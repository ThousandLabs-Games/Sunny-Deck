package com.thousandlabs.vigie;

import android.graphics.*;

/** Dessin des widgets Log Pose et des pictogrammes météo. */
public final class Cartes {
    private Cartes() { }
    private static final int ENCRE = 0xFF14233F, PAPIER = 0xFFF6E7C4, PAPIER2 = 0xFFE3C993;

    private static Paint pinceau() { return new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG); }
    private static void texte(Canvas c, Paint q, String s, float x, float y, float t, Typeface f, int col, float max, int al) {
        q.setShader(null); q.setTypeface(f); q.setTextSize(t); float L = q.measureText(s); if (L > max && L > 0) { q.setTextSize(t * max / L); L = max; } q.setColor(col); c.drawText(s, al < 0 ? x : al == 0 ? x - L / 2 : x - L, y, q);
    }

    /** Fond commun : un hublot sur la mer, aux couleurs de l'heure. */
    static void fond(Canvas c, int w, int h, int minute, float mer) {
        int[] p = new int[7]; Decor.couleurs(minute, p); Paint q = pinceau(); float R = Math.min(w, h) * .19f; Path z = new Path(); z.addRoundRect(new RectF(0, 0, w, h), R, R, Path.Direction.CW); c.save(); c.clipPath(z);
        q.setShader(new LinearGradient(0, 0, 0, h * mer, new int[]{p[0], p[1], p[2]}, new float[]{0, .6f, 1}, Shader.TileMode.CLAMP)); c.drawRect(0, 0, w, h, q);
        float u = h / 100f; for (int i = 0; i < 3; i++) { float y0 = h * mer + (h - h * mer) * i * .3f, a = u * (1.4f + i), per = w / (4.5f - i); Path v = new Path(); for (int s = 0; s <= 90; s++) { float x = w * s / 90f, y = y0 - (float) Math.sin(2 * Math.PI * x / per + i * 1.9f) * a; if (s == 0) v.moveTo(x, y); else v.lineTo(x, y); } Path cr = new Path(v); v.lineTo(w, h); v.lineTo(0, h); v.close(); q.setShader(null); q.setColor(Decor.mix(p[3], p[4], i / 2f)); c.drawPath(v, q); q.setStyle(Paint.Style.STROKE); q.setStrokeWidth(u * (.7f + .4f * i)); q.setColor(0x8CFFFFFF); c.drawPath(cr, q); q.setStyle(Paint.Style.FILL); }
        c.restore();
    }
    static Bitmap horloge(int w, int h, int minute) { Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); Canvas c = new Canvas(b); fond(c, w, h, minute, .80f); float L = h * .40f; if (w > h * 1.6f) { c.save(); c.translate(w - L * 1.35f, h * .885f - L); Decor.dessinerBateau(c, L, 0xFF4FB4EE, Decor.nuit(minute)); c.restore(); } return b; }

    static Bitmap batterie(int w, int h, int minute, int niveau, boolean charge, String detail, Typeface titre, Typeface texte) {
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); Canvas c = new Canvas(b); Paint q = pinceau(); fond(c, w, h, minute, .74f); float u = h / 100f, m = u * 11, y = h * .74f;
        float L = u * 46, k = Math.max(0, Math.min(100, niveau)) / 100f, x0 = m, x1 = w - m - L; q.setColor(0xCCFFFFFF); for (int i = 0; i <= 10; i++) { float x = m + (w - 2 * m) * i / 10f; c.drawCircle(x, h * .90f, u * (i % 5 == 0 ? 2.2f : 1.3f), q); }
        q.setColor(0xFFFFC94A); c.drawRect(m, h * .888f, m + (w - 2 * m) * k, h * .912f, q); c.drawCircle(m + (w - 2 * m) * k, h * .90f, u * 3.4f, q);
        String n = niveau + " %"; boolean adroite = k < .5f; q.setTypeface(titre); float max = w - L - m * 2.4f; int bl = 0xFFFFFFFF, om = 0x6604133A; float tx = adroite ? w - m : m; int al = adroite ? 1 : -1;
        texte(c, q, n, tx + u, u * 40 + u, u * 35, titre, om, max, al); texte(c, q, n, tx, u * 40, u * 35, titre, bl, max, al); texte(c, q, detail, tx + u * .5f, u * 57 + u * .5f, u * 13.5f, texte, om, max, al); texte(c, q, detail, tx, u * 57, u * 13.5f, texte, bl, max, al);
        c.save(); c.translate(x0 + (x1 - x0) * k, y + u * 6 - L); Decor.dessinerBateau(c, L, 0xFF4FB4EE, Decor.nuit(minute)); c.restore(); return b;
    }

    /** Le compas : l'aiguille suit l'heure, la couronne montre la batterie. L'heure en chiffres est ajoutée par le widget. */
    static Bitmap compas(int t, int minute, int niveau, boolean charge, String temp, int code, Typeface titre, Typeface texte) {
        Bitmap b = Bitmap.createBitmap(t, t, Bitmap.Config.ARGB_8888); Canvas c = new Canvas(b); Paint q = pinceau(); float u = t / 100f, o = t / 2f; int[] p = new int[7]; Decor.couleurs(minute, p); boolean nuit = Decor.nuit(minute) > .5f;
        /* laiton */
        q.setShader(new LinearGradient(0, 0, t, t, new int[]{0xFFFFE7A3, 0xFFC98B2C, 0xFF7A4A12, 0xFFE8B653}, new float[]{0, .4f, .72f, 1}, Shader.TileMode.CLAMP)); c.drawCircle(o, o, u * 49, q); q.setShader(new LinearGradient(t, t, 0, 0, new int[]{0xFFFFDF8F, 0xFF8A5516}, null, Shader.TileMode.CLAMP)); c.drawCircle(o, o, u * 46.2f, q); q.setShader(null);
        q.setColor(0xFF0B1836); c.drawCircle(o, o, u * 44.6f, q);
        /* couronne de batterie */
        q.setStyle(Paint.Style.STROKE); q.setStrokeCap(Paint.Cap.ROUND); q.setStrokeWidth(u * 3.4f); RectF r = new RectF(o - u * 41.4f, o - u * 41.4f, o + u * 41.4f, o + u * 41.4f); q.setColor(0x33FFFFFF); c.drawArc(r, -90, 359.9f, false, q); q.setColor(niveau <= 15 && !charge ? 0xFFFF6B5E : charge ? 0xFF6FE3A5 : 0xFFFFC94A); c.drawArc(r, -90, Math.max(1, 359.9f * niveau / 100f), false, q); q.setStyle(Paint.Style.FILL);
        /* cadran : le ciel de l'heure et la mer */
        Path z = new Path(); z.addCircle(o, o, u * 38, Path.Direction.CW); c.save(); c.clipPath(z); q.setShader(new LinearGradient(0, o - u * 38, 0, o + u * 24, new int[]{p[0], p[1], p[2]}, new float[]{0, .62f, 1}, Shader.TileMode.CLAMP)); c.drawRect(0, 0, t, t, q); q.setShader(null);
        for (int i = 0; i < 2; i++) { Path v = new Path(); float y0 = o + u * (21 + i * 7); v.moveTo(0, y0); for (int s = 0; s <= 60; s++) v.lineTo(t * s / 60f, y0 - (float) Math.sin(s / 60f * Math.PI * (8 - 2 * i) + i * 2) * u * 1.3f); v.lineTo(t, t); v.lineTo(0, t); v.close(); q.setColor(Decor.mix(p[3], p[4], i * .7f)); c.drawPath(v, q); }
        q.setColor(0x2EFFFFFF); Decor.etoile(c, q, o, o, u * 36, u * 6, 0); Decor.etoile(c, q, o, o, u * 24, u * 5, 45); c.restore();
        for (int i = 0; i < 60; i++) { double a = Math.toRadians(i * 6 - 90); float l = i % 15 == 0 ? 4.6f : i % 5 == 0 ? 3.2f : 1.5f, x = (float) Math.cos(a), y = (float) Math.sin(a); q.setColor(i % 15 == 0 ? 0xFFFFC94A : 0xCCFFFFFF); q.setStrokeWidth(u * (i % 5 == 0 ? .9f : .45f)); c.drawLine(o + x * u * 37, o + y * u * 37, o + x * u * (37 - l), o + y * u * (37 - l), q); }
        /* aiguille : petite aiguille d'une montre */
        c.save(); c.translate(o, o); c.rotate((minute % 720) / 2f); Path n = new Path(); n.moveTo(-u * 2.9f, 0); n.lineTo(0, -u * 30); n.lineTo(u * 2.9f, 0); n.close(); q.setColor(0xFFE5463C); c.drawPath(n, q); n = new Path(); n.moveTo(0, -u * 30); n.lineTo(u * 2.9f, 0); n.lineTo(0, 0); n.close(); q.setColor(0xFFB02A26); c.drawPath(n, q); n = new Path(); n.moveTo(-u * 2.9f, 0); n.lineTo(0, u * 13); n.lineTo(u * 2.9f, 0); n.close(); q.setColor(0xFFF6F1E4); c.drawPath(n, q); c.restore();
        q.setColor(0xFF7A4A12); c.drawCircle(o, o, u * 3, q); q.setColor(0xFFFFD978); c.drawCircle(o, o, u * 2, q);
        /* plaque de l'heure, météo, batterie */
        q.setColor(0xC70B1836); c.drawRoundRect(new RectF(o - u * 22, o + u * 7.5f, o + u * 22, o + u * 24.5f), u * 5, u * 5, q);
        texte(c, q, niveau + " %", o, o + u * 31.8f, u * 6.6f, titre, 0xFFFFFFFF, u * 20, 0);
        /* reflet du verre */
        q.setShader(new LinearGradient(0, o - u * 38, 0, o, new int[]{0x4DFFFFFF, 0x00FFFFFF}, null, Shader.TileMode.CLAMP)); c.save(); c.clipPath(z); c.drawOval(new RectF(o - u * 30, o - u * 40, o + u * 30, o - u * 8), q); c.restore(); q.setShader(null);
        if (!temp.isEmpty()) { q.setColor(0x990B1836); c.drawRoundRect(new RectF(o - u * 13, o - u * 31, o + u * 13, o - u * 21), u * 5, u * 5, q); meteo(c, code, o - u * 7, o - u * 26, u * 3.6f, nuit); texte(c, q, temp, o + u * 5, o - u * 23.6f, u * 6.6f, titre, 0xFFFFFFFF, u * 13, 0); }
        return b;
    }

    /** jours : libellé, code, max, min. */
    static Bitmap meteo(int w, int h, int minute, String ville, String temp, String ciel, int code, String[][] jours, Typeface titre, Typeface texte) {
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); Canvas c = new Canvas(b); Paint q = pinceau(); fond(c, w, h, minute, .88f); float u = h / 100f, m = u * 11; boolean nuit = Decor.nuit(minute) > .5f, large = w > h * 1.7f && jours != null && jours.length > 0; float g = large ? w * .46f : w - m * 2; int om = 0x6604133A;
        meteo(c, code, m + u * 15, u * 32, u * 15.5f, nuit); texte(c, q, temp, m + u * 36 + u, u * 44 + u, u * 34, titre, om, g - u * 36, -1); texte(c, q, temp, m + u * 36, u * 44, u * 34, titre, 0xFFFFFFFF, g - u * 36, -1);
        for (int i = 1; i >= 0; i--) { float o = i * u * .7f; texte(c, q, ciel, m + o, u * 64 + o, u * 13, texte, i == 1 ? 0x9904133A : 0xFFFFFFFF, g, -1); texte(c, q, ville, m + o, u * 78 + o, u * 11, texte, i == 1 ? 0x9904133A : 0xFFFFFFFF, g, -1); }
        if (large) { int n = Math.min(3, jours.length); float x0 = m + g + u * 6, L = (w - m * .6f - x0) / n; q.setColor(0x3803102E); c.drawRoundRect(new RectF(x0, u * 12, w - m * .7f, u * 76), u * 9, u * 9, q); for (int i = 0; i < n; i++) { float x = x0 + L * (i + .47f); texte(c, q, jours[i][0], x, u * 26, u * 11, texte, 0xFFFFFFFF, L * .9f, 0); meteo(c, Integer.parseInt(jours[i][1]), x, u * 42, u * 9, false); texte(c, q, jours[i][2], x, u * 61, u * 11.5f, titre, 0xFFFFFFFF, L * .9f, 0); texte(c, q, jours[i][3], x, u * 72, u * 9.5f, texte, 0xCCFFFFFF, L * .9f, 0); } }
        return b;
    }

    /** Avis de recherche : papier usé, photo choisie par l'utilisateur, nom et prime. */
    static Bitmap avis(int w, int h, Bitmap photo, String nom, String prime, Typeface affiche, Typeface texte) {
        float ph = Math.min(h, w * 1.42f), pw = ph / 1.42f; int W = Math.round(pw), Ht = Math.round(ph); Bitmap b = Bitmap.createBitmap(W, Ht, Bitmap.Config.ARGB_8888); Canvas c = new Canvas(b); Paint q = pinceau(); float u = pw / 100f; java.util.Random g = new java.util.Random(5);
        Path z = new Path(); float d = u * 1.1f; int n = 34; z.moveTo(d, d); for (int i = 1; i <= n; i++) z.lineTo(d + (pw - 2 * d) * i / n, d * g.nextFloat() * 1.5f); for (int i = 1; i <= n; i++) z.lineTo(pw - d * g.nextFloat() * 1.5f, d + (ph - 2 * d) * i / n); for (int i = 1; i <= n; i++) z.lineTo(pw - d - (pw - 2 * d) * i / n, ph - d * g.nextFloat() * 1.5f); for (int i = 1; i < n; i++) z.lineTo(d * g.nextFloat() * 1.5f, ph - d - (ph - 2 * d) * i / n); z.close();
        q.setColor(PAPIER); c.drawPath(z, q); c.save(); c.clipPath(z); q.setShader(new RadialGradient(pw / 2, ph * .46f, ph * .72f, new int[]{0x00C79B55, 0x18B07F3C, 0x8C8A5A22}, new float[]{0, .62f, 1}, Shader.TileMode.CLAMP)); c.drawRect(0, 0, pw, ph, q); q.setShader(null);
        for (int i = 0; i < 90; i++) { q.setColor(0x127A4E1C); c.drawCircle(g.nextFloat() * pw, g.nextFloat() * ph, u * (.2f + g.nextFloat() * 1.3f), q); } c.restore();
        int brun = 0xFF3C2412; texte(c, q, "AVIS DE", pw / 2, u * 15, u * 11, affiche, brun, pw * .6f, 0); texte(c, q, "RECHERCHE", pw / 2, u * 29.5f, u * 17, affiche, brun, pw * .86f, 0);
        RectF f = new RectF(u * 9, u * 34, pw - u * 9, u * 104); q.setColor(brun); c.drawRect(f.left - u * 1.1f, f.top - u * 1.1f, f.right + u * 1.1f, f.bottom + u * 1.1f, q); q.setColor(PAPIER2); c.drawRect(f, q);
        if (photo != null) { float iw = photo.getWidth(), ih = photo.getHeight(), k = Math.max(f.width() / iw, f.height() / ih), sw = f.width() / k, sh = f.height() / k; float oy = (ih - sh) * .28f; c.drawBitmap(photo, new Rect((int) ((iw - sw) / 2), (int) oy, (int) ((iw + sw) / 2), (int) (oy + sh)), f, q); }
        else { q.setColor(0xFFB98F52); Decor.etoile(c, q, pw / 2, f.centerY() - u * 5, u * 21, u * 5, 0); Decor.etoile(c, q, pw / 2, f.centerY() - u * 5, u * 12, u * 4, 45); texte(c, q, "Ajoutez vos images", pw / 2, f.bottom - u * 7, u * 8, texte, brun, f.width() * .85f, 0); }
        texte(c, q, nom.toUpperCase(java.util.Locale.FRENCH), pw / 2, u * 119, u * 13, affiche, brun, pw * .84f, 0); if (!prime.isEmpty()) texte(c, q, prime, pw / 2, u * 133, u * 11, affiche, brun, pw * .84f, 0); return b;
    }

    /** Pictogramme selon le code météo (norme WMO). */
    static void meteo(Canvas c, int code, float x, float y, float s, boolean nuit) {
        if (code < 0) return; Paint q = pinceau(); boolean pluie = code >= 51 && code <= 67 || code >= 80 && code <= 82, orage = code >= 95, neige = code >= 71 && code <= 77 || code == 85 || code == 86, brume = code == 45 || code == 48, soleil = code <= 2, nuage = code >= 2;
        if (soleil || code >= 80 && code <= 82) { float ax = nuage ? x + s * .38f : x, ay = nuage ? y - s * .32f : y, ar = s * (nuage ? .46f : .56f); if (nuit) { Path l = new Path(); l.addCircle(ax, ay, ar * 1.1f, Path.Direction.CW); Path o = new Path(); o.addCircle(ax + ar * .55f, ay - ar * .35f, ar * .95f, Path.Direction.CW); l.op(o, Path.Op.DIFFERENCE); q.setColor(0xFFFFF0BE); c.drawPath(l, q); } else { q.setColor(0xFFFFC73A); c.drawCircle(ax, ay, ar, q); q.setStyle(Paint.Style.STROKE); q.setStrokeCap(Paint.Cap.ROUND); q.setStrokeWidth(s * .13f); for (int i = 0; i < 8; i++) { double a = i * Math.PI / 4; c.drawLine(ax + (float) Math.cos(a) * ar * 1.35f, ay + (float) Math.sin(a) * ar * 1.35f, ax + (float) Math.cos(a) * ar * 1.7f, ay + (float) Math.sin(a) * ar * 1.7f, q); } q.setStyle(Paint.Style.FILL); } }
        if (nuage) { int k = pluie || orage ? 0xFFC9D6EA : 0xFFFFFFFF; float oy = pluie || orage || neige ? -s * .18f : s * .1f; q.setColor(k); c.drawCircle(x - s * .42f, y + oy + s * .12f, s * .34f, q); c.drawCircle(x + s * .02f, y + oy - s * .12f, s * .47f, q); c.drawCircle(x + s * .48f, y + oy + s * .12f, s * .34f, q); c.drawRoundRect(new RectF(x - s * .76f, y + oy + s * .06f, x + s * .82f, y + oy + s * .46f), s * .2f, s * .2f, q); }
        q.setStrokeCap(Paint.Cap.ROUND); if (pluie || neige) for (int i = -1; i <= 1; i++) { float X = x + i * s * .42f, Y = y + s * .5f; if (neige) { q.setColor(0xFFFFFFFF); c.drawCircle(X, Y + s * .2f, s * .11f, q); } else { q.setColor(0xFF62C4FF); q.setStrokeWidth(s * .14f); c.drawLine(X + s * .06f, Y, X - s * .08f, Y + s * .36f, q); } }
        if (orage) { q.setColor(0xFFFFC73A); Path e = new Path(); e.moveTo(x + s * .12f, y + s * .12f); e.lineTo(x - s * .26f, y + s * .62f); e.lineTo(x, y + s * .62f); e.lineTo(x - s * .14f, y + s * 1.02f); e.lineTo(x + s * .32f, y + s * .46f); e.lineTo(x + s * .06f, y + s * .46f); e.close(); c.drawPath(e, q); }
        if (brume) { q.setColor(0xE6FFFFFF); q.setStrokeWidth(s * .11f); for (int i = 0; i < 2; i++) c.drawLine(x - s * .6f, y + s * (.68f + i * .24f), x + s * .6f, y + s * (.68f + i * .24f), q); }
    }
    static String ciel(int c) { return c == 0 ? "Ciel dégagé" : c <= 2 ? "Quelques nuages" : c == 3 ? "Couvert" : c <= 48 ? "Brume" : c <= 57 ? "Bruine" : c <= 67 ? "Pluie" : c <= 77 ? "Neige" : c <= 82 ? "Averses" : c <= 86 ? "Neige" : "Orage"; }
}
