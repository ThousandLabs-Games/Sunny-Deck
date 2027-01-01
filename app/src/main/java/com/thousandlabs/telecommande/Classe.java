package com.thousandlabs.telecommande;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.provider.OpenableColumns;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Onglets « Classe » et « Outils » : fichiers partagés par QR code, sondage en direct, transfert entre le téléphone et un ordinateur.
 * Serveur local à part de celui du grand écran. Les élèves entrent avec la clé du QR code ; un ordinateur seulement après accord sur le téléphone.
 */
final class Classe implements Http.Traiteur, Http.Flux {
    static final Classe UN = new Classe();
    static volatile Runnable signal; static volatile Ecran.Message message;
    private Classe() { }

    static final class Doc { int id, vus; String nom, mime; long taille = -1; Uri uri; }
    static final class Poste { String cookie, ip, nom; int code; boolean ok; long vu; }

    private Context c; private Http http; private int port; private String page;
    private String cleE = "";
    private final List<Doc> partage = new ArrayList<>(), envoi = new ArrayList<>(), recus = new ArrayList<>();
    private final List<Poste> postes = new ArrayList<>();
    private int suite = 1; private boolean transfert;
    private String question = ""; private String[] choix = new String[0]; private final Map<String, Integer> votes = new HashMap<>(); private boolean ouvert, montrer; private int sondageN;
    private String recoit = ""; private long recuO, recuT;
    /* Questions anonymes des élèves */
    static final class Question { int id; String t; long h; boolean lue; }
    private final List<Question> questions = new ArrayList<>(); private final Map<String, Long> derniere = new HashMap<>(); private boolean qOuvert;
    /* Quiz : 0 salle d'attente, 1 question en cours, 2 correction, 3 podium */
    private int qzEtat = -1, qzN, qzI, qzBon, qzDuree; private long qzDebut; private String qzQ = ""; private String[] qzC = new String[0];
    private final Map<String, String> joueurs = new HashMap<>(); private final Map<String, int[]> reps = new HashMap<>(); private final Map<String, Integer> scores = new HashMap<>(), gains = new HashMap<>();

    private static String hasard(int n) { byte[] b = new byte[n]; new SecureRandom().nextBytes(b); StringBuilder s = new StringBuilder(); for (byte x : b) s.append(String.format("%02x", x)); return s.toString(); }
    private static void prevenir() { Runnable r = signal; if (r != null) r.run(); }
    private static void dire(String m) { Ecran.Message x = message; if (x != null) x.dire(m); }

    /** Démarre le serveur une fois pour toute la vie de l'appli. Rend un message d'erreur, ou "". */
    synchronized String demarrer(Context x) {
        if (http != null) return ""; c = x.getApplicationContext();
        try {
            if (page == null) page = new String(MainActivity.tout(c.getAssets().open("classe.html"), 200000), "UTF-8");
            Http h = new Http(this); port = h.demarrer(8090, 8091, 8092, 0); http = h; cleE = hasard(6); return "";
        } catch (IOException e) { http = null; return "Le partage n’a pas pu démarrer. Réessayez."; }
    }

    /* ---- Côté téléphone ---- */
    synchronized void ajouter(Context x, List<Uri> l, boolean pourOrdi) {
        ContentResolver cr = x.getContentResolver();
        for (Uri u : l) {
            if (u == null) continue; Doc d = new Doc(); d.id = suite++; d.uri = u; d.nom = "Fichier";
            try { cr.takePersistableUriPermission(u, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION); } catch (Exception e) { /* accès limité à cette session */ }
            try (Cursor k = cr.query(u, null, null, null, null)) { if (k != null && k.moveToFirst()) { int i = k.getColumnIndex(OpenableColumns.DISPLAY_NAME), t = k.getColumnIndex(OpenableColumns.SIZE); if (i >= 0 && k.getString(i) != null) d.nom = k.getString(i); if (t >= 0 && !k.isNull(t)) d.taille = k.getLong(t); } } catch (Exception e) { /* nom inconnu */ }
            String m = null; try { m = cr.getType(u); } catch (Exception e) { /* type inconnu */ } d.mime = m == null ? "application/octet-stream" : m;
            (pourOrdi ? envoi : partage).add(d);
        }
        prevenir();
    }

    synchronized void ordre(Map<String, String> p) {
        String a = v(p, "a");
        if (a.equals("retirer")) { int id = entier(v(p, "id")); for (List<Doc> l : listes()) for (Iterator<Doc> i = l.iterator(); i.hasNext(); ) if (i.next().id == id) i.remove(); }
        else if (a.equals("vider")) { String l = v(p, "l"); (l.equals("e") ? envoi : l.equals("r") ? recus : partage).clear(); }
        else if (a.equals("cle")) { cleE = hasard(6); votes.clear(); }
        else if (a.equals("sondage")) { String q = v(p, "q").trim(); List<String> o = new ArrayList<>(); for (String s : v(p, "c").split("\n")) { s = s.trim(); if (!s.isEmpty() && o.size() < 8) o.add(s.length() > 80 ? s.substring(0, 80) : s); } if (o.size() < 2) return; question = q.length() > 200 ? q.substring(0, 200) : q; choix = o.toArray(new String[0]); votes.clear(); ouvert = true; montrer = "1".equals(v(p, "m")); sondageN++; }
        else if (a.equals("ouvert")) ouvert = "1".equals(v(p, "b"));
        else if (a.equals("montrer")) montrer = "1".equals(v(p, "b"));
        else if (a.equals("finSondage")) { choix = new String[0]; question = ""; votes.clear(); ouvert = false; sondageN++; }
        else if (a.equals("transfert")) transfert = "1".equals(v(p, "b"));
        else if (a.equals("questions")) qOuvert = "1".equals(v(p, "b"));
        else if (a.equals("lue")) { int id = entier(v(p, "id")); for (Question x : questions) if (x.id == id) x.lue = !x.lue; }
        else if (a.equals("effacerQ")) { int id = entier(v(p, "id")); if (id < 0) questions.clear(); else for (Iterator<Question> i = questions.iterator(); i.hasNext(); ) if (i.next().id == id) i.remove(); }
        else if (a.equals("qzSalle")) { qzEtat = 0; qzN++; qzI = 0; joueurs.clear(); reps.clear(); scores.clear(); gains.clear(); }
        else if (a.equals("qzQuestion") && qzEtat >= 0) { List<String> o = new ArrayList<>(); for (String x : v(p, "c").split("\n")) { x = x.trim(); if (!x.isEmpty() && o.size() < 4) o.add(x.length() > 80 ? x.substring(0, 80) : x); } if (o.size() < 2) return; qzQ = v(p, "q").length() > 200 ? v(p, "q").substring(0, 200) : v(p, "q"); qzC = o.toArray(new String[0]); qzBon = Math.max(0, Math.min(o.size() - 1, entier(v(p, "b")))); qzDuree = Math.max(5, Math.min(120, entier(v(p, "d")))) * 1000; qzI = entier(v(p, "i")); reps.clear(); gains.clear(); qzDebut = System.currentTimeMillis(); qzEtat = 1; }
        else if (a.equals("qzCorriger") && qzEtat == 1) { for (Map.Entry<String, int[]> e : reps.entrySet()) if (e.getValue()[0] == qzBon) { int g = 500 + Math.round(500f * Math.max(0, qzDuree - e.getValue()[1]) / qzDuree); gains.put(e.getKey(), g); Integer x = scores.get(e.getKey()); scores.put(e.getKey(), (x == null ? 0 : x) + g); } qzEtat = 2; }
        else if (a.equals("qzPodium") && qzEtat >= 0) qzEtat = 3;
        else if (a.equals("qzFin")) { qzEtat = -1; joueurs.clear(); reps.clear(); scores.clear(); gains.clear(); qzN++; }
        else if (a.equals("accepter") || a.equals("refuser") || a.equals("deconnecter")) { int id = entier(v(p, "id")); for (Iterator<Poste> i = postes.iterator(); i.hasNext(); ) { Poste x = i.next(); if (x.code != id) continue; if (a.equals("accepter")) x.ok = true; else i.remove(); } }
        prevenir();
    }
    private List<List<Doc>> listes() { List<List<Doc>> l = new ArrayList<>(); l.add(partage); l.add(envoi); l.add(recus); return l; }
    private static String v(Map<String, String> p, String n) { String s = p.get(n); return s == null ? "" : s; }
    private static int entier(String s) { try { return Integer.parseInt(s.trim()); } catch (NumberFormatException e) { return -1; } }

    synchronized Uri recu(int id) { for (Doc d : recus) if (d.id == id) return d.uri; return null; }

    synchronized boolean sondageOuvert() { return choix.length > 0; }
    synchronized String etat() {
        try {
            JSONObject o = new JSONObject().put("on", http != null); if (http == null) return o.toString();
            JSONArray ad = new JSONArray(); for (InetAddress a : Ecran.adresses()) ad.put(a.getHostAddress() + ":" + port);
            o.put("ad", ad).put("k", cleE).put("tr", transfert).put("p", docs(partage)).put("e", docs(envoi)).put("r", docs(recus));
            if (!recoit.isEmpty()) o.put("rc", new JSONObject().put("n", recoit).put("o", recuO).put("t", recuT));
            long m = System.currentTimeMillis(); JSONArray ps = new JSONArray(); for (Poste x : postes) if (x.ok || m - x.vu < 20000) ps.put(new JSONObject().put("id", x.code).put("n", x.nom).put("ok", x.ok).put("la", m - x.vu < 20000)); o.put("postes", ps);
            if (choix.length > 0) o.put("so", sondage(null, true));
            o.put("qo", qOuvert); JSONArray qs = new JSONArray(); for (Question x : questions) qs.put(new JSONObject().put("id", x.id).put("t", x.t).put("h", x.h).put("lue", x.lue)); o.put("qs", qs);
            if (qzEtat >= 0) o.put("qz", quiz(null));
            return o.toString();
        } catch (JSONException e) { return "{}"; }
    }
    private static JSONArray docs(List<Doc> l) throws JSONException { JSONArray a = new JSONArray(); for (Doc d : l) a.put(new JSONObject().put("id", d.id).put("n", d.nom).put("t", d.taille).put("vus", d.vus)); return a; }
    private JSONObject sondage(String votant, boolean tout) throws JSONException {
        JSONObject s = new JSONObject().put("n", sondageN).put("q", question).put("c", new JSONArray(java.util.Arrays.asList(choix))).put("ouvert", ouvert).put("montrer", montrer).put("tot", votes.size());
        if (votant != null && votes.containsKey(votant)) s.put("mon", votes.get(votant));
        if (tout || montrer) { int[] n = new int[choix.length]; for (int x : votes.values()) if (x >= 0 && x < n.length) n[x]++; JSONArray r = new JSONArray(); for (int x : n) r.put(x); s.put("r", r); }
        return s;
    }

    private JSONObject quiz(String v) throws JSONException {
        JSONObject q = new JSONObject().put("e", qzEtat).put("n", qzN).put("i", qzI).put("j", joueurs.size());
        if (qzEtat == 1 || qzEtat == 2) { q.put("q", qzQ).put("c", new JSONArray(java.util.Arrays.asList(qzC))).put("reste", Math.max(0, qzDuree - (System.currentTimeMillis() - qzDebut))).put("d", qzDuree).put("nr", reps.size()); }
        if (qzEtat == 2) { int[] n = new int[qzC.length]; for (int[] x : reps.values()) if (x[0] >= 0 && x[0] < n.length) n[x[0]]++; JSONArray r = new JSONArray(); for (int x : n) r.put(x); q.put("bon", qzBon).put("r", r); }
        if (qzEtat >= 2) { List<Map.Entry<String, Integer>> l = new ArrayList<>(scores.entrySet()); java.util.Collections.sort(l, (x, y) -> y.getValue() - x.getValue()); JSONArray t = new JSONArray(); for (int i = 0; i < l.size() && i < (v == null ? 10 : 5); i++) t.put(new JSONArray().put(joueurs.get(l.get(i).getKey())).put(l.get(i).getValue())); q.put("top", t);
            if (v != null && scores.containsKey(v)) { int r = 1; for (Map.Entry<String, Integer> e : l) { if (e.getKey().equals(v)) break; r++; } q.put("rang", r).put("pts", scores.get(v)); } }
        if (qzEtat == 0 && v == null) { JSONArray t = new JSONArray(); for (String x : joueurs.values()) t.put(x); q.put("noms", t); }
        if (v != null) { if (joueurs.containsKey(v)) q.put("moi", joueurs.get(v)); int[] r = reps.get(v); if (r != null) q.put("rep", r[0]); if (gains.containsKey(v)) q.put("gain", gains.get(v)); }
        return q;
    }

    /* ---- Côté navigateur des élèves et de l'ordinateur ---- */
    @Override public boolean flux(Http.Requete q) { return q.methode.equals("POST") && q.chemin.equals("/envoi"); }

    @Override public void traiter(Http.Requete q, Http.Reponse r) throws IOException {
        String u = q.chemin, h = q.h("host").replaceAll(":\\d+$", "").replace("[", "").replace("]", "");
        // Seules les adresses IP sont acceptées : un site piégé qui se fait passer pour le téléphone (« DNS rebinding ») est refusé.
        if (!h.isEmpty() && !h.matches("[0-9.]+|[0-9a-fA-F:%.a-z]*:[0-9a-fA-F:%.a-z]*|localhost")) { r.fermer = true; r.texte(403, "text/plain", ""); return; }
        // Un élève = une adresse sur le réseau : vider le navigateur ne donne pas de vote ou de joueur en plus.
        final String ip = q.ip.getHostAddress(); Poste moi = poste(q);
        if (u.equals("/") && q.methode.matches("GET|HEAD")) { r.entete("Content-Security-Policy", "default-src 'self'; style-src 'unsafe-inline'; script-src 'unsafe-inline'; img-src 'self' data:"); r.texte(200, "text/html", page); return; }
        if (u.equals("/etat")) { etatPour(q, r, moi, ip); return; }
        if (u.startsWith("/f/")) { Doc d = null; int id = entier(u.substring(3)); synchronized (this) { boolean e = cleE.equals(q.p("k")); for (Doc x : e ? partage : moi != null && moi.ok ? envoi : new ArrayList<Doc>()) if (x.id == id) d = x; if (d != null) d.vus++; } if (d == null) { r.texte(403, "text/plain", "Lien expiré"); return; } prevenir(); donner(d, r); return; }
        if (u.equals("/vote") && q.methode.equals("POST")) { synchronized (this) { if (!cleE.equals(q.p("k")) || !ouvert) { r.texte(403, "text/plain", ""); return; } int x = entier(q.p("c")); if (x < 0 || x >= choix.length || entier(q.p("n")) != sondageN) { r.texte(409, "text/plain", ""); return; } if (votes.size() < 500 || votes.containsKey(ip)) votes.put(ip, x); } prevenir(); r.texte(200, "application/json", "{}"); return; }
        if (q.methode.equals("POST") && (u.equals("/question") || u.equals("/joindre") || u.equals("/repondre"))) { String v = ip; int code = 200;
            synchronized (this) {
                if (!cleE.equals(q.p("k"))) code = 403;
                else if (u.equals("/question")) { String t = q.p("t").trim(); Long d = derniere.get(v); long m = System.currentTimeMillis(); if (!qOuvert || t.isEmpty() || t.length() > 300 || questions.size() >= 200) code = 409; else if (d != null && m - d < 20000) code = 429; else { Question x = new Question(); x.id = suite++; x.t = t; x.h = m; questions.add(x); derniere.put(v, m); } }
                else if (u.equals("/joindre")) { String n = q.p("p").trim().replaceAll("\\s+", " "); if (qzEtat < 0 || n.isEmpty() || n.length() > 24 || (joueurs.size() >= 200 && !joueurs.containsKey(v))) code = 409; else { for (Map.Entry<String, String> e : joueurs.entrySet()) if (!e.getKey().equals(v) && e.getValue().equalsIgnoreCase(n)) code = 422; if (code == 200) joueurs.put(v, n); } }
                else { int c = entier(q.p("c")); long t = System.currentTimeMillis() - qzDebut; if (qzEtat != 1 || !joueurs.containsKey(v) || reps.containsKey(v) || entier(q.p("i")) != qzI || entier(q.p("n")) != qzN || c < 0 || c >= qzC.length || t > qzDuree + 1500) code = 409; else reps.put(v, new int[]{c, (int) Math.min(t, qzDuree)}); }
            }
            if (code == 200) prevenir(); r.texte(code, "application/json", "{}"); return; }
        if (u.equals("/envoi")) { if (moi == null || !moi.ok) { r.fermer = true; r.texte(403, "text/plain", ""); return; } recevoir(q, r); return; }
        r.texte(404, "text/plain", "Absent");
    }

    private synchronized Poste poste(Http.Requete q) { String k = q.cookie("sd"); if (k.isEmpty()) return null; for (Poste x : postes) if (x.cookie.equals(k) && x.ip.equals(q.ip.getHostAddress())) { x.vu = System.currentTimeMillis(); return x; } return null; }

    private void etatPour(Http.Requete q, Http.Reponse r, Poste moi, String ip) throws IOException {
        JSONObject o; boolean neuf = false;
        try {
            synchronized (this) {
                if (!q.p("k").isEmpty() && cleE.equals(q.p("k"))) o = new JSONObject().put("m", "e").put("f", docs(partage)).put("so", choix.length > 0 ? sondage(ip, false) : JSONObject.NULL).put("qo", qOuvert).put("qz", qzEtat >= 0 ? quiz(ip) : JSONObject.NULL);
                else if (!q.p("k").isEmpty()) o = new JSONObject().put("m", "x");
                else if (moi != null && moi.ok) o = new JSONObject().put("m", "t").put("f", docs(envoi)).put("r", recus.size()).put("ab", transfert);
                else if (moi != null) o = new JSONObject().put("m", "a").put("code", moi.code);
                else if (!transfert) o = new JSONObject().put("m", "n");
                else {
                    int n = 0; long m = System.currentTimeMillis(); for (Iterator<Poste> i = postes.iterator(); i.hasNext(); ) { Poste x = i.next(); if (!x.ok && m - x.vu > 60000) i.remove(); else if (!x.ok) n++; }
                    if (n >= 6) o = new JSONObject().put("m", "n");
                    else { Poste p = new Poste(); p.cookie = hasard(16); p.ip = q.ip.getHostAddress(); p.nom = nomme(q.h("user-agent")); p.vu = m; do { p.code = 10 + new SecureRandom().nextInt(90); } while (code(p.code)); postes.add(p); r.entete("Set-Cookie", "sd=" + p.cookie + "; Path=/; HttpOnly; SameSite=Strict"); o = new JSONObject().put("m", "a").put("code", p.code); neuf = true; }
                }
            }
        } catch (JSONException e) { o = new JSONObject(); }
        if (neuf) prevenir(); r.texte(200, "application/json", o.toString());
    }
    private boolean code(int n) { for (Poste x : postes) if (x.code == n) return true; return false; }
    private static String nomme(String u) { u = u.toLowerCase(Locale.ROOT); String s = u.contains("windows") ? "Ordinateur Windows" : u.contains("mac os") && !u.contains("iphone") && !u.contains("ipad") ? "Mac" : u.contains("cros") ? "Chromebook" : u.contains("android") ? "Appareil Android" : u.contains("iphone") || u.contains("ipad") ? "iPhone ou iPad" : u.contains("linux") ? "Ordinateur Linux" : "Ordinateur"; return s; }

    private void donner(Doc d, Http.Reponse r) throws IOException {
        InputStream i; try { i = c.getContentResolver().openInputStream(d.uri); } catch (Exception e) { i = null; } if (i == null) { r.texte(404, "text/plain", "Fichier introuvable sur le téléphone"); return; }
        File tmp = null;
        try {
            long t = d.taille;
            if (t < 0) { tmp = File.createTempFile("classe", null, c.getCacheDir()); try (OutputStream o = new FileOutputStream(tmp)) { copier(i, o, null); } i.close(); i = new java.io.FileInputStream(tmp); t = tmp.length(); }
            String a = d.nom.replaceAll("[^\\x20-\\x7e]", "_").replace("\"", "'");
            r.entete("Content-Disposition", "attachment; filename=\"" + a + "\"; filename*=UTF-8''" + URLEncoder.encode(d.nom, "UTF-8").replace("+", "%20")); r.entete("Cache-Control", "no-store");
            r.debut(200, d.mime, t); if (!r.tete) copier(i, r.o, null); r.o.flush();
        } finally { i.close(); if (tmp != null) tmp.delete(); }
    }
    private static void copier(InputStream i, OutputStream o, long[] compte) throws IOException { byte[] b = new byte[65536]; int z; while ((z = i.read(b)) > 0) { o.write(b, 0, z); if (compte != null) compte[0] += z; } }

    private void recevoir(Http.Requete q, Http.Reponse r) throws IOException {
        String nom; try { nom = URLDecoder.decode(q.h("x-nom"), "UTF-8"); } catch (Exception e) { nom = ""; }
        nom = nom.replaceAll("[\\\\/:*?\"<>|\\x00-\\x1f]", "_").trim(); if (nom.isEmpty() || nom.startsWith(".")) nom = "Fichier reçu" + nom; if (nom.length() > 120) nom = nom.substring(nom.length() - 120);
        ContentResolver cr = c.getContentResolver(); Uri u = null; File f = null; OutputStream o;
        if (Build.VERSION.SDK_INT >= 29) {
            ContentValues v = new ContentValues(); v.put(MediaStore.Downloads.DISPLAY_NAME, nom); v.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Sunny Deck"); v.put(MediaStore.Downloads.IS_PENDING, 1);
            u = cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v); if (u == null) { r.texte(500, "text/plain", "Enregistrement impossible"); return; } o = cr.openOutputStream(u);
        } else { File d = new File(c.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "Sunny Deck"); d.mkdirs(); f = new File(d, nom); for (int n = 2; f.exists(); n++) f = new File(d, n + " " + nom); o = new FileOutputStream(f); }
        synchronized (this) { recoit = nom; recuO = 0; recuT = q.taille; } prevenir();
        boolean ok = false; Http.Borne b = (Http.Borne) q.corps;
        try { byte[] x = new byte[65536]; int z; long der = 0; while ((z = b.read(x, 0, x.length)) > 0) { o.write(x, 0, z); long m = System.currentTimeMillis(); synchronized (this) { recuO += z; } if (m - der > 600) { der = m; prevenir(); } } o.close(); ok = b.reste == 0; }
        catch (IOException e) { try { o.close(); } catch (IOException z) { /* déjà fermé */ } }
        finally { synchronized (this) { recoit = ""; } }
        if (!ok) { if (u != null) try { cr.delete(u, null, null); } catch (Exception e) { /* déjà effacé */ } if (f != null) f.delete(); prevenir(); r.fermer = true; r.texte(500, "text/plain", "Envoi interrompu"); return; }
        if (u != null) { ContentValues v = new ContentValues(); v.put(MediaStore.Downloads.IS_PENDING, 0); cr.update(u, v, null, null); }
        Doc d = new Doc(); d.nom = nom; d.taille = q.taille; d.uri = u != null ? u : Uri.fromFile(f); String m = null; try { m = u != null ? cr.getType(u) : null; } catch (Exception e) { /* type inconnu */ } d.mime = m == null ? "application/octet-stream" : m;
        synchronized (this) { d.id = suite++; recus.add(0, d); if (recus.size() > 60) recus.remove(recus.size() - 1); }
        prevenir(); dire("Fichier reçu : " + nom + " (Téléchargements, dossier Sunny Deck)"); r.texte(200, "application/json", "{\"ok\":true}");
    }
}
