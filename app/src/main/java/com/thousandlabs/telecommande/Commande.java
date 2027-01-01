package com.thousandlabs.telecommande;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.InterfaceAddress;
import java.net.NetworkInterface;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Côté téléphone : contrôle de tout un écran, par Bluetooth ou par Wi-Fi avec Sunny Deck installé en face. */
final class Commande implements Lien.Secrets {
    static final Commande UN = new Commande(); static volatile Runnable signal; static final int PORT = 8787; private Commande() { }
    private final ExecutorService fil = Executors.newSingleThreadExecutor(), attente = Executors.newCachedThreadPool(); private Context c; private BluetoothClavier bt; private volatile Lien lien; private volatile String numero = "", etat = "", err = ""; private final Map<String, String> trouves = Collections.synchronizedMap(new LinkedHashMap<String, String>()); private volatile boolean cherche; private int ax, ay;
    private final Runnable dire = new Runnable() { public void run() { Runnable r = signal; if (r != null) r.run(); } };
    private SharedPreferences prefs() { return c.getSharedPreferences("commande", 0); }
    static String identite(Context c) { SharedPreferences p = c.getSharedPreferences("commande", 0); String i = p.getString("moi", ""); if (i.isEmpty()) { StringBuilder b = new StringBuilder(); for (byte x : Lien.alea(12)) b.append(String.format("%02x", x)); i = b.toString(); p.edit().putString("moi", i).apply(); } return i; }
    synchronized Commande ouvrir(Context x) { if (c == null) { c = x.getApplicationContext(); if (Build.VERSION.SDK_INT >= 28) { bt = new BluetoothClavier(c, dire); if (!bt.present()) bt = null; else bt.azerty = prefs().getBoolean("azerty", false); } } return this; }
    private boolean permis() { return Build.VERSION.SDK_INT < 31 || c.checkSelfPermission("android.permission.BLUETOOTH_CONNECT") == 0; }

    public byte[] secret(String id) { String s = prefs().getString("e" + id, null); if (s == null) return null; try { return android.util.Base64.decode(new JSONObject(s).getString("s"), 0); } catch (JSONException e) { return null; } }
    public void retenir(String id, String nom, byte[] s) { try { prefs().edit().putString("e" + id, new JSONObject().put("n", nom).put("h", lieu).put("s", android.util.Base64.encodeToString(s, 2)).toString()).apply(); } catch (JSONException e) { /* impossible */ } }
    private String lieu = "";

    /** Un écran est-il relié, par Wi-Fi ou par Bluetooth ? */
    boolean relie() { return lien != null || bt != null && bt.connecte(); }
    String etat() {
        try {
            JSONObject o = new JSONObject(), b = new JSONObject(); b.put("dispo", bt != null); if (bt != null) { boolean p = permis(); b.put("perm", p).put("allume", p && bt.allume()).put("pret", bt.pret()).put("err", bt.err).put("etat", bt.etat).put("azerty", bt.azerty); if (p) { b.put("nom", bt.nom()).put("lie", bt.ecran()); JSONArray l = new JSONArray(); for (String[] d : bt.connus()) l.put(new JSONObject().put("a", d[0]).put("n", d[1])); b.put("connus", l); } }
            JSONObject w = new JSONObject().put("lie", lien == null ? "" : lien.nom).put("numero", numero).put("etat", etat).put("err", err).put("cherche", cherche); JSONArray t = new JSONArray(), k = new JSONArray(); synchronized (trouves) { for (Map.Entry<String, String> e : trouves.entrySet()) t.put(new JSONObject().put("h", e.getKey()).put("n", e.getValue())); }
            for (Map.Entry<String, ?> e : prefs().getAll().entrySet()) if (e.getKey().startsWith("e") && e.getKey().length() > 8) { JSONObject x = new JSONObject(String.valueOf(e.getValue())); k.put(new JSONObject().put("id", e.getKey().substring(1)).put("n", x.optString("n")).put("h", x.optString("h"))); }
            return o.put("bt", b).put("wf", w.put("trouves", t).put("connus", k)).toString();
        } catch (JSONException e) { return "{}"; }
    }
    void ordre(final Http.Requete q) {
        final String a = q.p("a"); if (c == null) return;
        if (a.equals("souris")) { synchronized (this) { ax += (int) q.nombre("x", 0); ay += (int) q.nombre("y", 0); if (Math.abs(ax) > 4000) ax = 0; if (Math.abs(ay) > 4000) ay = 0; } } // regroupe les mouvements en attente
        fil.execute(new Runnable() { public void run() { try { faire(a, q); } catch (IOException e) { Lien l = lien; lien = null; if (l != null) { l.fermer(); err = "coupe"; dire.run(); } } catch (RuntimeException e) { /* commande ignorée */ } } });
    }
    private void faire(String a, Http.Requete q) throws IOException {
        switch (a) {
            case "btDemarrer": if (bt != null && permis()) bt.demarrer(); return; case "btConnecter": if (bt != null) bt.connecter(q.p("id")); return; case "btArreter": if (bt != null) bt.arreter(); return;
            case "clavier": if (bt != null) { bt.azerty = q.p("m").equals("azerty"); prefs().edit().putBoolean("azerty", bt.azerty).apply(); } dire.run(); return;
            case "wfChercher": chercher(); return; case "wfConnecter": connecter(q.p("h"), q.p("id")); return; case "wfOublier": prefs().edit().remove("e" + q.p("id")).apply(); dire.run(); return;
            case "wfArreter": { Lien l = lien; lien = null; numero = etat = err = ""; if (l != null) l.fermer(); dire.run(); return; }
        }
        Lien l = lien; boolean b = l == null && bt != null && bt.connecte(); int g = (int) q.nombre("b", 0);
        switch (a) {
            case "souris": { int x, y; synchronized (this) { x = ax; y = ay; ax = ay = 0; } if (x == 0 && y == 0) return; if (l != null) l.dire("m " + x + " " + y); else if (b) bt.souris(g, x, y, 0); return; }
            case "clic": if (l != null) l.dire(q.p("n").equals("2") ? "long" : "clic"); else if (b) bt.clic(q.p("n").equals("2") ? 2 : 1); return;
            case "tenir": if (l != null) l.dire("tenir " + g); else if (b) bt.souris(g, 0, 0, 0); return;
            case "roue": { int n = (int) q.nombre("n", 0); if (l != null) l.dire("roue " + n); else if (b) bt.souris(0, 0, 0, n); return; }
            case "touche": if (l != null) l.dire("touche " + q.p("k")); else if (b) bt.nommee(q.p("k")); return;
            case "texte": { String s = q.p("s"); if (s.length() > 1000) s = s.substring(0, 1000); if (l != null) l.dire("texte " + s); else if (b) bt.texte(s); return; }
            case "ouvrir": { String u = Ecran.UN.adresse(); if (l != null && !u.isEmpty()) l.dire("ouvrir " + u); return; }
        }
    }
    private void chercher() {
        if (cherche) return; cherche = true; trouves.clear(); dire.run();
        attente.execute(new Runnable() { public void run() {
            DatagramSocket s = null; try { s = new DatagramSocket(); s.setBroadcast(true); s.setSoTimeout(300); byte[] m = "SUNNYDECK?".getBytes("UTF-8"), b = new byte[300]; long fin = System.currentTimeMillis() + 3500, relance = 0;
                while (System.currentTimeMillis() < fin) {
                    if (System.currentTimeMillis() > relance) { for (InetAddress a : Ecran.adresses()) { NetworkInterface n = NetworkInterface.getByInetAddress(a); if (n != null) for (InterfaceAddress x : n.getInterfaceAddresses()) if (x.getBroadcast() != null) try { s.send(new DatagramPacket(m, m.length, x.getBroadcast(), PORT)); } catch (IOException e) { /* interface suivante */ } } relance = System.currentTimeMillis() + 900; }
                    DatagramPacket p = new DatagramPacket(b, b.length); try { s.receive(p); } catch (SocketTimeoutException e) { continue; } String t = new String(b, 0, p.getLength(), "UTF-8"); if (t.startsWith("SUNNYDECK! ") && trouves.size() < 20) { trouves.put(p.getAddress().getHostAddress(), t.substring(11)); dire.run(); }
                }
            } catch (IOException e) { /* pas de réseau */ } finally { if (s != null) s.close(); cherche = false; dire.run(); }
        } });
    }
    private void connecter(final String h, final String id) {
        if (!h.matches("\\d{1,3}(\\.\\d{1,3}){3}") || etat.equals("attente")) { if (!etat.equals("attente")) { err = "adresse"; dire.run(); } return; } Lien v = lien; lien = null; if (v != null) v.fermer(); etat = "attente"; err = numero = ""; dire.run();
        attente.execute(new Runnable() { public void run() {
            try {
                String i = id; if (i.isEmpty()) for (Map.Entry<String, ?> e : prefs().getAll().entrySet()) if (e.getKey().startsWith("e") && e.getKey().length() > 8 && String.valueOf(e.getValue()).contains("\"h\":\"" + h + "\"")) i = e.getKey().substring(1);
                byte[] s = i.isEmpty() ? null : secret(i); Lien l; lieu = h;
                try { l = appeler(h, s); } catch (Lien.Refus e) { if (s == null || !"oublie".equals(e.getMessage())) throw e; l = appeler(h, null); }
                l.s.setSoTimeout(0); lien = l; surveiller(l);
            } catch (Lien.Refus e) { err = "ferme".equals(e.getMessage()) ? "ferme" : "refus"; } catch (IOException e) { err = "absent"; }
            etat = numero = ""; dire.run();
        } });
    }
    private Lien appeler(String h, byte[] s) throws IOException { Socket k = new Socket(); try { k.connect(new InetSocketAddress(h, PORT), 4000); } catch (IOException e) { k.close(); throw e; } return Lien.appeler(k, identite(c), Build.MODEL, s, new Lien.Accord() { public boolean demander(String n, String nom) { numero = n; dire.run(); return true; } }, this); }
    /** Sait tout de suite si l'écran raccroche, et garde la liaison ouverte. */
    private void surveiller(final Lien l) { attente.execute(new Runnable() { public void run() { try { while (true) l.lire(); } catch (IOException e) { l.fermer(); if (lien == l) { lien = null; err = "coupe"; dire.run(); } } } }); }
    boolean volume(boolean plus, boolean appui) { if (lien == null && (bt == null || !bt.connecte())) return false; if (appui) { Http.Requete q = new Http.Requete(); q.params.put("a", "touche"); q.params.put("k", plus ? "vol+" : "vol-"); ordre(q); } return true; }
}
