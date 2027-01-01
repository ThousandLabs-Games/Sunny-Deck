package com.thousandlabs.telecommande;

import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.net.wifi.WifiManager;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import android.webkit.MimeTypeMap;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.DatagramSocket;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/** L'affichage sur grand écran : fichiers choisis, page montrée, écrans autorisés, télé DLNA. Tout reste sur le réseau local. */
final class Ecran {
    static final Ecran UN = new Ecran(); static volatile Runnable signal; private Ecran() { }

    static final class Fichier { int id; String type, nom, mime = "", etat = "prepa", err = ""; Uri uri; File copie; Pages pages; Lecture lecture; String[] notes; int n = 1, avance = -1, l, h; Pages source(Vue v) { return v.mode.equals("lecture") && lecture != null ? lecture : pages; } boolean media() { return type.equals("video") || type.equals("audio"); } boolean doc() { return pages != null; } }
    static final class Vue { int page; String mode = "page"; float z = 1, x = .5f, y; Vue copie() { Vue v = new Vue(); v.page = page; v.mode = mode; v.z = z; v.x = x; v.y = y; return v; } }
    static volatile Message message; interface Message { void dire(String m); }
    static final class Client { boolean cherchee; final String lecteur = hasard(); String cle, ip, nom; int num, etat; long vu; float aspect = 16 / 9f; }

    private Context c; private Http http; private int port; private String jeton = ""; private volatile boolean actif;
    private final List<Fichier> fichiers = new ArrayList<>(); private final List<Client> clients = new ArrayList<>(); private final Set<String> refuses = new HashSet<>();
    private int suite = 1, v = 1, vv = 1, saut, volume = -1; private Fichier courant; private Vue vue = new Vue(); private boolean joue; private double pos, dur; private float[] pointeur; private float aspect = 16 / 9f; private long activite;
    private boolean masque, reprise; private long posA; private String mediaErr = "", directIp;
    private boolean auto, autoNon; // envoi direct choisi par l'appli ; refusé pour cet affichage
    private Upnp.Tele tele; private String teleErr = "", teleEtat = ""; private List<Upnp.Tele> trouves = new ArrayList<>(); private boolean cherche; private Network lie;
    /** Chrono ou minuteur affiché sur les écrans ; presse-papiers partagé ; logo montré à la connexion. */
    private String chM = "", pp = "", ppDe = ""; private long chD, chAcc, chDebut; private boolean chOn; private int chT, ppN, intro = 1; private String cl = ""; // panneau de l'onglet Classe (QR code, sondage, tirage)
    static volatile boolean presentateur; // vue « Présentateur » ouverte : les touches de volume tournent les pages
    private final List<JSONObject> gestes = new ArrayList<>(); private int geste; private float[] curseur;
    private final Object rendu = new Object(); private final Map<String, byte[]> cache = new LinkedHashMap<String, byte[]>(16, .75f, true) { @Override protected boolean removeEldestEntry(Map.Entry<String, byte[]> e) { return size() > 10; } };
    private ExecutorService prepa, filTele, avance; private ScheduledExecutorService ronde; private final AtomicBoolean teleAttend = new AtomicBoolean(), avanceAttend = new AtomicBoolean(); private String page;

    /* ---- Session ---- */
    synchronized String demarrer(Context x) {
        activite = System.currentTimeMillis(); if (actif) return ""; c = x.getApplicationContext();
        try {
            if (page == null) page = new String(MainActivity.tout(c.getAssets().open("ecran.html"), 400000), "UTF-8");
            vider(new File(c.getCacheDir(), "ecran")); jeton = hasard(); lierWifi(); http = new Http(new Http.Traiteur() { public void traiter(Http.Requete q, Http.Reponse r) throws IOException { servir(q, r); } }); port = http.demarrer(8080, 8081, 8888, 0);
        } catch (IOException e) { http = null; return "Le partage n’a pas pu démarrer. Réessayez."; }
        prepa = Executors.newSingleThreadExecutor(); filTele = Executors.newSingleThreadExecutor(); avance = Executors.newSingleThreadExecutor(); ronde = Executors.newSingleThreadScheduledExecutor(); actif = true;
        ronde.scheduleWithFixedDelay(new Runnable() { public void run() { try { ronde(); } catch (Throwable e) { /* tour suivant */ } } }, 2, 2, TimeUnit.SECONDS);
        try { c.startForegroundService(new Intent(c, EcranService.class)); } catch (Exception e) { /* l'affichage marche tant que l'appli reste ouverte */ }
        return "";
    }
    void arreter() {
        final Upnp.Tele t; final Context x; ExecutorService ft;
        synchronized (this) {
            if (!actif) return; actif = false; x = c; t = tele; tele = null; teleErr = teleEtat = ""; http.arreter(); prepa.shutdownNow(); avance.shutdownNow(); ronde.shutdownNow(); ft = filTele;
            final List<Fichier> l = new ArrayList<>(fichiers); fichiers.clear(); clients.clear(); refuses.clear(); trouves = new ArrayList<>(); courant = null; vue = new Vue(); joue = false; pos = dur = 0; masque = reprise = false; mediaErr = ""; directIp = null; auto = autoNon = false; pointeur = curseur = null; gestes.clear(); dessins.clear(); cache.clear(); aspect = 16 / 9f; volume = -1; v++; vv++; notifyAll(); delier();
            new Thread(new Runnable() { public void run() { synchronized (rendu) { for (Fichier f : l) fermer(f); if (!actif) vider(new File(x.getCacheDir(), "ecran")); } } }).start();
        }
        if (t != null) ft.execute(new Runnable() { public void run() { try { t.arreter(); } catch (IOException e) { /* télé déjà éteinte */ } } }); ft.shutdown();
        x.stopService(new Intent(x, EcranService.class)); prevenir();
    }
    private static void fermer(Fichier f) { if (f.pages != null) try { f.pages.fermer(); } catch (RuntimeException e) { /* déjà fermé */ } if (f.copie != null) f.copie.delete(); }
    private static void vider(File d) { File[] l = d.listFiles(); if (l != null) for (File f : l) f.delete(); d.mkdirs(); }
    private static String hasard() { byte[] b = new byte[16]; new SecureRandom().nextBytes(b); StringBuilder s = new StringBuilder(); for (byte x : b) s.append(String.format("%02x", x)); return s.toString(); }
    /** Avec un VPN allumé, on demande à Android de passer quand même par le Wi-Fi local. */
    private void lierWifi() {
        try {
            ConnectivityManager m = (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE); Network w = null; if (vpn()) for (Network n : m.getAllNetworks()) { NetworkCapabilities k = m.getNetworkCapabilities(n); if (k != null && k.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) && k.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)) w = n; }
            if (w == null ? lie != null : !w.equals(lie)) { m.bindProcessToNetwork(w); lie = w; }
        } catch (RuntimeException e) { /* réseau par défaut */ }
    }
    private void delier() { if (lie != null) try { ((ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE)).bindProcessToNetwork(null); } catch (RuntimeException e) { /* déjà libre */ } lie = null; }
    private static boolean vpn() { try { for (NetworkInterface n : Collections.list(NetworkInterface.getNetworkInterfaces())) if (n.isUp() && n.getName().matches("(tun|ppp|wg|ipsec).*")) return true; } catch (Exception e) { /* inconnu */ } return false; }
    /** Adresses du téléphone sur le Wi-Fi ou sur son partage de connexion. Jamais celle du réseau mobile. */
    static List<InetAddress> adresses() {
        List<InetAddress> r = new ArrayList<>();
        try { for (NetworkInterface n : Collections.list(NetworkInterface.getNetworkInterfaces())) { if (!n.isUp() || !n.getName().matches("(wlan|swlan|ap|softap|eth|rndis|usb|bt-pan|p2p).*")) continue; for (InetAddress a : Collections.list(n.getInetAddresses())) if (a instanceof Inet4Address && !a.isLoopbackAddress() && !a.isLinkLocalAddress()) { if (n.getName().startsWith("wlan")) r.add(0, a); else r.add(a); } } } catch (Exception e) { /* aucun réseau */ }
        return r;
    }
    private void prevenir() { Runnable r = signal; if (r != null) r.run(); }
    private synchronized void change(boolean image) { v++; if (image) vv++; activite = System.currentTimeMillis(); notifyAll(); prevenir(); if (image) versTele(); }

    /* ---- Fichiers ---- */
    synchronized void ajouter(final Uri u) {
        if (!actif || fichiers.size() >= 80) return; final Fichier f = new Fichier(); f.id = suite++; f.type = "doc"; f.nom = "Fichier"; f.uri = u; fichiers.add(f); final Context x = c; change(false);
        prepa.execute(new Runnable() { public void run() { try { preparer(x, f); } catch (Throwable e) { rate(f, e instanceof SecurityException ? "Ce fichier est protégé par un mot de passe ou n’est plus accessible." : "Ce fichier est illisible."); } } });
    }
    private void rate(Fichier f, String m) { synchronized (this) { f.etat = "erreur"; f.err = m; } change(false); }
    /** Taille de l'image, dans le sens où elle s'affiche. */
    private static void mesurer(Context x, Fichier f) {
        android.media.MediaMetadataRetriever m = new android.media.MediaMetadataRetriever();
        try { if (f.copie != null) m.setDataSource(f.copie.getPath()); else m.setDataSource(x, f.uri); int l = entier(m.extractMetadata(18)), h = entier(m.extractMetadata(19)), r = entier(m.extractMetadata(24)); if (l > 0 && h > 0) { f.l = r % 180 == 0 ? l : h; f.h = r % 180 == 0 ? h : l; } } catch (Exception e) { /* format inconnu du téléphone */ } finally { try { m.release(); } catch (Exception e) { /* déjà libre */ } }
    }
    private void preparer(Context x, final Fichier f) throws IOException {
        String mime = x.getContentResolver().getType(f.uri), nom = null; Cursor k = x.getContentResolver().query(f.uri, null, null, null, null);
        if (k != null) try { int i = k.getColumnIndex(OpenableColumns.DISPLAY_NAME); if (k.moveToFirst() && i >= 0) nom = k.getString(i); } finally { k.close(); }
        if (nom == null || nom.isEmpty()) nom = "Fichier"; if (nom.length() > 120) nom = nom.substring(0, 120); String ext = nom.contains(".") ? nom.substring(nom.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT) : ""; if (mime == null || mime.equals("application/octet-stream")) { String m = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext); if (m != null) mime = m; } if (mime == null) mime = "";
        final String t = ext.equals("pdf") || mime.equals("application/pdf") ? "pdf" : ext.matches("pptx|ppsx|potx|pptm") || mime.contains("presentationml") ? "pptx" : ext.matches("docx|docm") || mime.contains("wordprocessingml") ? "docx" : ext.matches("cbz|zip") || mime.contains("comicbook+zip") || mime.equals("application/zip") ? "planches" : mime.startsWith("image/") ? "image" : mime.startsWith("video/") || ext.matches("mkv|mp4|webm|avi|mov") ? "video" : mime.startsWith("audio/") ? "audio" : "";
        synchronized (this) { f.nom = nom; f.type = t.isEmpty() ? "doc" : t; f.mime = t.equals("video") && !mime.startsWith("video/") ? ext.equals("mkv") ? "video/x-matroska" : "video/mp4" : mime.replaceAll("[^\\w.+/-]", ""); } change(false);
        if (t.isEmpty()) { rate(f, ext.matches("ppt|pps|doc") ? "Ancien format. Enregistrez-le en PDF, puis réessayez." : ext.matches("xlsx?|csv|ods") ? "Les tableaux Excel ne sont pas pris en charge. Enregistrez celui-ci en PDF." : "Ce type de fichier n’est pas pris en charge."); return; }
        if (f.media()) { ParcelFileDescriptor p = x.getContentResolver().openFileDescriptor(f.uri, "r"); if (p == null) throw new IOException("absent"); long n = p.getStatSize(); p.close(); if (n <= 0) f.copie = copier(x, f); if (t.equals("video")) mesurer(x, f); pret(f, null, null); return; }
        f.copie = copier(x, f);
        if (t.equals("pptx")) f.notes = Notes.lire(f.copie);
        if (t.equals("pptx") || t.equals("docx")) {
            final File sortie = new File(f.copie.getPath() + ".pdf"); final ExecutorService ex = prepa;
            Convertir.lancer(x, f.copie, t, sortie, new Convertir.Fin() { public void fini(final File pdf, final String e) { try { ex.execute(new Runnable() { public void run() { if (e != null) { rate(f, e); return; } f.copie.delete(); f.copie = pdf; try { ouvrir(f, Pages.pdf(pdf)); } catch (Exception z) { rate(f, "Ce document n’a pas pu être préparé. Essayez sa version PDF."); } } }); } catch (java.util.concurrent.RejectedExecutionException z) { /* affichage arrêté entre-temps */ } } }); return;
        }
        ouvrir(f, t.equals("pdf") ? Pages.pdf(f.copie) : t.equals("image") ? Pages.image(f.copie) : Pages.archive(f.copie));
    }
    /** Un document vertical est tout de suite remis en page pour l'écran ; au-delà de 60 pages, seulement si on le demande. */
    private void ouvrir(Fichier f, Pages p) throws IOException { float[] a = p.taille(0); boolean texte = f.type.matches("pdf|docx") && a[1] > a[0]; if (texte && p.n <= 60) try { f.lecture = lire(f, p); } catch (IOException | RuntimeException e) { f.lecture = null; } pret(f, p, f.lecture != null ? "lecture" : texte ? "large" : "page"); }
    private Lecture lire(final Fichier f, Pages p) throws IOException { try { return Lecture.preparer(p, rendu, new Lecture.Suivi() { public boolean continuer(int k, int n) { int a = k * 100 / n; if (a / 5 != f.avance / 5) { f.avance = a; change(false); } return actif && fichiers.contains(f); } }); } finally { f.avance = -1; } }
    private void enLecture(final Fichier f) { if (f.avance >= 0) return; f.avance = 0; change(false); prepa.execute(new Runnable() { public void run() { try { Lecture l = f.lecture != null ? f.lecture : lire(f, f.pages); synchronized (Ecran.this) { f.lecture = l; } mode(f, "lecture"); } catch (Throwable e) { f.avance = -1; change(false); dire("Ce document n’a pas pu être remis en page."); } } }); }
    private synchronized void mode(Fichier f, String m) {
        if (f != courant) { modes.put(f.id, m); return; } if (f.media()) { vue.mode = m; modes.put(f.id, m); change(false); return; }
        Vue n = vue.copie(); int p = origine(f, n); n.mode = m; n.z = 1; n.x = .5f; n.y = 0; n.page = m.equals("lecture") && f.lecture != null ? f.lecture.premiere(p) : p; modes.put(f.id, m); vue = n; change(true);
    }
    private static int origine(Fichier f, Vue a) { return a.mode.equals("lecture") && f.lecture != null ? f.lecture.origine(a.page) : a.page; }
    private static void dire(String m) { Message x = message; if (x != null) x.dire(m); }
    /** Enregistre le document mis en page pour un écran large : lisible en plein écran partout, sans Sunny Deck. */
    void exporter(final int id, final Uri u) {
        final Fichier f; final Context x = c; synchronized (this) { f = trouver(id); if (!actif || f == null || !f.doc() || f.avance >= 0) { dire("Ce document n’est pas prêt."); return; } f.avance = 0; } change(false);
        prepa.execute(new Runnable() { public void run() {
            try {
                if (f.lecture == null) { Lecture l = lire(f, f.pages); synchronized (Ecran.this) { f.lecture = l; } } OutputStream o = x.getContentResolver().openOutputStream(u, "wt"); if (o == null) throw new IOException("absent");
                try { java.io.BufferedOutputStream b = new java.io.BufferedOutputStream(o, 65536); PdfImages p = new PdfImages(b); for (int i = 0; i < f.lecture.n; i++) { if (!actif || !fichiers.contains(f)) throw new IOException("arrêté"); Bitmap m; synchronized (rendu) { m = f.lecture.vue(i, "lecture", 1, .5f, 0, 1920, 1080); } ByteArrayOutputStream j = new ByteArrayOutputStream(300000); m.compress(Bitmap.CompressFormat.JPEG, 88, j); m.recycle(); p.page(j.toByteArray(), 1920, 1080); f.avance = (i + 1) * 100 / f.lecture.n; if (i % 3 == 0) change(false); } p.finir(); } finally { o.close(); }
                dire("PDF enregistré. Ouvrez-le en plein écran sur le tableau.");
            } catch (Throwable e) { try { android.provider.DocumentsContract.deleteDocument(x.getContentResolver(), u); } catch (Exception z) { /* fichier laissé vide */ } dire("Le PDF n’a pas pu être enregistré."); } finally { f.avance = -1; change(false); }
        } });
    }
    private File copier(Context x, Fichier f) throws IOException {
        File o = new File(new File(x.getCacheDir(), "ecran"), f.id + "-" + hasard().substring(0, 8)); InputStream i = x.getContentResolver().openInputStream(f.uri); if (i == null) throw new IOException("absent");
        try { OutputStream s = new FileOutputStream(o); try { byte[] b = new byte[65536]; int n; while ((n = i.read(b)) > 0) { if (!actif) throw new IOException("arrêté"); s.write(b, 0, n); } } finally { s.close(); } } finally { i.close(); } return o;
    }
    private final Map<Integer, String> modes = new HashMap<>();
    private void pret(Fichier f, Pages p, String mode) {
        synchronized (this) { if (!fichiers.contains(f)) { if (p != null) p.fermer(); if (f.copie != null) f.copie.delete(); return; } f.pages = p; f.n = p == null ? 1 : p.n; f.etat = "ok"; modes.put(f.id, mode == null ? "page" : mode); if (courant == null || f.id == voulu) { voulu = -1; montrer(f); return; } } change(false);
    }
    private synchronized void montrer(Fichier f) { courant = f; vue = new Vue(); String m = modes.get(f.id); if (m != null) vue.mode = m.equals("lecture") && f.lecture == null && !f.media() ? "large" : m; pos = dur = 0; joue = f.media() && !masque; reprise = f.media(); mediaErr = ""; saut++; pointeur = null; if (!autoDirect()) change(true); }
    /** Une vidéo destinée à la page d'une télé Samsung passe par le lecteur de la télé, quand elle l'accepte. Vrai si c'est parti. */
    private boolean autoDirect() {
        if (tele != null || autoNon || !c.getSharedPreferences("ecran", 0).getBoolean("direct", true)) return false; Client s = null; int n = 0; long m = System.currentTimeMillis(); for (Client k : clients) if (k.etat == 1 && m - k.vu < 50000) { n++; s = k; }
        if (n != 1 || !s.nom.equals("Écran Samsung")) return false; for (Upnp.Tele t : trouves) if (t.hote.equals(s.ip)) { if (courant == null || !courant.type.equals("video") || vue.mode.equals("large")) return false; /* « Remplir l'écran » n'existe que dans le navigateur */ auto = true; pos = posIci(); posA = m; vv++; prendre(t); return true; }
        if (!s.cherchee) { s.cherchee = true; chercher(); } return false;
    }
    /** Retour à la page du navigateur, là où la vidéo en était. */
    private void quitterDirect() { pos = posIci(); posA = System.currentTimeMillis(); tele = null; if (auto) autoNon = true; auto = false; teleErr = teleEtat = ""; change(false); }
    /** Position estimée maintenant : la télé ne la donne que toutes les deux secondes. */
    private double posIci() { return joue && dur > 0 ? Math.min(dur, pos + (System.currentTimeMillis() - posA) / 1000.0) : pos; }
    private void prendre(Upnp.Tele t) { tele = t; teleErr = mediaErr = ""; teleEtat = "Connexion…"; volume = -1; lireVolume(t); change(false); versTele(); }
    synchronized void blanc() { if (!actif) return; Fichier f = new Fichier(); f.id = suite++; f.type = "blanc"; int n = 1; for (Fichier x : fichiers) if (x.type.equals("blanc")) n++; f.nom = "Tableau blanc" + (n > 1 ? " " + n : ""); f.etat = "ok"; fichiers.add(f); montrer(f); }
    private Fichier trouver(int id) { for (Fichier f : fichiers) if (f.id == id) return f; return null; }
    private Fichier voisin(int sens) { for (int i = fichiers.indexOf(courant) + sens; i >= 0 && i < fichiers.size(); i += sens) if (fichiers.get(i).etat.equals("ok")) return fichiers.get(i); return null; }

    /* ---- Pages ---- */
    /** Vue suivante ou précédente dans le même fichier, null au bout. Quand la page dépasse de l'écran, on descend d'abord. */
    private Vue avancer(Fichier f, Vue a, int sens) throws IOException {
        Vue n = a.copie(); Pages s = f.source(a); if (s == null) return null; float[] t, p; synchronized (rendu) { t = s.contenu(a.page, a.mode); } int l = 1600, h = Math.round(1600 / aspect); p = Pages.placer(t[0], t[1], a.mode, a.z, a.x, a.y, l, h);
        if (p[4] > h * 1.02f && (sens > 0 ? a.y < .995f : a.y > .005f)) { n.y = Math.max(0, Math.min(1, a.y + sens * .86f * h / (p[4] - h))); return n; }
        int k = "deux".equals(a.mode) ? 2 : 1, q = a.page + sens * k; if (q >= s.n || a.page == 0 && sens < 0) return null; n.page = Math.max(0, q); n.y = sens > 0 ? 0 : 1; return n;
    }
    private void tourner(int sens) throws IOException { Fichier f; Vue a; synchronized (this) { f = courant; a = vue; } if (f == null) return; Vue n = f.doc() ? avancer(f, a, sens) : null; synchronized (this) { if (courant != f || vue != a) return; if (n != null) { vue = n; change(true); return; } Fichier x = voisin(sens); if (x != null) { montrer(x); if (sens < 0 && x.doc()) { int z = x.source(vue).n; vue.page = "deux".equals(vue.mode) ? (z - 1) / 2 * 2 : z - 1; vue.y = 1; change(true); } } } }
    private byte[] image(Fichier f, Vue a, int l, int h) throws IOException {
        String k = f.id + "/" + a.page + "/" + a.mode + "/" + a.z + "/" + a.x + "/" + a.y + "/" + l + "x" + h; synchronized (this) { byte[] b = cache.get(k); if (b != null) return b; }
        synchronized (rendu) {
            synchronized (this) { byte[] b = cache.get(k); if (b != null) return b; if (!fichiers.contains(f)) throw new IOException("retiré"); }
            Bitmap m; if (f.pages == null) { m = Bitmap.createBitmap(l, h, Bitmap.Config.ARGB_8888); m.eraseColor(f.type.equals("blanc") ? 0xFFFFFFFF : 0xFF101124); } else m = f.source(a).vue(a.page, a.mode, a.z, a.x, a.y, l, h);
            ByteArrayOutputStream o = new ByteArrayOutputStream(300000); m.compress(Bitmap.CompressFormat.JPEG, l > 800 ? 90 : 80, o); m.recycle(); byte[] b = o.toByteArray(); synchronized (this) { if (actif) cache.put(k, b); } return b;
        }
    }
    /** Prépare la page suivante pendant qu'on lit celle-ci. */
    private void preparerSuite(final int l, final int h) { if (!avanceAttend.compareAndSet(false, true)) return; try { avance.execute(new Runnable() { public void run() { avanceAttend.set(false); try { Fichier f; Vue a; synchronized (Ecran.this) { f = courant; a = vue; } if (f != null && f.doc()) { Vue n = avancer(f, a, 1); if (n != null) image(f, n, l, h); } } catch (Throwable e) { /* sera refait à la demande */ } } }); } catch (RuntimeException e) { avanceAttend.set(false); } }
    /** Aperçu pour l'écran du téléphone : {image, version}. */
    Object[] apercu(int l) throws IOException { Fichier f; Vue a; int n; float r; synchronized (this) { f = courant; a = vue; n = vv; r = aspect; } if (f == null || f.media()) return null; return new Object[]{image(f, a, l, Math.round(l / r)), n}; }

    /* ---- Ordres, venus du téléphone ou d'un écran autorisé ---- */
    void ordre(Http.Requete q, boolean telephone) throws IOException {
        String a = q.p("a"); if (!actif) return; activite = System.currentTimeMillis();
        if (telephone && a.equals("chrono")) { chrono(q.p("o"), q.nombre("d", 0)); return; }
        if (a.equals("presse")) { presse(q.p("s"), telephone); return; }
        if (telephone && a.equals("classe")) { String j = q.p("j"); synchronized (this) { cl = j.length() > 30000 ? "" : j; change(false); } return; }
        if (telephone && a.equals("logo")) { synchronized (this) { intro++; change(false); } return; }
        if (a.equals("suivant")) { tourner(1); return; } if (a.equals("precedent")) { tourner(-1); return; }
        synchronized (this) {
            Fichier f = courant;
            if (a.equals("item")) { Fichier x = trouver((int) q.nombre("id", -1)); if (x != null && x.etat.equals("ok")) montrer(x); return; }
            if (telephone && a.equals("supprimer")) { final Fichier x = trouver((int) q.nombre("id", -1)); if (x == null) return; Fichier s = x == courant ? voisin(1) != null ? voisin(1) : voisin(-1) : null; fichiers.remove(x); prepa.execute(new Runnable() { public void run() { synchronized (rendu) { fermer(x); } } }); if (x == courant) { if (s != null) montrer(s); else { courant = null; joue = false; change(true); } } else change(false); return; }
            if (telephone && a.equals("monter")) { Fichier x = trouver((int) q.nombre("id", -1)); int i = fichiers.indexOf(x); if (i > 0) { Collections.swap(fichiers, i, i - 1); change(false); } return; }
            if (telephone && (a.equals("accepter") || a.equals("refuser") || a.equals("retirer"))) { for (Client k : new ArrayList<>(clients)) if (k.num == (int) q.nombre("id", -1)) { if (a.equals("accepter")) { k.etat = 1; k.vu = System.currentTimeMillis(); autoDirect(); } else { k.etat = 2; clients.remove(k); if (a.equals("refuser")) refuses.add(k.ip); } } change(false); return; }
            if (telephone && a.equals("pointeur")) { pointeur = q.p("x").isEmpty() ? null : new float[]{borne(q.nombre("x", 0), 0, 1), borne(q.nombre("y", 0), 0, 1)}; v++; notifyAll(); return; }
            if (telephone && a.equals("tele")) { for (Upnp.Tele t : trouves) if (t.id.equals(q.p("id"))) { auto = false; prendre(t); return; } return; }
            if (telephone && a.equals("direct")) { for (Client k : clients) if (k.etat == 1 && System.currentTimeMillis() - k.vu < 50000) directIp = k.ip; for (Upnp.Tele t : trouves) if (t.hote.equals(directIp)) { directIp = null; prendre(t); return; } chercher(); return; }
            if (telephone && a.equals("masquer")) { boolean m = q.p("m").equals("1"); if (m == masque) return; if (m) { reprise = joue; pos = posIci(); joue = false; } else joue = reprise && f != null && f.media(); posA = System.currentTimeMillis(); masque = m; saut++; change(true); return; }
            if (telephone && a.equals("quitterTele")) { final Upnp.Tele t = tele; quitterDirect(); if (t != null) filTele.execute(new Runnable() { public void run() { try { t.arreter(); } catch (IOException e) { /* éteinte */ } } }); return; }
            if (telephone && a.equals("auto")) { boolean o = q.p("o").equals("1"); c.getSharedPreferences("ecran", 0).edit().putBoolean("direct", o).apply(); if (o) { autoNon = false; if (autoDirect()) return; } change(false); return; }
            if (telephone && a.equals("reessayer")) { teleErr = ""; change(false); versTele(); return; }
            if (telephone && a.equals("chercher")) { chercher(); return; }
            if (telephone && a.equals("geste")) { geste(q); return; }
            if (f == null) return;
            if (a.equals("mode")) { String m = q.p("m"); if (f.media() ? !m.matches("page|large") : !f.doc() || !m.matches("page|large|deux|lecture")) return; if (m.equals("lecture") && f.lecture == null) enLecture(f); else mode(f, m); return; }
            if (f.doc()) {
                Vue n = vue.copie();
                if (a.equals("page")) { int k = (int) borne(q.nombre("n", 1) - 1, 0, f.n - 1); n.page = n.mode.equals("lecture") && f.lecture != null ? f.lecture.premiere(k) : k; n.y = 0; }
                else if (a.equals("vue")) { n.z = borne(q.nombre("z", n.z), 1, 6); n.x = borne(q.nombre("x", n.x), 0, 1); n.y = borne(q.nombre("y", n.y), 0, 1); }
                else return;
                vue = n; change(true); return;
            }
            if (f.media()) {
                final Upnp.Tele t = tele;
                if (a.equals("lire") || a.equals("pause")) { if (masque) { reprise = a.equals("lire"); change(false); return; } pos = posIci(); posA = System.currentTimeMillis(); joue = a.equals("lire"); if (joue && dur > 0 && pos >= dur - 1) { pos = 0; saut++; } final boolean j = joue; surTele(new Ordre() { public void faire(Upnp.Tele z) throws IOException { if (j) z.lire(); else z.pause(); } }); change(false); }
                else if (a.equals("aller")) { pos = borne(q.nombre("t", pos), 0, dur > 0 ? (float) dur : 1e6f); posA = System.currentTimeMillis(); saut++; final double p = pos; if (!masque) surTele(new Ordre() { public void faire(Upnp.Tele z) throws IOException { z.aller(p); } }); change(false); }
                else if (a.equals("fin") && t == null && (int) q.nombre("id", -1) == f.id && (int) q.nombre("s", -1) == saut) fini();
            }
            if (a.equals("volume")) { volume = (int) borne(q.nombre("n", 50), 0, 100); final int n = volume; surTele(new Ordre() { public void faire(Upnp.Tele z) throws IOException { z.volume(n); } }); change(false); }
        }
    }
    /* ---- Dessins tracés par Atlas : gardés ici, page par page, pour revenir après un rechargement ou un autre document ---- */
    private static final int DESSINS = 40; private int dessinN; private final Map<String, String[]> dessins = new java.util.LinkedHashMap<>();
    /** Fichier, page et cadrage : la même clé que sur la page du grand écran (cle). */
    private String cleDessin() { return courant == null ? "" : courant.id + "/" + (vue.page + 1) + "/" + vue.mode + "/" + vue.z + "/" + vue.x + "/" + vue.y; }
    /** « l » : une liste de traits déjà vérifiée par la porte. Vide : le dessin de cette page est effacé. */
    synchronized boolean dessiner(String l) { if (!actif || courant == null || courant.media()) return false; String k = cleDessin(); dessins.remove(k); dessins.put(k, new String[]{String.valueOf(++dessinN), l}); while (dessins.size() > DESSINS) dessins.remove(dessins.keySet().iterator().next()); change(false); return true; }
    synchronized boolean dessinIci() { String[] d = dessins.get(cleDessin()); return d != null && d[1].length() > 2; }
    /** Rouvre un fichier déjà envoyé, à la page demandée. Faux : il n'est plus dans la liste. */
    synchronized boolean rouvrir(int id, int page, String mode) { Fichier f = trouver(id); if (f == null || !f.etat.equals("ok")) return false; if (f != courant) montrer(f); if (f.doc()) { if (mode.matches("page|large|deux|lecture") && !(mode.equals("lecture") && f.lecture == null)) vue.mode = mode; int n = f.source(vue).n; vue.page = Math.max(0, Math.min(n - 1, page)); vue.z = 1; vue.x = .5f; vue.y = 0; change(true); } return true; }
    /** Numéro du fichier affiché, et où l'on en est dedans : de quoi y revenir exactement. */
    synchronized int[] ou() { return courant == null ? new int[]{-1, 0} : new int[]{courant.id, vue.page}; }
    synchronized String modeIci() { return vue.mode; }

    /** Pavé tactile du téléphone : curseur, clics, traits et textes, rejoués dans l'ordre par la page du grand écran. */
    private void geste(Http.Requete q) {
        String t = q.p("t"); if (!t.matches("curseur|clic|debut|trait|fin|texte|annuler|effacer|cacher")) return; float x = borne(q.nombre("x", .5), 0, 1), y = borne(q.nombre("y", .5), 0, 1);
        if (t.equals("cacher")) curseur = null; else if (t.equals("curseur") || t.equals("clic")) curseur = new float[]{x, y};
        if (!t.matches("curseur|cacher")) try { JSONObject o = new JSONObject().put("n", ++geste).put("t", t).put("x", x).put("y", y); String s = q.p("s"), k = q.p("c"); if (k.matches("#[0-9A-Fa-f]{6}")) o.put("c", k); if (t.equals("texte")) o.put("s", s.length() > 600 ? s.substring(0, 600) : s).put("id", q.p("id").replaceAll("\\W", "")); gestes.add(o); if (gestes.size() > 800) gestes.remove(0); } catch (JSONException e) { return; }
        v++; activite = System.currentTimeMillis(); notifyAll();
    }
    private void fini() { Fichier x = voisin(1); if (x != null && x.media()) montrer(x); else { joue = false; pos = dur; change(false); } }
    private static float borne(double x, double a, double b) { return (float) Math.max(a, Math.min(b, x)); }
    /** Boutons de volume du téléphone. */
    boolean volume(boolean plus) { synchronized (this) { if (!actif || courant == null || !courant.media() || tele == null && clients.isEmpty()) return false; } Http.Requete q = new Http.Requete(); q.params.put("a", "volume"); q.params.put("n", String.valueOf((volume < 0 ? 30 : volume) + (plus ? 4 : -4))); try { ordre(q, true); } catch (IOException e) { /* rien */ } return true; }

    /* ---- Télé DLNA ---- */
    private interface Ordre { void faire(Upnp.Tele t) throws IOException; }
    private void surTele(final Ordre o) { final Upnp.Tele t = tele; if (t == null) return; try { filTele.execute(new Runnable() { public void run() { try { o.faire(t); } catch (IOException e) { erreurTele(t, e); } } }); } catch (RuntimeException e) { /* arrêt en cours */ } }
    private void erreurTele(Upnp.Tele t, IOException e) { synchronized (this) { if (tele != t) return; if (auto) { quitterDirect(); return; } String m = String.valueOf(e.getMessage()); teleErr = m.startsWith("refus") ? "La télé a refusé. Si elle affiche une demande, acceptez-la avec sa télécommande, puis touchez Réessayer. Sinon, ce format ne lui convient peut-être pas." : "La télé ne répond plus. Vérifiez qu’elle est allumée et sur le même Wi-Fi."; teleEtat = ""; } change(false); }
    private void lireVolume(final Upnp.Tele t) { filTele.execute(new Runnable() { public void run() { try { int n = t.volume(); if (n >= 0) synchronized (Ecran.this) { if (tele == t && volume < 0) volume = n; } } catch (IOException e) { /* sans importance */ } } }); }
    /** Envoie à la télé ce qui est affiché. Plusieurs changements rapides n'en font qu'un. */
    private void versTele() {
        if (tele == null || !teleAttend.compareAndSet(false, true)) return;
        try { filTele.execute(new Runnable() { public void run() {
            teleAttend.set(false); Upnp.Tele t; Fichier f; int n; boolean noir; double reprendre; synchronized (Ecran.this) { t = tele; f = courant; n = vv; noir = masque; reprendre = pos; } if (t == null || f == null) return;
            try {
                if (noir) { t.afficher("http://" + vers(t.hote) + ":" + port + "/d/" + jeton + "/0/" + n + ".jpg", "image/jpeg", "Sunny Deck"); synchronized (Ecran.this) { if (tele == t) { teleErr = ""; teleEtat = "Masqué"; } } change(false); return; }
                String mime = f.media() ? f.mime : "image/jpeg", ext = f.media() ? f.nom.contains(".") ? f.nom.substring(f.nom.lastIndexOf('.') + 1).replaceAll("\\W", "") : "mp4" : "jpg";
                t.afficher("http://" + vers(t.hote) + ":" + port + "/d/" + jeton + "/" + f.id + "/" + n + "." + ext, mime, f.nom); synchronized (Ecran.this) { if (tele == t) { teleErr = ""; teleEtat = "Affiché"; } } change(false);
                if (f.media() && (reprendre > 1 || !joue)) { for (int i = 0; i < 16 && !t.etat().equals("PLAYING"); i++) Moteur.dormir(500); if (reprendre > 1) t.aller(reprendre); boolean j; synchronized (Ecran.this) { j = joue; pos = reprendre; posA = System.currentTimeMillis(); } if (!j) t.pause(); } // retour après un écran masqué
            } catch (IOException e) { erreurTele(t, e); }
        } }); } catch (RuntimeException e) { teleAttend.set(false); }
    }
    /** L'adresse du téléphone vue depuis cette télé. */
    private static String vers(String hote) throws IOException { DatagramSocket s = new DatagramSocket(); try { s.connect(InetAddress.getByName(hote), 9); String a = s.getLocalAddress().getHostAddress(); for (InetAddress x : adresses()) if (x.getHostAddress().equals(a)) return a; } catch (RuntimeException e) { /* on prend la première */ } finally { s.close(); } List<InetAddress> l = adresses(); if (l.isEmpty()) throw new IOException("pas de réseau"); return l.get(0).getHostAddress(); }
    private void chercher() {
        if (cherche) return; cherche = true; final Context x = c; change(false); Thread t = new Thread(new Runnable() { public void run() {
            WifiManager.MulticastLock m = null; List<Upnp.Tele> l = new ArrayList<>(); try { m = ((WifiManager) x.getSystemService(Context.WIFI_SERVICE)).createMulticastLock("sunnydeck"); m.acquire(); l = Upnp.chercher(adresses(), 4000, 1900); } catch (RuntimeException e) { /* pas de Wi-Fi */ } finally { if (m != null && m.isHeld()) m.release(); }
            synchronized (Ecran.this) { cherche = false; if (!actif) return; trouves = l; if (directIp != null) { Upnp.Tele d = null; for (Upnp.Tele t : l) if (t.hote.equals(directIp)) d = t; directIp = null; if (d != null) prendre(d); else dire("Cet écran n’accepte pas l’envoi direct."); } else autoDirect(); } change(false);
        } }, "ecran-cherche"); t.setDaemon(true); t.start();
    }
    private int tour, arrets;
    /** Toutes les 2 secondes : position de lecture de la télé, écrans partis, arrêt après une heure sans personne. */
    private void ronde() {
        long m = System.currentTimeMillis(); boolean parti = false; Upnp.Tele t; Fichier f; boolean j;
        synchronized (this) { for (Client k : new ArrayList<>(clients)) if (m - k.vu > (k.etat == 0 ? 30000 : 3600000)) { clients.remove(k); parti = true; } for (Client k : clients) if (k.etat == 1 && m - k.vu < 50000 || k.etat == 0) activite = Math.max(activite, m - 1800000); if (tele != null && joue) activite = m; t = tele; f = courant; j = joue; if (++tour % 5 == 0) lierWifi(); }
        if (parti) change(false); if (m - activite > 3600000) { arreter(); return; }
        if (t != null && f != null && f.media() && j && teleErr.isEmpty()) surTele(new Ordre() { public void faire(Upnp.Tele z) throws IOException {
            Fichier g; synchronized (Ecran.this) { g = courant; } double[] p = z.position(); String e = z.etat(); boolean stop = e.equals("STOPPED") || e.equals("NO_MEDIA_PRESENT");
            synchronized (Ecran.this) { if (tele != z || courant != g || !joue) return; if (p[1] > 0) dur = p[1]; if (!stop) { pos = p[0]; posA = System.currentTimeMillis(); arrets = 0; } else if (pos > 0 && ++arrets >= 2) { arrets = 0; if (dur > 0 && pos > dur - 6) { fini(); return; } joue = false; } } prevenir();
        } });
    }

    /* ---- Ce que voient les écrans ---- */
    private boolean permise(Http.Requete q) { if (q.local.isLoopbackAddress()) return true; for (InetAddress a : adresses()) if (a.equals(q.local)) return true; return false; }
    private void servir(Http.Requete q, Http.Reponse r) throws IOException {
        if (!actif || !permise(q) || !q.h("host").matches("[0-9.]+(:\\d+)?|localhost(:\\d+)?")) { r.fermer = true; r.texte(403, "text/plain", "Accès refusé"); return; }
        String u = q.chemin; if (u.startsWith("/d/")) { pourTele(q, r); return; }
        // Le lecteur vidéo des télés demande le fichier lui-même, souvent sans le cookie de la page : il présente un jeton propre à l'écran accepté.
        if (u.startsWith("/m/") && !q.p("j").isEmpty()) { Fichier f = null; synchronized (this) { for (Client x : clients) if (x.etat == 1 && x.lecteur.equals(q.p("j")) && x.ip.equals(q.ip.getHostAddress())) f = trouver(entier(u.substring(3))); } r.fermer = true; if (f != null && f.media() && f.etat.equals("ok")) media(f, q, r); else r.texte(403, "text/plain", "Accès refusé"); return; }
        Client k = null; String cle = q.cookie("ecran"); synchronized (this) { for (Client x : clients) if (!cle.isEmpty() && x.cle.equals(cle) && x.ip.equals(q.ip.getHostAddress())) k = x; if (k != null) k.vu = System.currentTimeMillis(); }
        if (u.equals("/") && q.methode.equals("GET")) {
            if (k == null) {
                boolean non; synchronized (this) { int n = 0; for (Client x : clients) if (x.etat == 0) n++; non = refuses.contains(q.ip.getHostAddress()) || n >= 4 || clients.size() > 20; if (!non) { k = new Client(); k.cle = hasard(); k.ip = q.ip.getHostAddress(); k.nom = nomme(q.h("user-agent")); k.vu = System.currentTimeMillis(); boolean pris = true; while (pris) { k.num = 10 + new SecureRandom().nextInt(90); pris = false; for (Client x : clients) if (x.num == k.num) pris = true; } clients.add(k); } }
                if (non) { r.texte(403, "text/html", "<meta charset=utf-8><body style='font:5vmin sans-serif;background:#12132B;color:#fff;text-align:center;padding-top:35vh'>Le téléphone n’a pas autorisé cet écran."); return; }
                r.entete("Set-Cookie", "ecran=" + k.cle + "; Path=/; HttpOnly; SameSite=Strict"); change(false); EcranService.demande(c, k.nom, k.num);
            }
            r.entete("Content-Security-Policy", "default-src 'self' 'unsafe-inline'; img-src 'self' data: blob:; frame-ancestors 'none'"); r.entete("Referrer-Policy", "no-referrer"); r.texte(200, "text/html", page); return;
        }
        if (k == null) { r.texte(403, "application/json", "{\"dehors\":1}"); return; }
        if (u.equals("/etat")) {
            int vu = (int) q.nombre("v", 0); long fin = System.currentTimeMillis() + 20000; String s; double as = q.nombre("r", 0); if (k.etat == 1 && as > .4 && as < 4 && Math.abs(as - k.aspect) > .02) { synchronized (this) { k.aspect = (float) as; aspect = (float) as; } change(false); }
            synchronized (this) { while (actif && v == vu && k.etat != 2 && System.currentTimeMillis() < fin) try { wait(Math.max(1, fin - System.currentTimeMillis())); } catch (InterruptedException e) { return; } k.vu = System.currentTimeMillis(); s = k.etat == 1 ? pourEcran(k, (int) q.nombre("g", -1)) : "{\"v\":" + v + ",\"num\":" + k.num + (k.etat == 2 || !clients.contains(k) ? ",\"dehors\":1" : "") + "}"; }
            r.texte(200, "application/json", s); return;
        }
        if (k.etat != 1) { r.texte(403, "text/plain", "En attente"); return; }
        if (u.startsWith("/logo/")) { String n = u.substring(6); if (!n.matches("equipe|appli|pirate")) { r.texte(404, "text/plain", ""); return; } ByteArrayOutputStream o = new ByteArrayOutputStream(); try (InputStream i = c.getAssets().open("logos/" + n + ".png")) { byte[] b = new byte[8192]; int z; while ((z = i.read(b)) > 0) o.write(b, 0, z); } r.entete("Cache-Control", "max-age=86400"); r.envoyer(200, "image/png", o.toByteArray()); return; }
        if (u.equals("/vue")) { Fichier f; Vue a; synchronized (this) { f = courant; a = vue; } if (f == null || f.media()) return; int l = (int) borne(q.nombre("l", 1920), 320, 2560), h = (int) borne(q.nombre("h", 1080), 240, 2560); if ((long) l * h > 4100000) { double e = Math.sqrt(4100000.0 / l / h); l *= e; h *= e; } byte[] b = image(f, a, l, h); r.entete("Cache-Control", "no-store"); r.envoyer(200, "image/jpeg", b); preparerSuite(l, h); return; }
        if (u.startsWith("/m/")) { Fichier f; synchronized (this) { f = trouver(entier(u.substring(3))); } if (f != null && f.media() && f.etat.equals("ok")) media(f, q, r); return; }
        if (u.equals("/dessin")) { String[] d; synchronized (this) { d = dessins.get(cleDessin()); } r.entete("Cache-Control", "no-store"); r.texte(200, "application/json", d == null ? "{\"n\":0,\"l\":[]}" : "{\"n\":" + d[0] + ",\"l\":" + d[1] + "}"); return; }
        if (u.equals("/ordre") && q.methode.equals("POST") && q.h("x-sunny").equals("1")) { ordre(q, false); r.texte(200, "text/plain", ""); return; }
        if (u.equals("/rapport") && q.methode.equals("POST") && q.h("x-sunny").equals("1")) { synchronized (this) { if (tele == null && courant != null && courant.media() && courant.id == (int) q.nombre("id", -1) && (int) q.nombre("s", -1) == saut) { String z = q.p("err"); if (z.matches("format|lent|reseau")) mediaErr = z; else { mediaErr = ""; pos = q.nombre("t", pos); posA = System.currentTimeMillis(); dur = q.nombre("d", dur); } } } prevenir(); r.texte(200, "text/plain", ""); return; }
    }
    private static int entier(String s) { try { return Integer.parseInt(s.replaceAll("\\D.*", "")); } catch (NumberFormatException e) { return -1; } }
    private void pourTele(Http.Requete q, Http.Reponse r) throws IOException {
        String[] m = q.chemin.split("/"); Upnp.Tele t; Fichier f; Vue a; synchronized (this) { t = tele; f = m.length == 5 ? trouver(entier(m[3])) : null; a = vue; }
        if (t != null && m.length == 5 && m[3].equals("0") && m[2].equals(jeton) && q.ip.getHostAddress().equals(t.hote)) { r.entete("contentFeatures.dlna.org", Upnp.profil("image/jpeg")); r.entete("transferMode.dlna.org", "Interactive"); r.fermer = true; Bitmap b = Bitmap.createBitmap(1920, 1080, Bitmap.Config.RGB_565); b.eraseColor(0xFF000000); ByteArrayOutputStream o = new ByteArrayOutputStream(); b.compress(Bitmap.CompressFormat.JPEG, 80, o); b.recycle(); r.envoyer(200, "image/jpeg", o.toByteArray()); return; }
        if (t == null || f == null || !m[2].equals(jeton) || !q.ip.getHostAddress().equals(t.hote)) { r.texte(403, "text/plain", "Accès refusé"); return; }
        r.entete("contentFeatures.dlna.org", Upnp.profil(f.media() ? f.mime : "image/jpeg")); r.entete("transferMode.dlna.org", f.media() ? "Streaming" : "Interactive"); r.fermer = true;
        if (f.media()) media(f, q, r); else { synchronized (this) { if (f != courant) a = new Vue(); } r.envoyer(200, "image/jpeg", image(f, a, 1920, 1080)); preparerSuite(1920, 1080); }
    }
    private void media(Fichier f, Http.Requete q, Http.Reponse r) throws IOException {
        ParcelFileDescriptor p = f.copie != null ? ParcelFileDescriptor.open(f.copie, ParcelFileDescriptor.MODE_READ_ONLY) : c.getContentResolver().openFileDescriptor(f.uri, "r"); if (p == null) return;
        FileInputStream i = new ParcelFileDescriptor.AutoCloseInputStream(p);
        try {
            long n = p.getStatSize(); long[] b = q.h("range").isEmpty() ? null : Http.bornes(q.h("range"), n); r.entete("Accept-Ranges", "bytes"); if (b != null && b.length == 0) { r.entete("Content-Range", "bytes */" + n); r.envoyer(416, "text/plain", new byte[0]); return; }
            long d = b == null ? 0 : b[0], t = b == null ? n : b[1] - b[0] + 1; if (b != null) r.entete("Content-Range", "bytes " + b[0] + "-" + b[1] + "/" + n); r.debut(b == null ? 200 : 206, f.mime.isEmpty() ? "application/octet-stream" : f.mime, t); if (r.tete) { r.o.flush(); return; }
            i.getChannel().position(d); byte[] z = new byte[65536]; while (t > 0) { int k = i.read(z, 0, (int) Math.min(z.length, t)); if (k < 0) { r.fermer = true; break; } r.o.write(z, 0, k); t -= k; if (!actif) { r.fermer = true; return; } } r.o.flush();
        } finally { i.close(); }
    }
    private static String nomme(String u) { u = u.toLowerCase(Locale.ROOT); return u.contains("tizen") || u.contains("smart-tv") ? "Écran Samsung" : u.contains("web0s") ? "Télé LG" : u.contains("android") ? "Écran ou appareil Android" : u.contains("windows") ? "Ordinateur Windows" : u.contains("iphone") || u.contains("ipad") ? "iPhone ou iPad" : u.contains("mac os") ? "Mac" : u.contains("linux") || u.contains("cros") ? "Écran ou ordinateur" : "Navigateur"; }
    private JSONArray liste() throws JSONException { JSONArray l = new JSONArray(); for (Fichier f : fichiers) l.put(new JSONObject().put("id", f.id).put("n", f.nom).put("t", f.type).put("e", f.etat).put("m", f.err).put("p", f.n).put("av", f.avance).put("l", f.l).put("h", f.h)); return l; }
    private JSONObject commun() throws JSONException {
        JSONObject o = new JSONObject().put("v", v).put("vv", vv).put("noir", masque).put("liste", liste());
        if (!chM.isEmpty()) o.put("ch", new JSONObject().put("m", chM).put("d", chD).put("e", chAcc + (chOn ? System.currentTimeMillis() - chDebut : 0)).put("on", chOn).put("t", chT));
        if (!cl.isEmpty()) try { o.put("cl", new JSONObject(cl)); } catch (JSONException e) { cl = ""; }
        if (ppN > 0) o.put("pp", new JSONObject().put("s", pp).put("n", ppN).put("de", ppDe));
        if (c != null) { android.content.SharedPreferences s = c.getSharedPreferences("ecran", 0); o.put("lg", s.getString("logo", "equipe")).put("lgn", s.getString("nom", "Thousand Labs")).put("li", intro); }
        if (courant == null) return o;
        return o.put("item", courant.id).put("t", courant.type).put("n", courant.nom).put("page", vue.page + 1).put("pages", courant.doc() ? courant.source(vue).n : 1).put("pr", origine(courant, vue) + 1).put("np", courant.n).put("mode", vue.mode).put("z", vue.z).put("x", vue.x).put("y", vue.y).put("joue", joue).put("pos", pos).put("dur", dur).put("saut", saut).put("vol", volume);
    }
    private String pourEcran(Client k, int vu) { try { if (tele != null && k.ip.equals(tele.hote)) return new JSONObject().put("v", v).put("g", geste).put("direct", true).put("liste", new JSONArray()).toString(); // la même télé reçoit déjà le fichier sans passer par sa page
        JSONObject o = commun().put("g", geste).put("jm", k.lecteur); Client chef = null; long m = System.currentTimeMillis(); for (Client z : clients) if (z.etat == 1 && m - z.vu < 50000 && chef == null) chef = z; o.put("chef", chef == k); if (curseur != null) o.put("cu", new JSONArray().put(curseur[0]).put(curseur[1])); if (vu >= 0 && vu < geste) { JSONArray l = new JSONArray(); for (JSONObject z : gestes) if (z.optInt("n") > vu) l.put(z); o.put("ge", l); } String[] ds = dessins.get(cleDessin()); o.put("dn", ds == null ? 0 : Integer.parseInt(ds[0])); if (pointeur != null) o.put("pt", new JSONArray().put(pointeur[0]).put(pointeur[1])); return o.toString(); } catch (JSONException e) { return "{\"v\":" + v + "}"; } }
    synchronized String etat() {
        try {
            JSONObject o = commun().put("on", actif); if (!actif) return o.toString(); if (courant != null && courant.notes != null) { int p = origine(courant, vue); o.put("no", p < courant.notes.length ? courant.notes[p] : ""); } JSONArray ad = new JSONArray(), at = new JSONArray(), ok = new JSONArray(), tr = new JSONArray(); for (InetAddress a : adresses()) ad.put(a.getHostAddress() + ":" + port); long m = System.currentTimeMillis();
            for (Client k : clients) (k.etat == 1 ? ok : at).put(new JSONObject().put("id", k.num).put("n", k.nom).put("la", m - k.vu < 50000)); for (Upnp.Tele t : trouves) tr.put(new JSONObject().put("id", t.id).put("n", t.nom));
            o.put("auto", c.getSharedPreferences("ecran", 0).getBoolean("direct", true)).put("age", joue && dur > 0 ? m - posA : 0).put("rep", reprise).put("merr", mediaErr).put("ad", ad).put("vpn", vpn()).put("attente", at).put("ecrans", ok).put("trouves", tr).put("cherche", cherche).put("r", aspect); if (tele != null) o.put("tele", new JSONObject().put("n", tele.nom).put("a", auto).put("e", teleEtat).put("err", teleErr)); return o.toString();
        } catch (JSONException e) { return "{}"; }
    }
    /** Rend vrai si l'appui a servi, y compris le relâchement de la touche. */
    private synchronized void chrono(String o, double d) {
        long m = System.currentTimeMillis();
        if (o.equals("c") || o.equals("m")) { chM = o; chD = o.equals("m") ? (long) Math.max(1, Math.min(359999, d)) * 1000 : 0; chAcc = 0; chOn = true; chDebut = m; if (chT == 2) chT = 0; } // un nouveau lancement se voit toujours sur l'écran
        else if (chM.isEmpty()) return;
        else if (o.equals("pause")) { if (chOn) { chAcc += m - chDebut; chOn = false; } }
        else if (o.equals("lance")) { if (!chOn) { chOn = true; chDebut = m; } }
        else if (o.equals("zero")) { chAcc = 0; chDebut = m; }
        else if (o.equals("ajout") && chM.equals("m")) chD = Math.max(1000, Math.min(359999000L, chD + (long) d * 1000));
        else if (o.matches("t[012]")) chT = o.charAt(1) - '0';
        else if (o.equals("stop")) chM = "";
        change(false);
    }
    private void presse(String s, boolean tel) {
        if (s.length() > 8000) s = s.substring(0, 8000); final String t = s;
        synchronized (this) { pp = t; ppDe = tel ? "t" : "e"; ppN++; change(false); }
        if (tel || t.trim().isEmpty() || c == null) return;
        new android.os.Handler(android.os.Looper.getMainLooper()).post(new Runnable() { public void run() { try { ((android.content.ClipboardManager) c.getSystemService(Context.CLIPBOARD_SERVICE)).setPrimaryClip(android.content.ClipData.newPlainText("Sunny Deck", t)); } catch (Exception e) { /* presse-papiers refusé */ } } });
        Message mm = message; if (mm != null) mm.dire("Texte reçu de l’écran, copié sur le téléphone");
    }
    /** Image de la page suivante, pour la vue « Présentateur ». */
    Object[] suivante(int l) throws IOException {
        Fichier f; Vue a; float r; synchronized (this) { f = courant; a = vue; r = aspect; } if (f == null || !f.doc() || f.pages == null) return null;
        Vue n = a.copie(); n.page += "deux".equals(a.mode) ? 2 : 1; if (n.page >= f.source(a).n) return new Object[]{new byte[0]}; n.z = 1; n.x = .5f; n.y = 0;
        return new Object[]{image(f, n, l, Math.round(l / r))};
    }
    boolean volume2(boolean plus, boolean appui) {
        if (presentateur) { boolean d; synchronized (this) { d = actif && courant != null && courant.doc(); } if (d) { final int s = plus ? 1 : -1; if (appui) new Thread(new Runnable() { public void run() { try { tourner(s); } catch (IOException e) { /* rien */ } } }).start(); return true; } } synchronized (this) { if (!actif || courant == null || !courant.media() || tele == null && clients.isEmpty()) return false; } return !appui || volume(plus); }
    /** Adresse interne d'une vidéo, pour la voir aussi sur le téléphone. */
    synchronized String source(int id) { Fichier f = trouver(id); return f == null || !f.media() || !f.etat.equals("ok") ? "" : f.copie != null ? Uri.fromFile(f.copie).toString() : String.valueOf(f.uri); }
    /** Adresse à ouvrir dans un navigateur, vide si rien n'est en marche. */
    synchronized String adresse() { List<InetAddress> l = adresses(); return !actif || l.isEmpty() ? "" : "http://" + l.get(0).getHostAddress() + ":" + port + "/"; }
    boolean actif() { return actif; }

    /* ---- Pour la porte d'Atlas ---- */
    private int voulu = -1;
    /** Ajoute un document et le montre dès qu'il est prêt. Rend son numéro, ou -1. */
    synchronized int projeter(Uri u) { int n = fichiers.size(); ajouter(u); if (fichiers.size() == n) return -1; voulu = fichiers.get(n).id; return voulu; }
    synchronized int ecrans() { int n = tele != null ? 1 : 0; long m = System.currentTimeMillis(); for (Client k : clients) if (k.etat == 1 && m - k.vu < 50000 && (tele == null || !k.ip.equals(tele.hote))) n++; return actif ? n : 0; }
    synchronized JSONObject document(int id) throws JSONException { Fichier f = trouver(id); JSONObject o = new JSONObject().put("ok", f != null).put("etat", f == null ? "erreur" : f.etat).put("err", f == null ? "retiré de la liste" : f.err).put("ecrans", ecrans()); if (tele != null) o.put("nom", tele.nom); else for (Client k : clients) if (k.etat == 1) o.put("nom", k.nom); return o; }
    synchronized JSONObject resume() throws JSONException { JSONObject o = new JSONObject().put("on", actif).put("ecrans", ecrans()).put("vv", vv); Fichier f = courant; if (f == null) return o.put("doc", false).put("media", false); return o.put("doc", f.doc() || f.type.equals("blanc")).put("media", f.media()).put("page", origine(f, vue) + 1).put("pages", f.n).put("np", f.n).put("id", f.id).put("blanc", f.type.equals("blanc")).put("dessin", dessinIci()); }
    synchronized int son() { return volume < 0 ? 30 : volume; }
    synchronized void zoomer(float k) { if (courant == null || !courant.doc()) return; Vue n = vue.copie(); n.z = k <= 0 ? 1 : borne(n.z * k, 1, 6); if (k <= 0) { n.x = .5f; n.y = 0; } vue = n; change(true); }
    /** Lancé par Atlas pendant que l'appli était fermée, l'affichage n'a pas pu garder le téléphone éveillé : on le fait à l'ouverture. */
    void veiller(Context x) { if (actif) try { x.startForegroundService(new Intent(x, EcranService.class)); } catch (Exception e) { /* déjà en marche */ } }
}
