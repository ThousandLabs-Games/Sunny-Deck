package com.thousandlabs.telecommande;

import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;

/** Écrit un PDF dont chaque page est une image JPEG, au fil de l'eau. Java pur. */
final class PdfImages {
    private final OutputStream o; private long n; private final List<Long> pos = new ArrayList<>(); private int pages;
    PdfImages(OutputStream o) throws IOException { this.o = o; e("%PDF-1.4\n"); pos.add(0L); pos.add(0L); }
    private void e(String s) throws IOException { e(s.getBytes("ISO-8859-1")); } private void e(byte[] b) throws IOException { o.write(b); n += b.length; }
    void page(byte[] jpeg, int l, int h) throws IOException {
        int k = 3 + pages++ * 3; pos.add(n); e(k + " 0 obj\n<</Type/XObject/Subtype/Image/Width " + l + "/Height " + h + "/ColorSpace/DeviceRGB/BitsPerComponent 8/Filter/DCTDecode/Length " + jpeg.length + ">>stream\n"); e(jpeg); e("\nendstream endobj\n");
        String c = "q 960 0 0 540 0 0 cm /I Do Q"; pos.add(n); e((k + 1) + " 0 obj\n<</Length " + c.length() + ">>stream\n" + c + "\nendstream endobj\n"); pos.add(n); e((k + 2) + " 0 obj\n<</Type/Page/Parent 2 0 R/MediaBox[0 0 960 540]/Resources<</XObject<</I " + k + " 0 R>>>>/Contents " + (k + 1) + " 0 R>>endobj\n");
    }
    void finir() throws IOException {
        pos.set(0, n); e("1 0 obj\n<</Type/Catalog/Pages 2 0 R/PageLayout/SinglePage/PageMode/FullScreen>>endobj\n"); pos.set(1, n); StringBuilder k = new StringBuilder(); for (int i = 0; i < pages; i++) k.append(5 + i * 3).append(" 0 R "); e("2 0 obj\n<</Type/Pages/Count " + pages + "/Kids[" + k + "]>>endobj\n");
        long x = n; e("xref\n0 " + (pos.size() + 1) + "\n0000000000 65535 f \n"); for (long p : pos) e(String.format(java.util.Locale.ROOT, "%010d 00000 n \n", p)); e("trailer\n<</Size " + (pos.size() + 1) + "/Root 1 0 R>>\nstartxref\n" + x + "\n%%EOF"); o.flush();
    }
}
