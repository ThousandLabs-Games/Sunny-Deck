package com.thousandlabs.vigie;

import android.os.Build;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;

final class Ecran {
    private Ecran() { }
    static void encoche(Window w) { if (w == null || Build.VERSION.SDK_INT < 28) return; try { WindowManager.LayoutParams a = w.getAttributes(); WindowManager.LayoutParams.class.getField("layoutInDisplayCutoutMode").setInt(a, 1); w.setAttributes(a); } catch (Exception e) { w.getAttributes(); } }
    static void plein(Window w) { w.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION); }
}
