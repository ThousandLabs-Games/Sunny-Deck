package com.thousandlabs.telecommande;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.wifi.WifiManager;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Télés Samsung associées par Wi-Fi. Une touche s'écrit « W<télé>,KEY_VOLUP » : elle marche donc aussi dans les séquences, le widget et les programmes. */
final class TeleWifi {
    private static final Map<String, Samsung> OUVERTES = new HashMap<>();
    interface Ordre { void faire(Samsung s) throws IOException; }
    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("telewifi", 0); }

    private static List<Upnp.Tele> parcourir(Context c, int ms) { WifiManager.MulticastLock m = null; try { m = ((WifiManager) c.getApplicationContext().getSystemService(Context.WIFI_SERVICE)).createMulticastLock("sunnydeck-tv"); m.acquire(); return Upnp.chercher(Ecran.adresses(), ms, 1900); } catch (RuntimeException e) { return new ArrayList<>(); } finally { if (m != null && m.isHeld()) m.release(); } }
    static String chercher(Context c) {
        JSONArray l = new JSONArray(); Set<String> vus = new HashSet<>(); for (Upnp.Tele t : parcourir(c, 4000)) { if (!vus.add(t.hote)) continue; String[] i = Samsung.infos(t.hote); if (i != null) try { l.put(new JSONObject().put("h", t.hote).put("n", i[0]).put("mod", i[1])); } catch (JSONException e) { /* suivante */ } } return l.toString();
    }
    /** Demande l'accord de la télé. Rend {"id","n"} ou {"err"}. */
    static String associer(Context c, String hote) {
        JSONObject r = new JSONObject();
        try {
            if (!hote.matches("\\d{1,3}(\\.\\d{1,3}){3}")) return r.put("err", "Adresse illisible.").toString(); String[] i = Samsung.infos(hote); if (i == null) return r.put("err", "Aucune télé Samsung compatible à cette adresse. Il faut un modèle de 2016 ou plus récent.").toString();
            Samsung s; try { s = new Samsung(hote, 8002, "", "", 45000); } catch (Samsung.Refus e) { return r.put("err", e.getMessage().equals("refus") ? "La télé a refusé. Sur la télé : Paramètres, Général, Gestionnaire de périphériques externes, puis autorisez Sunny Deck." : "La télé n’a pas répondu à la demande. Réessayez et choisissez Autoriser avec sa télécommande.").toString(); }
            String udn = ""; for (Upnp.Tele t : parcourir(c, 1500)) if (t.hote.equals(hote)) udn = t.id; String id = Long.toString(System.currentTimeMillis(), 36);
            prefs(c).edit().putString(id, new JSONObject().put("h", hote).put("j", s.jeton).put("m", i[2]).put("u", udn).put("e", s.empreinte).toString()).apply(); synchronized (OUVERTES) { OUVERTES.put(id, s); } return r.put("id", id).put("n", i[0]).toString();
        } catch (IOException e) { try { return r.put("err", "La télé ne répond pas. Vérifiez qu’elle est allumée et sur le même Wi-Fi.").toString(); } catch (JSONException z) { return "{}"; } } catch (JSONException e) { return "{}"; }
    }
    private static Samsung liaison(Context c, String id) throws IOException, JSONException {
        synchronized (OUVERTES) {
            Samsung s = OUVERTES.get(id); if (s != null) { if (s.vivante()) return s; s.fermer(); OUVERTES.remove(id); }
            String x = prefs(c).getString(id, null); if (x == null) throw new Samsung.Refus("absente"); JSONObject o = new JSONObject(x); String h = o.getString("h");
            try { s = new Samsung(h, 8002, o.optString("j"), o.optString("e"), 15000); }
            catch (Samsung.Refus e) { throw e; }
            catch (IOException e) { String n = null; if (!o.optString("u").isEmpty()) for (Upnp.Tele t : parcourir(c, 2500)) if (t.id.equals(o.optString("u")) && !t.hote.equals(h)) n = t.hote; if (n == null) throw e; o.put("h", n); s = new Samsung(n, 8002, o.optString("j"), o.optString("e"), 15000); } // la box a pu lui donner une autre adresse
            if (!s.jeton.equals(o.optString("j")) || !o.getString("h").equals(h)) { o.put("j", s.jeton); prefs(c).edit().putString(id, o.toString()).apply(); } OUVERTES.put(id, s); return s;
        }
    }
    static String faire(Context c, String id, Ordre r) {
        try { Samsung s = liaison(c, id); try { r.faire(s); } catch (IOException e) { s.fermer(); synchronized (OUVERTES) { OUVERTES.remove(id); } r.faire(liaison(c, id)); } return ""; }
        catch (Samsung.Refus e) { return e.getMessage().equals("absente") ? "Cette télé n’est plus associée. Ajoutez-la à nouveau." : e.getMessage().equals("change") ? "Cette télé a changé. Supprimez-la, puis ajoutez-la à nouveau." : "La télé n’a pas donné son accord."; }
        catch (IOException | JSONException e) { return "La télé ne répond pas. Elle est peut-être éteinte ou sur un autre Wi-Fi."; }
    }
    /** Ouvre la liaison à l'avance, sans rien dire si la télé est éteinte : elle peut alors signaler qu'elle attend du texte. */
    static void veiller(final Context c, final String id) {
        Thread t = new Thread(new Runnable() { public void run() { try { String x = prefs(c).getString(id, null); if (x == null) return; synchronized (OUVERTES) { Samsung s = OUVERTES.get(id); if (s != null && s.vivante()) return; } if (Samsung.infos(new JSONObject(x).getString("h")) != null) liaison(c, id); } catch (IOException | JSONException e) { /* pour plus tard */ } } }, "samsung-veille"); t.setDaemon(true); t.start();
    }
    static String nom(Samsung s) { synchronized (OUVERTES) { for (Map.Entry<String, Samsung> e : OUVERTES.entrySet()) if (e.getValue() == s) return e.getKey(); } return ""; }
    static String touche(Context c, String code) {
        int k = code.indexOf(','); if (k < 2) return "Commande illisible."; final String id = code.substring(1, k), t = code.substring(k + 1); String r = faire(c, id, new Ordre() { public void faire(Samsung s) throws IOException { s.touche(t); } });
        if (!r.isEmpty() && t.equals("KEY_POWER")) try { String m = new JSONObject(prefs(c).getString(id, "{}")).optString("m"); if (!m.isEmpty()) { Samsung.reveiller(m); return "Allumage demandé. Si la télé reste éteinte, utilisez l’infrarouge."; } } catch (Exception e) { /* message d'origine */ } return r;
    }
    static void oublier(Context c, String id) { prefs(c).edit().remove(id).apply(); synchronized (OUVERTES) { Samsung s = OUVERTES.remove(id); if (s != null) s.fermer(); } }
}
