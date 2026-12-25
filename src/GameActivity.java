package com.ivvy.ds;

import android.app.Activity;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.*;
import java.io.DataInputStream;

public class GameActivity extends Activity {
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setFitsSystemWindows(true);
        root.setBackgroundColor(Color.BLACK);
        root.addView(screen("Tela superior\n" + header()));
        root.addView(screen("Tela inferior\n(ainda sem emulação)"));
        setContentView(root);
    }

    private TextView screen(String text) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setGravity(Gravity.CENTER);
        t.setTextColor(Color.WHITE);
        t.setBackgroundColor(Color.rgb(35, 35, 45));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, 0, 1);
        p.setMargins(8, 8, 8, 8);
        t.setLayoutParams(p);
        return t;
    }

    private String header() {
        try {
            DataInputStream in = new DataInputStream(getContentResolver().openInputStream(getIntent().getData()));
            byte[] h = new byte[16];
            in.readFully(h);
            in.close();
            return new String(h, 0, 12, "US-ASCII").trim() + " [" + new String(h, 12, 4, "US-ASCII") + "]";
        } catch (Exception e) {
            return "ROM inválida";
        }
    }
}
