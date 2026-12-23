package com.thousandlabs.telecommande;

import android.content.Context;
import org.json.JSONArray;
import org.json.JSONObject;

/** Tout ce que l'utilisateur a réglé, dans un seul texte JSON : appareils, séquences, programmes, raccourcis. */
final class Memoire {
    static String texte(Context c) { return c.getSharedPreferences("telecommande", 0).getString("etat", "{}"); }
    static void ecrire(Context c, String s) { c.getSharedPreferences("telecommande", 0).edit().putString("etat", s).apply(); }
    static synchronized JSONObject lire(Context c) { try { return new JSONObject(texte(c)); } catch (Exception e) { return new JSONObject(); } }
    static JSONArray liste(JSONObject o, String cle) { JSONArray a = o.optJSONArray(cle); return a == null ? new JSONArray() : a; }
    static JSONObject trouver(JSONArray a, String id) { for (int i = 0; i < a.length(); i++) { JSONObject o = a.optJSONObject(i); if (o != null && id.equals(o.optString("id"))) return o; } return null; }
}
