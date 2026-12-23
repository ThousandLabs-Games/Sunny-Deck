package com.thousandlabs.telecommande;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.Calendar;

/** Programmes horaires : une seule alarme Android, réglée sur le prochain programme. */
public class Programmes extends BroadcastReceiver {
    static final String SONNE = "com.thousandlabs.telecommande.PROGRAMME";

    @Override public void onReceive(final Context c, final Intent i) {
        final Context a = c.getApplicationContext(); final PendingResult r = goAsync();
        Moteur.FIL.execute(new Runnable() { public void run() {
            android.os.PowerManager.WakeLock w = null;
            try {
                if (SONNE.equals(i.getAction())) { w = ((android.os.PowerManager) a.getSystemService(Context.POWER_SERVICE)).newWakeLock(1, "sunnydeck:programme"); w.acquire(60000); lancer(a, i.getLongExtra("quand", 0)); }
                planifier(a, i.getLongExtra("quand", 0));
            } catch (Throwable t) { android.util.Log.w("SunnyDeck", "programme", t); } finally { if (w != null && w.isHeld()) w.release(); r.finish(); }
        } });
    }
    private static void lancer(Context c, long quand) throws Exception {
        // Plus de 30 minutes de retard (téléphone éteint) : on n'envoie rien, pour ne pas allumer un appareil au mauvais moment.
        if (Math.abs(System.currentTimeMillis() - quand) > 1800000L) return;
        JSONArray l = Memoire.liste(Memoire.lire(c), "programmes");
        for (int k = 0; k < l.length(); k++) {
            JSONObject p = l.optJSONObject(k); if (p == null || !p.optBoolean("on") || prochain(p, quand - 1000) != quand) continue;
            String e = Moteur.executer(c, p.getJSONObject("pas"), 0);
            synchronized (Memoire.class) {
                JSONObject m = Memoire.lire(c), q = Memoire.trouver(Memoire.liste(m, "programmes"), p.optString("id"));
                if (q != null) { q.put("dernier", System.currentTimeMillis()); q.put("erreur", e); if (jours(q) == 0) q.put("on", false); Memoire.ecrire(c, m.toString()); }
            }
        }
        Runnable s = Moteur.signal; if (s != null) s.run();
    }
    static int jours(JSONObject p) { int b = 0; JSONArray j = Memoire.liste(p, "jours"); for (int i = 0; i < 7; i++) if (j.optInt(i) == 1) b |= 1 << i; return b; }
    /** Prochaine échéance après t. Les jours vont de lundi (0) à dimanche (6) ; aucun jour = une seule fois. */
    static long prochain(JSONObject p, long t) {
        int b = jours(p); Calendar d = Calendar.getInstance(); d.setTimeInMillis(t); d.set(Calendar.HOUR_OF_DAY, p.optInt("h")); d.set(Calendar.MINUTE, p.optInt("m")); d.set(Calendar.SECOND, 0); d.set(Calendar.MILLISECOND, 0);
        for (int i = 0; i < 9; i++) { int jour = (d.get(Calendar.DAY_OF_WEEK) + 5) % 7; if (d.getTimeInMillis() > t && (b == 0 || (b >> jour & 1) == 1)) return d.getTimeInMillis(); d.add(Calendar.DAY_OF_YEAR, 1); }
        return Long.MAX_VALUE;
    }
    static void planifier(Context c, long apres) {
        long t = Math.max(System.currentTimeMillis(), apres), q = Long.MAX_VALUE; JSONArray l = Memoire.liste(Memoire.lire(c), "programmes");
        for (int i = 0; i < l.length(); i++) { JSONObject p = l.optJSONObject(i); if (p != null && p.optBoolean("on")) q = Math.min(q, prochain(p, t)); }
        AlarmManager m = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        PendingIntent pi = PendingIntent.getBroadcast(c, 1, new Intent(c, Programmes.class).setAction(SONNE).putExtra("quand", q), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        m.cancel(pi); if (q == Long.MAX_VALUE) return;
        try { m.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, q, pi); } catch (SecurityException e) { m.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, q, pi); }
    }
}
