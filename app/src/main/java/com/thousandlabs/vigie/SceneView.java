package com.thousandlabs.vigie;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.RectF;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.format.DateFormat;
import android.view.MotionEvent;
import android.view.View;
import java.io.File;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Affiche la scène à 30 images par seconde ; les préparations longues se font en arrière-plan. */
public class SceneView extends View {
    interface Sortie { void sortir(); }
    private final Handler ui = new Handler(Looper.getMainLooper());
    private ExecutorService fond;
    private final Decor.Etat e = new Decor.Etat();
    private final boolean apercu; private Sortie sortie;
    private Decor decor; private boolean prepare, visible; private int generation;
    private final long debut = SystemClock.uptimeMillis();
    private long lent, rapide, imageLe, fonduLe; private int rang = -1; private List<File> images = new ArrayList<File>(); private boolean charge;

    public SceneView(Context c, boolean apercu) { super(c); this.apercu = apercu; }
    void quandToucher(Sortie s) { sortie = s; }
    /** Relit les réglages. */
    void recharger() { generation++; decor = null; e.image = e.imageAvant = null; rang = -1; imageLe = 0; lent = 0; rapide = 0; prepare = false; charge = false; invalidate(); }

    @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); fond = Executors.newSingleThreadExecutor(); recharger(); }
    @Override protected void onDetachedFromWindow() { super.onDetachedFromWindow(); generation++; if (fond != null) fond.shutdownNow(); decor = null; e.image = e.imageAvant = null; }
    @Override protected void onWindowVisibilityChanged(int v) { super.onWindowVisibilityChanged(v); visible = v == VISIBLE; if (visible) invalidate(); }
    @Override protected void onSizeChanged(int w, int h, int a, int b) { super.onSizeChanged(w, h, a, b); recharger(); }

    private void faire(Runnable r) { if (fond != null && !fond.isShutdown()) fond.execute(r); }
    private void preparerDecor() {
        final int w = getWidth(), h = getHeight(), m = Infos.minute(), g = generation; if (prepare || w < 10 || h < 10) return; prepare = true; final Context c = getContext().getApplicationContext();
        faire(new Runnable() { public void run() { Decor n; try { n = new Decor(w, h, m, Reglages.titre(c), Reglages.texte(c)); } catch (OutOfMemoryError x) { n = null; } final Decor d = n; ui.post(new Runnable() { public void run() { if (g != generation) return; prepare = false; if (d != null) { decor = d; invalidate(); } } }); } });
    }
    private void suivante() {
        if (charge) return; charge = true; final int g = generation, max = Math.max(getWidth(), getHeight()) * 2 / 3, r = rang; final Context c = getContext().getApplicationContext();
        faire(new Runnable() { public void run() { final List<File> l = Images.liste(c); final int n = l.isEmpty() ? -1 : r < 0 ? new Random().nextInt(l.size()) : (r + 1) % l.size(); final Bitmap b = n < 0 ? null : Images.lire(l.get(n), Math.max(480, max)); if (b != null) b.prepareToDraw();
            ui.post(new Runnable() { public void run() { if (g != generation) return; charge = false; images = l; rang = n; imageLe = SystemClock.uptimeMillis(); if (b != null) { e.imageAvant = e.image; e.image = b; e.fondu = 0; fonduLe = imageLe; } } }); } });
    }
    private void lenteMaj(long t) {
        final Context c = getContext(); Date d = new Date(); e.heure = new java.text.SimpleDateFormat(DateFormat.is24HourFormat(c) ? "HH:mm" : "h:mm", Locale.FRENCH).format(d); e.date = Reglages.oui(c, "date") ? Infos.date() : ""; e.remplir = Reglages.oui(c, "remplir");
        Infos.batterie(c, e); if (!Reglages.oui(c, "batterie")) { e.batterie = ""; e.detail = ""; }
        int m = Infos.minute(); e.sombre = !apercu && Reglages.oui(c, "nuit") && (m >= 23 * 60 || m < 6 * 60); e.montrerMusique = Reglages.oui(c, "musique");
        String[][] w = Reglages.oui(c, "meteo") ? Meteo.derniere(c) : null; e.meteo = w == null ? "" : w[0][0]; e.meteoCode = w == null ? -1 : Integer.parseInt(w[0][1]); e.ville = Reglages.p(c).getString("ville", "");
        if (Reglages.oui(c, "meteo") && Meteo.ancienne(c)) { final Context a = c.getApplicationContext(); faire(new Runnable() { public void run() { Meteo.actualiser(a); } }); }
        if (decor == null || Math.abs(decor.minute - m) >= 4) preparerDecor(); lent = t;
    }
    @Override protected void onDraw(Canvas c) {
        long t = SystemClock.uptimeMillis(); if (lent == 0 || t - lent > 5000) lenteMaj(t); if (e.montrerMusique && (rapide == 0 || t - rapide > 1500)) { Infos.musique(getContext(), e); rapide = t; }
        if (decor == null) c.drawColor(0xFF14233F);
        else {
            if (Reglages.oui(getContext(), "images") && (e.image == null && imageLe == 0 || images.size() > 1 && t - imageLe >= Reglages.intervalle(getContext()) * 1000L)) suivante();
            if (e.fondu < 1) { e.fondu = Math.min(1, (t - fonduLe) / 900f); if (e.fondu >= 1) e.imageAvant = null; }
            decor.dessiner(c, (t - debut) / 1000f, e);
        }
        if (visible) postInvalidateDelayed(e.sombre ? 60 : 24);
    }
    private float ax, ay;
    @Override public boolean onTouchEvent(MotionEvent m) {
        if (apercu) return false; if (m.getAction() == MotionEvent.ACTION_DOWN) { ax = m.getX(); ay = m.getY(); return true; } if (m.getAction() != MotionEvent.ACTION_UP) return true;
        if (decor != null && e.montrerMusique) for (int i = 0; i < 3; i++) { RectF b = decor.boutons[i]; if (b.contains(ax, ay)) { if (b.contains(m.getX(), m.getY())) { Infos.touche(getContext(), i); rapide = SystemClock.uptimeMillis() - 1100; } return true; } }
        if (sortie != null) sortie.sortir(); return true;
    }
}
