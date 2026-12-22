package com.thousandlabs.vigie;

import android.content.Context;
import android.content.SharedPreferences;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.text.SimpleDateFormat;
import java.util.*;
import org.json.*;

/** Météo Open-Meteo : sans compte ni clé. Seules les coordonnées de la ville choisie sont envoyées. */
final class Meteo {
    private Meteo() { }
    private static volatile boolean encours; private static volatile long essai; private static volatile String derniers = "";
    static String lire(String u) throws Exception {
        HttpURLConnection h = (HttpURLConnection) new URL(u).openConnection(); h.setConnectTimeout(9000); h.setReadTimeout(9000);
        try { InputStream in = h.getInputStream(); ByteArrayOutputStream o = new ByteArrayOutputStream(); byte[] b = new byte[8192]; int n; while ((n = in.read(b)) > 0 && o.size() < 500000) o.write(b, 0, n); return o.toString("UTF-8"); } finally { h.disconnect(); }
    }
    /** Résultats : {nom complet, nom court, latitude, longitude}. */
    static List<String[]> chercher(String q) throws Exception {
        JSONArray a = new JSONObject(lire("https://geocoding-api.open-meteo.com/v1/search?count=8&language=fr&name=" + URLEncoder.encode(q, "UTF-8"))).optJSONArray("results"); List<String[]> l = new ArrayList<String[]>(); if (a == null) return l;
        for (int i = 0; i < a.length(); i++) { JSONObject o = a.getJSONObject(i); String r = o.optString("admin1", ""), p = o.optString("country", ""); l.add(new String[]{o.getString("name") + (r.isEmpty() ? "" : ", " + r) + (p.isEmpty() ? "" : ", " + p), o.getString("name"), "" + o.getDouble("latitude"), "" + o.getDouble("longitude")}); } return l;
    }
    static boolean ancienne(Context c) { return System.currentTimeMillis() - Reglages.p(c).getLong("m_le", 0) > 45 * 60000L; }
    /** À appeler hors du fil d'affichage. */
    static boolean actualiser(Context c) {
        SharedPreferences p = Reglages.p(c); String la = p.getString("lat", ""), lo = p.getString("lon", ""); long t = System.currentTimeMillis(); if (la.isEmpty() || encours || (la + lo).equals(derniers) && Math.abs(t - essai) < 180000) return false; encours = true; essai = t; derniers = la + lo;
        try { JSONObject o = new JSONObject(lire("https://api.open-meteo.com/v1/forecast?latitude=" + la + "&longitude=" + lo + "&current=temperature_2m,weather_code&daily=weather_code,temperature_2m_max,temperature_2m_min&timezone=auto&forecast_days=4")), n = o.getJSONObject("current"), d = o.getJSONObject("daily"); n.getDouble("temperature_2m"); d.getJSONArray("time"); p.edit().putString("m_json", o.toString()).putLong("m_le", System.currentTimeMillis()).apply(); return true; }
        catch (Exception e) { return false; } finally { encours = false; }
    }
    /** Dernière météo connue, si elle a moins de 6 heures : {température, code} puis 3 jours {nom, code, max, min}. */
    static String[][] derniere(Context c) {
        SharedPreferences p = Reglages.p(c); if (System.currentTimeMillis() - p.getLong("m_le", 0) > 6 * 3600000L) return null;
        try { JSONObject o = new JSONObject(p.getString("m_json", "")), n = o.getJSONObject("current"), d = o.getJSONObject("daily"); JSONArray t = d.getJSONArray("time"), k = d.getJSONArray("weather_code"), x = d.getJSONArray("temperature_2m_max"), m = d.getJSONArray("temperature_2m_min"); int J = Math.min(3, t.length() - 1); String[][] r = new String[1 + J][]; r[0] = new String[]{Math.round(n.getDouble("temperature_2m")) + "°", "" + n.getInt("weather_code")};
            for (int i = 1; i <= J; i++) { String j = new SimpleDateFormat("EEE", Locale.FRENCH).format(new SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(t.getString(i))).replace(".", ""); r[i] = new String[]{j.substring(0, 1).toUpperCase(Locale.FRENCH) + j.substring(1), "" + k.getInt(i), Math.round(x.getDouble(i)) + "°", Math.round(m.getDouble(i)) + "°"}; } return r;
        } catch (Exception e) { return null; }
    }
}
