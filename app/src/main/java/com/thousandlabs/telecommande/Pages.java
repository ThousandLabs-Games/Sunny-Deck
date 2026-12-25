package com.thousandlabs.telecommande;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.pdf.PdfRenderer;
import android.media.ExifInterface;
import android.os.ParcelFileDescriptor;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Un document vu comme une suite de pages à dessiner : PDF, images, archives de planches. */
abstract class Pages {
    int n; int fond(int i) { return 0xFF101124; } abstract float[] taille(int i) throws IOException; abstract void dessiner(Bitmap b, int i, Matrix m, Rect zone) throws IOException; void fermer() { }

    static Pages pdf(File f) throws IOException {
        final ParcelFileDescriptor p = ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY); final PdfRenderer r; try { r = new PdfRenderer(p); } catch (IOException | RuntimeException e) { p.close(); throw e; }
        Pages x = new Pages() {
            private final float[][] t = new float[r.getPageCount()][];
            float[] taille(int i) { if (t[i] == null) { PdfRenderer.Page g = r.openPage(i); t[i] = new float[]{g.getWidth(), g.getHeight()}; g.close(); } return t[i]; }
            void dessiner(Bitmap b, int i, Matrix m, Rect zone) { PdfRenderer.Page g = r.openPage(i); try { g.render(b, zone, m, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY); } finally { g.close(); } }
            void fermer() { r.close(); }
        };
        x.n = r.getPageCount(); if (x.n == 0) { x.fermer(); throw new IOException("vide"); } return x;
    }
    static Pages image(final File f) throws IOException { Pages p = new Images() { InputStream ouvrir(int i) throws IOException { return new FileInputStream(f); } }; p.n = 1; p.taille(0); return p; }
    static Pages archive(File f) throws IOException {
        final ZipFile z = new ZipFile(f); final List<ZipEntry> l = new ArrayList<>();
        for (Enumeration<? extends ZipEntry> e = z.entries(); e.hasMoreElements(); ) { ZipEntry x = e.nextElement(); String nom = x.getName().toLowerCase(Locale.ROOT); if (!x.isDirectory() && !nom.contains("__macosx") && nom.matches(".*\\.(jpe?g|png|webp|gif|bmp)$") && x.getSize() < 60000000 && l.size() < 4000) l.add(x); }
        if (l.isEmpty()) { z.close(); throw new IOException("aucune image"); }
        Collections.sort(l, new Comparator<ZipEntry>() { public int compare(ZipEntry a, ZipEntry b) { return naturel(a.getName(), b.getName()); } });
        Pages p = new Images() { InputStream ouvrir(int i) throws IOException { return z.getInputStream(l.get(i)); } @Override void fermer() { super.fermer(); try { z.close(); } catch (IOException e) { /* déjà fermé */ } } };
        p.n = l.size(); return p;
    }
    /** 2 avant 10. */
    static int naturel(String a, String b) {
        int i = 0, j = 0; a = a.toLowerCase(Locale.ROOT); b = b.toLowerCase(Locale.ROOT);
        while (i < a.length() && j < b.length()) {
            char c = a.charAt(i), d = b.charAt(j);
            if (c >= '0' && c <= '9' && d >= '0' && d <= '9') { int k = i, l = j; while (k < a.length() && Character.isDigit(a.charAt(k))) k++; while (l < b.length() && Character.isDigit(b.charAt(l))) l++; String x = a.substring(i, k).replaceFirst("^0+(?=.)", ""), y = b.substring(j, l).replaceFirst("^0+(?=.)", ""); int r = x.length() != y.length() ? x.length() - y.length() : x.compareTo(y); if (r != 0) return r; i = k; j = l; }
            else { if (c != d) return c - d; i++; j++; }
        }
        return (a.length() - i) - (b.length() - j);
    }

    /** Images décodées à une taille raisonnable et remises à l'endroit ; les deux dernières restent en mémoire. */
    private abstract static class Images extends Pages {
        private final Bitmap[] b = new Bitmap[2]; private final int[] q = {-1, -1}; private int tour;
        abstract InputStream ouvrir(int i) throws IOException;
        private Bitmap lire(int i) throws IOException {
            for (int k = 0; k < 2; k++) if (q[k] == i) return b[k];
            byte[] d = MainActivity.tout(ouvrir(i), 80000000); BitmapFactory.Options o = new BitmapFactory.Options(); o.inJustDecodeBounds = true; BitmapFactory.decodeByteArray(d, 0, d.length, o);
            if (o.outWidth <= 0) throw new IOException("image illisible"); o.inJustDecodeBounds = false; o.inSampleSize = 1; while (Math.max(o.outWidth, o.outHeight) / o.inSampleSize > 4096 || (long) o.outWidth * o.outHeight / o.inSampleSize / o.inSampleSize > 12000000) o.inSampleSize *= 2;
            Bitmap x = BitmapFactory.decodeByteArray(d, 0, d.length, o); if (x == null) throw new IOException("image illisible");
            int s = 1; try { s = new ExifInterface(new ByteArrayInputStream(d)).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1); } catch (Exception e) { /* pas d'indication */ }
            if (s > 1 && s < 9) { Matrix m = new Matrix(); if (s == 2 || s == 5 || s == 7) m.postScale(-1, 1); if (s == 4) m.postScale(1, -1); m.postRotate(s == 3 ? 180 : s == 6 || s == 7 ? 90 : s == 8 || s == 5 ? 270 : 0); x = Bitmap.createBitmap(x, 0, 0, x.getWidth(), x.getHeight(), m, true); }
            tour ^= 1; b[tour] = x; q[tour] = i; return x;
        }
        float[] taille(int i) throws IOException { Bitmap x = lire(i); return new float[]{x.getWidth(), x.getHeight()}; }
        void dessiner(Bitmap s, int i, Matrix m, Rect zone) throws IOException { Canvas c = new Canvas(s); c.clipRect(zone); c.drawBitmap(lire(i), m, new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG)); }
        @Override void fermer() { b[0] = b[1] = null; q[0] = q[1] = -1; }
    }

    /** Place le contenu dans un écran l x h. Rend {échelle, gauche, haut, largeur, hauteur du contenu}. */
    static float[] placer(float cl, float ch, String mode, float z, float x, float y, int l, int h) {
        float e = ("large".equals(mode) ? l / cl : Math.min(l / cl, h / ch)) * z, w = cl * e, k = ch * e;
        return new float[]{e, w > l ? -(w - l) * x : (l - w) / 2, k > h ? -(k - h) * y : (h - k) / 2, w, k};
    }
    /** Largeur et hauteur du contenu : une page, ou deux côte à côte ramenées à la même hauteur. */
    float[] contenu(int i, String mode) throws IOException { float[] a = taille(i); if (!"deux".equals(mode) || i + 1 >= n) return new float[]{a[0], a[1], 0}; float[] b = taille(i + 1); return new float[]{a[0] + a[0] * .015f + b[0] * a[1] / b[1], a[1], a[1] / b[1]}; }

    Bitmap vue(int i, String mode, float z, float x, float y, int l, int h) throws IOException {
        Bitmap s = Bitmap.createBitmap(l, h, Bitmap.Config.ARGB_8888); Canvas c = new Canvas(s); c.drawColor(fond(i)); float[] t = contenu(i, mode), p = placer(t[0], t[1], mode, z, x, y, l, h), a = taille(i);
        page(s, c, i, p[0], p[1], p[2], a, l, h); if (t[2] > 0) page(s, c, i + 1, p[0] * t[2], p[1] + a[0] * 1.015f * p[0], p[2], taille(i + 1), l, h); return s;
    }
    private void page(Bitmap s, Canvas c, int i, float e, float g, float t, float[] a, int l, int h) throws IOException {
        RectF r = new RectF(g, t, g + a[0] * e, t + a[1] * e); Rect z = new Rect(); r.round(z); if (!z.intersect(0, 0, l, h)) return; Paint f = new Paint(); f.setColor(Color.WHITE); c.drawRect(z, f);
        Matrix m = new Matrix(); m.setScale(e, e); m.postTranslate(g, t); dessiner(s, i, m, z);
    }
}
