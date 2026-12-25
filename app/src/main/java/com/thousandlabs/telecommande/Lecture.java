package com.thousandlabs.telecommande;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** Le même document remis en page pour un écran large : marges retirées, texte agrandi, pages coupées entre deux lignes. Rien n'est réécrit. */
final class Lecture extends Pages {
    static final int L = 1600, H = 900; interface Suivi { boolean continuer(int fait, int total); }
    private final Pages base; private final List<Decoupe.Tranche> t; private final Object verrou;
    private Lecture(Pages b, List<Decoupe.Tranche> l, Object v) { base = b; t = l; n = l.size(); verrou = v; }

    /** Une page à la fois sous [verrou], pour ne pas bloquer l'affichage en cours. */
    static Lecture preparer(Pages b, Object verrou, Suivi s) throws IOException {
        List<Decoupe.Page> l = new ArrayList<>();
        for (int i = 0; i < b.n; i++) {
            if (!s.continuer(i, b.n)) throw new IOException("arrêté"); int w, h; float[] a; int[] px;
            synchronized (verrou) { a = b.taille(i); w = a[0] > a[1] * 1.2f ? 400 : 900; h = Math.max(1, Math.min(3000, Math.round(w * a[1] / a[0]))); Bitmap m = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); m.eraseColor(-1); Matrix x = new Matrix(); x.setScale(w / a[0], h / a[1]); b.dessiner(m, i, x, new Rect(0, 0, w, h)); px = new int[w * h]; m.getPixels(px, 0, w, 0, 0, w, h); m.recycle(); }
            l.add(new Decoupe.Page(px, w, h, a[0], a[1]));
        }
        return new Lecture(b, Decoupe.decouper(l), verrou);
    }
    int origine(int i) { return t.get(Math.max(0, Math.min(n - 1, i))).page; }
    int premiere(int page) { for (int i = 0; i < n; i++) if (t.get(i).page >= page) return i; return n - 1; }
    @Override int fond(int i) { return t.get(i).fond; }
    float[] taille(int i) { return new float[]{L, H}; }
    void dessiner(Bitmap b, int i, Matrix m, Rect zone) throws IOException {
        Decoupe.Tranche q = t.get(i); Canvas c = new Canvas(b); Paint p = new Paint(); p.setColor(q.fond); c.drawRect(zone, p);
        float k = q.entiere ? 1 : .95f, e = Math.min(L * k / q.w, H * k / q.h), g = (L - q.w * e) / 2, h = q.entiere ? (H - q.h * e) / 2 : Math.min((H - q.h * e) / 2, H * .025f); Matrix x = new Matrix(); x.setScale(e, e); x.postTranslate(g - q.x * e, h - q.y * e); x.postConcat(m);
        RectF r = new RectF(q.x, q.y, q.x + q.w, q.y + q.h); x.mapRect(r); Rect z = new Rect(); r.round(z); if (!z.intersect(zone)) return; p.setColor(-1); c.drawRect(z, p); base.dessiner(b, q.page, x, z);
    }
}
