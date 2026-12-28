package com.thousandlabs.telecommande;

import android.app.AppOpsManager;
import android.app.usage.NetworkStats;
import android.app.usage.NetworkStatsManager;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.net.ConnectivityManager;
import android.os.Build;
import android.os.Process;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Données consommées par appli, lues dans les statistiques d'Android. Rien ne quitte le téléphone. */
final class Donnees {
    private Donnees() { }
    private static final Map<String, String> ICONES = new HashMap<>();

    static boolean permis(Context c) {
        AppOpsManager a = (AppOpsManager) c.getSystemService(Context.APP_OPS_SERVICE);
        int m = Build.VERSION.SDK_INT >= 29 ? a.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.getPackageName()) : a.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.getPackageName());
        return m == AppOpsManager.MODE_ALLOWED;
    }

    /** periode : 0 aujourd'hui, 1 sept jours, 2 ce mois, 3 trente jours, 4 depuis le jour du mois « debut » (forfait). */
    static String lire(Context c, int periode, boolean wifi, int debut) {
        try {
            if (!permis(c)) return new JSONObject().put("perm", false).toString();
            Calendar k = Calendar.getInstance(); long fin = k.getTimeInMillis() + 60000;
            k.set(Calendar.HOUR_OF_DAY, 0); k.set(Calendar.MINUTE, 0); k.set(Calendar.SECOND, 0); k.set(Calendar.MILLISECOND, 0);
            if (periode == 1) k.add(Calendar.DAY_OF_MONTH, -6); else if (periode == 2) k.set(Calendar.DAY_OF_MONTH, 1); else if (periode == 3) k.add(Calendar.DAY_OF_MONTH, -29);
            else if (periode == 4) { int j = Math.max(1, Math.min(28, debut)); if (k.get(Calendar.DAY_OF_MONTH) < j) k.add(Calendar.MONTH, -1); k.set(Calendar.DAY_OF_MONTH, j); }
            long depuis = k.getTimeInMillis();
            NetworkStatsManager n = (NetworkStatsManager) c.getSystemService(Context.NETWORK_STATS_SERVICE); int type = wifi ? ConnectivityManager.TYPE_WIFI : ConnectivityManager.TYPE_MOBILE;
            Map<Integer, long[]> par = new HashMap<>(); long total = 0;
            NetworkStats s = n.querySummary(type, null, depuis, fin); NetworkStats.Bucket b = new NetworkStats.Bucket();
            try { while (s.hasNextBucket()) { s.getNextBucket(b); long[] x = par.get(b.getUid()); if (x == null) par.put(b.getUid(), x = new long[2]); x[0] += b.getRxBytes(); x[1] += b.getTxBytes(); total += b.getRxBytes() + b.getTxBytes(); } } finally { s.close(); }
            PackageManager pm = c.getPackageManager(); List<JSONObject> l = new ArrayList<>(); Map<String, JSONObject> noms = new HashMap<>();
            for (Map.Entry<Integer, long[]> e : par.entrySet()) {
                long t = e.getValue()[0] + e.getValue()[1]; if (t <= 0) continue; int uid = e.getKey(); String nom, paquet = ""; boolean sys = false;
                String[] p = uid >= Process.FIRST_APPLICATION_UID ? pm.getPackagesForUid(uid) : null;
                if (uid == NetworkStats.Bucket.UID_REMOVED) nom = "Applis désinstallées";
                else if (uid == NetworkStats.Bucket.UID_TETHERING) nom = "Partage de connexion";
                else if (p == null || p.length == 0) { nom = "Système Android"; sys = true; }
                else { paquet = p[0]; nom = paquet; for (String x : p) try { ApplicationInfo a = pm.getApplicationInfo(x, 0); nom = String.valueOf(pm.getApplicationLabel(a)); paquet = x; break; } catch (PackageManager.NameNotFoundException z) { /* paquet suivant */ } }
                String cle = sys ? "systeme" : paquet.isEmpty() ? nom : paquet; JSONObject o = noms.get(cle);
                if (o == null) { o = new JSONObject().put("n", nom).put("p", paquet).put("rx", 0L).put("tx", 0L); if (!paquet.isEmpty()) o.put("ic", icone(pm, paquet)); noms.put(cle, o); l.add(o); }
                o.put("rx", o.getLong("rx") + e.getValue()[0]).put("tx", o.getLong("tx") + e.getValue()[1]);
            }
            Collections.sort(l, (x, y) -> Long.compare(y.optLong("rx") + y.optLong("tx"), x.optLong("rx") + x.optLong("tx")));
            JSONArray a = new JSONArray(); for (JSONObject o : l) a.put(o);
            return new JSONObject().put("perm", true).put("tot", total).put("l", a).put("depuis", depuis).toString();
        } catch (SecurityException e) { return erreur("Android refuse de donner ces chiffres sur ce téléphone."); }
        catch (Exception e) { return erreur("Les chiffres n’ont pas pu être lus. Réessayez."); }
    }
    private static String erreur(String m) { try { return new JSONObject().put("perm", true).put("err", m).toString(); } catch (JSONException e) { return "{}"; } }

    private static synchronized String icone(PackageManager pm, String p) {
        String s = ICONES.get(p); if (s != null) return s;
        try { Drawable d = pm.getApplicationIcon(p); Bitmap b = Bitmap.createBitmap(72, 72, Bitmap.Config.ARGB_8888); Canvas k = new Canvas(b); d.setBounds(0, 0, 72, 72); d.draw(k); ByteArrayOutputStream o = new ByteArrayOutputStream(); b.compress(Bitmap.CompressFormat.PNG, 100, o); s = "data:image/png;base64," + Base64.encodeToString(o.toByteArray(), Base64.NO_WRAP); }
        catch (Exception e) { s = ""; }
        ICONES.put(p, s); return s;
    }
}
