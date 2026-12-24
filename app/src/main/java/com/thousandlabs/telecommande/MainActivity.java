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
    private final Runnable majs = new Runnable() { public void run() { js("window.majRecu&&majRecu()"); } };
    private final Runnable recharger = new Runnable() { public void run() { js("recharger()"); } };

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b); w = new WebView(this); boolean n = nuit(); w.setBackgroundColor(n ? 0xFF12132B : 0xFFEFEFF6); setContentView(w); barres(n);
        WebSettings s = w.getSettings(); s.setJavaScriptEnabled(true); s.setAllowFileAccess(true); s.setAllowContentAccess(false); s.setTextZoom(100); s.setBlockNetworkLoads(true);
        w.setOverScrollMode(View.OVER_SCROLL_NEVER); w.setVerticalScrollBarEnabled(false); w.addJavascriptInterface(new Pont(), "A");
        w.setOnLongClickListener(new View.OnLongClickListener() { public boolean onLongClick(View v) { return true; } });
        w.setWebViewClient(new WebViewClient() { @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) { return true; } });
        w.loadUrl("file:///android_asset/index.html");
    }
    private boolean nuit() { return (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES; }
    private void barres(boolean n) { int f = n ? 0xFF12132B : 0xFFEFEFF6; getWindow().setStatusBarColor(f); getWindow().setNavigationBarColor(f); getWindow().getDecorView().setSystemUiVisibility(n ? 0 : View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR); }
    void js(final String s) { runOnUiThread(new Runnable() { public void run() { if (w != null) w.evaluateJavascript(s, null); } }); }
    @Override protected void onResume() { super.onResume(); Moteur.signal = recharger; MisesAJour.signal = majs; js("window.recharger&&recharger();window.majRecu&&majRecu()"); }
    @Override protected void onPause() { super.onPause(); Moteur.signal = null; }
    @Override protected void onDestroy() { if (w != null) { w.destroy(); w = null; } super.onDestroy(); }
    @Override public void onBackPressed() { w.evaluateJavascript("retour()", new android.webkit.ValueCallback<String>() { public void onReceiveValue(String r) { if ("false".equals(r) || "null".equals(r)) finish(); } }); }
    @Override public void onConfigurationChanged(Configuration c) { super.onConfigurationChanged(c); js("theme()"); }
    /** Les touches de volume du téléphone règlent le son de la télé quand sa télécommande est ouverte. */
    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        int k = e.getKeyCode(); if (volume && (k == KeyEvent.KEYCODE_VOLUME_UP || k == KeyEvent.KEYCODE_VOLUME_DOWN)) { if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() % 3 == 0) js("volPhysique(" + (k == KeyEvent.KEYCODE_VOLUME_UP) + ")"); return true; }
        return super.dispatchKeyEvent(e);
    }
    @Override protected void onActivityResult(int code, int r, Intent d) {
        super.onActivityResult(code, r, d); if (r != RESULT_OK || d == null || d.getData() == null) return; final Uri u = d.getData();
        try {
            if (code == 1) {
                String nom = "Télécommande"; Cursor c = getContentResolver().query(u, null, null, null, null); if (c != null) { int i = c.getColumnIndex(OpenableColumns.DISPLAY_NAME); if (c.moveToFirst() && i >= 0) nom = c.getString(i); c.close(); }
                InputStream i = getContentResolver().openInputStream(u); String t = new String(tout(i, 4000000), "UTF-8"); js("fichierLu(" + JSONObject.quote(nom) + "," + JSONObject.quote(t) + ")");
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
        @JavascriptInterface public void majVerifier() { MisesAJour.verifier(getApplicationContext()); }
        @JavascriptInterface public void majInstaller(final String paquet) { runOnUiThread(new Runnable() { public void run() { MisesAJour.installer(MainActivity.this, paquet); } }); }
        /** L'écran reste allumé pendant les installations : Android peut demander une confirmation. */
        @JavascriptInterface public void eveil(final boolean b) { runOnUiThread(new Runnable() { public void run() { int f = android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON; if (b) getWindow().addFlags(f); else getWindow().clearFlags(f); } }); }
        @JavascriptInterface public String version() { try { return getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (Exception e) { return ""; } }
    }
}
