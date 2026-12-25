package com.thousandlabs.telecommande;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECGenParameterSpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Arrays;
import javax.crypto.Cipher;
import javax.crypto.KeyAgreement;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Liaison chiffrée entre le téléphone et un écran où Sunny Deck est installé. Java pur.
 * Première fois : les deux appareils calculent le même numéro à quatre chiffres, comparé à l'œil ; chacun s'engage avant de voir la clé de l'autre, donc personne ne peut s'intercaler.
 * Ensuite : le secret retenu suffit, avec une clé neuve à chaque liaison.
 */
final class Lien {
    interface Accord { boolean demander(String numero, String nom) throws IOException; }
    interface Secrets { byte[] secret(String id); void retenir(String id, String nom, byte[] secret); }
    static final class Refus extends IOException { Refus(String m) { super(m); } }
    final Socket s; private final DataInputStream i; private final DataOutputStream o; private byte[] clE, clR; private long nE, nR; String autre = "", nom = "";
    private Lien(Socket s) throws IOException { this.s = s; s.setTcpNoDelay(true); s.setSoTimeout(8000); i = new DataInputStream(new java.io.BufferedInputStream(s.getInputStream())); o = new DataOutputStream(s.getOutputStream()); }

    /** Côté téléphone. [secret] null : première association. */
    static Lien appeler(Socket s, String id, String nom, byte[] secret, Accord a, Secrets r) throws IOException {
        Lien l = new Lien(s);
        try {
            l.brut(("SUNNY1 " + (secret == null ? "nouveau" : "connu") + " " + id + " " + court(nom)).getBytes("UTF-8")); String[] rep = l.texteBrut().split(" ", 3); if (rep.length < 3 || !rep[0].equals("SUNNY1")) throw new Refus(rep[0].equals("NON") ? rep.length > 1 ? rep[1] : "refus" : "inconnu"); l.autre = rep[1]; l.nom = rep[2];
            if (secret != null) { byte[] n = alea(32); l.brut(n); l.cles(secret, n, l.brut(), true); l.dire("bonjour"); if (!"pret".equals(l.lire())) throw new Refus("refus"); return l; }
            KeyPair k = paire(); byte[] a1 = k.getPublic().getEncoded(); l.brut(sha(a1)); byte[] b1 = l.brut(); l.brut(a1); byte[] z = commun(k, b1, a1, b1); l.cles(z, a1, b1, true); s.setSoTimeout(90000); a.demander(numero(z), l.nom); if (!"accord".equals(l.lire())) throw new Refus("refus"); r.retenir(l.autre, l.nom, sha("secret".getBytes(), z)); s.setSoTimeout(8000); return l;
        } catch (GeneralSecurityException | RuntimeException e) { l.fermer(); throw new Refus("refus"); } catch (IOException e) { l.fermer(); throw e; }
    }
    /** Côté écran. [ouvert] : la page de réception est affichée, une nouvelle association est possible. */
    static Lien repondre(Socket s, String id, String nom, boolean ouvert, Accord a, Secrets r) throws IOException {
        Lien l = new Lien(s);
        try {
            String[] q = l.texteBrut().split(" ", 4); if (q.length < 4 || !q[0].equals("SUNNY1") || !q[2].matches("\\w{8,40}")) throw new Refus("inconnu"); l.autre = q[2]; l.nom = q[3]; byte[] secret = q[1].equals("connu") ? r.secret(l.autre) : null;
            if (secret == null && (q[1].equals("connu") || !ouvert)) { l.brut(("NON " + (q[1].equals("connu") ? "oublie" : "ferme")).getBytes("UTF-8")); throw new Refus("ferme"); } l.brut(("SUNNY1 " + id + " " + court(nom)).getBytes("UTF-8"));
            if (secret != null) { byte[] n = l.brut(), m = alea(32); l.brut(m); l.cles(secret, n, m, false); if (!"bonjour".equals(l.lire())) throw new Refus("refus"); l.dire("pret"); return l; }
            byte[] promesse = l.brut(); KeyPair k = paire(); byte[] b1 = k.getPublic().getEncoded(); l.brut(b1); byte[] a1 = l.brut(); if (!MessageDigest.isEqual(promesse, sha(a1))) throw new Refus("refus"); byte[] z = commun(k, a1, a1, b1); l.cles(z, a1, b1, false);
            if (!a.demander(numero(z), l.nom)) { l.dire("non"); throw new Refus("refus"); } r.retenir(l.autre, l.nom, sha("secret".getBytes(), z)); l.dire("accord"); return l;
        } catch (GeneralSecurityException | RuntimeException e) { l.fermer(); throw new Refus("refus"); } catch (IOException e) { l.fermer(); throw e; }
    }
    synchronized void dire(String t) throws IOException { try { Cipher c = Cipher.getInstance("AES/GCM/NoPadding"); c.init(1, new SecretKeySpec(clE, "AES"), new GCMParameterSpec(128, iv(nE++))); brut(c.doFinal(t.getBytes("UTF-8"))); } catch (GeneralSecurityException e) { throw new IOException("chiffrement"); } }
    /** Message suivant ; toute altération coupe la liaison. */
    String lire() throws IOException { byte[] b = brut(); try { Cipher c = Cipher.getInstance("AES/GCM/NoPadding"); c.init(2, new SecretKeySpec(clR, "AES"), new GCMParameterSpec(128, iv(nR++))); return new String(c.doFinal(b), "UTF-8"); } catch (GeneralSecurityException e) { throw new Refus("refus"); } }
    void fermer() { try { s.close(); } catch (IOException e) { /* déjà fermée */ } }

    private void brut(byte[] b) throws IOException { ByteBuffer t = ByteBuffer.allocate(b.length + 2); t.putShort((short) b.length).put(b); o.write(t.array()); o.flush(); }
    private byte[] brut() throws IOException { int n = i.readUnsignedShort(); if (n > 16000) throw new IOException("trop long"); byte[] b = new byte[n]; i.readFully(b); return b; }
    private String texteBrut() throws IOException { return new String(brut(), "UTF-8"); }
    private void cles(byte[] k, byte[] a, byte[] b, boolean appelant) throws GeneralSecurityException { byte[] x = hmac(k, "vers l'ecran", a, b), y = hmac(k, "vers le telephone", a, b); clE = appelant ? x : y; clR = appelant ? y : x; }
    private static byte[] iv(long n) { return ByteBuffer.allocate(12).putInt(0).putLong(n).array(); }
    private static byte[] hmac(byte[] k, String t, byte[]... d) throws GeneralSecurityException { Mac m = Mac.getInstance("HmacSHA256"); m.init(new SecretKeySpec(k, "HmacSHA256")); m.update(t.getBytes()); for (byte[] x : d) m.update(x); return m.doFinal(); }
    private static byte[] sha(byte[]... d) throws GeneralSecurityException { MessageDigest m = MessageDigest.getInstance("SHA-256"); for (byte[] x : d) m.update(x); return m.digest(); }
    static byte[] alea(int n) { byte[] b = new byte[n]; new SecureRandom().nextBytes(b); return b; }
    private static KeyPair paire() throws GeneralSecurityException { KeyPairGenerator g = KeyPairGenerator.getInstance("EC"); g.initialize(new ECGenParameterSpec("secp256r1")); return g.generateKeyPair(); }
    private static byte[] commun(KeyPair moi, byte[] lui, byte[] a, byte[] b) throws GeneralSecurityException { ECPublicKey p = (ECPublicKey) KeyFactory.getInstance("EC").generatePublic(new X509EncodedKeySpec(lui)); if (p.getParams().getOrder().bitLength() != 256 || Arrays.equals(lui, moi.getPublic().getEncoded())) throw new GeneralSecurityException("clé"); KeyAgreement k = KeyAgreement.getInstance("ECDH"); k.init(moi.getPrivate()); k.doPhase(p, true); return sha(k.generateSecret(), a, b); }
    private static String numero(byte[] z) throws GeneralSecurityException { byte[] h = sha("numero".getBytes(), z); return String.valueOf(1000 + (int) ((ByteBuffer.wrap(h).getInt() & 0xFFFFFFFFL) % 9000)); }
    private static String court(String n) { n = n.replaceAll("[\\r\\n]", " ").trim(); return n.isEmpty() ? "Appareil" : n.length() > 40 ? n.substring(0, 40) : n; }
}
