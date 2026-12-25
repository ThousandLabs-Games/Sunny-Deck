package com.thousandlabs.telecommande;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Point;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.Map;
import java.util.concurrent.SynchronousQueue;
import java.util.concurrent.TimeUnit;

/** Côté écran (tableau, télé ou téléphone Android) : reçoit les ordres d'un téléphone accepté et agit comme un doigt. Ne lit rien d'autre que le champ de texte où l'on écrit. */
public class Cible extends AccessibilityService implements Lien.Secrets {
    static volatile Cible active; static volatile Runnable signal; static volatile boolean page; private static volatile String numero = "", demandeur = ""; private static final SynchronousQueue<Boolean> REPONSE = new SynchronousQueue<>();
    private final Handler h = new Handler(Looper.getMainLooper()); private ServerSocket s; private DatagramSocket u; private volatile Lien lien; private View fleche; private WindowManager.LayoutParams p; private WindowManager wm; private float x = -1, y; private Path trace; private long debut;
    private static void dire() { Runnable r = signal; if (r != null) r.run(); }
    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("cible", 0); }
    static String nom(Context c) { String n = Settings.Global.getString(c.getContentResolver(), "device_name"); return n == null || n.isEmpty() ? Build.MODEL : n; }

    public byte[] secret(String id) { try { return android.util.Base64.decode(new JSONObject(prefs(this).getString("t" + id, "")).getString("s"), 0); } catch (JSONException e) { return null; } }
    public void retenir(String id, String nom, byte[] k) { try { prefs(this).edit().putString("t" + id, new JSONObject().put("n", nom).put("s", android.util.Base64.encodeToString(k, 2)).toString()).apply(); } catch (JSONException e) { /* impossible */ } }
    static String etat(Context c) { try { Cible a = active; JSONArray l = new JSONArray(), t = new JSONArray(); for (InetAddress i : Ecran.adresses()) l.put(i.getHostAddress()); for (Map.Entry<String, ?> e : prefs(c).getAll().entrySet()) if (e.getKey().startsWith("t")) t.put(new JSONObject().put("id", e.getKey().substring(1)).put("n", new JSONObject(String.valueOf(e.getValue())).optString("n"))); return new JSONObject().put("actif", a != null).put("nom", nom(c)).put("ad", l).put("numero", numero).put("de", demandeur).put("lie", a == null || a.lien == null ? "" : a.lien.nom).put("tels", t).toString(); } catch (JSONException e) { return "{}"; } }
    static void repondre(boolean oui) { try { REPONSE.offer(oui, 300, TimeUnit.MILLISECONDS); } catch (InterruptedException e) { /* page fermée */ } }
    static void oublier(Context c, String id) { prefs(c).edit().remove("t" + id).apply(); Cible a = active; if (a != null) { Lien l = a.lien; if (l != null && l.autre.equals(id)) l.fermer(); } dire(); }

    @Override protected void onServiceConnected() {
        active = this; wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        try { final ServerSocket z = new ServerSocket(); z.setReuseAddress(true); z.bind(new InetSocketAddress(Commande.PORT), 4); s = z; fil(new Runnable() { public void run() { while (!z.isClosed()) try { final Socket k = z.accept(); if (!proche(k)) { k.close(); continue; } fil(new Runnable() { public void run() { servir(k); } }); } catch (IOException e) { Moteur.dormir(100); } } }); } catch (IOException e) { /* port pris : l'état restera sans liaison */ }
        try { final DatagramSocket z = new DatagramSocket(null); z.setReuseAddress(true); z.bind(new InetSocketAddress(Commande.PORT)); u = z; fil(new Runnable() { public void run() { byte[] b = new byte[64]; while (!z.isClosed()) try { DatagramPacket q = new DatagramPacket(b, b.length); z.receive(q); if (new String(b, 0, q.getLength(), "UTF-8").equals("SUNNYDECK?")) { byte[] r = ("SUNNYDECK! " + nom(Cible.this)).getBytes("UTF-8"); z.send(new DatagramPacket(r, r.length, q.getAddress(), q.getPort())); } } catch (IOException e) { Moteur.dormir(100); } } }); } catch (IOException e) { /* l'adresse reste utilisable */ }
        dire();
    }
    private static void fil(Runnable r) { Thread t = new Thread(r, "cible"); t.setDaemon(true); t.start(); }
    /** Seulement le réseau local, jamais le réseau mobile. */
    private static boolean proche(Socket k) { if (k.getLocalAddress().isLoopbackAddress()) return true; for (InetAddress a : Ecran.adresses()) if (a.equals(k.getLocalAddress())) return true; return false; }
    @Override public boolean onUnbind(Intent i) { fin(); return super.onUnbind(i); } @Override public void onDestroy() { fin(); super.onDestroy(); } @Override public void onAccessibilityEvent(AccessibilityEvent e) { } @Override public void onInterrupt() { }
    private void fin() { if (active == this) active = null; try { if (s != null) s.close(); } catch (IOException e) { /* déjà fermé */ } if (u != null) u.close(); Lien l = lien; if (l != null) l.fermer(); cacher(); dire(); }

    private void servir(Socket k) {
        Lien l = null;
        try {
            l = Lien.repondre(k, Commande.identite(this), nom(this), page && numero.isEmpty(), new Lien.Accord() { public boolean demander(String n, String nom) { numero = n; demandeur = nom; dire(); try { Boolean r = REPONSE.poll(75, TimeUnit.SECONDS); return r != null && r; } catch (InterruptedException e) { return false; } finally { numero = demandeur = ""; dire(); } } }, this);
            Lien v = lien; lien = l; if (v != null) v.fermer(); dire(); k.setSoTimeout(0); k.setKeepAlive(true); while (true) { final String m = l.lire(); h.post(new Runnable() { public void run() { try { agir(m); } catch (RuntimeException e) { /* ordre ignoré */ } } }); }
        } catch (IOException e) { /* téléphone parti ou refusé */ } finally { if (l != null) l.fermer(); try { k.close(); } catch (IOException e) { /* déjà fermé */ } if (l != null && lien == l) { lien = null; h.post(new Runnable() { public void run() { cacher(); } }); } dire(); }
    }

    /* ---- Actions, sur le fil principal ---- */
    private final Runnable masque = new Runnable() { public void run() { cacher(); } };
    private void cacher() { if (fleche != null) try { wm.removeView(fleche); } catch (RuntimeException e) { /* déjà retirée */ } fleche = null; }
    private Point ecran() { Point t = new Point(); wm.getDefaultDisplay().getRealSize(t); return t; }
    private void montrer() {
        Point t = ecran(); if (x < 0) { x = t.x / 2f; y = t.y / 2f; } x = Math.max(0, Math.min(t.x - 2, x)); y = Math.max(0, Math.min(t.y - 2, y)); int d = Math.max(36, Math.min(t.x, t.y) / 22);
        if (fleche == null) {
            fleche = new View(this) { @Override protected void onDraw(Canvas c) { float e = getWidth() / 24f; Path q = new Path(); q.moveTo(2 * e, 1 * e); q.lineTo(9 * e, 21 * e); q.lineTo(12.5f * e, 12.5f * e); q.lineTo(21 * e, 9 * e); q.close(); Paint a = new Paint(Paint.ANTI_ALIAS_FLAG); a.setColor(0xFFFFFFFF); c.drawPath(q, a); a.setStyle(Paint.Style.STROKE); a.setStrokeWidth(2 * e); a.setStrokeJoin(Paint.Join.ROUND); a.setColor(0xFF12132B); c.drawPath(q, a); } };
            p = new WindowManager.LayoutParams(d, d, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT); p.gravity = Gravity.TOP | Gravity.LEFT; if (Build.VERSION.SDK_INT >= 28) p.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES; if (Build.VERSION.SDK_INT >= 30) p.setFitInsetsTypes(0); p.x = (int) x; p.y = (int) y; wm.addView(fleche, p);
        } else { p.x = (int) x; p.y = (int) y; wm.updateViewLayout(fleche, p); }
        h.removeCallbacks(masque); h.postDelayed(masque, 12000);
    }
    private void geste(Path q, long ms) { dispatchGesture(new GestureDescription.Builder().addStroke(new GestureDescription.StrokeDescription(q, 0, Math.max(1, ms))).build(), null, null); }
    private void glisser(float x1, float y1, float x2, float y2, long ms) { Point t = ecran(); Path q = new Path(); q.moveTo(Math.max(1, Math.min(t.x - 2, x1)), Math.max(1, Math.min(t.y - 2, y1))); q.lineTo(Math.max(1, Math.min(t.x - 2, x2)), Math.max(1, Math.min(t.y - 2, y2))); geste(q, ms); }
    private void toucher(long ms) { montrer(); Path q = new Path(); q.moveTo(x, y); geste(q, ms); }
    void agir(String m) {
        String[] a = m.split(" ", 2); String r = a.length > 1 ? a[1] : "";
        switch (a[0]) {
            case "m": { String[] d = r.split(" "); Point t = ecran(); float e = Math.min(t.x, t.y) / 700f; if (x < 0) montrer(); x += Integer.parseInt(d[0]) * e; y += Integer.parseInt(d[1]) * e; montrer(); if (trace != null) trace.lineTo(x, y); return; }
            case "clic": toucher(60); return; case "long": toucher(700); return;
            case "tenir": if (r.equals("1")) { montrer(); trace = new Path(); trace.moveTo(x, y); debut = System.currentTimeMillis(); } else if (trace != null) { Path q = trace; trace = null; geste(q, Math.max(300, Math.min(4000, System.currentTimeMillis() - debut))); } return; // glisser-déposer ou trait, joué quand on relâche
            case "roue": { montrer(); float d = Math.max(-6, Math.min(6, Integer.parseInt(r))) * ecran().y / 12f; glisser(x, y - d / 2 + 1, x, y + d / 2, 260); return; }
            case "texte": ecrire(r, false); return; case "ouvrir": if (r.matches("http://\\d{1,3}(\\.\\d{1,3}){3}:\\d+/")) startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(r)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return;
            case "touche": touche(r); return;
        }
    }
    private void touche(String k) {
        Point t = ecran(); AudioManager son = (AudioManager) getSystemService(AUDIO_SERVICE);
        switch (k) {
            case "retour": case "echap": performGlobalAction(GLOBAL_ACTION_BACK); return; case "accueil": case "demarrer": performGlobalAction(GLOBAL_ACTION_HOME); return; case "applis": performGlobalAction(GLOBAL_ACTION_RECENTS); return; case "notifs": performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS); return; case "marche": performGlobalAction(GLOBAL_ACTION_POWER_DIALOG); return;
            case "suivant": case "droite": glisser(t.x * .78f, t.y * .5f, t.x * .22f, t.y * .5f, 180); return; case "precedent": case "gauche": glisser(t.x * .22f, t.y * .5f, t.x * .78f, t.y * .5f, 180); return; case "bas": glisser(t.x * .5f, t.y * .7f, t.x * .5f, t.y * .3f, 220); return; case "haut": glisser(t.x * .5f, t.y * .3f, t.x * .5f, t.y * .7f, 220); return;
            case "vol+": son.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI); return; case "vol-": son.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI); return; case "muet": son.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_TOGGLE_MUTE, AudioManager.FLAG_SHOW_UI); return;
            case "lecture": media(son, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE); return; case "piste+": media(son, KeyEvent.KEYCODE_MEDIA_NEXT); return; case "piste-": media(son, KeyEvent.KEYCODE_MEDIA_PREVIOUS); return;
            case "effacer": ecrire("", true); return; case "entree": { AccessibilityNodeInfo n = champ(); if (n == null) toucher(60); else if (Build.VERSION.SDK_INT >= 30) n.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.getId()); else ecrire("\n", false); return; }
        }
    }
    private static void media(AudioManager s, int k) { s.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, k)); s.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, k)); }
    private AccessibilityNodeInfo champ() { AccessibilityNodeInfo n = findFocus(AccessibilityNodeInfo.FOCUS_INPUT), r = n == null ? getRootInActiveWindow() : null; if (r != null) n = r.findFocus(AccessibilityNodeInfo.FOCUS_INPUT); if (n != null) n.refresh(); return n != null && n.isEditable() ? n : null; }
    private void ecrire(String t, boolean efface) { AccessibilityNodeInfo n = champ(); if (n == null) return; String v = n.getText() == null || n.isShowingHintText() ? "" : n.getText().toString(); if (efface) v = v.isEmpty() ? "" : v.substring(0, v.offsetByCodePoints(v.length(), -1)); Bundle b = new Bundle(); b.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, v + t); n.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, b); }
}
