package com.thousandlabs.telecommande;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URLDecoder;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** Petit serveur web pour les écrans du même réseau, et petit client pour parler aux télés. Java pur : essayé sans téléphone. */
final class Http {
    interface Traiteur { void traiter(Requete q, Reponse r) throws IOException; }
    /** Traiteur qui lit lui-même le corps d'une demande (envoi de gros fichiers), sans limite de taille. */
    interface Flux { boolean flux(Requete q); }
    static final class Borne extends InputStream {
        private final InputStream i; long reste; Borne(InputStream i, long n) { this.i = i; reste = n; }
        @Override public int read() throws IOException { if (reste <= 0) return -1; int c = i.read(); if (c >= 0) reste--; return c; }
        @Override public int read(byte[] b, int o, int l) throws IOException { if (reste <= 0) return -1; int z = i.read(b, o, (int) Math.min(l, reste)); if (z > 0) reste -= z; return z; }
        @Override public long skip(long n) throws IOException { long d = 0; byte[] b = new byte[16384]; while (d < n) { int z = read(b, 0, (int) Math.min(b.length, n - d)); if (z < 0) return -1; d += z; } return d; }
    }

    static final class Requete {
        String methode, chemin; InputStream corps; long taille; final Map<String, String> params = new HashMap<>(), entetes = new HashMap<>(); InetAddress ip, local;
        String p(String n) { String v = params.get(n); return v == null ? "" : v; }
        String h(String n) { String v = entetes.get(n); return v == null ? "" : v; }
        double nombre(String n, double d) { try { double v = Double.parseDouble(p(n)); return Double.isNaN(v) || Double.isInfinite(v) ? d : v; } catch (NumberFormatException e) { return d; } }
        String cookie(String n) { for (String c : h("cookie").split(";")) { c = c.trim(); if (c.startsWith(n + "=")) return c.substring(n.length() + 1); } return ""; }
    }

    static final class Reponse {
        final OutputStream o; boolean fermer, tete, envoyee; private final StringBuilder plus = new StringBuilder();
        Reponse(OutputStream o) { this.o = o; }
        void entete(String n, String v) { plus.append(n).append(": ").append(v.replaceAll("[\\r\\n]", " ")).append("\r\n"); }
        void debut(int code, String type, long taille) throws IOException {
            String m = code == 200 ? "OK" : code == 206 ? "Partial Content" : code == 204 ? "No Content" : code == 403 ? "Forbidden" : code == 404 ? "Not Found" : code == 416 ? "Range Not Satisfiable" : "Error";
            o.write(("HTTP/1.1 " + code + " " + m + "\r\nContent-Type: " + type + "\r\nContent-Length: " + taille + "\r\nX-Content-Type-Options: nosniff\r\n" + plus + "Connection: " + (fermer ? "close" : "keep-alive") + "\r\n\r\n").getBytes("ISO-8859-1")); envoyee = true;
        }
        void envoyer(int code, String type, byte[] b) throws IOException { debut(code, type, b.length); if (!tete) o.write(b); o.flush(); }
        void texte(int code, String type, String s) throws IOException { entete("Cache-Control", "no-store"); envoyer(code, type + "; charset=utf-8", s.getBytes("UTF-8")); }
    }

    private final Traiteur t; private final Set<Socket> ouverts = ConcurrentHashMap.newKeySet(); private volatile ServerSocket s;
    Http(Traiteur t) { this.t = t; }

    int demarrer(int... ports) throws IOException {
        IOException der = null;
        for (int p : ports) try {
            final ServerSocket x = new ServerSocket(); x.setReuseAddress(true); x.bind(new InetSocketAddress(p), 32); s = x;
            Thread f = new Thread(new Runnable() { public void run() { accepter(x); } }, "ecran-accueil"); f.setDaemon(true); f.start(); return x.getLocalPort();
        } catch (IOException e) { der = e; }
        throw der;
    }
    void arreter() { try { if (s != null) s.close(); } catch (IOException e) { /* déjà fermé */ } for (Socket c : ouverts) try { c.close(); } catch (IOException e) { /* déjà fermé */ } }

    private void accepter(ServerSocket x) {
        while (!x.isClosed()) try {
            final Socket c = x.accept(); if (ouverts.size() >= 48) { c.close(); continue; }
            ouverts.add(c); Thread f = new Thread(new Runnable() { public void run() { try { servir(c); } catch (Throwable e) { /* l'écran a raccroché */ } finally { ouverts.remove(c); try { c.close(); } catch (IOException e) { /* déjà fermé */ } } } }, "ecran-client"); f.setDaemon(true); f.start();
        } catch (IOException e) { if (x.isClosed()) return; try { Thread.sleep(50); } catch (InterruptedException i) { return; } }
    }

    private void servir(Socket c) throws IOException {
        c.setSoTimeout(45000); c.setTcpNoDelay(true); InputStream i = new BufferedInputStream(c.getInputStream(), 8192); OutputStream o = c.getOutputStream();
        while (true) {
            String l = ligne(i, 8192); if (l == null) return; if (l.isEmpty()) continue; String[] m = l.split(" "); if (m.length < 3) return;
            Requete q = new Requete(); q.methode = m[0]; q.ip = c.getInetAddress(); q.local = c.getLocalAddress(); int total = 0;
            while (true) { String h = ligne(i, 8192); if (h == null) return; if (h.isEmpty()) break; if ((total += h.length()) > 32768) return; int k = h.indexOf(':'); if (k > 0) q.entetes.put(h.substring(0, k).trim().toLowerCase(Locale.ROOT), h.substring(k + 1).trim()); }
            String u = m[1]; int k = u.indexOf('?'); q.chemin = k < 0 ? u : u.substring(0, k); if (k >= 0) lire(u.substring(k + 1), q.params);
            Reponse r = new Reponse(o); r.tete = q.methode.equals("HEAD"); r.fermer = m[2].equals("HTTP/1.0") || q.h("connection").equalsIgnoreCase("close");
            if (!q.h("transfer-encoding").isEmpty()) return;
            int n = 0; try { n = q.h("content-length").isEmpty() ? 0 : Integer.parseInt(q.h("content-length")); } catch (NumberFormatException e) { return; }
            if (n < 0) return;
            if (t instanceof Flux && ((Flux) t).flux(q)) { Borne b = new Borne(i, n); q.corps = b; q.taille = n; t.traiter(q, r); if (!r.envoyee) r.texte(404, "text/plain", "Absent"); if (b.reste > 0 && b.skip(b.reste) < 0) return; if (b.reste > 0 || r.fermer) return; continue; }
            if (n > 65536) return; if (n > 0) { byte[] b = new byte[n]; int d = 0; while (d < n) { int z = i.read(b, d, n - d); if (z < 0) return; d += z; } lire(new String(b, "UTF-8"), q.params); }
            t.traiter(q, r); if (!r.envoyee) r.texte(404, "text/plain", "Absent"); if (r.fermer) return;
        }
    }
    static void lire(String s, Map<String, String> m) { for (String x : s.split("&")) { int k = x.indexOf('='); if (k > 0) try { m.put(URLDecoder.decode(x.substring(0, k), "UTF-8"), URLDecoder.decode(x.substring(k + 1), "UTF-8")); } catch (Exception e) { /* paramètre illisible */ } } }
    private static String ligne(InputStream i, int max) throws IOException { ByteArrayOutputStream b = new ByteArrayOutputStream(); int c; while ((c = i.read()) >= 0) { if (c == '\n') break; if (c != '\r') b.write(c); if (b.size() > max) throw new IOException("ligne trop longue"); } return c < 0 && b.size() == 0 ? null : b.toString("ISO-8859-1"); }

    /** Bornes d'une demande partielle : {début, fin incluse}, null si tout est demandé, tableau vide si impossible. */
    static long[] bornes(String r, long taille) {
        if (!r.startsWith("bytes=") || r.indexOf(',') >= 0) return null;
        try { String[] x = r.substring(6).trim().split("-", -1); long a, b; if (x[0].isEmpty()) { a = Math.max(0, taille - Long.parseLong(x[1])); b = taille - 1; } else { a = Long.parseLong(x[0]); b = x[1].isEmpty() ? taille - 1 : Math.min(taille - 1, Long.parseLong(x[1])); } return a > b || a >= taille ? new long[0] : new long[]{a, b}; } catch (RuntimeException e) { return null; }
    }

    /** Demande simple à un appareil du réseau. Rend {code, texte}. */
    static String[] demander(String methode, String hote, int port, String chemin, String entetes, String corps, int delai) throws IOException {
        Socket c = new Socket();
        try {
            c.connect(new InetSocketAddress(hote, port), Math.min(delai, 4000)); c.setSoTimeout(delai); byte[] b = corps == null ? new byte[0] : corps.getBytes("UTF-8");
            OutputStream o = c.getOutputStream(); ByteArrayOutputStream e = new ByteArrayOutputStream(); e.write((methode + " " + chemin + " HTTP/1.1\r\nHost: " + hote + ":" + port + "\r\nUser-Agent: SunnyDeck\r\nConnection: close\r\n" + entetes + (corps == null ? "" : "Content-Length: " + b.length + "\r\n") + "\r\n").getBytes("ISO-8859-1")); e.write(b); o.write(e.toByteArray()); o.flush();
            InputStream i = new BufferedInputStream(c.getInputStream()); String l = ligne(i, 8192); if (l == null) throw new IOException("pas de réponse"); if (l.split(" ").length < 2) throw new IOException("réponse illisible"); String code = l.split(" ")[1]; long n = -1; boolean mor = false;
            while ((l = ligne(i, 8192)) != null && !l.isEmpty()) { String h = l.toLowerCase(Locale.ROOT); if (h.startsWith("content-length:")) try { n = Long.parseLong(h.substring(15).trim()); } catch (NumberFormatException x) { n = -1; } if (h.startsWith("transfer-encoding:") && h.contains("chunked")) mor = true; }
            ByteArrayOutputStream r = new ByteArrayOutputStream();
            if (mor) while ((l = ligne(i, 100)) != null) { int z = Integer.parseInt(l.split(";")[0].trim(), 16); if (z == 0) break; copier(i, r, z); ligne(i, 100); } else copier(i, r, n < 0 ? Long.MAX_VALUE : n);
            return new String[]{code, r.toString("UTF-8")};
        } catch (NumberFormatException x) { throw new IOException("réponse illisible"); } finally { c.close(); }
    }
    private static void copier(InputStream i, ByteArrayOutputStream r, long n) throws IOException { byte[] b = new byte[8192]; while (n > 0) { int z = i.read(b, 0, (int) Math.min(b.length, n)); if (z < 0) return; r.write(b, 0, z); n -= z; if (r.size() > 1000000) throw new IOException("réponse trop longue"); } }
}
