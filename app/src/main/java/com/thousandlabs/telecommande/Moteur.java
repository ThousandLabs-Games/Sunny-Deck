package com.thousandlabs.telecommande;

import android.content.Context;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/** Exécute une touche, un réglage de climatiseur ou une séquence, depuis l'appli, le widget ou un programme. */
final class Moteur {
    static final ExecutorService FIL = Executors.newSingleThreadExecutor();
    static final AtomicInteger ATTENTE = new AtomicInteger();
    /** Prévient l'écran ouvert que la mémoire a changé. */
    static volatile Runnable signal;

    /** Pas = {"c":"code"} ou {"a":"appareil","clim":"état"} ou {"s":"séquence"} ; "d" = attente après, en millisecondes. */
    static String executer(Context c, JSONObject pas, int niveau) {
        String r = "";
        if (pas.has("s")) {
            if (niveau > 0) return "";
            JSONObject s = Memoire.trouver(Memoire.liste(Memoire.lire(c), "sequences"), pas.optString("s")); if (s == null) return "Séquence supprimée.";
            JSONArray l = Memoire.liste(s, "pas"); for (int i = 0; i < l.length(); i++) { JSONObject p = l.optJSONObject(i); if (p == null) continue; String e = executer(c, p, 1); if (!e.isEmpty()) r = e; dormir(p.optInt("d", 700)); }
            return r;
        }
        if (pas.has("clim")) return clim(c, pas.optString("a"), pas.optString("clim"));
        String k = pas.optString("c"); return k.startsWith("W") ? TeleWifi.touche(c, k) : Infra.envoyer(c, k);
    }
    /** Certaines clims ne reçoivent que les changements : il faut donc retenir le dernier réglage envoyé. */
    static String clim(Context c, String id, String etat) {
        synchronized (Memoire.class) {
            try {
                JSONObject m = Memoire.lire(c), a = Memoire.trouver(Memoire.liste(m, "appareils"), id); if (a == null) return "Appareil supprimé.";
                JSONObject k = a.getJSONObject("clim"); String r = Infra.envoyer(c, "C" + k.getInt("p") + "," + k.getInt("m") + ";" + etat + ";" + k.optString("etat"));
                if (r.isEmpty()) { k.put("etat", etat); Memoire.ecrire(c, m.toString()); Runnable s = signal; if (s != null) s.run(); }
                return r;
            } catch (Exception e) { return "Réglage illisible."; }
        }
    }
    static void dormir(long ms) { try { Thread.sleep(Math.max(0, Math.min(60000, ms))); } catch (InterruptedException e) { } }
}
