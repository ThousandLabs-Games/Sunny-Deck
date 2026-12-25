package com.thousandlabs.telecommande;
import java.io.*; import java.net.*; import java.util.*;
/** Essaie Http et Upnp sans téléphone. Arguments : port de recherche, port du serveur. Lancé par essai.py. */
public class Essai {
    static void v(boolean b, String m) { System.out.println((b ? "ok    " : "RATE  ") + m); if (!b) System.exitCode = 1; }
    static class System { static int exitCode; static PrintStream out = java.lang.System.out; }
    public static void main(String[] a) throws Exception {
        Http h = new Http((q, r) -> { if (q.chemin.equals("/x")) r.texte(200, "text/plain", q.methode + q.p("k") + q.cookie("c")); }); int p = h.demarrer(0);
        v(Http.demander("GET", "127.0.0.1", p, "/x?k=%C3%A9", "Cookie: b=1; c=7\r\n", null, 3000)[1].equals("GETé7"), "lecture des paramètres et du cookie");
        v(Http.demander("POST", "127.0.0.1", p, "/x", "", "k=1%2B1", 3000)[1].equals("POST1+1"), "envoi d'un formulaire"); v(Http.demander("GET", "127.0.0.1", p, "/rien", "", null, 3000)[0].equals("404"), "page absente");
        Socket s = new Socket("127.0.0.1", p); s.getOutputStream().write("GET /x HTTP/1.1\r\nHost: a\r\n\r\nGET /x HTTP/1.1\r\nHost: a\r\nConnection: close\r\n\r\n".getBytes()); String t = new String(s.getInputStream().readAllBytes()); v(t.split("HTTP/1.1 200").length == 3, "deux demandes sur la même connexion");
        s = new Socket("127.0.0.1", p); s.getOutputStream().write("n'importe quoi\r\n\r\n".getBytes()); s.setSoTimeout(3000); v(s.getInputStream().readAllBytes().length == 0, "demande illisible rejetée");
        s = new Socket("127.0.0.1", p); s.getOutputStream().write("POST /x HTTP/1.1\r\nContent-Length: 999999999\r\n\r\n".getBytes()); s.setSoTimeout(3000); v(s.getInputStream().readAllBytes().length == 0, "envoi géant rejeté");
        v(Arrays.equals(Http.bornes("bytes=0-", 10), new long[]{0, 9}) && Arrays.equals(Http.bornes("bytes=-3", 10), new long[]{7, 9}) && Arrays.equals(Http.bornes("bytes=2-50", 10), new long[]{2, 9}) && Http.bornes("bytes=10-", 10).length == 0 && Http.bornes("autre", 10) == null, "demandes partielles");
        h.arreter(); v(Upnp.heure(3725).equals("01:02:05") && Upnp.secondes("1:02:05.5") == 3725.5, "durées");
        List<Upnp.Tele> l = Upnp.chercher(Collections.singletonList(InetAddress.getByName(a[0])), 2500, 1900); v(l.size() == 1, "télé trouvée : " + l.size()); Upnp.Tele z = l.get(0); v(z.nom.equals("Télé du salon & co"), "nom : " + z.nom);
        z.afficher("http://1.2.3.4:8080/d/j/1/2.jpg", "image/jpeg", "Cours <1> & suite.pdf"); v(true, "image envoyée, après un premier refus"); z.volume(33); v(z.volume() == 33, "volume"); z.aller(75); v(z.position()[0] == 75 && z.position()[1] == 600, "position"); z.pause(); v(z.etat().equals("PAUSED_PLAYBACK"), "pause");
        try { z.commande("AVTransport", z.av, "Inconnu", ""); v(false, "refus"); } catch (IOException e) { v(e.getMessage().equals("refus 401"), "refus de la télé compris"); }
        int pt = Integer.parseInt(a[1]); Samsung w = new Samsung("127.0.0.1", pt, "", "", 5000); v(w.jeton.equals("4242") && w.empreinte.length() == 64, "télé Wi-Fi : accord et jeton"); w.touche("KEY_VOLUP"); w.texte("été \"x\""); w.souris(4, -3); w.ouvrir("http://192.168.1.2:8080/"); StringBuilder g = new StringBuilder(); for (int i = 0; i < 300; i++) g.append('k'); w.touche(g.toString()); Thread.sleep(300); v(w.vivante(), "liaison gardée ouverte"); w.fermer(); v(!w.vivante(), "liaison fermée reconnue");
        w = new Samsung("127.0.0.1", pt, "4242", w.empreinte, 5000); v(w.jeton.equals("4242"), "retour sans nouvelle demande"); w.fermer(); try { new Samsung("127.0.0.1", pt, "4242", "00", 3000); v(false, "autre télé"); } catch (Samsung.Refus e) { v(e.getMessage().equals("change"), "télé remplacée refusée"); } try { new Samsung("127.0.0.1", pt, "non", "", 3000); v(false, "refus"); } catch (Samsung.Refus e) { v(e.getMessage().equals("refus"), "refus sur la télé compris"); }
        v(Samsung.champ("{\"name\":\"T\\u00e9l\\u00e9 \\\"49\\\"\"}", "name").equals("Télé \"49\""), "nom avec accents");
        int W = 900, H = 1273; int[] px = new int[W * H]; Arrays.fill(px, -1); for (int k = 0; k < 40; k++) for (int y = 120 + k * 25; y < 137 + k * 25; y++) for (int x = 130; x < 770; x++) px[y * W + x] = 0xFF222222; for (int y = 1220; y < 1235; y++) for (int x = 445; x < 455; x++) px[y * W + x] = 0xFF000000;
        List<Decoupe.Tranche> d = Decoupe.decouper(Collections.singletonList(new Decoupe.Page(px, W, H, 595, 842))); boolean coupe = false; float bas = 0; for (Decoupe.Tranche q : d) { for (float y : new float[]{q.y, q.y + q.h}) { int r = Math.round(y * W / 595); if (r > 120 && r < 1112 && px[Math.min(H - 1, r) * W + 400] != -1) coupe = true; } bas = Math.max(bas, q.y + q.h); } v(d.size() >= 3 && !coupe, d.size() + " écrans, aucune ligne coupée"); v(bas * W / 595 < 1130 && bas * W / 595 > 1110, "numéro de page écarté, dernière ligne gardée");
        java.lang.System.exit(System.exitCode);
    }
}
