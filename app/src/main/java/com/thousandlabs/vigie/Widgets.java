package com.thousandlabs.vigie;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.*;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.os.SystemClock;
import android.util.TypedValue;
import android.widget.RemoteViews;
import java.io.File;
import java.util.Calendar;
import java.util.List;

/** Les cinq widgets Log Pose. Aucun service ne tourne : Android les réveille toutes les 5 minutes environ, écran allumé. */
public class Widgets extends AppWidgetProvider {
    public static class Horloge extends Widgets { }
    public static class Batterie extends Widgets { }
    public static class Ciel extends Widgets { }
    public static class Avis extends Widgets { }
    public static class Compas extends Widgets { }
    static final Class<?>[] TOUS = {Compas.class, Horloge.class, Batterie.class, Ciel.class, Avis.class};
    static final String MAJ = "com.thousandlabs.vigie.MAJ", TOUCHE = "com.thousandlabs.vigie.TOUCHE";

    @Override public void onReceive(final Context c, Intent i) {
        String a = i.getAction(); if (MAJ.equals(a)) { arriere(c, false); return; }
        if (TOUCHE.equals(a)) { if (this instanceof Avis) { android.content.SharedPreferences p = Reglages.p(c); p.edit().putInt("a_dec", p.getInt("a_dec", 0) + 1).apply(); arriere(c, false); } else arriere(c, this instanceof Ciel || this instanceof Compas); return; }
        super.onReceive(c, i);
    }
    @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) { programmer(c); arriere(c, false); }
    @Override public void onAppWidgetOptionsChanged(Context c, AppWidgetManager m, int id, Bundle o) { arriere(c, false); }
    @Override public void onDisabled(Context c) { if (!presents(c)) ((AlarmManager) c.getSystemService(Context.ALARM_SERVICE)).cancel(reveil(c)); }

    private void arriere(final Context c, final boolean forcer) {
        final BroadcastReceiver.PendingResult r = goAsync(); final Context a = c.getApplicationContext();
        new Thread(new Runnable() { public void run() { try { AppWidgetManager m = AppWidgetManager.getInstance(a); dessiner(a); if (m.getAppWidgetIds(new ComponentName(a, Ciel.class)).length + m.getAppWidgetIds(new ComponentName(a, Compas.class)).length > 0 && (forcer || Meteo.ancienne(a)) && Meteo.actualiser(a)) { dessiner(a, m, Ciel.class); dessiner(a, m, Compas.class); } } catch (Throwable t) { android.util.Log.w("Vigie", "widget", t); } finally { if (r != null) r.finish(); } } }).start();
    }
    static boolean presents(Context c) { AppWidgetManager m = AppWidgetManager.getInstance(c); for (Class<?> k : TOUS) if (m.getAppWidgetIds(new ComponentName(c, k)).length > 0) return true; return false; }
    private static PendingIntent reveil(Context c) { return PendingIntent.getBroadcast(c, 1, new Intent(c, Batterie.class).setAction(MAJ), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT); }
    static void programmer(Context c) { ((AlarmManager) c.getSystemService(Context.ALARM_SERVICE)).setInexactRepeating(AlarmManager.ELAPSED_REALTIME, SystemClock.elapsedRealtime() + 300000, 300000, reveil(c)); }
    static void dessiner(Context c) { AppWidgetManager m = AppWidgetManager.getInstance(c); for (Class<?> k : TOUS) dessiner(c, m, k); }

    /** L'avis du jour : change chaque jour, ou quand on le touche. */
    static File duJour(Context c) { List<File> l = Images.liste(c); if (l.isEmpty()) return null; Calendar d = Calendar.getInstance(); long n = d.get(Calendar.YEAR) * 366L + d.get(Calendar.DAY_OF_YEAR) + Reglages.p(c).getInt("a_dec", 0); return l.get((int) (n % l.size())); }
    static Bitmap image(Context c, Class<?> k, int w, int h) {
        int mi = Infos.minute(); if (k == Horloge.class) return Cartes.horloge(w, h, mi);
        if (k == Batterie.class) { Decor.Etat e = new Decor.Etat(); Infos.batterie(c, e); return Cartes.batterie(w, h, mi, e.niveau, e.charge, e.detail, Reglages.titre(c), Reglages.texte(c)); }
        if (k == Compas.class) { Decor.Etat e = new Decor.Etat(); Infos.batterie(c, e); String[][] m = Meteo.derniere(c); return Cartes.compas(Math.min(w, h), mi, e.niveau, e.charge, m == null ? "" : m[0][0], m == null ? -1 : Integer.parseInt(m[0][1]), Reglages.titre(c), Reglages.texte(c)); }
        if (k == Ciel.class) { String v = Reglages.p(c).getString("ville", ""); String[][] m = Meteo.derniere(c); if (m == null) return Cartes.meteo(w, h, mi, v.isEmpty() ? "dans La Vigie" : v, "--°", v.isEmpty() ? "Choisissez une ville" : "En attente de réseau", -1, null, Reglages.titre(c), Reglages.texte(c)); String[][] j = new String[m.length - 1][]; System.arraycopy(m, 1, j, 0, j.length); int code = Integer.parseInt(m[0][1]); return Cartes.meteo(w, h, mi, v, m[0][0], Cartes.ciel(code), code, j, Reglages.titre(c), Reglages.texte(c)); }
        File f = duJour(c); return Cartes.avis(w, h, f == null ? null : Images.lire(f, 560), f == null ? "Inconnu" : Reglages.p(c).getString("n_" + f.getName(), "Pirate"), f == null ? "" : Reglages.p(c).getString("p_" + f.getName(), ""), Reglages.affiche(c), Reglages.texte(c));
    }
    static void dessiner(Context c, AppWidgetManager m, Class<?> k) {
        float d = c.getResources().getDisplayMetrics().density; for (int id : m.getAppWidgetIds(new ComponentName(c, k))) {
            Bundle o = m.getAppWidgetOptions(id); int w = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0), h = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0); if (w < 40) w = k == Avis.class ? 150 : 300; if (h < 40) h = k == Avis.class ? 210 : 130; w = Math.min(900, Math.round(w * d)); h = Math.min(900, Math.round(h * d)); if (k == Compas.class) w = h = Math.min(640, Math.min(w, h)); else if (k != Avis.class) h = Math.min(h, Math.round(w * .62f));
            RemoteViews v = new RemoteViews(c.getPackageName(), k == Compas.class ? R.layout.widget_compas : k == Horloge.class ? R.layout.widget_horloge : R.layout.widget_image); v.setImageViewBitmap(R.id.fond, image(c, k, w, h));
            if (k == Compas.class) { v.setTextViewTextSize(R.id.heure, TypedValue.COMPLEX_UNIT_PX, w * .145f); v.setViewPadding(R.id.textes, 0, Math.round(w * .32f), 0, 0); }
            if (k == Horloge.class) { v.setTextViewTextSize(R.id.heure, TypedValue.COMPLEX_UNIT_PX, Math.min(h * .44f, w * .25f)); v.setTextViewTextSize(R.id.date, TypedValue.COMPLEX_UNIT_PX, Math.min(h * .135f, w * .075f)); int g = Math.round(h * .11f); v.setViewPadding(R.id.textes, g, Math.round(h * .03f), g, 0); }
            PendingIntent p = k == Horloge.class ? PendingIntent.getActivity(c, 2, new Intent(c, VigieActivity.class), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT) : k == Ciel.class && Reglages.p(c).getString("lat", "").isEmpty() ? PendingIntent.getActivity(c, 3, new Intent(c, MainActivity.class), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT) : PendingIntent.getBroadcast(c, 4, new Intent(c, k).setAction(TOUCHE), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            v.setOnClickPendingIntent(R.id.racine, p); m.updateAppWidget(id, v);
        }
    }
}
