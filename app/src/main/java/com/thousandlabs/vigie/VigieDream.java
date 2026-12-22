package com.thousandlabs.vigie;

import android.service.dreams.DreamService;
import android.view.KeyEvent;

/** Économiseur d'écran : Android le lance tout seul pendant la charge. */
public class VigieDream extends DreamService {
    @Override public void onAttachedToWindow() {
        super.onAttachedToWindow(); setInteractive(true); setFullscreen(true); Ecran.encoche(getWindow()); SceneView v = new SceneView(this, false); v.quandToucher(new SceneView.Sortie() { public void sortir() { finish(); } }); setContentView(v);
        int m = Infos.minute(); if (Reglages.oui(this, "nuit") && (m >= 23 * 60 || m < 6 * 60)) setScreenBright(false);
    }
    @Override public boolean dispatchKeyEvent(KeyEvent e) { if (e.getKeyCode() == KeyEvent.KEYCODE_BACK) { finish(); return true; } return super.dispatchKeyEvent(e); }
}
