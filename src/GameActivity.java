package com.ivvy.ds;

import android.app.Activity;
import android.database.Cursor;
import android.graphics.*;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import java.io.*;
import android.media.*;
import java.util.concurrent.*;

public class GameActivity extends Activity implements SurfaceHolder.Callback {
    private final Bitmap frame = Bitmap.createBitmap(256, 384, Bitmap.Config.RGB_565);
    private final Rect dst = new Rect();
    private volatile int keys, x, y;
    private volatile boolean down, running;
    private boolean loaded;
    private Thread thread;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setFitsSystemWindows(true);
        root.setBackgroundColor(Color.BLACK);
        SurfaceView view = new SurfaceView(this);
        view.getHolder().addCallback(this);
        view.setOnTouchListener((v, ev) -> {
            float px = (ev.getX() - dst.left) / Math.max(1, dst.width());
            float py = (ev.getY() - dst.top) / Math.max(1, dst.height());
            x = (int) (px * 65535) - 32768;
            y = (int) (py * 65535) - 32768;
            down = ev.getAction() != MotionEvent.ACTION_UP && ev.getAction() != MotionEvent.ACTION_CANCEL
                    && px >= 0 && px < 1 && py >= 0 && py < 1;
            return true;
        });
        root.addView(view, new LinearLayout.LayoutParams(-1, 0, 1));
        root.addView(row(new String[]{"L", "↑", "SEL", "START", "X", "R"}, new int[]{10, 4, 2, 3, 9, 11}));
        root.addView(row(new String[]{"←", "↓", "→", "Y", "B", "A"}, new int[]{6, 5, 7, 1, 0, 8}));
        setContentView(root);
    }

    private LinearLayout row(String[] labels, int[] ids) {
        LinearLayout line = new LinearLayout(this);
        for (int i = 0; i < ids.length; i++) {
            final int bit = 1 << ids[i];
            Button b = new Button(this);
            b.setText(labels[i]);
            b.setTextSize(12);
            b.setOnTouchListener((v, ev) -> {
                if (ev.getAction() == MotionEvent.ACTION_DOWN) keys |= bit;
                if (ev.getAction() == MotionEvent.ACTION_UP || ev.getAction() == MotionEvent.ACTION_CANCEL) keys &= ~bit;
                return false;
            });
            line.addView(b, new LinearLayout.LayoutParams(0, -2, 1));
        }
        return line;
    }

    @Override public void surfaceCreated(SurfaceHolder holder) {
        running = true;
        thread = new Thread(() -> emulate(holder));
        thread.start();
    }

    @Override public void surfaceChanged(SurfaceHolder h, int format, int width, int height) {
        float scale = Math.min(width / 256f, height / 384f);
        int w = (int) (256 * scale), hh = (int) (384 * scale);
        dst.set((width - w) / 2, (height - hh) / 2, (width + w) / 2, (height + hh) / 2);
    }

    @Override public void surfaceDestroyed(SurfaceHolder holder) {
        running = false;
        try { thread.join(); } catch (InterruptedException ignored) { }
    }

    private void emulate(SurfaceHolder holder) {
        if (!loaded) {
            try {
                loaded = Core.load(copyRom().getPath(), getFilesDir().getPath());
            } catch (IOException e) {
                loaded = false;
            }
            if (!loaded) {
                runOnUiThread(() -> Toast.makeText(this, "Não consegui abrir a ROM", Toast.LENGTH_LONG).show());
                return;
            }
        }
        android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_DISPLAY);
        int min = AudioTrack.getMinBufferSize(44100, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT);
        AudioTrack audio = new AudioTrack(AudioManager.STREAM_MUSIC, 44100, AudioFormat.CHANNEL_OUT_STEREO,
                AudioFormat.ENCODING_PCM_16BIT, Math.max(min, 16384), AudioTrack.MODE_STREAM);
        ExecutorService screen = Executors.newSingleThreadExecutor();
        ExecutorService sound = Executors.newSingleThreadExecutor();
        Semaphore slots = new Semaphore(4);
        Bitmap show = frame.copy(Bitmap.Config.RGB_565, true);
        Canvas copy = new Canvas(show);
        Future<?> draw = null;
        short[] pcm = new short[8192];
        long cost = 0;
        int count = 0, skip = 1;
        String[] info = {"medindo..."};
        long mark = System.nanoTime();
        Paint paint = new Paint();
        paint.setColor(Color.GREEN);
        paint.setTextSize(32);
        audio.play();
        while (running) {
            long start = System.nanoTime();
            int r = Core.step(frame, keys, x, y, down, pcm);
            cost += System.nanoTime() - start;
            if ((r & 0x10000) != 0 && (draw == null || draw.isDone())) {
                copy.drawBitmap(frame, 0, 0, null);
                draw = screen.submit(() -> {
                    Canvas c = holder.lockHardwareCanvas();
                    if (c == null) return;
                    c.drawColor(Color.BLACK);
                    c.drawBitmap(show, null, dst, null);
                    c.drawText(info[0], 16, 40, paint);
                    holder.unlockCanvasAndPost(c);
                });
            }
            short[] chunk = java.util.Arrays.copyOf(pcm, r & 0xffff);
            slots.acquireUninterruptibly();
            sound.execute(() -> {
                audio.write(chunk, 0, chunk.length);
                slots.release();
            });
            if (++count == 60) {
                long ms = cost / count / 1_000_000L;
                long now = System.nanoTime();
                info[0] = (60_000_000_000L / (now - mark)) + " fps | nucleo " + ms + " ms | pulo " + skip;
                mark = now;
                if (ms >= 15 && skip < 4) Core.setSkip(++skip);
                else if (ms < 10 && skip > 1) Core.setSkip(--skip);
                cost = 0;
                count = 0;
            }
        }
        screen.shutdown();
        sound.shutdown();
        try {
            screen.awaitTermination(1, TimeUnit.SECONDS);
            sound.awaitTermination(1, TimeUnit.SECONDS);
        } catch (InterruptedException ignored) { }
        audio.release();
    }

    private File copyRom() throws IOException {
        String name = "jogo.nds";
        try (Cursor c = getContentResolver().query(getIntent().getData(), new String[]{"_display_name"}, null, null, null)) {
            if (c != null && c.moveToFirst()) name = c.getString(0);
        }
        File out = new File(getCacheDir(), name);
        long size;
        try (android.os.ParcelFileDescriptor fd = getContentResolver().openFileDescriptor(getIntent().getData(), "r")) {
            size = fd.getStatSize();
        }
        if (out.length() == size) return out;
        try (InputStream in = getContentResolver().openInputStream(getIntent().getData());
             OutputStream os = new FileOutputStream(out)) {
            byte[] buf = new byte[65536];
            for (int n; (n = in.read(buf)) > 0; ) os.write(buf, 0, n);
        }
        return out;
    }

    @Override protected void onDestroy() {
        super.onDestroy();
        if (isFinishing()) {
            if (loaded) Core.close();
            android.os.Process.killProcess(android.os.Process.myPid());
        }
    }
}
