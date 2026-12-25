package com.ivvy.ds;

import android.graphics.Bitmap;

final class Core {
    static {
        System.loadLibrary("retro");
        System.loadLibrary("ivvy");
    }
    static native boolean load(String rom, String dir);
    static native void step(Bitmap frame, int keys, int x, int y, boolean down);
    static native void close();
}
