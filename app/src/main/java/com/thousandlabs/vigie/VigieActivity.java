package com.thousandlabs.vigie;

import android.app.Activity;
import android.os.Bundle;
import android.view.WindowManager;

/** La même scène, ouverte à la main (bouton, réglages rapides). */
public class VigieActivity extends Activity {
    @Override protected void onCreate(Bundle b) { super.onCreate(b); getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); Ecran.encoche(getWindow()); SceneView v = new SceneView(this, false); v.quandToucher(new SceneView.Sortie() { public void sortir() { finish(); } }); setContentView(v); }
    @Override public void onWindowFocusChanged(boolean f) { super.onWindowFocusChanged(f); if (f) Ecran.plein(getWindow()); }
}
