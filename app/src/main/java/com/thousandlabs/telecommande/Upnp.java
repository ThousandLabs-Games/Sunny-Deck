package com.thousandlabs.telecommande;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.MulticastSocket;
import java.net.NetworkInterface;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Trouve les télés du réseau qui acceptent d'afficher un fichier (norme DLNA) et leur envoie les ordres. Java pur. */
final class Upnp {
    static final class Tele {
        String id, nom, hote; int port; String av, son; // adresses des services : lecture et volume
        String commande(String service, String url, String action, String args) throws IOException {
            String c = "<?xml version=\"1.0\" encoding=\"utf-8\"?><s:Envelope xmlns:s=\"http://schemas.xmlsoap.org/soap/envelope/\" s:encodingStyle=\"http://schemas.xmlsoap.org/soap/encoding/\"><s:Body><u:" + action + " xmlns:u=\"urn:schemas-upnp-org:service:" + service + ":1\"><InstanceID>0</InstanceID>" + args + "</u:" + action + "></s:Body></s:Envelope>";
            String[] r = Http.demander("POST", hote, port, url, "Content-Type: text/xml; charset=\"utf-8\"\r\nSOAPACTION: \"urn:schemas-upnp-org:service:" + service + ":1#" + action + "\"\r\n", c, 12000);
            if (!r[0].equals("200")) { String e = balise(r[1], "errorCode"); throw new IOException("refus " + (e.isEmpty() ? r[0] : e)); } return r[1];
        }
        private String lecture(String action, String args) throws IOException { return commande("AVTransport", av, action, args); }
        void afficher(String url, String mime, String titre) throws IOException {
            String a = "<CurrentURI>" + x(url) + "</CurrentURI><CurrentURIMetaData>" + x(fiche(url, mime, titre)) + "</CurrentURIMetaData>";
            try { lecture("SetAVTransportURI", a); } catch (IOException e) { if (e.getMessage() == null || !e.getMessage().startsWith("refus")) throw e; try { arreter(); } catch (IOException z) { /* rien à arrêter */ } lecture("SetAVTransportURI", a); } // certaines télés veulent un arrêt d'abord
            lire();
        }
        void lire() throws IOException { lecture("Play", "<Speed>1</Speed>"); }
        void pause() throws IOException { lecture("Pause", ""); }
        void arreter() throws IOException { lecture("Stop", ""); }
        void aller(double s) throws IOException { lecture("Seek", "<Unit>REL_TIME</Unit><Target>" + heure(s) + "</Target>"); }
        /** {position, durée} en secondes. */
        double[] position() throws IOException { String r = lecture("GetPositionInfo", ""); return new double[]{secondes(balise(r, "RelTime")), secondes(balise(r, "TrackDuration"))}; }
        String etat() throws IOException { return balise(lecture("GetTransportInfo", ""), "CurrentTransportState"); }
        void volume(int v) throws IOException { if (son != null) commande("RenderingControl", son, "SetVolume", "<Channel>Master</Channel><DesiredVolume>" + v + "</DesiredVolume>"); }
        int volume() throws IOException { if (son == null) return -1; try { return Integer.parseInt(balise(commande("RenderingControl", son, "GetVolume", "<Channel>Master</Channel>"), "CurrentVolume")); } catch (NumberFormatException e) { return -1; } }
    }

    /** Ce que la télé doit savoir du fichier, écrit comme les Samsung l'attendent. */
    static String profil(String mime) { boolean i = mime.startsWith("image/"); return (i ? "DLNA.ORG_PN=JPEG_LRG;" : "") + "DLNA.ORG_OP=" + (i ? "00" : "01") + ";DLNA.ORG_CI=0;DLNA.ORG_FLAGS=" + (i ? "00f00000" : "01700000") + "000000000000000000000000"; }
    static String fiche(String url, String mime, String titre) {
        String c = mime.startsWith("image/") ? "object.item.imageItem.photo" : mime.startsWith("audio/") ? "object.item.audioItem.musicTrack" : "object.item.videoItem.movie";
        return "<DIDL-Lite xmlns=\"urn:schemas-upnp-org:metadata-1-0/DIDL-Lite/\" xmlns:dc=\"http://purl.org/dc/elements/1.1/\" xmlns:upnp=\"urn:schemas-upnp-org:metadata-1-0/upnp/\"><item id=\"0\" parentID=\"-1\" restricted=\"1\"><dc:title>" + x(titre) + "</dc:title><upnp:class>" + c + "</upnp:class><res protocolInfo=\"http-get:*:" + mime + ":" + profil(mime) + "\">" + x(url) + "</res></item></DIDL-Lite>";
    }
    static String x(String s) { return s.replaceAll("[\\x00-\\x08\\x0B\\x0C\\x0E-\\x1F]", "").replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;"); }
    static String balise(String t, String n) { Matcher m = Pattern.compile("<(?:\\w+:)?" + n + "(?:\\s[^>]*)?>([^<]*)</").matcher(t); return m.find() ? m.group(1).trim().replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&apos;", "'").replace("&amp;", "&") : ""; }
    static String heure(double s) { long n = Math.max(0, Math.round(s)); return String.format(Locale.ROOT, "%02d:%02d:%02d", n / 3600, n / 60 % 60, n % 60); }
    static double secondes(String s) { try { double r = 0; for (String p : s.split(":")) r = r * 60 + Double.parseDouble(p); return r; } catch (NumberFormatException e) { return 0; } }

    /** Cherche pendant [ms] millisecondes sur chaque adresse du téléphone. */
    static List<Tele> chercher(List<InetAddress> adresses, int ms, int port) {
        final Set<String> lieux = java.util.Collections.synchronizedSet(new HashSet<String>()); List<Thread> f = new ArrayList<>(); final int duree = ms, dest = port;
        for (final InetAddress a : adresses) { Thread t = new Thread(new Runnable() { public void run() { ecouter(a, duree, dest, lieux); } }); t.start(); f.add(t); }
        for (Thread t : f) try { t.join(ms + 1500); } catch (InterruptedException e) { return new ArrayList<>(); }
        List<Tele> r = new ArrayList<>(); Set<String> vus = new HashSet<>();
        for (String l : new ArrayList<>(lieux)) try { Tele t = decrire(l); if (t != null && vus.add(t.id)) r.add(t); } catch (Exception e) { /* appareil muet : on passe */ }
        return r;
    }
    private static void ecouter(InetAddress a, int ms, int port, Set<String> lieux) {
        MulticastSocket s = null;
        try {
            s = new MulticastSocket(new InetSocketAddress(a, 0)); NetworkInterface n = NetworkInterface.getByInetAddress(a); if (n != null) s.setNetworkInterface(n); s.setTimeToLive(4);
            InetAddress g = InetAddress.getByName("239.255.255.250"); long fin = System.currentTimeMillis() + ms, relance = 0; byte[] b = new byte[4096];
            while (System.currentTimeMillis() < fin) {
                if (System.currentTimeMillis() > relance) { for (String st : new String[]{"urn:schemas-upnp-org:device:MediaRenderer:1", "urn:schemas-upnp-org:service:AVTransport:1"}) { byte[] m = ("M-SEARCH * HTTP/1.1\r\nHOST: 239.255.255.250:1900\r\nMAN: \"ssdp:discover\"\r\nMX: 2\r\nST: " + st + "\r\n\r\n").getBytes("ISO-8859-1"); s.send(new DatagramPacket(m, m.length, g, port)); } relance = System.currentTimeMillis() + 1200; }
                s.setSoTimeout(300); DatagramPacket p = new DatagramPacket(b, b.length); try { s.receive(p); } catch (SocketTimeoutException e) { continue; }
                Matcher m = Pattern.compile("(?im)^location:\\s*(http://\\S+)").matcher(new String(b, 0, p.getLength(), "ISO-8859-1"));
                // seule l'adresse de l'appareil qui répond est acceptée
                if (m.find() && lieux.size() < 24) { URI u = URI.create(m.group(1)); if (p.getAddress().getHostAddress().equals(u.getHost())) lieux.add(m.group(1)); }
            }
        } catch (Exception e) { /* réseau sans multidiffusion */ } finally { if (s != null) s.close(); }
    }
    static Tele decrire(String lieu) throws IOException {
        URI u = URI.create(lieu); int port = u.getPort() < 0 ? 80 : u.getPort(); String[] r = Http.demander("GET", u.getHost(), port, (u.getRawPath() == null || u.getRawPath().isEmpty() ? "/" : u.getRawPath()) + (u.getRawQuery() == null ? "" : "?" + u.getRawQuery()), "", null, 5000); if (!r[0].equals("200")) return null;
        Tele t = new Tele(); t.nom = balise(r[1], "friendlyName"); t.id = balise(r[1], "UDN"); String base = balise(r[1], "URLBase"); URI b = base.startsWith("http://" + u.getHost()) ? URI.create(base) : u;
        Matcher m = Pattern.compile("<(?:\\w+:)?service>(.*?)</(?:\\w+:)?service>", Pattern.DOTALL).matcher(r[1]);
        while (m.find()) { String type = balise(m.group(1), "serviceType"), c = balise(m.group(1), "controlURL"); if (c.isEmpty()) continue; URI z = b.resolve(c); if (z.getHost() == null || !z.getHost().equals(u.getHost())) continue; t.hote = z.getHost(); int po = z.getPort() < 0 ? 80 : z.getPort(); String ch = z.getRawPath() + (z.getRawQuery() == null ? "" : "?" + z.getRawQuery()); if (type.contains(":AVTransport:")) { t.av = ch; t.port = po; } else if (type.contains(":RenderingControl:")) t.son = ch; }
        if (t.av == null) return null; if (t.nom.isEmpty()) t.nom = "Écran " + t.hote; if (t.id.isEmpty()) t.id = lieu; return t;
    }
}
