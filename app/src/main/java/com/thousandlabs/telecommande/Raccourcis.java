package com.thousandlabs.telecommande;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.view.View;
import android.widget.RemoteViews;
import android.widget.Toast;
import org.json.JSONArray;
import org.json.JSONObject;

/** Widget d'accueil : jusqu'à huit raccourcis (touche, réglage de clim ou séquence). */
public class Raccourcis extends AppWidgetProvider {
    static final String APPUI = "com.thousandlabs.telecommande.APPUI";
    private static final int[] CASES = {R.id.c0, R.id.c1, R.id.c2, R.id.c3, R.id.c4, R.id.c5, R.id.c6, R.id.c7}, IMAGES = {R.id.i0, R.id.i1, R.id.i2, R.id.i3, R.id.i4, R.id.i5, R.id.i6, R.id.i7}, TEXTES = {R.id.t0, R.id.t1, R.id.t2, R.id.t3, R.id.t4, R.id.t5, R.id.t6, R.id.t7};

    @Override public void onReceive(final Context c, Intent i) {
        if (!APPUI.equals(i.getAction())) { super.onReceive(c, i); return; }
        final Context a = c.getApplicationContext(); final String id = String.valueOf(i.getStringExtra("id")); final PendingResult r = goAsync();
        Moteur.FIL.execute(new Runnable() { public void run() {
            String e; try { JSONObject f = Memoire.trouver(Memoire.liste(Memoire.lire(a), "favoris"), id); e = f == null ? "Raccourci supprimé." : Moteur.executer(a, f.getJSONObject("pas"), 0); } catch (Throwable t) { e = "Raccourci illisible."; }
            final String m = e; if (!m.isEmpty()) new android.os.Handler(android.os.Looper.getMainLooper()).post(new Runnable() { public void run() { Toast.makeText(a, m, Toast.LENGTH_LONG).show(); } });
            r.finish();
        } });
    }
    @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) { dessiner(c); }

    static int image(String cat) {
        if ("clim".equals(cat)) return R.drawable.w_clim; if ("tv".equals(cat) || "decodeur".equals(cat) || "boxtv".equals(cat)) return R.drawable.w_tv;
        if ("ventilo".equals(cat)) return R.drawable.w_ventilo; if ("lampe".equals(cat)) return R.drawable.w_lampe; if ("audio".equals(cat)) return R.drawable.w_audio;
        if ("sequence".equals(cat)) return R.drawable.w_sequence; return R.drawable.w_marche;
    }
    static void dessiner(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c); int[] ids = m.getAppWidgetIds(new ComponentName(c, Raccourcis.class)); if (ids.length == 0) return;
        JSONArray l = Memoire.liste(Memoire.lire(c), "favoris"); RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.raccourcis); int n = Math.min(8, l.length());
        for (int i = 0; i < 8; i++) {
            JSONObject f = i < n ? l.optJSONObject(i) : null; v.setViewVisibility(CASES[i], f == null ? (n > 0 && i < (n > 4 ? 8 : 4) ? View.INVISIBLE : View.GONE) : View.VISIBLE); if (f == null) continue;
            v.setTextViewText(TEXTES[i], f.optString("nom")); v.setImageViewResource(IMAGES[i], image(f.optString("cat"))); v.setContentDescription(CASES[i], f.optString("nom"));
            v.setOnClickPendingIntent(CASES[i], PendingIntent.getBroadcast(c, 100 + i, new Intent(c, Raccourcis.class).setAction(APPUI).putExtra("id", f.optString("id")), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
        }
        v.setViewVisibility(R.id.rang2, n > 4 ? View.VISIBLE : View.GONE); v.setViewVisibility(R.id.vide, n == 0 ? View.VISIBLE : View.GONE);
        v.setOnClickPendingIntent(R.id.vide, PendingIntent.getActivity(c, 2, new Intent(c, MainActivity.class), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
        m.updateAppWidget(ids, v);
    }
}
