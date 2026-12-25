package com.thousandlabs.telecommande;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.security.cert.X509Certificate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;

/** Télécommande Wi-Fi des télés Samsung (2016 et après) : liaison chiffrée, acceptée une fois sur la télé. Java pur, essayé sans téléphone. */
final class Samsung {
    static final class Refus extends IOException { Refus(String m) { super(m); } }
    /** Ce que dit la télé de sa zone de texte : « start », « update » (avec le texte qu'elle contient) ou « end ». */
    interface Ecoute { void ime(Samsung s, String quoi, String texte); }
    static volatile Ecoute ecoute; private volatile boolean finie;
    private final Socket s; private final InputStream i; private final OutputStream o; private final SecureRandom r = new SecureRandom(); String jeton = "", empreinte = ""; volatile long vu = System.currentTimeMillis();

    /** {nom, modèle, adresse matérielle} si une télé Samsung répond, sinon null. */
    static String[] infos(String hote) {
        try { String[] x = Http.demander("GET", hote, 8001, "/api/v2/", "", null, 3000); if (!x[0].equals("200") || !x[1].contains("\"device\"")) return null; String n = champ(x[1], "name"); return new String[]{n.isEmpty() ? "Télé Samsung" : n, champ(x[1], "modelName"), champ(x[1], "wifiMac")}; } catch (IOException e) { return null; }
    }
    static String champ(String t, String n) { Matcher m = Pattern.compile("\"" + n + "\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"").matcher(t); if (!m.find()) return ""; String v = m.group(1); Matcher u = Pattern.compile("\\\\(u([0-9a-fA-F]{4})|.)").matcher(v); StringBuffer b = new StringBuffer(); while (u.find()) u.appendReplacement(b, Matcher.quoteReplacement(u.group(2) != null ? String.valueOf((char) Integer.parseInt(u.group(2), 16)) : u.group(1))); u.appendTail(b); return b.toString(); }

    /** Ouvre la liaison. Sans jeton, la télé affiche une demande : on attend la réponse jusqu'à [attente] ms. [connue] : empreinte retenue au premier accord. */
    Samsung(String hote, int port, String ancien, String connue, int attente) throws IOException {
        Socket b = new Socket(); SSLSocket t; final X509Certificate[] recu = new X509Certificate[1];
        try {
            b.connect(new InetSocketAddress(hote, port), 3500); b.setSoTimeout(6000); SSLContext c = SSLContext.getInstance("TLS");
            // Les télés signent elles-mêmes leur certificat : on retient son empreinte au premier accord, puis on exige la même.
            c.init(null, new TrustManager[]{new X509TrustManager() { public void checkClientTrusted(X509Certificate[] x, String a) { } public void checkServerTrusted(X509Certificate[] x, String a) { recu[0] = x[0]; } public X509Certificate[] getAcceptedIssuers() { return new X509Certificate[0]; } }}, r);
            t = (SSLSocket) c.getSocketFactory().createSocket(b, hote, port, true); t.startHandshake(); byte[] h = MessageDigest.getInstance("SHA-256").digest(recu[0].getEncoded()); StringBuilder e = new StringBuilder(); for (byte x : h) e.append(String.format("%02x", x)); empreinte = e.toString();
        } catch (IOException e) { b.close(); throw e; } catch (Exception e) { b.close(); throw new IOException("chiffrement"); }
        s = t; i = new BufferedInputStream(t.getInputStream()); o = t.getOutputStream();
        try {
            if (!connue.isEmpty() && !connue.equals(empreinte)) throw new Refus("change");
            byte[] k = new byte[16]; r.nextBytes(k); o.write(("GET /api/v2/channels/samsung.remote.control?name=" + base64("Sunny Deck".getBytes("UTF-8")).replace("=", "%3D") + (ancien.isEmpty() ? "" : "&token=" + ancien.replaceAll("\\W", "")) + " HTTP/1.1\r\nHost: " + hote + ":" + port + "\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Key: " + base64(k) + "\r\nSec-WebSocket-Version: 13\r\n\r\n").getBytes("ISO-8859-1")); o.flush();
            String l = ligne(); if (l == null || !l.contains(" 101")) throw new IOException("non reconnue"); while ((l = ligne()) != null && !l.isEmpty()) { /* entêtes */ }
            long fin = System.currentTimeMillis() + attente;
            while (true) { long reste = fin - System.currentTimeMillis(); if (reste <= 0) throw new Refus("delai"); s.setSoTimeout((int) reste); String m; try { m = lire(); } catch (SocketTimeoutException e) { throw new Refus("delai"); } if (m == null) throw new IOException("fermée"); String ev = champ(m, "event"); if (ev.equals("ms.channel.connect")) { String j = champ(m, "token"); if (j.isEmpty()) { Matcher z = Pattern.compile("\"token\"\\s*:\\s*(\\d+)").matcher(m); if (z.find()) j = z.group(1); } jeton = j.isEmpty() ? ancien : j; break; } if (ev.equals("ms.channel.unauthorized")) throw new Refus("refus"); if (ev.equals("ms.channel.timeOut")) throw new Refus("delai"); }
            s.setSoTimeout(0);
        } catch (IOException e) { fermer(); throw e; }
        Thread f = new Thread(new Runnable() { public void run() { try { String m; while ((m = lire()) != null) { vu = System.currentTimeMillis(); entendre(m); } } catch (IOException | RuntimeException e) { /* liaison coupée */ } finie = true; fermer(); } }, "samsung"); f.setDaemon(true); f.start();
    }
    private void entendre(String m) { String e = champ(m, "event"); Ecoute z = ecoute; if (z == null || !e.startsWith("ms.remote.ime")) return; String q = e.substring(13).toLowerCase(java.util.Locale.ROOT), t = ""; if (q.equals("update")) try { t = new String(java.util.Base64.getDecoder().decode(champ(m, "data")), "UTF-8"); } catch (IOException | IllegalArgumentException x) { return; } if (q.matches("start|update|end")) z.ime(this, q, t); }
    void touche(String k) throws IOException { envoyer("{\"method\":\"ms.remote.control\",\"params\":{\"Cmd\":\"Click\",\"DataOfCmd\":\"" + k.replaceAll("\\W", "") + "\",\"Option\":\"false\",\"TypeOfRemote\":\"SendRemoteKey\"}}"); }
    void souris(int x, int y) throws IOException { envoyer("{\"method\":\"ms.remote.control\",\"params\":{\"Cmd\":\"Move\",\"Position\":{\"x\":" + x + ",\"y\":" + y + ",\"Time\":\"0\"},\"TypeOfRemote\":\"ProcessMouseDevice\"}}"); }
    void clic() throws IOException { envoyer("{\"method\":\"ms.remote.control\",\"params\":{\"Cmd\":\"LeftClick\",\"TypeOfRemote\":\"ProcessMouseDevice\"}}"); }
    /** Contenu entier de la zone de texte ; à renvoyer à chaque lettre. */
    void ecrire(String t) throws IOException { envoyer("{\"method\":\"ms.remote.control\",\"params\":{\"Cmd\":\"" + base64(t.getBytes("UTF-8")) + "\",\"DataOfCmd\":\"base64\",\"TypeOfRemote\":\"SendInputString\"}}"); }
    void valider() throws IOException { envoyer("{\"method\":\"ms.remote.control\",\"params\":{\"TypeOfRemote\":\"SendInputEnd\"}}"); }
    void texte(String t) throws IOException { ecrire(t); valider(); }
    /** Ouvre le navigateur de la télé sur une adresse. */
    void ouvrir(String url) throws IOException { envoyer("{\"method\":\"ms.channel.emit\",\"params\":{\"event\":\"ed.apps.launch\",\"to\":\"host\",\"data\":{\"action_type\":\"NATIVE_LAUNCH\",\"appId\":\"org.tizen.browser\",\"metaTag\":\"" + url.replaceAll("[\"\\\\]", "") + "\"}}}"); }

    synchronized void envoyer(String t) throws IOException { trame(1, t.getBytes("UTF-8")); vu = System.currentTimeMillis(); }
    private synchronized void trame(int type, byte[] b) throws IOException {
        ByteArrayOutputStream f = new ByteArrayOutputStream(); f.write(0x80 | type); if (b.length < 126) f.write(0x80 | b.length); else { f.write(0x80 | 126); f.write(b.length >> 8); f.write(b.length); } byte[] m = new byte[4]; r.nextBytes(m); f.write(m); for (int k = 0; k < b.length; k++) f.write(b[k] ^ m[k & 3]); o.write(f.toByteArray()); o.flush();
    }
    /** Message suivant de la télé, null si elle a raccroché. */
    private String lire() throws IOException {
        ByteArrayOutputStream t = new ByteArrayOutputStream();
        while (true) {
            int a = i.read(), b = i.read(); if (a < 0 || b < 0) return null; long n = b & 127; if (n == 126) n = i.read() << 8 | i.read(); else if (n == 127) { n = 0; for (int k = 0; k < 8; k++) n = n << 8 | i.read(); } if (n < 0 || n > 2000000 || (b & 128) != 0) throw new IOException("trame");
            byte[] d = new byte[(int) n]; int k = 0; while (k < n) { int z = i.read(d, k, (int) n - k); if (z < 0) return null; k += z; } int type = a & 15; if (type == 8) return null; if (type == 9) { trame(10, d); continue; } if (type == 10) continue; t.write(d); if ((a & 128) != 0) return t.toString("UTF-8");
        }
    }
    /** Faux si la liaison est coupée, ou muette depuis trop longtemps pour s'y fier. */
    boolean vivante() { return !finie && !s.isClosed() && System.currentTimeMillis() - vu < 90000; }
    void fermer() { try { s.close(); } catch (IOException e) { /* déjà fermée */ } }
    private String ligne() throws IOException { StringBuilder b = new StringBuilder(); int c; while ((c = i.read()) >= 0 && c != '\n') if (c != '\r' && b.length() < 4000) b.append((char) c); return c < 0 && b.length() == 0 ? null : b.toString(); }
    /** Réveil d'une télé éteinte mais encore branchée. */
    static void reveiller(String mac) throws IOException { String m = mac.replaceAll("[^0-9a-fA-F]", ""); if (m.length() != 12) throw new IOException("adresse inconnue"); byte[] p = new byte[102]; for (int k = 0; k < 6; k++) p[k] = -1; for (int k = 6; k < 102; k++) p[k] = (byte) Integer.parseInt(m.substring(k % 6 * 2, k % 6 * 2 + 2), 16); DatagramSocket s = new DatagramSocket(); try { s.setBroadcast(true); for (int k = 0; k < 3; k++) s.send(new DatagramPacket(p, 102, InetAddress.getByName("255.255.255.255"), 9)); } finally { s.close(); } }
    static String base64(byte[] b) { String a = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"; StringBuilder s = new StringBuilder(); for (int k = 0; k < b.length; k += 3) { int v = (b[k] & 255) << 16 | (k + 1 < b.length ? (b[k + 1] & 255) << 8 : 0) | (k + 2 < b.length ? b[k + 2] & 255 : 0); s.append(a.charAt(v >> 18)).append(a.charAt(v >> 12 & 63)).append(k + 1 < b.length ? a.charAt(v >> 6 & 63) : '=').append(k + 2 < b.length ? a.charAt(v & 63) : '='); } return s.toString(); }
}
