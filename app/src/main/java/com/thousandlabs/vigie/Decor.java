package com.thousandlabs.vigie;

import android.graphics.*;
import java.util.Random;

/**
 * Dessine la scène de la Vigie. Tout ce qui est lourd (ciel, nuages, vagues, îles, bateau) est préparé une fois
 * dans des images ; à chaque instant, on ne fait que les déplacer. C'est ce qui garde l'affichage fluide.
 * Aucune dépendance à Android autre que android.graphics : le rendu peut donc être testé sur un ordinateur.
 */
public final class Decor {
    /** Ce qui est affiché. */
    public static final class Etat {
        public String heure = "", date = "", batterie = "", detail = "", meteo = "", ville = "", titre = "";
        public int niveau = 50, meteoCode = -1;
        public boolean charge, musique, montrerMusique, sombre;
        public Bitmap image, imageAvant;
        public float fondu = 1f;
        public boolean remplir;
    }

    private static final int[] H = {0, 330, 400, 480, 720, 1010, 1130, 1190, 1260, 1440};
    /* haut du ciel, milieu, horizon, mer au loin, mer devant, nuage clair, nuage ombre */
    private static final int[][] C = {
        {0xFF060A20, 0xFF12234F, 0xFF2C4C86, 0xFF1C3C70, 0xFF071633, 0xFF43598F, 0xFF22376A},
        {0xFF0D1437, 0xFF2E3672, 0xFF8A5A8C, 0xFF33457F, 0xFF0D1D45, 0xFF7C6FA8, 0xFF41447F},
        {0xFF33418C, 0xFFDB7683, 0xFFFFCB8C, 0xFF6E6FA6, 0xFF1D2F6B, 0xFFFFD9C2, 0xFFC87F97},
        {0xFF1E86D8, 0xFF6CC3F0, 0xFFE4F6F4, 0xFF38A5CF, 0xFF0B4C93, 0xFFFFFFFF, 0xFFA9D3EC},
        {0xFF0F74D1, 0xFF4FB4EE, 0xFFD3F3F8, 0xFF24A1CF, 0xFF07458D, 0xFFFFFFFF, 0xFF9FCEEB},
        {0xFF1B74C6, 0xFF7CC0E4, 0xFFFFEBC2, 0xFF3C9BC0, 0xFF0C4482, 0xFFFFFDF2, 0xFFB6CBDD},
        {0xFF2E2A72, 0xFFDC5A68, 0xFFFFBE5E, 0xFF8A5480, 0xFF1C2258, 0xFFFFC9A0, 0xFFB65A7C},
        {0xFF141B4B, 0xFF573D7E, 0xFFD7727A, 0xFF40427A, 0xFF0E1A46, 0xFF8E6A9B, 0xFF453F78},
        {0xFF080D28, 0xFF1A2A5C, 0xFF3A5A92, 0xFF213F75, 0xFF081838, 0xFF4C6296, 0xFF263B70},
        {0xFF060A20, 0xFF12234F, 0xFF2C4C86, 0xFF1C3C70, 0xFF071633, 0xFF43598F, 0xFF22376A}};

    public final int w, h, minute;
    private final boolean large;
    private final float u, horizon;
    private final int[] pal = new int[7];
    private final float nuit;
    private Bitmap ciel, nuageA, nuageB, bateau, depart, arrivee;
    private final Bitmap[] vagues = new Bitmap[4];
    private final float[] vagueY = new float[4];
    private final Typeface titre, texte;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint img = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final RectF r = new RectF();
    private final Rect src = new Rect();
    private final float[] etoiles;
    /** Zones tactiles : précédent, lecture, suivant. */
    public final RectF[] boutons = {new RectF(), new RectF(), new RectF()};

    public Decor(int w, int h, int minute, Typeface titre, Typeface texte) {
        this.w = Math.max(64, w); this.h = Math.max(64, h); this.minute = minute; this.titre = titre; this.texte = texte;
        large = this.w > this.h;
        u = Math.min(this.w, this.h) / 100f;
        horizon = this.h * (large ? .66f : .68f);
        couleurs(minute, pal);
        nuit = nuit(minute);
        Random g = new Random(7);
        etoiles = new float[24 * 3];
        for (int i = 0; i < 24; i++) { etoiles[i * 3] = g.nextFloat() * this.w; etoiles[i * 3 + 1] = g.nextFloat() * horizon * .7f; etoiles[i * 3 + 2] = g.nextFloat() * 6.28f; }
        preparer();
    }

    static void couleurs(int m, int[] out) {
        int i = 0; while (i < H.length - 2 && m >= H[i + 1]) i++;
        float k = (m - H[i]) / (float) (H[i + 1] - H[i]);
        for (int c = 0; c < 7; c++) out[c] = mix(C[i][c], C[i + 1][c], k);
    }
    static float nuit(int m) { return m < 330 || m > 1230 ? 1 : m < 440 ? 1 - (m - 330) / 110f : m > 1120 ? (m - 1120) / 110f : 0; }
    static int mix(int a, int b, float k) {
        k = Math.max(0, Math.min(1, k)); int o = 0;
        for (int s = 0; s < 32; s += 8) { int x = a >>> s & 255, y = b >>> s & 255; o |= (int) (x + (y - x) * k + .5f) << s; }
        return o;
    }
    static int alpha(int c, float a) { return (c & 0xFFFFFF) | (int) (Math.max(0, Math.min(1, a)) * 255) << 24; }
    static Shader degrade(float y0, float y1, int... c) { return new LinearGradient(0, y0, 0, y1, c, null, Shader.TileMode.CLAMP); }

    /* ---------- Préparation ---------- */
    private void preparer() {
        /* ciel, astre, lueur, étoiles fixes */
        ciel = Bitmap.createBitmap(w, (int) horizon + 2, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(ciel); Paint q = new Paint(Paint.ANTI_ALIAS_FLAG);
        q.setShader(new LinearGradient(0, 0, 0, horizon, new int[]{pal[0], pal[1], pal[2]}, new float[]{0, .62f, 1}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, horizon + 2, q); q.setShader(null);
        if (nuit > .05f) { Random g = new Random(3); for (int i = 0; i < 170; i++) { float y = g.nextFloat(); q.setColor(alpha(0xFFEAF1FF, nuit * (1 - y) * (.25f + g.nextFloat() * .6f))); c.drawCircle(g.nextFloat() * w, y * horizon * .95f, u * (.1f + g.nextFloat() * .16f), q); } }
        boolean jour = minute > 375 && minute < 1165;
        float k = jour ? (minute - 375) / 790f : ((minute + 1440 - 1165) % 1440) / 650f;
        float mont = (float) Math.sin(Math.min(1, k) * Math.PI), ax = large ? w * (.56f + .20f * k) : w * (.20f + .62f * k), ay = horizon * (jour ? .98f - (large ? .74f : .50f) * mont : .70f - (large ? .46f : .20f) * mont), ar = u * (jour ? 6.5f : 5.2f);
        q.setShader(new RadialGradient(ax, ay, ar * 6, new int[]{alpha(jour ? 0xFFFFF3C4 : 0xFFBFD2FF, jour ? .75f : .32f), alpha(jour ? 0xFFFFDFA0 : 0xFFBFD2FF, jour ? .22f : .10f), 0x00FFFFFF & (jour ? 0xFFDFA0 : 0xBFD2FF)}, new float[]{0, .4f, 1}, Shader.TileMode.CLAMP));
        c.drawCircle(ax, ay, ar * 6, q); q.setShader(null);
        q.setColor(jour ? 0xFFFFF8DE : 0xFFF1F4FF); c.drawCircle(ax, ay, ar, q);
        if (!jour) { q.setColor(0x268FA6D8); c.drawCircle(ax - ar * .3f, ay - ar * .2f, ar * .26f, q); c.drawCircle(ax + ar * .35f, ay + ar * .3f, ar * .18f, q); c.drawCircle(ax + ar * .1f, ay - ar * .55f, ar * .12f, q); }
        nuageA = nuage(u * 74, 11, 1f); nuageB = nuage(u * 46, 23, .82f);
        /* vagues : bandes qui se raccordent sur les côtés */
        float bas = h - horizon;
        for (int i = 0; i < 4; i++) {
            float f = i / 3f, amp = u * (.7f + 1.5f * f); vagueY[i] = horizon - u * .4f + bas * (i == 0 ? 0 : i == 1 ? .17f : i == 2 ? .42f : .72f);
            vagues[i] = vague(i, amp, h - vagueY[i] + u * 4, mix(pal[3], pal[4], f), mix(pal[3], pal[4], Math.min(1, f + .45f)));
        }
        bateau = bateau((int) (u * (large ? 30 : 34)));
        lueur = new LinearGradient(w * .98f, 0, w * .56f, 0, new int[]{0x66FFF0B8, 0x00FFF0B8}, null, Shader.TileMode.CLAMP);
        voile = large ? new LinearGradient(0, 0, w * .5f, 0, new int[]{alpha(pal[0], .50f), alpha(pal[0], 0)}, null, Shader.TileMode.CLAMP) : degrade(0, h * .36f, alpha(pal[0], .55f), alpha(pal[0], 0));
        depart = ile((int) (u * 30), false); arrivee = ile((int) (u * 40), true);
    }

    private Bitmap nuage(float L, long graine, float op) {
        int bw = (int) L, bh = (int) (L * .46f); Bitmap b = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888); Canvas c = new Canvas(b); Paint q = new Paint(Paint.ANTI_ALIAS_FLAG); Random g = new Random(graine);
        int n = 9; float base = bh * .93f; float[] X = new float[n], Y = new float[n], R = new float[n];
        for (int i = 0; i < n; i++) { float t = (i + .5f) / n, env = (float) Math.sin(t * Math.PI); R[i] = bh * (.12f + .27f * env * (.75f + .5f * g.nextFloat())); X[i] = bw * (.12f + .76f * t); Y[i] = Math.max(R[i] + 1, base - R[i] * (1 + .75f * env * g.nextFloat())); }
        c.clipRect(0, 0, bw, base);
        /* ombre d'ensemble, puis volumes clairs : le même dégradé partout, donc pas de bulles visibles */
        q.setShader(degrade(0, base, mix(pal[5], pal[6], .45f), pal[6])); for (int i = 0; i < n; i++) c.drawCircle(X[i], Y[i], R[i], q);
        q.setShader(degrade(0, base * .97f, pal[5], mix(pal[5], pal[6], .85f))); for (int i = 0; i < n; i++) c.drawCircle(X[i] - R[i] * .1f, Y[i] - R[i] * .13f, R[i] * .9f, q);
        return b;
    }

    private Bitmap vague(int i, float amp, float ht, int haut, int bas) {
        int per = Math.round(w / (i == 0 ? 7f : i == 1 ? 5f : i == 2 ? 3.4f : 2.3f) * (large ? .62f : 1.05f)), n = Math.max(1, Math.round(w * .5f / per)), bw = per * n * 2, bh = (int) ht + 1;
        Bitmap b = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888); Canvas c = new Canvas(b); Paint q = new Paint(Paint.ANTI_ALIAS_FLAG);
        float y0 = amp * 1.7f; Path crete = new Path(), corps = new Path(); int pas = 48 * n * 2;
        for (int s = 0; s <= pas; s++) { float x = bw * s / (float) pas, y = y0 - onde(x, per, bw) * amp; if (s == 0) { crete.moveTo(x, y); corps.moveTo(x, y); } else { crete.lineTo(x, y); corps.lineTo(x, y); } }
        corps.lineTo(bw, bh); corps.lineTo(0, bh); corps.close();
        q.setShader(degrade(0, Math.min(bh, u * (16 + 14 * i)), haut, bas)); c.drawPath(corps, q); q.setShader(null);
        /* reflets sous la crête, puis écume */
        q.setStyle(Paint.Style.STROKE); q.setStrokeCap(Paint.Cap.ROUND);
        Random g = new Random(40 + i); int traits = i == 0 ? 0 : 5 * n;
        for (int t = 0; t < traits; t++) { float x = g.nextFloat() * bw, y = y0 + amp * (1.6f + g.nextFloat() * (3 + 2 * i)), L = per * (.05f + .09f * g.nextFloat()); q.setStrokeWidth(u * (.14f + .12f * i)); q.setColor(alpha(mix(haut, 0xFFFFFFFF, .5f), .34f)); for (int d = -1; d <= 1; d++) { r.set(x - L + d * bw, y - amp * .3f, x + L + d * bw, y + amp * .3f); c.drawArc(r, 200, 140, false, q); } }
        q.setColor(alpha(mix(haut, 0xFFFFFFFF, .82f - nuit * .4f), .92f)); q.setStrokeWidth(u * (.18f + .22f * i)); c.drawPath(crete, q);
        q.setStyle(Paint.Style.FILL); return b;
    }
    private static float onde(float x, float per, float bw) { double a = 2 * Math.PI * x / per; double s = Math.sin(a); return (float) (.62 * (2 * Math.pow((s + 1) / 2, 1.7) - 1) + .28 * Math.sin(2 * Math.PI * 2 * x / bw + 1) ); }

    private Bitmap ile(int L, boolean phare) {
        int bh = (int) (L * .86f); Bitmap b = Bitmap.createBitmap(L, bh, Bitmap.Config.ARGB_8888); Canvas c = new Canvas(b); Paint q = new Paint(Paint.ANTI_ALIAS_FLAG); float s = L / 100f, B = bh;
        float ob = .15f + .55f * nuit; int ombre = mix(pal[1], 0xFF0A1438, .5f), roche = mix(0xFF7C6A5C, ombre, ob), roche2 = mix(0xFF4F463F, ombre, ob), vert = mix(0xFF4FA35A, ombre, ob), vert2 = mix(0xFF27704A, ombre, ob), sable = mix(0xFFF2D8A0, ombre, ob);
        q.setColor(sable); r.set(2 * s, B - 11 * s, 98 * s, B + 12 * s); c.drawOval(r, q);
        if (phare) {
            Path m = new Path(); m.moveTo(12 * s, B - 4 * s); m.cubicTo(18 * s, B - 30 * s, 24 * s, B - 46 * s, 34 * s, B - 52 * s); m.cubicTo(42 * s, B - 56 * s, 46 * s, B - 40 * s, 54 * s, B - 38 * s); m.cubicTo(66 * s, B - 36 * s, 74 * s, B - 20 * s, 84 * s, B - 4 * s); m.close();
            q.setShader(degrade(B - 54 * s, B, vert, vert2)); c.drawPath(m, q); q.setShader(null);
            Path f = new Path(); f.moveTo(34 * s, B - 52 * s); f.cubicTo(44 * s, B - 56 * s, 46 * s, B - 40 * s, 54 * s, B - 38 * s); f.cubicTo(50 * s, B - 26 * s, 60 * s, B - 16 * s, 56 * s, B - 4 * s); f.lineTo(38 * s, B - 4 * s); f.cubicTo(44 * s, B - 22 * s, 32 * s, B - 34 * s, 34 * s, B - 52 * s); f.close(); q.setColor(alpha(roche2, .6f)); c.drawPath(f, q);
            /* phare */
            Path t = new Path(); t.moveTo(67 * s, B - 6 * s); t.lineTo(69.5f * s, B - 52 * s); t.lineTo(78.5f * s, B - 52 * s); t.lineTo(81 * s, B - 6 * s); t.close(); q.setColor(mix(0xFFF7F3EA, ombre, ob * .8f)); c.drawPath(t, q);
            c.save(); c.clipPath(t); q.setColor(mix(0xFFD8433B, ombre, ob * .8f)); c.drawRect(60 * s, B - 44 * s, 90 * s, B - 34 * s, q); c.drawRect(60 * s, B - 24 * s, 90 * s, B - 14 * s, q); q.setColor(0x22000000); c.drawRect(75 * s, 0, 90 * s, B, q); c.restore();
            q.setColor(roche2); c.drawRect(67 * s, B - 54 * s, 81 * s, B - 51.500f * s, q); q.setColor(mix(0xFFFFE28A, 0xFFFFF6CF, nuit)); c.drawRect(70.5f * s, B - 62 * s, 77.5f * s, B - 54 * s, q);
            Path d = new Path(); d.moveTo(68 * s, B - 62 * s); d.lineTo(74 * s, B - 70 * s); d.lineTo(80 * s, B - 62 * s); d.close(); q.setColor(mix(0xFFB5322E, ombre, ob * .8f)); c.drawPath(d, q);
        } else {
            q.setColor(roche); r.set(16 * s, B - 24 * s, 60 * s, B + 14 * s); c.drawOval(r, q); q.setColor(vert); r.set(20 * s, B - 27 * s, 56 * s, B - 6 * s); c.drawOval(r, q);
        }
        palmier(c, q, phare ? 22 * s : 66 * s, B - 6 * s, s * (phare ? .62f : 1f), vert, vert2, roche2, 1); if (!phare) palmier(c, q, 78 * s, B - 5 * s, s * .72f, vert, vert2, roche2, -1);
        return b;
    }
    private void palmier(Canvas c, Paint q, float x, float y, float s, int v, int v2, int tronc, int sens) {
        Path t = new Path(); t.moveTo(x - 2 * s, y); t.quadTo(x + 1 * s, y - 20 * s, x + sens * 9 * s, y - 38 * s); t.lineTo(x + sens * 9 * s + 2.4f * s, y - 37 * s); t.quadTo(x + 5 * s, y - 18 * s, x + 2.6f * s, y); t.close(); q.setColor(tronc); c.drawPath(t, q);
        float cx = x + sens * 10 * s, cy = y - 38 * s; for (int i = 0; i < 7; i++) { double a = Math.PI * (1.0 + i / 6.0 * 1.0) ; float ex = cx + (float) Math.cos(a) * 20 * s, ey = cy + (float) Math.sin(a) * 9 * s + (Math.abs(i - 3) * 3.4f) * s; Path f = new Path(); f.moveTo(cx, cy); f.quadTo((cx + ex) / 2, Math.min(cy, ey) - 9 * s, ex, ey); f.quadTo((cx + ex) / 2, Math.min(cy, ey) - 2 * s, cx, cy + 2 * s); f.close(); q.setColor(i % 2 == 0 ? v : v2); c.drawPath(f, q); }
    }

    /** Une caravelle d'invention : coque en bois, trois voiles, une étoile des vents sur la grand-voile. */
    private Bitmap bateau(int L) {
        int bh = (int) (L * 1.02f); Bitmap b = Bitmap.createBitmap(L, bh, Bitmap.Config.ARGB_8888); dessinerBateau(new Canvas(b), L, pal[1], nuit); return b;
    }
    static void dessinerBateau(Canvas c, float L, int ambiance, float nuit) {
        Paint q = new Paint(Paint.ANTI_ALIAS_FLAG); float s = L / 100f, ob = .06f + .42f * nuit; int om = mix(ambiance, 0xFF0A1438, .5f), bois = mix(0xFFB4692F, om, ob), bois2 = mix(0xFF6E3719, om, ob), or = mix(0xFFFFC94A, om, ob * .7f), toile = mix(0xFFFFFAEC, om, ob * .8f), toile2 = mix(0xFFD9C9A8, om, ob), mat = mix(0xFF7A4522, om, ob), rouge = mix(0xFFD9413A, om, ob * .8f);
        RectF r = new RectF();
        q.setColor(mat); c.drawRect(46.6f * s, 10 * s, 49.4f * s, 76 * s, q); c.drawRect(23 * s, 26 * s, 25.2f * s, 72 * s, q); q.setStyle(Paint.Style.STROKE); q.setStrokeWidth(2 * s); c.drawLine(78 * s, 68 * s, 97 * s, 55 * s, q);
        q.setStrokeWidth(.5f * s); q.setColor(alpha(mat, .8f)); c.drawLine(48 * s, 12 * s, 96 * s, 56 * s, q); c.drawLine(48 * s, 12 * s, 24 * s, 27 * s, q); c.drawLine(24 * s, 27 * s, 9 * s, 66 * s, q); q.setStyle(Paint.Style.FILL);
        /* foc */
        Path f = new Path(); f.moveTo(56 * s, 26 * s); f.quadTo(78 * s, 38 * s, 93 * s, 56.5f * s); f.quadTo(76 * s, 62 * s, 60 * s, 61 * s); f.quadTo(66 * s, 44 * s, 56 * s, 26 * s); f.close(); q.setShader(degrade(26 * s, 62 * s, toile, toile2)); c.drawPath(f, q);
        /* grand-voile et hunier */
        Path g = new Path(); g.moveTo(34 * s, 33 * s); g.lineTo(62 * s, 33 * s); g.cubicTo(73 * s, 44 * s, 72 * s, 56 * s, 65 * s, 65 * s); g.quadTo(48 * s, 60 * s, 32 * s, 65 * s); g.cubicTo(41 * s, 54 * s, 41 * s, 44 * s, 34 * s, 33 * s); g.close(); q.setShader(new LinearGradient(34 * s, 0, 71 * s, 0, new int[]{toile2, toile, toile, mix(toile, toile2, .5f)}, new float[]{0, .3f, .75f, 1}, Shader.TileMode.CLAMP)); c.drawPath(g, q);
        Path h = new Path(); h.moveTo(38 * s, 17 * s); h.lineTo(58 * s, 17 * s); h.quadTo(66 * s, 24 * s, 62 * s, 30.500f * s); h.quadTo(48 * s, 28 * s, 35 * s, 30.5f * s); h.quadTo(42 * s, 24 * s, 38 * s, 17 * s); h.close(); c.drawPath(h, q);
        /* voile arrière */
        Path a = new Path(); a.moveTo(24 * s, 30 * s); a.quadTo(33 * s, 46 * s, 30 * s, 62 * s); a.quadTo(18 * s, 60 * s, 8 * s, 64 * s); a.quadTo(20 * s, 48 * s, 24 * s, 30 * s); a.close(); q.setShader(degrade(30 * s, 64 * s, toile, toile2)); c.drawPath(a, q); q.setShader(null);
        q.setColor(mat); c.drawRect(36 * s, 15.6f * s, 60 * s, 17.4f * s, q); c.drawRect(32.5f * s, 31.4f * s, 64 * s, 33.4f * s, q);
        /* étoile des vents */
        float ex = 54 * s, ey = 48.500f * s; q.setColor(rouge); etoile(c, q, ex, ey, 10.5f * s, 2.6f * s, 0); q.setColor(mix(rouge, 0xFF000000, .18f)); etoile(c, q, ex, ey, 5.8f * s, 2 * s, 45); q.setColor(or); c.drawCircle(ex, ey, 1.9f * s, q);
        /* vigie */
        q.setColor(bois2); r.set(43.2f * s, 7.5f * s, 52.8f * s, 13.5f * s); c.drawRoundRect(r, 1.5f * s, 1.5f * s, q); q.setColor(or); c.drawRect(42.6f * s, 7 * s, 53.4f * s, 8.4f * s, q);
        /* pavillons */
        q.setColor(rouge); Path v = new Path(); v.moveTo(48 * s, 0); v.quadTo(41 * s, 3 * s, 35 * s, 1.2f * s); v.quadTo(38 * s, 3.400f * s, 34.500f * s, 6 * s); v.quadTo(42 * s, 6.500f * s, 48 * s, 5 * s); v.close(); c.drawPath(v, q); q.setColor(mat); c.drawRect(47.6f * s, 0, 48.6f * s, 9 * s, q);
        /* coque */
        Path k = new Path(); k.moveTo(4 * s, 60 * s); k.lineTo(26 * s, 62 * s); k.lineTo(29 * s, 70 * s); k.lineTo(70 * s, 70 * s); k.quadTo(80 * s, 69 * s, 90 * s, 62 * s); k.cubicTo(88 * s, 80 * s, 80 * s, 95 * s, 66 * s, 98 * s); k.lineTo(26 * s, 98 * s); k.cubicTo(12 * s, 96 * s, 8 * s, 78 * s, 4 * s, 60 * s); k.close();
        q.setShader(degrade(60 * s, 98 * s, bois, bois2)); c.drawPath(k, q); q.setShader(null); c.save(); c.clipPath(k); q.setStyle(Paint.Style.STROKE); q.setStrokeWidth(.7f * s); q.setColor(alpha(bois2, .7f));
        for (int i = 0; i < 4; i++) { Path l = new Path(); float y = (79 + i * 5) * s; l.moveTo(0, y - 3 * s); l.quadTo(48 * s, y + 3 * s, 96 * s, y - 6 * s); c.drawPath(l, q); }
        q.setStrokeWidth(2.6f * s); q.setColor(or); Path o = new Path(); o.moveTo(0, 71 * s); o.quadTo(48 * s, 78 * s, 98 * s, 66 * s); c.drawPath(o, q); q.setStyle(Paint.Style.FILL); c.restore();
        for (int i = 0; i < 4; i++) { q.setColor(bois2); c.drawCircle((30 + i * 11) * s, 81.5f * s, 2.7f * s, q); q.setColor(mix(0xFF2A1610, 0xFFFFD877, nuit)); c.drawCircle((30 + i * 11) * s, 81.5f * s, 1.8f * s, q); }
        q.setColor(mix(0xFF9ADCF2, 0xFFFFD877, nuit)); r.set(11 * s, 64.500f * s, 15 * s, 69 * s); c.drawRoundRect(r, s, s, q); r.set(18 * s, 65 * s, 22 * s, 69.500f * s); c.drawRoundRect(r, s, s, q); q.setColor(or); c.drawCircle(91 * s, 61.5f * s, 2.2f * s, q);
    }
    static void etoile(Canvas c, Paint q, float x, float y, float R, float in, float rot) {
        Path t = new Path(); for (int i = 0; i < 8; i++) { double a = Math.toRadians(rot + i * 45 - 90); float d = i % 2 == 0 ? R : in; float px = x + (float) Math.cos(a) * d, py = y + (float) Math.sin(a) * d; if (i == 0) t.moveTo(px, py); else t.lineTo(px, py); } t.close(); c.drawPath(t, q);
    }

    /* ---------- Affichage ---------- */
    public void dessiner(Canvas c, float t, Etat e) {
        c.drawBitmap(ciel, 0, 0, img);
        if (nuit > .3f) for (int i = 0; i < etoiles.length; i += 3) { p.setColor(alpha(0xFFFFFFFF, nuit * (.35f + .5f * (float) Math.sin(t * 1.3f + etoiles[i + 2])))); c.drawCircle(etoiles[i], etoiles[i + 1], u * .26f, p); }
        boolean image = e.image != null;
        if (!image) { nuage(c, nuageA, t * u * .55f, horizon - nuageA.getHeight() * 1.02f, .1f); nuage(c, nuageB, t * u * .9f, horizon * .30f, .65f); nuage(c, nuageB, t * u * .75f, horizon * .56f, .3f); }
        else { nuage(c, nuageB, t * u * .75f, horizon * .56f, .3f); }
        p.setShader(voile); p.setAlpha(255); if (large) c.drawRect(0, 0, w * .5f, horizon, p); else c.drawRect(0, 0, w, h * .36f, p); p.setShader(null);
        /* route : du port de départ au phare */
        float iy = vagueY[1] + u * 1.2f, x0 = w * .02f, x1 = w * .98f;
        c.drawBitmap(depart, x0 - depart.getWidth() * .28f, iy - depart.getHeight(), img);
        c.drawBitmap(arrivee, x1 - arrivee.getWidth() * .74f, iy - arrivee.getHeight(), img);
        if (nuit > .25f) { float px = x1 + arrivee.getWidth() * .0f, py = iy - arrivee.getHeight() * .77f, a = .22f * nuit; p.setShader(null); float dir = (float) Math.sin(t * .5f); p.setShader(lueur); p.setAlpha((int) (255 * nuit * (.5f + .5f * Math.abs(dir)))); Path f = faisceau; f.reset(); f.moveTo(px, py); f.lineTo(px - w * .42f, py - u * (12 + 16 * dir)); f.lineTo(px - w * .42f, py + u * (2 - 16 * dir)); f.close(); c.drawPath(f, p); p.setShader(null); }
        vague(c, 0, t); vague(c, 1, t);
        float k = Math.max(0, Math.min(100, e.niveau)) / 100f, bl = bateau.getWidth(), bx = x0 + u * 13 + (x1 - x0 - u * 31 - bl) * k, by = vagueY[2] + u * 3.4f + (float) Math.sin(t * 1.15f) * u * .7f;
        c.save(); c.translate(bx + bl / 2, by); c.rotate((float) Math.sin(t * .9f + .6f) * 2.6f); c.drawBitmap(bateau, -bl / 2, -bateau.getHeight(), img); c.restore();
        vague(c, 2, t); vague(c, 3, t);
        if (image) { zone(e); if (e.imageAvant != null && e.fondu < 1) image(c, e.imageAvant, 1 - e.fondu, e.remplir); image(c, e.image, e.fondu, e.remplir); }
        infos(c, e, image);
        if (e.sombre) { c.drawColor(0x99000008); }
    }
    private final Path faisceau = new Path();
    private Shader lueur, voile;
    private void nuage(Canvas c, Bitmap b, float dx, float y, float dep) { img.setAlpha(b == nuageA ? 245 : 220); float L = w + b.getWidth() * 1.2f, x = ((dx + dep * L) % L) - b.getWidth() * 1.1f; c.drawBitmap(b, x, y, img); img.setAlpha(255); }
    private void vague(Canvas c, int i, float t) {
        Bitmap b = vagues[i]; float v = u * (1.4f + 2.3f * i) * (i % 2 == 0 ? -1 : -1.15f), bw = b.getWidth(), x = (t * v) % bw; if (x > 0) x -= bw; float y = vagueY[i] + (float) Math.sin(t * (.7f + .12f * i) + i * 1.7f) * u * .5f * (.4f + i * .4f) - u * 1.5f;
        for (; x < w; x += bw - .5f) c.drawBitmap(b, x, y, img);
    }
    private final RectF cadre = new RectF();
    private void zone(Etat e) { float m = u * 5; if (large) cadre.set(w * .47f, m, w - m, horizon - u * 6); else cadre.set(m, h * .30f, w - m, horizon - u * 5); }
    private void image(Canvas c, Bitmap b, float a, boolean remplir) {
        float iw = b.getWidth(), ih = b.getHeight(), cw = cadre.width(), ch = cadre.height(), k = remplir ? Math.max(cw / iw, ch / ih) : Math.min(cw / iw, ch / ih); img.setAlpha((int) (255 * Math.max(0, Math.min(1, a)))); p.setShader(null);
        if (remplir) { float sw = cw / k, sh = ch / k; src.set((int) ((iw - sw) / 2), (int) ((ih - sh) / 2), (int) ((iw + sw) / 2), (int) ((ih + sh) / 2)); r.set(cadre); }
        else { src.set(0, 0, (int) iw, (int) ih); float ww = iw * k, hh = ih * k, cx = large ? cadre.right - ww / 2 : cadre.centerX(), cy = cadre.centerY(); r.set(cx - ww / 2, cy - hh / 2, cx + ww / 2, cy + hh / 2); }
        float bo = u * .9f; p.setColor(alpha(0xFF04102A, .30f * a)); c.drawRoundRect(new RectF(r.left - bo, r.top, r.right + bo, r.bottom + bo * 2), u, u, p); p.setColor(alpha(0xFFFFFAEC, a)); c.drawRoundRect(new RectF(r.left - bo, r.top - bo, r.right + bo, r.bottom + bo), u, u, p); c.drawBitmap(b, src, r, img); img.setAlpha(255);
    }
    private void texte(Canvas c, String s, float x, float y, float t, Typeface f, float a, float max) {
        if (s == null || s.isEmpty()) return; p.setShader(null); p.setTypeface(f); p.setTextSize(t); float L = p.measureText(s); if (L > max && f == titre) { t *= max / L; p.setTextSize(t); L = max; } if (L > max + 1) { while (s.length() > 2 && p.measureText(s + "…") > max) s = s.substring(0, s.length() - 1); s = s.trim() + "…"; }
        p.setColor(alpha(0xFF04133A, .42f * a)); c.drawText(s, x + t * .025f, y + t * .055f, p); p.setColor(alpha(0xFFFFFFFF, a)); c.drawText(s, x, y, p);
    }
    private void infos(Canvas c, Etat e, boolean image) {
        float m = u * (large ? 6 : 7), max = large ? (image ? w * .39f : w * .60f) : w - 2 * m, T = large ? (image ? u * 27 : u * 34) : u * 34, y = m + T * .78f;
        texte(c, e.heure, m, y, T, titre, 1, max); y += u * 8.2f; texte(c, e.date, m + u * .6f, y, u * 6.2f, texte, .96f, max); y += u * 9.5f;
        texte(c, e.batterie, m + u * .6f, y, u * 7.4f, titre, 1, max); p.setTypeface(titre); p.setTextSize(u * 7.4f); float bx = p.measureText(e.batterie); texte(c, e.detail, m + bx + u * 2.6f, y, u * 5f, texte, .92f, max - bx - u * 2);
        /* météo : à droite en paysage sans image, sous la batterie sinon */
        if (!e.meteo.isEmpty()) { if (large && !image) { p.setTypeface(titre); p.setTextSize(u * 9); float L = p.measureText(e.meteo), x = w - m - L; Cartes.meteo(c, e.meteoCode, x - u * 9.5f, m + u * 6.3f, u * 6.2f, nuit > .5f); texte(c, e.meteo, x, m + u * 9.6f, u * 9, titre, 1, w); p.setTypeface(texte); p.setTextSize(u * 4.4f); L = Math.min(p.measureText(e.ville), u * 40); texte(c, e.ville, w - m - L, m + u * 15.5f, u * 4.4f, texte, .9f, u * 40); }
            else { y += u * 8.5f; Cartes.meteo(c, e.meteoCode, m + u * 3.4f, y - u * 2.200f, u * 3.6f, nuit > .5f); texte(c, e.meteo + (e.ville.isEmpty() ? "" : "  " + e.ville), m + u * 9, y, u * 5, texte, .95f, max - u * 9); } }
        for (RectF z : boutons) z.setEmpty(); if (!e.montrerMusique) return;
        float s = u * (large ? 5.2f : 7f), by = h - m - s * .4f, gx = large ? w / 2f : w / 2f, d = s * 3.1f; p.setShader(null); p.setColor(0x4D03102E); r.set(gx - d - s * 1.5f, by - s * 1.25f, gx + d + s * 1.5f, by + s * 1.25f); c.drawRoundRect(r, s * 1.25f, s * 1.25f, p);
        for (int i = 0; i < 3; i++) { float x = gx + (i - 1) * d; boutons[i].set(x - d / 2, by - s * 1.6f, x + d / 2, by + s * 1.6f); p.setColor(0xFFFFFFFF); if (i == 1) { if (e.musique) { c.drawRect(x - s * .55f, by - s * .7f, x - s * .15f, by + s * .7f, p); c.drawRect(x + s * .15f, by - s * .7f, x + s * .55f, by + s * .7f, p); } else tri(c, x, by, s * .8f, 1); } else { int g = i == 0 ? -1 : 1; tri(c, x - g * s * .12f, by, s * .55f, g); c.drawRect(x + g * s * .5f - s * .07f, by - s * .5f, x + g * s * .5f + s * .07f, by + s * .5f, p); } }
        if (!e.titre.isEmpty()) { p.setTypeface(texte); p.setTextSize(u * 4.6f); float mx = large ? w * .5f : w - 2 * m, L = Math.min(mx, p.measureText(e.titre)); texte(c, e.titre, gx - L / 2, by - s * 1.9f, u * 4.6f, texte, .95f, mx); }
    }
    private void tri(Canvas c, float x, float y, float s, int g) { faisceau.reset(); faisceau.moveTo(x - g * s * .7f, y - s); faisceau.lineTo(x + g * s, y); faisceau.lineTo(x - g * s * .7f, y + s); faisceau.close(); c.drawPath(faisceau, p); }
    public void liberer() { for (Bitmap b : new Bitmap[]{ciel, nuageA, nuageB, bateau, depart, arrivee, vagues[0], vagues[1], vagues[2], vagues[3]}) if (b != null) b.recycle(); }
}
