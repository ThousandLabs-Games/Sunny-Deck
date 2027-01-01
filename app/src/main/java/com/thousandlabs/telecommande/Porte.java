package com.thousandlabs.telecommande;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.database.Cursor;
import android.net.Uri;
import android.os.Binder;
import android.os.Build;
import android.os.Bundle;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.IOException;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * La porte d'Atlas : seul l'assistant Atlas, reconnu à son certificat, peut demander une action, et seulement une action de la liste.
 * Chaque valeur reçue est vérifiée ici. Rien n'est lisible par les autres applis, et l'utilisateur peut fermer la porte (Options).
 */
public class Porte extends ContentProvider {
    static final String ATLAS = "com.thousandlabs.atlas", EMPREINTE = "678CE79530CD1FC02823E8BFBE362A2C2077738DE668BC6F7D3EF43BAC86F079";
    private static final String PAGES = "accueil|types|tele|clim|sequences|programmes|ecran|total|ctl|partage|sondage|quiz|questions|tirage|appel|chrono|applis|transfert|donnees|pres|pave";
    private static final String TOUCHES_CONTROLE = "entree|echap|effacer|tab|suivant|precedent|droite|gauche|haut|bas|presenter|plein|noir|applis|demarrer|fermer|copier|coller|retour|accueil|lecture|vol\\+|vol-|muet";
    /** Page demandée par Atlas, lue par l'écran quand il s'ouvre. Jamais un texte libre : un nom de la liste et un identifiant. */
    static volatile String page = "";

    @Override public boolean onCreate() { return true; }
    static boolean ouverte(Context c) { return c.getSharedPreferences("porte", 0).getBoolean("atlas", true); }
    static void ouvrir(Context c, boolean b) { c.getSharedPreferences("porte", 0).edit().putBoolean("atlas", b).apply(); }

    /** L'appelant est identifié par Android (uid), pas par ce qu'il dit de lui-même. */
    private static boolean estAtlas(Context c, int uid) {
        try {
            PackageManager m = c.getPackageManager(); String[] p = m.getPackagesForUid(uid); if (p == null || p.length != 1 || !ATLAS.equals(p[0])) return false; Signature[] s;
            if (Build.VERSION.SDK_INT >= 28) { PackageInfo i = m.getPackageInfo(ATLAS, PackageManager.GET_SIGNING_CERTIFICATES); if (i.signingInfo == null || i.signingInfo.hasMultipleSigners()) return false; s = i.signingInfo.getApkContentsSigners(); }
            else s = m.getPackageInfo(ATLAS, PackageManager.GET_SIGNATURES).signatures;
            return bonne(s);
        } catch (Exception e) { return false; }
    }

    private static boolean bonne(Signature[] s) throws Exception {
            if (s == null || s.length != 1) return false; StringBuilder b = new StringBuilder(); for (byte x : MessageDigest.getInstance("SHA-256").digest(s[0].toByteArray())) b.append(String.format("%02X", x)); return EMPREINTE.contentEquals(b);
    }
    /** Le fichier téléchargé par la bibliothèque est-il bien l'Atlas de Thousand Labs ? */
    static boolean estAtlas(PackageInfo i) { try { return Build.VERSION.SDK_INT >= 28 && i.signingInfo != null && !i.signingInfo.hasMultipleSigners() && bonne(i.signingInfo.getApkContentsSigners()); } catch (Exception e) { return false; } }

    @Override public Bundle call(String action, String arg, Bundle b) {
        final Context c = getContext(); if (c == null || !estAtlas(c, Binder.getCallingUid())) throw new SecurityException("refus");
        JSONObject r; long id = Binder.clearCallingIdentity();
        try { if (b != null) b.setClassLoader(null); r = ouverte(c) ? faire(c.getApplicationContext(), action == null ? "" : action, b == null ? new Bundle() : b) : non("La porte d’Atlas est fermée dans Sunny Deck. Ouvre-la dans Télécommande, Options.", true); }
        catch (Exception e) { r = non("Sunny Deck n’a pas pu faire ça.", false); } finally { Binder.restoreCallingIdentity(id); }
        Bundle o = new Bundle(); o.putString("r", r.toString()); return o;
    }

    /* ---- Valeurs : toujours bornées ---- */
    private static String v(Bundle b, String k, int max) { String s; try { s = b.getString(k); } catch (RuntimeException e) { s = null; } if (s == null) return ""; s = s.replaceAll("[\\x00-\\x09\\x0B-\\x1F\\x7F]", " ").trim(); return s.length() > max ? s.substring(0, max) : s; }
    private static int n(Bundle b, String k, int min, int max, int defaut) { String s = v(b, k, 12); if (!s.matches("[+-]?\\d{1,9}")) return defaut; return Math.max(min, Math.min(max, Integer.parseInt(s))); }
    private static String id(Bundle b, String k) { String s = v(b, k, 60); return s.matches("[\\w.:-]{1,60}") ? s : ""; }
    private static JSONObject oui(String dit) { try { return new JSONObject().put("ok", true).put("dit", dit); } catch (JSONException e) { return new JSONObject(); } }
    private static JSONObject non(String dit, boolean ouvrir) { try { return new JSONObject().put("ok", false).put("dit", dit).put("ouvrir", ouvrir); } catch (JSONException e) { return new JSONObject(); } }
    private static JSONObject rendu(String erreur, String dit) { return erreur.isEmpty() ? oui(dit) : non(erreur, false); }

    private static JSONObject faire(final Context c, String action, Bundle b) throws Exception {
        switch (action) {
            case "etat": return etat(c);
            case "page": { String p = v(b, "v", 20); if (!p.matches(PAGES)) return non("Page inconnue.", false); String i = id(b, "id"); page = p + "|" + i; return oui("").put("ouvrir", true); }
            case "touche": { JSONObject a = appareil(c, id(b, "id")); if (a == null) return non("Cet appareil n’existe plus.", false); JSONObject t = a.optJSONObject("t"); String k = v(b, "t", 20); if (t == null || !t.has(k)) return non("Cette touche n’existe pas.", false); final String code = t.getString(k); final int n = k.matches("(vol|ch|temp|lum|vitesse|zoom)[+-]") ? n(b, "n", 1, 20, 1) : 1;
                return rendu(moteur(new Callable<String>() { public String call() throws Exception { String e = ""; for (int i = 0; i < n && e.isEmpty(); i++) { if (i > 0) Moteur.dormir(160); e = Moteur.executer(c, new JSONObject().put("c", code), 0); } return e; } }, 15), ""); }
            case "chaine": { JSONObject a = appareil(c, id(b, "id")); if (a == null) return non("Cet appareil n’existe plus.", false); final JSONObject t = a.optJSONObject("t"); final String n = v(b, "n", 4); if (t == null || !n.matches("\\d{1,4}")) return non("Numéro de chaîne illisible.", false); for (char x : n.toCharArray()) if (!t.has(String.valueOf(x))) return non("Cette télécommande n’a pas les chiffres.", false);
                return rendu(moteur(new Callable<String>() { public String call() throws Exception { String e = ""; for (int i = 0; i < n.length() && e.isEmpty(); i++) { if (i > 0) Moteur.dormir(380); e = Moteur.executer(c, new JSONObject().put("c", t.getString(n.substring(i, i + 1))), 0); } return e; } }, 15), ""); }
            case "clim": return clim(c, b);
            case "sequence": { final String s = id(b, "id"); if (Memoire.trouver(Memoire.liste(Memoire.lire(c), "sequences"), s) == null) return non("Cette séquence n’existe plus.", false); return rendu(moteur(new Callable<String>() { public String call() throws Exception { return Moteur.executer(c, new JSONObject().put("s", s), 0); } }, 6), ""); }
            case "programme": { String s = id(b, "id"); boolean on = v(b, "on", 1).equals("1"); synchronized (Memoire.class) { JSONObject m = Memoire.lire(c), p = Memoire.trouver(Memoire.liste(m, "programmes"), s); if (p == null) return non("Ce programme n’existe plus.", false); p.put("on", on); Memoire.ecrire(c, m.toString()); } Programmes.planifier(c, 0); signaler(); return oui(""); }
            case "ecran": return ecran(c, b);
            case "document": { String u = v(b, "uri", 2000); Uri x = Uri.parse(u); String h = x.getAuthority(); if (!"content".equals(x.getScheme()) || h == null || h.startsWith("com.thousandlabs.") && !h.equals("com.thousandlabs.allblue.fichiers")) return non("Ce document n’est pas lisible.", false);
                try { c.getContentResolver().openFileDescriptor(x, "r").close(); } catch (Exception e) { return non("Ce document n’est pas accessible.", false); } String e = Ecran.UN.demarrer(c); if (!e.isEmpty()) return non(e, false); int i = Ecran.UN.projeter(x); if (i < 0) return non("Trop de fichiers sont déjà ouverts.", false); page = "ecran|"; return oui("").put("id", i).put("ouvrir", true); }
            case "document_etat": return Ecran.UN.document(n(b, "id", 0, Integer.MAX_VALUE, -1));
            case "chrono": { String o = v(b, "o", 6); if (!o.matches("c|m|pause|lance|zero|ajout|stop|t[012]")) return non("Ordre inconnu.", false); boolean neuf = o.matches("c|m"); if (neuf) { String e = Ecran.UN.demarrer(c); if (!e.isEmpty()) return non(e, false); } else if (!Ecran.UN.actif()) return non("Aucun chrono n’est affiché.", false);
                ordre("chrono", "o", o, "d", String.valueOf(n(b, "d", -359999, 359999, 0))); if (neuf) page = "chrono|"; return oui(neuf && Ecran.UN.ecrans() == 0 ? "Chrono lancé, mais aucun écran n’est connecté. Choisis-le dans l’onglet Écran." : ""); }
            case "controle": return controle(c, b);
            case "dessin": return dessin(c, b);
            case "rouvrir": return Ecran.UN.actif() && Ecran.UN.rouvrir(n(b, "id", 0, Integer.MAX_VALUE, -1), n(b, "page", 0, 9999, 0), v(b, "m", 8)) ? oui("") : non("Ce document n’est plus ouvert dans Sunny Deck.", false);
            case "classe": return classe(c, b);
            case "donnees": return donnees(c, n(b, "p", 0, 3, 2));
            default: return non("Sunny Deck ne connaît pas cette action.", false);
        }
    }
    private static JSONObject appareil(Context c, String id) { return id.isEmpty() ? null : Memoire.trouver(Memoire.liste(Memoire.lire(c), "appareils"), id); }
    private static void signaler() { Runnable s = Moteur.signal; if (s != null) s.run(); }
    /** L'infrarouge et les télés passent par le même fil que l'appli : un seul envoi à la fois. */
    private static String moteur(final Callable<String> f, int secondes) throws Exception { Future<String> r = Moteur.FIL.submit(new Callable<String>() { public String call() { try { return f.call(); } catch (Exception e) { return "Commande illisible."; } } }); try { return r.get(secondes, TimeUnit.SECONDS); } catch (TimeoutException e) { return ""; /* une longue séquence continue seule */ } }

    /* ---- Ce qu'Atlas a besoin de savoir : des noms et ce qui est possible, jamais un code, un fichier ou une réponse d'élève ---- */
    private static JSONObject etat(Context c) throws JSONException {
        JSONObject m = Memoire.lire(c); JSONArray a = new JSONArray(), l = Memoire.liste(m, "appareils");
        for (int i = 0; i < l.length() && i < 60; i++) { JSONObject x = l.optJSONObject(i); if (x == null) continue; JSONObject t = x.optJSONObject("t"); a.put(new JSONObject().put("id", x.optString("id")).put("nom", x.optString("nom")).put("cat", x.optString("cat")).put("clim", x.has("clim")).put("touches", t == null || t.names() == null ? new JSONArray() : t.names())); }
        JSONObject e = Ecran.UN.resume(); if (e.optBoolean("on")) e.put("vue", Ecran.UN.ou()[1]).put("mode", Ecran.UN.modeIci()); return new JSONObject().put("ok", true).put("v", 2).put("appareils", a).put("sequences", noms(m, "sequences")).put("programmes", noms(m, "programmes")).put("listes", noms(m, "listes")).put("ecran", e).put("controle", Commande.UN.ouvrir(c).relie()).put("sondage", Classe.UN.sondageOuvert()).put("ir", Infra.disponible(c));
    }
    private static JSONArray noms(JSONObject m, String k) throws JSONException { JSONArray r = new JSONArray(), l = Memoire.liste(m, k); for (int i = 0; i < l.length() && i < 60; i++) { JSONObject x = l.optJSONObject(i); if (x == null) continue; JSONObject p = x.optJSONObject("pas"); String n = x.optString("nom"); r.put(new JSONObject().put("id", x.optString("id")).put("nom", n.isEmpty() && p != null ? p.optString("nom") : n)); } return r; }

    /* ---- Climatiseur ---- */
    private static JSONObject clim(final Context c, Bundle b) throws Exception {
        final String id = id(b, "id"); JSONObject a = appareil(c, id), k = a == null ? null : a.optJSONObject("clim"); if (k == null) return non("Ce climatiseur n’existe plus.", false);
        String[] e = k.optString("etat").split(","); if (e.length < 14) return non("Réglage illisible. Ouvre-le une fois dans Sunny Deck.", true); boolean marchait = e[0].equals("1");
        String[] f = (k.optString("f").isEmpty() ? "16,30|13420|0134|0||" : k.optString("f")).split("\\|", -1), d = f[0].split(","); int mn = Math.max(10, entier(d[0], 16)), mx = d.length > 1 ? entier(d[1], 30) : 30; String modes = f.length > 1 ? f[1] : "", vit = f.length > 2 ? f[2] : "", vv = f.length > 3 ? f[3] : "", op = f.length > 5 ? f[5] : "";
        if (v(b, "marche", 1).equals("0")) { if (!marchait) return oui(a.optString("nom") + " : déjà éteint, d’après le dernier ordre. J’ai renvoyé l’arrêt.").put("e", envoyer(c, id, e, "0")); e[0] = "0"; }
        else {
            e[0] = "1"; List<String> refus = new ArrayList<>(); String mo = v(b, "mode", 1); if (!mo.isEmpty()) { if (mo.matches("[0-4]") && modes.contains(mo)) e[1] = mo; else refus.add("ce mode"); }
            double t = entier(e[2], 48) / 2.0; if (!v(b, "temp", 3).isEmpty()) t = n(b, "temp", 0, 50, (int) t); t += n(b, "dtemp", -10, 10, 0); if (t < mn || t > mx) { refus.add("moins de " + mn + " ou plus de " + mx + " °C"); t = Math.max(mn, Math.min(mx, t)); } e[2] = String.valueOf((int) Math.round(t * 2));
            String x = v(b, "vitesse", 1); if (!x.isEmpty()) { if (x.equals("5") && !vit.contains("5")) x = vit.contains("4") ? "4" : x; if (x.equals("2") && !vit.contains("2")) x = vit.contains("1") ? "1" : x; if (x.matches("[0-6]") && vit.contains(x)) e[3] = x; else refus.add("cette ventilation"); }
            x = v(b, "volet", 1); if (!x.isEmpty()) { if (x.matches("[0-5]") && vv.contains(x)) e[4] = x; else refus.add("ces volets"); }
            String[][] o = {{"silence", "q", "6"}, {"turbo", "t", "7"}, {"eco", "e", "8"}, {"sommeil", "s", "13"}}; for (String[] z : o) if (v(b, z[0], 1).equals("1")) { if (op.contains(z[1])) { e[Integer.parseInt(z[2])] = "1"; if (z[0].equals("turbo")) e[6] = "0"; if (z[0].equals("silence")) e[7] = "0"; } else refus.add("le mode " + z[0]); }
            String r = envoyer(c, id, e, "1"); if (!r.isEmpty()) return non(r, false); String deg = e[2].matches("\\d+") ? (entier(e[2], 48) % 2 == 0 ? "" + entier(e[2], 48) / 2 : entier(e[2], 48) / 2 + ",5") : "";
            return oui(a.optString("nom") + " : " + deg + " °C, " + new String[]{"auto", "froid", "chaud", "sec", "ventilation"}[Math.max(0, Math.min(4, entier(e[1], 0)))] + "." + (refus.isEmpty() ? "" : " Ce modèle ne connaît pas " + android.text.TextUtils.join(", ", refus) + "."));
        }
        return rendu(envoyer(c, id, e, "0"), a.optString("nom") + " : éteint.");
    }
    private static String envoyer(final Context c, final String id, String[] e, String marche) throws Exception { e[0] = marche; final String s = android.text.TextUtils.join(",", e); return moteur(new Callable<String>() { public String call() { return Moteur.clim(c, id, s); } }, 12); }
    private static int entier(String s, int d) { try { return Integer.parseInt(s.trim()); } catch (RuntimeException e) { return d; } }

    /* ---- Grand écran ---- */
    private static void ordre(String a, String... kv) throws IOException { Http.Requete q = new Http.Requete(); q.params.put("a", a); for (int i = 0; i + 1 < kv.length; i += 2) q.params.put(kv[i], kv[i + 1]); Ecran.UN.ordre(q, true); }
    private static int ligne;
    /** Un dessin d'Atlas : une liste de traits et de textes courts, relue et réécrite ici. Rien d'autre qu'un nombre borné, une couleur ou un texte ne passe. */
    private static JSONObject dessin(Context c, Bundle b) throws Exception {
        String o = v(b, "o", 8); if (!o.matches("blanc|ici|effacer")) return non("Ordre inconnu.", false);
        if (o.equals("effacer")) { if (!Ecran.UN.actif() || !Ecran.UN.dessiner("[]")) return non("Aucun dessin n’est affiché.", false); return oui(""); }
        String brut; try { brut = b.getString("l"); } catch (RuntimeException e) { brut = null; } if (brut == null || brut.length() > 200000) return non("Ce dessin est trop grand.", false);
        JSONArray l = new JSONArray(brut), r = new JSONArray(); int pts = 0; if (l.length() == 0 || l.length() > 400) return non("Ce dessin n’est pas lisible.", false);
        for (int i = 0; i < l.length(); i++) {
            JSONObject x = l.getJSONObject(i), y = new JSONObject(); String k = x.optString("c"); if (!k.matches("#[0-9A-Fa-f]{6}")) k = "#22304A"; y.put("c", k);
            if (x.has("s")) { String t = x.getString("s").replaceAll("[\\x00-\\x1F\\x7F]", " "); y.put("s", t.length() > 120 ? t.substring(0, 120) : t).put("x", part(x, "x")).put("y", part(x, "y")).put("z", Math.max(.01, Math.min(.2, part(x, "z")))).put("w", Math.max(.02, part(x, "w"))); if (x.optInt("g") == 1) y.put("g", 1); }
            else { JSONArray p = x.getJSONArray("p"), q = new JSONArray(); pts += p.length(); if (p.length() < 2 || p.length() % 2 != 0 || pts > 30000) return non("Ce dessin n’est pas lisible.", false); for (int j = 0; j < p.length(); j++) { double d = p.getDouble(j); q.put(Math.max(0, Math.min(1, Double.isNaN(d) ? 0 : d))); } y.put("p", q).put("e", Math.max(.001, Math.min(.05, part(x, "e")))); String f = x.optString("f"); if (f.matches("#[0-9A-Fa-f]{6}")) y.put("f", f); }
            r.put(y);
        }
        String e = Ecran.UN.demarrer(c); if (!e.isEmpty()) return non(e, false); JSONObject av = Ecran.UN.resume();
        if (!av.optBoolean("doc") || o.equals("blanc") && !av.optBoolean("blanc")) { Ecran.UN.blanc(); ligne = 0; } else if (o.equals("blanc") && v(b, "n", 1).equals("1") && av.optBoolean("dessin")) { Ecran.UN.blanc(); ligne = 0; }
        if (!Ecran.UN.dessiner(r.toString())) return non("Le dessin n’a pas pu s’afficher.", false); boolean vide = Ecran.UN.ecrans() == 0; if (vide) page = "ecran|";
        return oui(vide ? "Le dessin est prêt, mais aucun écran n’est connecté. Choisis le tableau dans l’onglet Écran." : "").put("ouvrir", vide).put("id", Ecran.UN.ou()[0]);
    }
    private static double part(JSONObject x, String k) { double d = x.optDouble(k, 0); return Double.isNaN(d) ? 0 : Math.max(0, Math.min(1, d)); }
    private static JSONObject ecran(Context c, Bundle b) throws Exception {
        String o = v(b, "o", 12); if (o.equals("blanc")) { String e = Ecran.UN.demarrer(c); if (!e.isEmpty()) return non(e, false); Ecran.UN.blanc(); page = "ecran|"; ligne = 0; return oui(Ecran.UN.ecrans() == 0 ? "Tableau blanc prêt, mais aucun écran n’est connecté." : "").put("ouvrir", Ecran.UN.ecrans() == 0); }
        // écrire suppose une page : s'il n'y en a pas, une page blanche s'ouvre
        if (o.equals("texte") && !Ecran.UN.resume().optBoolean("doc")) { String e = Ecran.UN.demarrer(c); if (!e.isEmpty()) return non(e, false); Ecran.UN.blanc(); ligne = 0; }
        if (!Ecran.UN.actif()) return non("Rien n’est affiché sur le grand écran.", false);
        JSONObject av = Ecran.UN.resume(); boolean doc = av.optBoolean("doc"), media = av.optBoolean("media");
        switch (o) {
            case "arreter": Ecran.UN.arreter(); return oui("");
            case "masquer": ordre("masquer", "m", "1"); return oui(""); case "montrer": ordre("masquer", "m", "0"); return oui("");
            case "annuler": ordre("geste", "t", "annuler"); return oui("");
            case "effacer": ordre("geste", "t", "effacer"); Ecran.UN.dessiner("[]"); ligne = 0; return oui("");
            case "suivant": case "precedent": { for (int i = 0, k = n(b, "n", 1, 30, 1); i < k; i++) ordre(o); JSONObject ap = Ecran.UN.resume(); if (doc && av.optInt("vv") == ap.optInt("vv")) return non(o.equals("suivant") ? "C’était la dernière page." : "C’est déjà la première page.", false); return oui(ap.optInt("pages") > 1 ? "Page " + ap.optInt("page") + " sur " + ap.optInt("pages") + "." : ""); }
            case "page": { if (!doc) return non("Ce qui est affiché n’a pas de pages.", false); int n = n(b, "n", 1, 9999, 1), max = av.optInt("np", 1); ordre("page", "n", String.valueOf(Math.min(n, max))); return oui(n > max && n < 9999 ? "Il n’y a que " + max + " pages. Je montre la dernière." : "Page " + Math.min(n, max) + "."); }
            case "zoom": case "dezoom": if (!doc) return non("Seul un document peut être agrandi.", false); Ecran.UN.zoomer(o.equals("zoom") ? 1.5f : 0); return oui("");
            case "mode": { String m = v(b, "m", 8); if (!m.matches("page|large|deux|lecture") || !doc) return non("Cet affichage n’est pas possible ici.", false); ordre("mode", "m", m); return oui(""); }
            case "lire": case "pause": if (!media) return non("Aucune vidéo ni musique n’est affichée.", false); ordre(o); return oui("");
            case "volume": { if (!media) return non("Aucune vidéo ni musique n’est affichée.", false); String s = v(b, "n", 4); int n = s.startsWith("+") || s.startsWith("-") ? Ecran.UN.son() + n(b, "n", -100, 100, 0) : n(b, "n", 0, 100, 50); n = Math.max(0, Math.min(100, n)); ordre("volume", "n", String.valueOf(n)); return oui("Son à " + n + " %."); }
            case "texte": { String s = v(b, "s", 300); if (s.isEmpty()) return non("Rien à écrire.", false); ordre("geste", "t", "texte", "id", "a" + Long.toString(System.nanoTime(), 36), "x", ".06", "y", String.valueOf(.1 + .09 * (ligne++ % 9)), "c", "#1B2A6B", "s", s); return oui(""); }
            case "presse": { String s = v(b, "s", 8000); if (s.isEmpty()) return non("Le presse-papiers est vide.", false); ordre("presse", "s", s); return oui(""); }
            default: return non("Ordre inconnu.", false);
        }
    }

    /* ---- Souris et clavier d'un tableau ou d'un ordinateur déjà relié par l'utilisateur ---- */
    private static JSONObject controle(Context c, Bundle b) {
        Commande k = Commande.UN.ouvrir(c); if (!k.relie()) { page = "total|"; return non("Aucun écran n’est relié. Choisis-le dans « Contrôler l’écran ».", true); } String a = v(b, "a", 10); Http.Requete q = new Http.Requete();
        switch (a) {
            case "souris": q.params.put("a", "souris"); q.params.put("x", "" + n(b, "x", -800, 800, 0)); q.params.put("y", "" + n(b, "y", -800, 800, 0)); k.ordre(q); return oui("");
            case "clic": q.params.put("a", "clic"); q.params.put("n", v(b, "n", 1).equals("2") ? "2" : "1"); k.ordre(q); return oui("");
            case "double": for (int i = 0; i < 2; i++) { Http.Requete z = new Http.Requete(); z.params.put("a", "clic"); z.params.put("n", "1"); k.ordre(z); Moteur.dormir(90); } return oui("");
            case "roue": q.params.put("a", "roue"); q.params.put("n", "" + n(b, "n", -12, 12, 0)); k.ordre(q); return oui("");
            case "touche": { String t = v(b, "k", 12); if (!t.matches(TOUCHES_CONTROLE)) return non("Cette touche n’existe pas.", false); for (int i = 0, f = t.startsWith("vol") ? n(b, "f", 1, 10, 1) : 1; i < f; i++) { Http.Requete z = new Http.Requete(); z.params.put("a", "touche"); z.params.put("k", t); k.ordre(z); } return oui(""); }
            case "texte": { String brut = b.getString("s"), s = " ".equals(brut) ? " " : v(b, "s", 500); if (s.isEmpty()) return non("Rien à écrire.", false); q.params.put("a", "texte"); q.params.put("s", s); k.ordre(q); return oui(""); }
            default: return non("Ordre inconnu.", false);
        }
    }

    /* ---- Classe ---- */
    private static JSONObject classe(Context c, Bundle b) throws Exception {
        String a = v(b, "a", 12), e; if (a.matches("sondage|questions|montrer|finSondage")) { e = Classe.UN.demarrer(c); if (!e.isEmpty()) return non(e, false); } Map<String, String> m = new HashMap<>(); m.put("a", a); String o = v(b, "b", 1).equals("0") ? "0" : "1";
        switch (a) {
            case "sondage": { String q = v(b, "q", 200), l = v(b, "c", 700); if (l.split("\n").length < 2) return non("Il faut au moins deux réponses.", false); m.put("q", q); m.put("c", l); m.put("m", "0"); Classe.UN.ordre(m); page = "sondage|montrer"; return oui("").put("ouvrir", true); }
            case "finSondage": if (!Classe.UN.sondageOuvert()) return non("Aucun sondage en cours.", false); Classe.UN.ordre(m); panneau(""); return oui("");
            case "montrer": { if (!Classe.UN.sondageOuvert()) return non("Aucun sondage en cours.", false); m.put("b", o); Classe.UN.ordre(m); JSONObject s = new JSONObject(Classe.UN.etat()).optJSONObject("so"); JSONArray l = new JSONArray(); if (s != null && o.equals("1")) { JSONArray k = s.optJSONArray("c"), r = s.optJSONArray("r"); for (int i = 0; k != null && r != null && i < k.length(); i++) l.put(k.optString(i) + " : " + r.optInt(i)); page = "sondage|montrer"; } return oui(s == null ? "" : s.optInt("tot") + (s.optInt("tot") > 1 ? " votes." : " vote.")).put("lignes", l).put("ouvrir", o.equals("1")); }
            case "questions": m.put("b", o); Classe.UN.ordre(m); if (o.equals("1")) page = "questions|"; return oui("").put("ouvrir", o.equals("1"));
            case "tirage": case "groupes": return tirer(c, b, a.equals("groupes"));
            default: return non("Ordre inconnu.", false);
        }
    }
    private static void panneau(String j) throws IOException { if (Ecran.UN.actif()) ordre("classe", "j", j); }
    /** Comme le bouton « Tirer » : la même personne ne sort pas deux fois tant que tout le monde n'est pas passé. */
    private static JSONObject tirer(Context c, Bundle b, boolean groupes) throws Exception {
        List<String> l = new ArrayList<>(); JSONArray r = new JSONArray(), lignes = new JSONArray(); JSONObject p = new JSONObject().put("t", "tirage").put("ti", "Tirage au sort"); String dit;
        synchronized (Memoire.class) {
            JSONObject m = Memoire.lire(c), li = Memoire.trouver(Memoire.liste(m, "listes"), id(b, "liste")); if (li == null) return non("Cette liste n’existe plus.", false); JSONArray noms = Memoire.liste(li, "noms"), tires = Memoire.liste(li, "tires"); for (int i = 0; i < noms.length(); i++) l.add(noms.optString(i)); if (l.size() < 2) return non("Cette liste est trop courte.", false);
            if (groupes) { int de = n(b, "de", 0, 40, 0), g = de > 0 ? Math.max(1, Math.round(l.size() / (float) de)) : n(b, "n", 2, 40, 4); g = Math.min(g, l.size()); Collections.shuffle(l, new java.security.SecureRandom()); for (int i = 0; i < g; i++) r.put(new JSONArray()); for (int i = 0; i < l.size(); i++) r.getJSONArray(i % g).put(l.get(i)); for (int i = 0; i < g; i++) lignes.put("Groupe " + (i + 1) + " : " + r.getJSONArray(i).join(", ").replace("\"", "")); p.put("g", r); dit = g + " groupes."; }
            else { int k = Math.min(n(b, "n", 1, 40, 1), l.size()); JSONObject t = m.optJSONObject("tirage"); boolean sans = t == null || t.optBoolean("s", true); List<String> x = new ArrayList<>(l); if (sans) for (int i = 0; i < tires.length(); i++) x.remove(tires.optString(i)); if (x.size() < k) { x = new ArrayList<>(l); tires = new JSONArray(); } Collections.shuffle(x, new java.security.SecureRandom()); for (int i = 0; i < k; i++) { r.put(x.get(i)); if (sans) tires.put(x.get(i)); if (k > 1) lignes.put(x.get(i)); } li.put("tires", tires); Memoire.ecrire(c, m.toString()); p.put("r", r); dit = k == 1 ? x.get(0) + "." : k + " noms tirés."; }
        }
        signaler(); panneau(p.toString()); return oui(dit).put("lignes", lignes);
    }

    private static JSONObject donnees(Context c, int p) throws JSONException {
        JSONObject d = new JSONObject(Donnees.lire(c, p, false, 1)); if (!d.optBoolean("perm")) { page = "donnees|"; return non("Sunny Deck n’a pas encore accès à ces chiffres. Je t’ouvre la page pour l’accorder.", true); } if (d.has("err")) return non(d.optString("err"), false);
        JSONArray l = d.optJSONArray("l"), r = new JSONArray(); for (int i = 0; l != null && i < l.length() && i < 5; i++) { JSONObject x = l.getJSONObject(i); r.put(x.optString("n") + " : " + taille(x.optLong("rx") + x.optLong("tx"))); }
        return oui(taille(d.optLong("tot")) + " de données mobiles " + new String[]{"aujourd’hui", "sur 7 jours", "ce mois-ci", "sur 30 jours"}[p] + ".").put("lignes", r);
    }
    private static String taille(long t) { return t >= 1000000000L ? String.format(Locale.FRANCE, "%.1f Go", t / 1e9) : Math.round(t / 1e6) + " Mo"; }

    /* Aucune lecture de fichier ni de table : la porte ne sait que répondre à call(). */
    @Override public Cursor query(Uri u, String[] a, String b, String[] c, String d) { throw new SecurityException("refus"); }
    @Override public String getType(Uri u) { return null; }
    @Override public Uri insert(Uri u, ContentValues v) { throw new SecurityException("refus"); }
    @Override public int delete(Uri u, String a, String[] b) { throw new SecurityException("refus"); }
    @Override public int update(Uri u, ContentValues v, String a, String[] b) { throw new SecurityException("refus"); }
}
