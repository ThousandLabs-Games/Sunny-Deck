package com.thousandlabs.telecommande;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.security.MessageDigest;
import java.util.zip.GZIPInputStream;

/**
 * Reconstruit un nouvel APK à partir de celui qui est installé et d'un petit correctif (format dans
 * outils/correctifs/correctifs.py). Java pur, essayé sans téléphone. L'empreinte du résultat est
 * toujours contrôlée ensuite : un correctif faux ne peut rien installer.
 */
final class Correctif {
    private Correctif() { }

    static void appliquer(File ancien, InputStream correctif, File sortie) throws IOException {
        DataInputStream in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(correctif, 65536), 65536));
        if (in.readInt() != 0x53445031) throw new IOException("format");
        RandomAccessFile a = new RandomAccessFile(ancien, "r"); OutputStream o = new BufferedOutputStream(new FileOutputStream(sortie), 65536);
        try {
            byte[] b = new byte[65536]; long max = a.length();
            for (;;) {
                int t = in.read();
                if (t == 0) break;
                long n;
                if (t == 1) { long d = in.readLong(); n = in.readLong(); if (d < 0 || n < 0 || d + n > max) throw new IOException("hors du fichier"); a.seek(d);
                    while (n > 0) { int k = (int) Math.min(b.length, n); a.readFully(b, 0, k); o.write(b, 0, k); n -= k; } }
                else if (t == 2) { n = in.readInt() & 0xffffffffL; while (n > 0) { int k = (int) Math.min(b.length, n); in.readFully(b, 0, k); o.write(b, 0, k); n -= k; } }
                else throw new IOException("format");
            }
        } finally { a.close(); o.close(); in.close(); }
    }

    static String empreinte(File f) throws IOException {
        try {
            MessageDigest m = MessageDigest.getInstance("SHA-256"); InputStream i = new FileInputStream(f);
            try { byte[] b = new byte[65536]; int n; while ((n = i.read(b)) > 0) m.update(b, 0, n); } finally { i.close(); }
            StringBuilder s = new StringBuilder(); for (byte x : m.digest()) s.append(String.format("%02x", x)); return s.toString();
        } catch (java.security.NoSuchAlgorithmException e) { throw new IOException(e); }
    }

    /** Essai sans téléphone : java Correctif.java ANCIEN.apk CORRECTIF.sdp SORTIE.apk */
    public static void main(String[] a) throws Exception {
        FileInputStream c = new FileInputStream(a[1]); try { appliquer(new File(a[0]), c, new File(a[2])); } finally { c.close(); }
        System.out.println(empreinte(new File(a[2])));
    }
}
