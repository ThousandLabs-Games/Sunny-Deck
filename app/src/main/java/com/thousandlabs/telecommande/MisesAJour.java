package com.thousandlabs.telecommande;

import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Mises à jour groupées des applis Android Thousand Labs, depuis les versions publiées sur GitHub.
 * Seul endroit de Sunny Deck qui utilise internet, et seulement vers GitHub. Une appli après l'autre :
 * téléchargement, contrôle de l'empreinte, du nom et de la signature, puis installation par Android.
 */
final class MisesAJour {
    /** Une appli du catalogue. triple = numéro « 1.12.0 » (code 11200) ; sinon le dernier nombre de l'étiquette est le code. */
    static final class Appli {
        final String p, d; String n; boolean triple;
        long code = -1, nouveau; String version = "", nouvelle = "", lien = "", empreinte = "", etat = "", msg = "", icone = "", notes = "", correctif = ""; long taille, tc; int pc;
        JSONObject cat; String installe = "", iconeIns = ""; long installeQuand = -1, iconeQuand = -1;
        Appli(String p, String n, String d, boolean t) { this.p = p.indexOf('.') < 0 ? "com.thousandlabs." + p : p; this.n = n; this.d = d; triple = t; }
        boolean dispo() { return !lien.isEmpty() && nouveau > code; }
    }
    /** Sunny Deck reste en dernier : Android ferme l'appli quand elle se met elle-même à jour. */
    static final List<Appli> LISTE = new java.util.concurrent.CopyOnWriteArrayList<Appli>(new Appli[] {
        new Appli("ohara", "Ohara", "ThousandLabs-Games/Ohara", false), new Appli("allblue", "All Blue", "ThousandLabs/All-Blue", false),
        new Appli("tonedial", "Tone Dial", "ThousandLabs/Tone-Dial", false), new Appli("willofd", "Will of D", "ThousandLabs-Games/Will-of-D", true),
        new Appli("rioponeglyph", "Rio Poneglyph", "ThousandLabs-Games/Rio-Poneglyph", true), new Appli("admin", "Thousand Admin", "ThousandLabs/Thousand-Admin", false),
        new Appli("dlock", "D-Lock", "ThousandLabs/D-Lock", false), new Appli("atlas", "Atlas", "ThousandLabs-Games/Atlas-Telechargement", false),
        new Appli("sunnydeck", "Sunny Deck", "ThousandLabs-Games/Sunny-Deck", false) });

    /** Catalogue et correctifs préparés par .github/workflows/catalogue.yml (outils/correctifs). Les applis publiées plus tard s'y ajoutent seules. */
    static final String CORRECTIFS = "https://github.com/ThousandLabs-Games/Sunny-Deck/releases/download/correctifs/";
    private static volatile boolean catLu;
    private static synchronized void catalogue(Context c, String texte) {
        try {
            JSONArray l = new JSONObject(texte).getJSONArray("l");
            for (int i = 0; i < l.length(); i++) {
                JSONObject e = l.getJSONObject(i); String d = e.optString("d"), p = e.optString("p");
                if (!d.matches("ThousandLabs(-Games)?/[A-Za-z0-9._-]+") || !p.matches("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+") || p.equals(c.getPackageName()) && !d.equals("ThousandLabs-Games/Sunny-Deck")) continue;
                Appli a = null; for (Appli x : LISTE) if (x.p.equals(p)) a = x;
                if (a == null) { a = new Appli(p, e.optString("n", p), d, e.optBoolean("triple")); LISTE.add(Math.max(0, LISTE.size() - 1), a); }
                else if (!a.d.equalsIgnoreCase(d)) continue;
                a.cat = e; a.triple = e.optBoolean("triple", a.triple); String n = e.optString("n").trim(); if (!n.isEmpty()) a.n = n;
                String ic = e.optString("ic"); a.icone = ic.matches("data:image/(png|webp);base64,[A-Za-z0-9+/=]+") ? ic : ""; a.notes = e.optString("notes");
            }
        } catch (Exception e) { }
    }
    private static void catLire(Context c) {
        if (catLu) return; catLu = true;
        try { File f = new File(c.getFilesDir(), "catalogue.json"); if (f.exists()) { InputStream i = new FileInputStream(f); try { catalogue(c, new String(MainActivity.tout(i, 4000000), "UTF-8")); } finally { i.close(); } } } catch (Exception e) { }
    }
    private static void catCharger(Context c) {
        try {
            HttpURLConnection h = ouvrir(CORRECTIFS + "correctifs.json");
            try { if (h.getResponseCode() != 200) return; byte[] b = MainActivity.tout(h.getInputStream(), 4000000); catalogue(c, new String(b, "UTF-8"));
                File t = new File(c.getFilesDir(), "catalogue.tmp"); FileOutputStream o = new FileOutputStream(t); try { o.write(b); } finally { o.close(); } t.renameTo(new File(c.getFilesDir(), "catalogue.json")); }
            finally { h.disconnect(); }
        } catch (Exception e) { }
    }
    /** Icône d'une appli installée, telle qu'Android la dessine (gardée tant que l'appli n'a pas changé). */
    private static String iconeInstallee(Context c, Appli a) {
        try { PackageManager pm = c.getPackageManager(); long q = pm.getPackageInfo(a.p, 0).lastUpdateTime; if (q == a.iconeQuand) return a.iconeIns;
            android.graphics.drawable.Drawable d = pm.getApplicationIcon(a.p); android.graphics.Bitmap b = android.graphics.Bitmap.createBitmap(144, 144, android.graphics.Bitmap.Config.ARGB_8888);
            android.graphics.Canvas k = new android.graphics.Canvas(b); d.setBounds(0, 0, 144, 144); d.draw(k);
            java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream(); b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, o); b.recycle();
            a.iconeIns = "data:image/png;base64," + android.util.Base64.encodeToString(o.toByteArray(), android.util.Base64.NO_WRAP); a.iconeQuand = q; return a.iconeIns; }
        catch (Exception e) { return a.icone; }
    }
    /** Empreinte de l'APK installé, gardée tant que l'appli n'a pas changé. */
    private static String installeSha(Context c, Appli a) {
        try { android.content.pm.ApplicationInfo i = c.getPackageManager().getApplicationInfo(a.p, 0); long q = c.getPackageManager().getPackageInfo(a.p, 0).lastUpdateTime;
            if (i.splitSourceDirs != null && i.splitSourceDirs.length > 0) return "";
            if (q != a.installeQuand) { a.installe = Correctif.empreinte(new File(i.sourceDir)); a.installeQuand = q; } return a.installe; }
        catch (Exception e) { return ""; }
    }

    private static final ExecutorService FIL = Executors.newSingleThreadExecutor();
    private static final AtomicBoolean OCCUPE = new AtomicBoolean();
    static volatile Runnable signal; private static volatile long verifie; private static volatile String erreur = ""; private static volatile boolean cherche;

    static synchronized String etat(Context c) {
        catLire(c);
        try {
            JSONArray l = new JSONArray(); for (Appli a : LISTE) { installee(c, a); l.put(new JSONObject().put("p", a.p).put("n", a.n).put("ins", a.code >= 0).put("v", a.version).put("nv", a.nouvelle).put("maj", a.dispo()).put("t", a.correctif.isEmpty() ? a.taille : a.tc).put("tc", a.taille).put("c", !a.correctif.isEmpty()).put("ic", a.code >= 0 ? iconeInstallee(c, a) : a.icone).put("no", a.notes).put("d", a.d).put("e", a.etat).put("m", a.msg).put("pc", a.pc)); }
            return new JSONObject().put("l", l).put("occupe", OCCUPE.get()).put("cherche", cherche).put("quand", verifie).put("err", erreur).toString();
        } catch (Exception e) { return "{\"l\":[]}"; }
    }
    private static void dire() { Runnable s = signal; if (s != null) s.run(); }

    private static void installee(Context c, Appli a) {
        try { PackageInfo i = c.getPackageManager().getPackageInfo(a.p, 0); a.code = Build.VERSION.SDK_INT >= 28 ? i.getLongVersionCode() : i.versionCode; a.version = String.valueOf(i.versionName); }
        catch (PackageManager.NameNotFoundException e) { a.code = -1; a.version = ""; }
    }

    static void verifier(final Context c) {
        if (!OCCUPE.compareAndSet(false, true)) return; cherche = true; erreur = ""; dire();
        FIL.execute(new Runnable() { public void run() { try { chercher(c); } finally { cherche = false; OCCUPE.set(false); dire(); } } });
    }
    private static void chercher(Context c) {
        catLire(c); catCharger(c);
        for (Appli a : LISTE) { a.etat = ""; a.msg = ""; installee(c, a); try { lire(c, a); } catch (Limite e) { erreur = "GitHub limite le nombre de vérifications. Réessayez dans une heure."; return; } catch (Exception e) { erreur = "Pas de connexion, ou GitHub ne répond pas."; return; } }
        verifie = System.currentTimeMillis();
    }
    private static final class Limite extends Exception { }

    private static void lire(Context c, Appli a) throws Exception {
        a.correctif = ""; a.tc = 0; if (a.cat != null && a.cat.optBoolean("racine")) { racine(c, a); return; }
        HttpURLConnection h = ouvrir("https://api.github.com/repos/" + a.d + "/releases/latest");
        try {
            int r = h.getResponseCode(); if (r == 404) { a.lien = ""; return; } if (r == 403 || r == 429) throw new Limite(); if (r != 200) throw new java.io.IOException("HTTP " + r);
            JSONObject o = new JSONObject(new String(MainActivity.tout(h.getInputStream(), 2000000), "UTF-8")); long code = code(o.optString("tag_name"), a.triple); JSONArray f = o.optJSONArray("assets"); a.lien = "";
            for (int i = 0; f != null && i < f.length(); i++) { JSONObject x = f.getJSONObject(i); String u = x.optString("browser_download_url");
                if (x.optString("name").endsWith(".apk") && u.startsWith("https://github.com/" + a.d + "/releases/download/") && code > 0) { a.lien = u; a.nouveau = code; a.nouvelle = o.optString("tag_name").replaceFirst("^v", ""); a.taille = x.optLong("size"); String e = x.isNull("digest") ? "" : x.optString("digest"); a.empreinte = e.startsWith("sha256:") ? e.substring(7) : ""; break; } }
            // Le catalogue décrit la même version : son numéro interne est sûr, et un correctif peut servir.
            JSONObject k = a.cat; if (k == null || a.lien.isEmpty() || !k.optString("tag").equals(o.optString("tag_name")) || !k.optString("url").equals(a.lien)) return;
            if (a.empreinte.isEmpty()) a.empreinte = k.optString("sha"); if (!a.empreinte.equalsIgnoreCase(k.optString("sha"))) return;
            if (k.optLong("code") > 0) a.nouveau = k.optLong("code");
            petit(c, a, k);
        } finally { h.disconnect(); }
    }
    private static void petit(Context c, Appli a, JSONObject k) {
        if (a.code < 0 || a.nouveau <= a.code) return; JSONObject cs = k.optJSONObject("c"); String s = installeSha(c, a); if (cs == null || s.isEmpty()) return;
        JSONObject y = cs.optJSONObject(s); String nom = y == null ? "" : y.optString("f");
        if (nom.matches("[A-Za-z0-9._-]+\\.sdp")) { a.correctif = CORRECTIFS + nom; a.tc = y.optLong("t"); }
    }
    /** Appli dont l'APK est posé à la racine de son dépôt, sans « version » GitHub (Atlas). Le catalogue donne un lien figé sur un envoi précis, et l'empreinte est obligatoire. */
    private static void racine(Context c, Appli a) {
        JSONObject k = a.cat; a.lien = ""; String u = k.optString("url"), s = k.optString("sha"); long code = k.optLong("code");
        if (!u.matches("https://raw\\.githubusercontent\\.com/" + java.util.regex.Pattern.quote(a.d) + "/[0-9a-f]{40}/[A-Za-z0-9_-]+\\.apk") || !s.matches("[0-9a-f]{64}") || code <= 0) return;
        a.lien = u; a.empreinte = s; a.nouveau = code; a.nouvelle = k.optString("v"); a.taille = k.optLong("taille"); petit(c, a, k);
    }
    /** « v1.12.0 » donne 11200 (triple) ; « v3.0.7 » donne 7. */
    static long code(String tag, boolean triple) {
        try { String[] t = tag.replaceFirst("^v", "").split("\\."); if (!triple) return Long.parseLong(t[t.length - 1]); return t.length != 3 ? 0 : Long.parseLong(t[0]) * 10000 + Long.parseLong(t[1]) * 100 + Long.parseLong(t[2]); } catch (Exception e) { return 0; }
    }
    private static HttpURLConnection ouvrir(String u) throws java.io.IOException { HttpURLConnection h = (HttpURLConnection) new URL(u).openConnection(); h.setConnectTimeout(15000); h.setReadTimeout(30000); h.setRequestProperty("User-Agent", "Sunny-Deck"); return h; }

    /** Une seule appli (paquet), ou toutes celles qui sont installées et en retard (""). */
    static void installer(final MainActivity m, final String paquet) {
        if (!m.getPackageManager().canRequestPackageInstalls()) {
            m.js("dire('Autorisez Sunny Deck à installer des applis, puis recommencez')");
            try { m.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + m.getPackageName()))); } catch (Exception e) { m.js("dire('Réglage introuvable sur ce téléphone')"); }
            return;
        }
        if (!OCCUPE.compareAndSet(false, true)) return;
        final List<Appli> l = new ArrayList<Appli>(); for (Appli a : LISTE) { installee(m, a); if (paquet.isEmpty() ? a.code >= 0 && a.dispo() : a.p.equals(paquet) && a.dispo()) { a.etat = "attente"; a.msg = ""; a.pc = 0; l.add(a); } }
        dire();
        FIL.execute(new Runnable() { public void run() {
            try { for (Appli a : l) { try { une(m, a); a.etat = "ok"; a.msg = ""; } catch (Exception e) { a.etat = "erreur"; a.msg = e instanceof Refus ? e.getMessage() : "Le téléchargement a échoué. Vérifiez la connexion."; } installee(m, a); dire(); } }
            finally { OCCUPE.set(false); dire(); }
        } });
    }
    private static final class Refus extends Exception { Refus(String m) { super(m); } }

    private static void une(MainActivity m, Appli a) throws Exception {
        File d = new File(m.getCacheDir(), "maj"); d.mkdirs(); File f = new File(d, a.p + ".apk"), k = new File(d, a.p + ".sdp");
        try {
            a.etat = "charge"; dire();
            // D'abord le petit correctif, appliqué à l'APK installé ; au moindre souci, téléchargement complet.
            if (!a.correctif.isEmpty() && !a.empreinte.isEmpty()) {
                try { charger(a, a.correctif, k, null); a.etat = "assemble"; dire(); Correctif.appliquer(new File(m.getPackageManager().getApplicationInfo(a.p, 0).sourceDir), new FileInputStream(k), f);
                    if (a.empreinte.equalsIgnoreCase(Correctif.empreinte(f))) { android.util.Log.i("SunnyDeck", "correctif utilisé " + a.p + " " + k.length()); controler(m, a, f); a.etat = "installe"; dire(); poser(m, a, f); return; } }
                catch (Refus e) { throw e; } catch (Exception e) { android.util.Log.w("SunnyDeck", "correctif refusé " + a.p + " : " + e); } finally { k.delete(); }
                a.correctif = ""; a.etat = "charge"; a.pc = 0; dire();
            }
            MessageDigest sha = MessageDigest.getInstance("SHA-256"); charger(a, a.lien, f, sha);
            if (!a.empreinte.isEmpty()) { StringBuilder s = new StringBuilder(); for (byte x : sha.digest()) s.append(String.format("%02x", x)); if (!a.empreinte.equalsIgnoreCase(s.toString())) throw new Refus("Le fichier reçu ne correspond pas à celui publié. Rien n’a été installé."); }
            controler(m, a, f);
            a.etat = "installe"; dire(); poser(m, a, f);
        } finally { f.delete(); }
    }
    private static void charger(Appli a, String url, File f, MessageDigest sha) throws Exception {
        long fait = 0, total; HttpURLConnection h = ouvrir(url); a.pc = 0;
        try {
                if (h.getResponseCode() != 200) throw new java.io.IOException("HTTP"); total = h.getContentLengthLong();
                InputStream i = h.getInputStream(); FileOutputStream o = new FileOutputStream(f);
                try { byte[] b = new byte[65536]; int n; while ((n = i.read(b)) > 0) { o.write(b, 0, n); if (sha != null) sha.update(b, 0, n); fait += n; int p = total > 0 ? (int) (fait * 100 / total) : 0; if (p != a.pc) { a.pc = p; if (p % 4 == 0) dire(); } } } finally { o.close(); i.close(); }
        } finally { h.disconnect(); }
        if (total > 0 && fait != total) throw new java.io.IOException("incomplet");
    }
    /** Même appli et même clé de signature que la version installée. Android le vérifie aussi : ici, le refus est clair et sans fenêtre inutile. */
    private static void controler(Context c, Appli a, File f) throws Refus {
        PackageManager pm = c.getPackageManager(); PackageInfo i = pm.getPackageArchiveInfo(f.getPath(), Build.VERSION.SDK_INT >= 28 ? PackageManager.GET_SIGNING_CERTIFICATES : 0);
        if (i == null || !a.p.equals(i.packageName)) throw new Refus("Le fichier publié n’est pas " + a.n + ". Rien n’a été installé.");
        if (a.p.equals(Porte.ATLAS) && Build.VERSION.SDK_INT >= 28 && !Porte.estAtlas(i)) throw new Refus("Ce fichier n’est pas signé par Thousand Labs. Rien n’a été installé.");
        if (a.code < 0 || Build.VERSION.SDK_INT < 28 || i.signingInfo == null) return;
        Signature[] s = i.signingInfo.getApkContentsSigners(); if (s == null || s.length == 0) return;
        for (Signature x : s) if (pm.hasSigningCertificate(a.p, x.toByteArray(), PackageManager.CERT_INPUT_RAW_X509)) return;
        throw new Refus("La signature a changé. Rien n’a été installé.");
    }

    private static volatile CountDownLatch fin; private static volatile int resultat, session = -1; private static volatile MainActivity ecran;

    private static void poser(MainActivity m, Appli a, File f) throws Exception {
        PackageInstaller pi = m.getPackageManager().getPackageInstaller(); for (PackageInstaller.SessionInfo x : pi.getMySessions()) try { pi.abandonSession(x.getSessionId()); } catch (Exception e) { }
        PackageInstaller.SessionParams p = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL); p.setAppPackageName(a.p); p.setSize(f.length());
        // Dès la deuxième mise à jour faite par Sunny Deck, Android peut s'en passer de confirmation.
        if (Build.VERSION.SDK_INT >= 31) p.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED);
        int id = pi.createSession(p); fin = new CountDownLatch(1); resultat = PackageInstaller.STATUS_FAILURE; session = id; ecran = m; PackageInstaller.Session s = pi.openSession(id);
        try {
            OutputStream o = s.openWrite("appli.apk", 0, f.length()); InputStream i = new FileInputStream(f); try { byte[] b = new byte[65536]; int n; while ((n = i.read(b)) > 0) o.write(b, 0, n); s.fsync(o); } finally { i.close(); o.close(); }
            s.commit(PendingIntent.getBroadcast(m, id, new Intent(m, Recepteur.class), PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0)).getIntentSender());
        } finally { s.close(); }
        if (!fin.await(5, TimeUnit.MINUTES)) { try { pi.abandonSession(id); } catch (Exception e) { } throw new Refus("Pas de réponse à la fenêtre d’installation."); }
        if (resultat == PackageInstaller.STATUS_SUCCESS) return;
        throw new Refus(resultat == PackageInstaller.STATUS_FAILURE_ABORTED ? "Installation annulée." : resultat == PackageInstaller.STATUS_FAILURE_STORAGE ? "Pas assez de place sur le téléphone." : resultat == PackageInstaller.STATUS_FAILURE_CONFLICT ? "Android refuse : la signature ne correspond pas." : resultat == PackageInstaller.STATUS_FAILURE_BLOCKED ? "Android a bloqué l’installation." : "Android a refusé l’installation.");
    }

    /** Réponse d'Android à une installation : fenêtre à confirmer, ou résultat. */
    public static final class Recepteur extends BroadcastReceiver {
        @Override public void onReceive(Context c, Intent i) {
            if (i.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -2) != session) return; int r = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
            if (r == PackageInstaller.STATUS_PENDING_USER_ACTION) { Intent v = i.getParcelableExtra(Intent.EXTRA_INTENT); MainActivity m = ecran; try { if (m != null) m.startActivity(v); else c.startActivity(v.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return; } catch (Exception e) { r = PackageInstaller.STATUS_FAILURE; } }
            resultat = r; CountDownLatch f = fin; if (f != null) f.countDown();
        }
    }
}
