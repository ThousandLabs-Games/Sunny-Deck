package com.thousandlabs.telecommande;

import android.app.Activity;
import android.content.Intent;
import android.content.res.Configuration;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.view.HapticFeedbackConstants;
import android.view.KeyEvent;
import android.view.View;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.zip.InflaterInputStream;

/** L'écran : une page locale (assets/index.html). Elle n'a accès à aucun site ; seul MisesAJour parle à GitHub. */
public class MainActivity extends Activity {
    private WebView w; private volatile boolean volume; private String aEnregistrer;
    static volatile boolean visible; private static final java.util.concurrent.ExecutorService ORDRES = java.util.concurrent.Executors.newSingleThreadExecutor(); private final java.util.concurrent.atomic.AtomicBoolean apercuAttend = new java.util.concurrent.atomic.AtomicBoolean();
    private final Ecran.Message avis = new Ecran.Message() { public void dire(String m) { js("dire(" + JSONObject.quote(m) + ")"); } }; private int aExporter;
    private final java.util.concurrent.atomic.AtomicReference<String> ecrit = new java.util.concurrent.atomic.AtomicReference<>();
    private final Samsung.Ecoute saisie = new Samsung.Ecoute() { public void ime(Samsung s, String q, String t) { if (!visible) return; String id = TeleWifi.nom(s); if (!id.isEmpty()) js("window.wifiIme&&wifiIme(" + JSONObject.quote(id) + "," + JSONObject.quote(q) + "," + JSONObject.quote(t) + ")"); } };
    private static final java.util.concurrent.ExecutorService RESEAU = java.util.concurrent.Executors.newSingleThreadExecutor();
    private volatile boolean total; private final Runnable commandes = new Runnable() { public void run() { js("window.ctRecu&&ctRecu()"); } };
    private final Runnable ecrans = new Runnable() { public void run() { js("window.ecRecu&&ecRecu()"); } };
    private final Runnable classes = new Runnable() { public void run() { js("window.clRecu&&clRecu()"); } }; private boolean clOrdi; private static final java.util.concurrent.ExecutorService DONNEES = java.util.concurrent.Executors.newSingleThreadExecutor();
    private final Runnable majs = new Runnable() { public void run() { js("window.majRecu&&majRecu()"); } };
    private final Runnable recharger = new Runnable() { public void run() { js("recharger()"); } };

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b); if (getResources().getConfiguration().smallestScreenWidthDp < 600) setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT); if (b == null) intention = getIntent(); w = new WebView(this); boolean n = nuit(); w.setBackgroundColor(n ? 0xFF12132B : 0xFFEFEFF6); setContentView(w); barres(n);
        WebSettings s = w.getSettings(); s.setJavaScriptEnabled(true); s.setAllowFileAccess(true); s.setAllowContentAccess(true); s.setMediaPlaybackRequiresUserGesture(false); /* aperçu des vidéos choisies */ s.setTextZoom(100); s.setBlockNetworkLoads(true);
        w.setOverScrollMode(View.OVER_SCROLL_NEVER); w.setVerticalScrollBarEnabled(false); w.addJavascriptInterface(new Pont(), "A");
        w.setOnLongClickListener(new View.OnLongClickListener() { public boolean onLongClick(View v) { return true; } });
        w.setWebViewClient(new WebViewClient() { @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) { return true; } @Override public void onPageFinished(WebView v, String u) { recevoir(); } });
        w.loadUrl("file:///android_asset/index.html");
    }
    private Intent intention;
    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); intention = i; }
    /** Fichiers envoyés par le menu Partager d'une autre appli, ou retour depuis la notification. */
    private void recevoir() {
        String d = Porte.page; if (!d.isEmpty()) { Porte.page = ""; intention = null; Ecran.UN.veiller(this); notifications(); String[] z = d.split("\\|", -1); js("window.atlasPage&&atlasPage(" + JSONObject.quote(z[0]) + "," + JSONObject.quote(z.length > 1 ? z[1] : "") + ")"); return; }
        Intent i = intention; intention = null; if (i == null || (i.getFlags() & Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0) return; java.util.ArrayList<Uri> l = new java.util.ArrayList<>();
        try { if (Intent.ACTION_SEND.equals(i.getAction())) l.add((Uri) i.getParcelableExtra(Intent.EXTRA_STREAM)); else if (Intent.ACTION_SEND_MULTIPLE.equals(i.getAction())) { java.util.ArrayList<Uri> z = i.getParcelableArrayListExtra(Intent.EXTRA_STREAM); if (z != null) l.addAll(z); } else if (!"ecran".equals(i.getStringExtra("onglet"))) return; } catch (RuntimeException e) { return; }
        montrer(l); js("window.ecOuvrir&&ecOuvrir()");
    }
    private void montrer(java.util.List<Uri> l) {
        boolean un = false; for (Uri u : l) if (u != null && "content".equals(u.getScheme()) && !getPackageName().equals(u.getAuthority())) { if (!un) { String e = Ecran.UN.demarrer(this); if (!e.isEmpty()) { js("dire(" + JSONObject.quote(e) + ")"); return; } un = true; notifications(); } Ecran.UN.ajouter(u); }
    }
    private void notifications() { if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != android.content.pm.PackageManager.PERMISSION_GRANTED && !getSharedPreferences("ecran", 0).getBoolean("avis", false)) { getSharedPreferences("ecran", 0).edit().putBoolean("avis", true).apply(); requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 5); } }
    private boolean nuit() { return (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES; }
    private void barres(boolean n) { int f = n ? 0xFF12132B : 0xFFEFEFF6; getWindow().setStatusBarColor(f); getWindow().setNavigationBarColor(f); getWindow().getDecorView().setSystemUiVisibility(n ? 0 : View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR); }
    void js(final String s) { runOnUiThread(new Runnable() { public void run() { if (w != null) w.evaluateJavascript(s, null); } }); }
    @Override protected void onResume() { super.onResume(); Moteur.signal = recharger; MisesAJour.signal = majs; Ecran.signal = ecrans; Ecran.message = avis; Classe.signal = classes; Classe.message = avis; Commande.signal = commandes; Cible.signal = commandes; Samsung.ecoute = saisie; visible = true; if (w.getProgress() == 100) recevoir(); js("window.ecRecu&&ecRecu();window.recharger&&recharger();window.majRecu&&majRecu()"); }
    @Override protected void onPause() { super.onPause(); visible = false; Cible.page = false; Moteur.signal = null; }
    @Override protected void onDestroy() { if (Samsung.ecoute == saisie) Samsung.ecoute = null; if (Ecran.signal == ecrans) { Ecran.signal = null; Ecran.message = null; } if (Commande.signal == commandes) Commande.signal = null; if (Cible.signal == commandes) Cible.signal = null; if (w != null) { w.destroy(); w = null; } super.onDestroy(); }
    @Override public void onBackPressed() { w.evaluateJavascript("retour()", new android.webkit.ValueCallback<String>() { public void onReceiveValue(String r) { if ("false".equals(r) || "null".equals(r)) finish(); } }); }
    @Override public void onConfigurationChanged(Configuration c) { super.onConfigurationChanged(c); js("theme()"); }
    /** Les touches de volume du téléphone règlent le son de la télé quand sa télécommande est ouverte. */
    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        int k = e.getKeyCode(); if (total && (k == KeyEvent.KEYCODE_VOLUME_UP || k == KeyEvent.KEYCODE_VOLUME_DOWN) && Commande.UN.volume(k == KeyEvent.KEYCODE_VOLUME_UP, e.getAction() == KeyEvent.ACTION_DOWN)) return true;
        if (!volume && (k == KeyEvent.KEYCODE_VOLUME_UP || k == KeyEvent.KEYCODE_VOLUME_DOWN) && Ecran.UN.volume2(k == KeyEvent.KEYCODE_VOLUME_UP, e.getAction() == KeyEvent.ACTION_DOWN)) return true;
        if (volume && (k == KeyEvent.KEYCODE_VOLUME_UP || k == KeyEvent.KEYCODE_VOLUME_DOWN)) { if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() % 3 == 0) js("volPhysique(" + (k == KeyEvent.KEYCODE_VOLUME_UP) + ")"); return true; }
        return super.dispatchKeyEvent(e);
    }
    @Override public void onRequestPermissionsResult(int code, String[] p, int[] r) { super.onRequestPermissionsResult(code, p, r); if (code == 6) { ordre("a=btDemarrer"); js("window.ctRecu&&ctRecu()"); } }
    private void ordre(String q) { Http.Requete r = new Http.Requete(); Http.lire(q, r.params); Commande.UN.ouvrir(this).ordre(r); }
    @Override protected void onActivityResult(int code, int r, Intent d) {
        super.onActivityResult(code, r, d); if (code == 7) { ordre("a=btDemarrer"); return; } if (code == 9) { if (r != RESULT_OK || d == null) return; java.util.ArrayList<Uri> l = new java.util.ArrayList<>(); android.content.ClipData c = d.getClipData(); if (c != null) for (int i = 0; i < c.getItemCount(); i++) l.add(c.getItemAt(i).getUri()); else l.add(d.getData()); Classe.UN.ajouter(this, l, clOrdi); return; } if (code == 3) { if (r != RESULT_OK || d == null) return; java.util.ArrayList<Uri> l = new java.util.ArrayList<>(); android.content.ClipData c = d.getClipData(); if (c != null) for (int i = 0; i < c.getItemCount(); i++) l.add(c.getItemAt(i).getUri()); else l.add(d.getData()); montrer(l); return; }
        if (r != RESULT_OK || d == null || d.getData() == null) return; final Uri u = d.getData();
        try {
            if (code == 1) {
                String nom = "Télécommande"; Cursor c = getContentResolver().query(u, null, null, null, null); if (c != null) { int i = c.getColumnIndex(OpenableColumns.DISPLAY_NAME); if (c.moveToFirst() && i >= 0) nom = c.getString(i); c.close(); }
                InputStream i = getContentResolver().openInputStream(u); String t = new String(tout(i, 4000000), "UTF-8"); js("fichierLu(" + JSONObject.quote(nom) + "," + JSONObject.quote(t) + ")");
            } else if (code == 4) { Ecran.UN.exporter(aExporter, u);
            } else if (code == 2 && aEnregistrer != null) { OutputStream o = getContentResolver().openOutputStream(u, "wt"); o.write(aEnregistrer.getBytes("UTF-8")); o.close(); js("dire('Sauvegarde enregistrée')"); }
        } catch (Exception e) { js("dire('Ce fichier n’a pas pu être ouvert')"); }
    }
    static byte[] tout(InputStream i, int max) throws java.io.IOException { try { ByteArrayOutputStream o = new ByteArrayOutputStream(); byte[] b = new byte[16384]; int n; while ((n = i.read(b)) > 0) { o.write(b, 0, n); if (o.size() > max) throw new java.io.IOException("trop gros"); } return o.toByteArray(); } finally { i.close(); } }

    /** Ce que la page peut demander au téléphone. */
    final class Pont {
        @JavascriptInterface public boolean ir() { return Infra.disponible(MainActivity.this); }
        @JavascriptInterface public boolean nuit() { final boolean n = MainActivity.this.nuit(); return n; }
        @JavascriptInterface public void barres(final boolean n) { runOnUiThread(new Runnable() { public void run() { MainActivity.this.barres(n); w.setBackgroundColor(n ? 0xFF12132B : 0xFFEFEFF6); } }); }
        @JavascriptInterface public String lire() { return Memoire.texte(MainActivity.this); }
        @JavascriptInterface public void ecrire(String s, boolean programmes, boolean raccourcis) { synchronized (Memoire.class) { Memoire.ecrire(MainActivity.this, s); } if (programmes) Programmes.planifier(getApplicationContext(), 0); if (raccourcis) Raccourcis.dessiner(getApplicationContext()); }
        @JavascriptInterface public String fichier(String nom) { try { if (!nom.matches("[a-z]+\\.json")) return "{}"; return new String(tout(getAssets().open("base/" + nom), 9000000), "UTF-8"); } catch (Exception e) { return "{}"; } }
        @JavascriptInterface public String marque(String cat, int debut, int taille) {
            try { if (!cat.matches("[a-z]+")) return "[]"; InputStream i = getAssets().open("base/" + cat + ".bin"); try { long s = debut; while (s > 0) { long n = i.skip(s); if (n <= 0) return "[]"; s -= n; } byte[] b = new byte[taille]; int k = 0; while (k < taille) { int n = i.read(b, k, taille - k); if (n < 0) return "[]"; k += n; } return new String(tout(new InflaterInputStream(new java.io.ByteArrayInputStream(b)), 30000000), "UTF-8"); } finally { i.close(); } } catch (Exception e) { return "[]"; }
        }
        @JavascriptInterface public String fonctions(int p, int m) { return Infra.fonctions(p, m); }
        /** Répétitions (touche maintenue) : ignorées si l'envoi précédent n'est pas fini. */
        @JavascriptInterface public void envoyer(final String pas, boolean repetition) {
            if (repetition && Moteur.ATTENTE.get() > 0) return; Moteur.ATTENTE.incrementAndGet();
            Moteur.FIL.execute(new Runnable() { public void run() { String e; try { e = Moteur.executer(getApplicationContext(), new JSONObject(pas), 0); } catch (Throwable t) { e = "Commande illisible."; } finally { Moteur.ATTENTE.decrementAndGet(); } js("envoye(" + JSONObject.quote(e) + ")"); } });
        }
        @JavascriptInterface public void vibrer() { runOnUiThread(new Runnable() { public void run() { if (w != null) w.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP); } }); }
        @JavascriptInterface public void volume(boolean b) { volume = b; }
        @JavascriptInterface public void ouvrir(String u) { if (u.startsWith("https://github.com/") || u.startsWith("https://thousandlabs")) try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(u))); } catch (Exception e) { js("dire('Aucun navigateur disponible')"); } }
        @JavascriptInterface public void importer() { try { startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), 1); } catch (Exception e) { js("dire('Aucun gestionnaire de fichiers')"); } }
        @JavascriptInterface public void sauver(String t) { aEnregistrer = t; try { startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/json").putExtra(Intent.EXTRA_TITLE, "SunnyDeck-sauvegarde.json"), 2); } catch (Exception e) { js("dire('Aucun gestionnaire de fichiers')"); } }
        @JavascriptInterface public String majEtat() { return MisesAJour.etat(MainActivity.this); }
        @JavascriptInterface public void appliOuvrir(String p) { for (MisesAJour.Appli a : MisesAJour.LISTE) if (a.p.equals(p)) { Intent i = getPackageManager().getLaunchIntentForPackage(p); if (i != null) try { startActivity(i); return; } catch (Exception e) { } js("dire('Impossible d’ouvrir cette appli')"); } }
        @JavascriptInterface public void majVerifier() { MisesAJour.verifier(getApplicationContext()); }
        @JavascriptInterface public void majInstaller(final String paquet) { runOnUiThread(new Runnable() { public void run() { MisesAJour.installer(MainActivity.this, paquet); } }); }
        /** L'écran reste allumé pendant les installations : Android peut demander une confirmation. */
        @JavascriptInterface public void eveil(final boolean b) { runOnUiThread(new Runnable() { public void run() { int f = android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON; if (b) getWindow().addFlags(f); else getWindow().clearFlags(f); } }); }
        /* Affichage sur grand écran */
        @JavascriptInterface public String ecEtat() { return Ecran.UN.etat(); }
        @JavascriptInterface public void ecAjouter() { try { startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true), 3); } catch (Exception e) { js("dire('Aucun gestionnaire de fichiers')"); } }
        @JavascriptInterface public void ecBlanc() { runOnUiThread(new Runnable() { public void run() { String e = Ecran.UN.demarrer(MainActivity.this); if (e.isEmpty()) { notifications(); Ecran.UN.blanc(); } else js("dire(" + JSONObject.quote(e) + ")"); } }); }
        @JavascriptInterface public void ecExporter(int id, String nom) { aExporter = id; try { startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/pdf").putExtra(Intent.EXTRA_TITLE, nom.replaceAll("[\\\\/:*?\"<>|]", " ")), 4); } catch (Exception e) { js("dire('Aucun gestionnaire de fichiers')"); } }
        /* Contrôle de tout un écran */
        @JavascriptInterface public String ctEtat() { return Commande.UN.ouvrir(MainActivity.this).etat(); }
        @JavascriptInterface public void ctOrdre(String q) { ordre(q); }
        @JavascriptInterface public void ctVolume(boolean b) { total = b; }
        @JavascriptInterface public void ctBluetooth(final String quoi) { runOnUiThread(new Runnable() { public void run() { try { if (quoi.equals("permission")) { if (Build.VERSION.SDK_INT >= 31) requestPermissions(new String[]{"android.permission.BLUETOOTH_CONNECT", "android.permission.BLUETOOTH_ADVERTISE"}, 6); } else if (quoi.equals("allumer")) startActivityForResult(new Intent(android.bluetooth.BluetoothAdapter.ACTION_REQUEST_ENABLE), 7); else startActivityForResult(new Intent(android.bluetooth.BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE).putExtra(android.bluetooth.BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, 300), 8); } catch (RuntimeException e) { js("dire('Impossible d’ouvrir le réglage Bluetooth')"); } } }); }
        @JavascriptInterface public String ciEtat() { return Cible.etat(MainActivity.this); }
        @JavascriptInterface public void ciPage(boolean b) { Cible.page = b && visible; }
        @JavascriptInterface public void ciRepondre(boolean b) { Cible.repondre(b); }
        @JavascriptInterface public void ciOublier(String id) { Cible.oublier(MainActivity.this, id); }
        @JavascriptInterface public void ciReglages(boolean fiche) { try { startActivity(fiche ? new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName())) : new Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS)); } catch (Exception e) { js("dire('Réglages introuvables sur cet appareil')"); } }
        /* Télé Samsung par Wi-Fi */
        @JavascriptInterface public void wifiChercher() { RESEAU.execute(new Runnable() { public void run() { js("wifiListe(" + TeleWifi.chercher(getApplicationContext()) + ")"); } }); }
        @JavascriptInterface public void wifiAssocier(final String h) { RESEAU.execute(new Runnable() { public void run() { js("wifiReponse(" + TeleWifi.associer(getApplicationContext(), h) + ")"); } }); }
        @JavascriptInterface public void wifiOublier(String id) { TeleWifi.oublier(getApplicationContext(), id); }
        private void wifi(final String id, final String fait, final TeleWifi.Ordre o) { RESEAU.execute(new Runnable() { public void run() { String e = TeleWifi.faire(getApplicationContext(), id, o); if (!e.isEmpty() || !fait.isEmpty()) js("dire(" + JSONObject.quote(e.isEmpty() ? fait : e) + ")"); } }); }
        @JavascriptInterface public void wifiTexte(String id, final String t) { wifi(id, "Texte envoyé", new TeleWifi.Ordre() { public void faire(Samsung s) throws java.io.IOException { s.texte(t); } }); }
        /** Lettre par lettre : seul le dernier état du texte part, même si l'on tape plus vite que le réseau. */
        @JavascriptInterface public void wifiEcrire(final String id, String t) { if (ecrit.getAndSet(t) != null) return; wifi(id, "", new TeleWifi.Ordre() { String z; public void faire(Samsung s) throws java.io.IOException { String n = ecrit.getAndSet(null); if (n != null) z = n; if (z != null) s.ecrire(z); } }); }
        @JavascriptInterface public void wifiFin(String id) { wifi(id, "", new TeleWifi.Ordre() { public void faire(Samsung s) throws java.io.IOException { s.valider(); } }); }
        @JavascriptInterface public void wifiVeiller(String id) { TeleWifi.veiller(getApplicationContext(), id); }
        /** Montre le clavier du téléphone pour le champ qui vient d'être sélectionné. */
        @JavascriptInterface public void clavier() { runOnUiThread(new Runnable() { public void run() { if (w == null) return; w.requestFocus(); ((android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).showSoftInput(w, 0); } }); }
        @JavascriptInterface public void wifiSouris(String id, final int x, final int y, final boolean clic) { wifi(id, "", new TeleWifi.Ordre() { public void faire(Samsung s) throws java.io.IOException { if (clic) s.clic(); else s.souris(x, y); } }); }
        /** Ouvre la page du grand écran dans le navigateur de la télé : aucune adresse à taper. */
        @JavascriptInterface public void wifiOuvrir(String id) { final String a = Ecran.UN.adresse(); if (a.isEmpty()) { js("dire('Choisissez d’abord un fichier')"); return; } wifi(id, "Page demandée. Répondez Oui quand le numéro s’affiche.", new TeleWifi.Ordre() { public void faire(Samsung s) throws java.io.IOException { s.ouvrir(a); } }); }
        @JavascriptInterface public String ecSource(int id) { return Ecran.UN.source(id); }
        @JavascriptInterface public void ecArreter() { ORDRES.execute(new Runnable() { public void run() { Ecran.UN.arreter(); } }); }
        @JavascriptInterface public void ecOrdre(final String q) { ORDRES.execute(new Runnable() { public void run() { try { Http.Requete r = new Http.Requete(); Http.lire(q, r.params); Ecran.UN.ordre(r, true); } catch (Exception e) { js("dire('Cette page est illisible')"); } } }); }
        @JavascriptInterface public void ecApercu(final int l) { if (!apercuAttend.compareAndSet(false, true)) return; ORDRES.execute(new Runnable() { public void run() { apercuAttend.set(false); try { Object[] a = Ecran.UN.apercu(Math.max(200, Math.min(1080, l))); js("ecImage(" + (a == null ? "'',0" : "'" + android.util.Base64.encodeToString((byte[]) a[0], android.util.Base64.NO_WRAP) + "'," + a[1]) + ")"); } catch (Throwable e) { js("ecImage('',0)"); } } }); }
        /** Vue « Présentateur » : volume = page suivante ou précédente. */
        /** Logo montré sur un écran qui se connecte : equipe, appli, pirate ou aucun ; nom en dessous. */
        @JavascriptInterface public String ecLogoLire() { android.content.SharedPreferences p = getSharedPreferences("ecran", 0); return p.getString("logo", "equipe") + "|" + p.getString("nom", "Thousand Labs"); }
        @JavascriptInterface public void ecLogo(String l, String n) { if (!l.matches("equipe|appli|pirate|aucun")) return; getSharedPreferences("ecran", 0).edit().putString("logo", l).putString("nom", n.length() > 40 ? n.substring(0, 40) : n).apply(); }
        @JavascriptInterface public void presentateur(boolean b) { Ecran.presentateur = b; }
        @JavascriptInterface public void ecSuivante(final int l) { ORDRES.execute(new Runnable() { public void run() { try { Object[] a = Ecran.UN.suivante(Math.max(200, Math.min(800, l))); byte[] b = a == null ? null : (byte[]) a[0]; js("presSuiv('" + (b == null || b.length == 0 ? "" : android.util.Base64.encodeToString(b, android.util.Base64.NO_WRAP)) + "'," + (a != null && b.length == 0) + ")"); } catch (Exception e) { js("presSuiv('',false)"); } } }); }
        /** Ouvre l'affichage sans fichier, pour le chrono ou le presse-papiers. */
        @JavascriptInterface public void ecDemarrer() { runOnUiThread(new Runnable() { public void run() { String e = Ecran.UN.demarrer(MainActivity.this); if (e.isEmpty()) { notifications(); js("ecRecu()"); } else js("dire(" + JSONObject.quote(e) + ")"); } }); }
        @JavascriptInterface public String presseLire() { final String[] r = {""}; final java.util.concurrent.CountDownLatch f = new java.util.concurrent.CountDownLatch(1); runOnUiThread(new Runnable() { public void run() { try { android.content.ClipData d = ((android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE)).getPrimaryClip(); if (d != null && d.getItemCount() > 0) { CharSequence t = d.getItemAt(0).coerceToText(MainActivity.this); if (t != null) r[0] = t.toString(); } } catch (Exception e) { /* refusé */ } f.countDown(); } }); try { f.await(2, java.util.concurrent.TimeUnit.SECONDS); } catch (InterruptedException e) { /* rien */ } return r[0]; }
        @JavascriptInterface public void presseCopier(final String s) { runOnUiThread(new Runnable() { public void run() { try { ((android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(android.content.ClipData.newPlainText("Sunny Deck", s)); js("dire('Copié sur le téléphone')"); } catch (Exception e) { js("dire('Copie refusée')"); } } }); }
        @JavascriptInterface public void partagerTexte(String titre, String t) { try { startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, titre).putExtra(Intent.EXTRA_TEXT, t), titre)); } catch (Exception e) { js("dire('Partage impossible')"); } }
        @JavascriptInterface public String clDemarrer() { return Classe.UN.demarrer(MainActivity.this); }
        @JavascriptInterface public String clEtat() { return Classe.UN.etat(); }
        @JavascriptInterface public void clOrdre(String q) { java.util.Map<String, String> m = new java.util.HashMap<>(); Http.lire(q, m); Classe.UN.ordre(m); }
        @JavascriptInterface public void clAjouter(boolean ordi) { clOrdi = ordi; try { startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true), 9); } catch (Exception e) { js("dire('Aucun gestionnaire de fichiers')"); } }
        @JavascriptInterface public void clOuvrir(int id) { Uri u = Classe.UN.recu(id); if (u == null || !"content".equals(u.getScheme())) { js("dire('Ouvrez le dossier Téléchargements, puis Sunny Deck')"); return; } try { startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(u, getContentResolver().getType(u)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)); } catch (Exception e) { js("dire('Aucune appli ne sait ouvrir ce fichier')"); } }
        @JavascriptInterface public void donnees(final int periode, final boolean wifi, final int debut) { DONNEES.execute(new Runnable() { public void run() { js("donRecu(" + JSONObject.quote(Donnees.lire(getApplicationContext(), periode, wifi, debut)) + ")"); } }); }
        /** La porte d'Atlas, fermée ou ouverte par l'utilisateur. */
        @JavascriptInterface public boolean porteLire() { return Porte.ouverte(MainActivity.this); }
        @JavascriptInterface public void porteEcrire(boolean b) { Porte.ouvrir(MainActivity.this, b); }
        @JavascriptInterface public void donReglage() { try { startActivity(new Intent(android.provider.Settings.ACTION_USAGE_ACCESS_SETTINGS)); } catch (Exception e) { js("dire('Réglages introuvables')"); } }
        @JavascriptInterface public String version() { try { return getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (Exception e) { return ""; } }
    }
}
