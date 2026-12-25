package com.thousandlabs.telecommande;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Choisit où couper les pages pour un écran 16:9, d'après leur image. Java pur, essayé sans téléphone. */
final class Decoupe {
    static final class Tranche { int page, fond; float x, y, w, h; boolean entiere; }
    /** Ce qu'on retient d'une page : fond, largeur utile et lignes de contenu {haut, bas, largeur}. */
    static final class Page {
        final float l, h; final int fond; float g, d; boolean large, vide; final List<float[]> lignes = new ArrayList<>(); final int[] encre; final float pas;
        Page(int[] px, int w, int ht, float l, float h) {
            this.l = l; this.h = h; pas = l / w; large = l > h * 1.2f; fond = fond(px, w, ht); encre = new int[ht]; int[] col = new int[w]; int[] a = new int[ht], b = new int[ht]; Arrays.fill(a, w);
            for (int y = 0; y < ht; y++) for (int x = 0; x < w; x++) { int c = px[y * w + x]; if (Math.abs((c >> 16 & 255) - (fond >> 16 & 255)) + Math.abs((c >> 8 & 255) - (fond >> 8 & 255)) + Math.abs((c & 255) - (fond & 255)) > 96) { encre[y]++; col[x]++; if (x < a[y]) a[y] = x; if (x > b[y]) b[y] = x; } }
            int g0 = 0, d0 = w - 1; while (g0 < w && col[g0] < 2) g0++; while (d0 > g0 && col[d0] < 2) d0--; vide = g0 >= w; g = g0 * pas; d = (d0 + 1) * pas;
            int deb = -1, blanc = 0; for (int y = 0; y <= ht; y++) { boolean e = y < ht && encre[y] > 0; if (e) { if (deb < 0) deb = y; blanc = 0; } else if (deb >= 0 && (++blanc >= 2 || y == ht)) { int fin = y - blanc + 1, x0 = w, x1 = 0; for (int z = deb; z < fin; z++) { x0 = Math.min(x0, a[z]); x1 = Math.max(x1, b[z]); } lignes.add(new float[]{deb * pas, fin * pas, (x1 - x0 + 1) * pas}); deb = -1; } }
            // Un numéro de page seul tout en bas ne mérite pas un écran à lui.
            int k = lignes.size(); while (k > 1 && lignes.size() - k < 2 && lignes.get(k - 1)[0] > h * .86f && lignes.get(k - 1)[1] - lignes.get(k - 1)[0] < h * .025f && lignes.get(k - 1)[2] < l * .2f) k--; if (k < lignes.size() && lignes.get(k)[0] - lignes.get(k - 1)[1] > h * .02f) while (lignes.size() > k) lignes.remove(lignes.size() - 1); if (lignes.isEmpty()) vide = true;
        }
        /** Couleur la plus fréquente au bord. */
        private static int fond(int[] px, int w, int h) { Map<Integer, int[]> m = new HashMap<>(); int[] r = null; for (int k = 0; k < 2 * (w + h); k++) { int c = k < w ? px[k] : k < 2 * w ? px[(h - 1) * w + k - w] : k < 2 * w + h ? px[(k - 2 * w) * w] : px[(k - 2 * w - h) * w + w - 1]; int q = c & 0xF0F0F0; int[] n = m.get(q); if (n == null) m.put(q, n = new int[]{0, c}); n[0]++; if (r == null || n[0] > r[0]) r = n; } return r[1] | 0xFF000000; }
    }

    static List<Tranche> decouper(List<Page> p) {
        List<Float> g = new ArrayList<>(), d = new ArrayList<>(); for (Page x : p) if (!x.large && !x.vide) { g.add(x.g / x.l); d.add(x.d / x.l); } java.util.Collections.sort(g); java.util.Collections.sort(d);
        float g0 = g.isEmpty() ? 0 : g.get(g.size() / 10), d0 = d.isEmpty() ? 1 : d.get(d.size() - 1 - d.size() / 10); List<Tranche> r = new ArrayList<>();
        for (int i = 0; i < p.size(); i++) {
            Page x = p.get(i); if (x.large) { r.add(t(i, x, 0, 0, x.l, x.h, true)); continue; } if (x.vide) continue;
            float a = Math.min(g0 * x.l, x.g), b = Math.max(d0 * x.l, x.d), min = x.l * .5f; if (b - a < min) { float m = (a + b) / 2; a = Math.max(0, m - min / 2); b = Math.min(x.l, a + min); } float w = b - a, e = w * 9 / 16;
            List<float[]> l = x.lignes; int k = 0; float y = l.get(0)[0];
            while (k < l.size()) {
                if (l.get(l.size() - 1)[1] <= y + e) { r.add(t(i, x, a, y, w, l.get(l.size() - 1)[1] - y, false)); break; }
                int dernier = -1, choix = -1; float trou = 0; for (int j = k; j < l.size() - 1 && l.get(j)[1] <= y + e; j++) { dernier = j; float v = l.get(j + 1)[0] - l.get(j)[1]; if (l.get(j)[1] >= y + e * .68f && v >= trou) { trou = v; choix = j; } }
                if (choix < 0) choix = dernier;
                if (choix >= 0) { r.add(t(i, x, a, y, w, l.get(choix)[1] - y, false)); k = choix + 1; y = l.get(k)[0]; continue; }
                // Un bloc plus haut que l'écran, tableau ou image : entier s'il reste lisible, sinon coupé là où il y a le moins d'encre.
                float bas = l.get(k)[1]; if (bas - y <= e * 1.5f) { r.add(t(i, x, a, y, w, bas - y, false)); k++; if (k < l.size()) y = l.get(k)[0]; continue; }
                int m = Math.round((y + e) / x.pas), q = m; for (int z = m; z > (y + e * .72f) / x.pas; z--) if (x.encre[Math.min(z, x.encre.length - 1)] < x.encre[Math.min(q, x.encre.length - 1)]) q = z; float c = q * x.pas; r.add(t(i, x, a, y, w, c - y, false)); y = c;
            }
        }
        if (r.isEmpty()) for (int i = 0; i < p.size(); i++) r.add(t(i, p.get(i), 0, 0, p.get(i).l, p.get(i).h, true)); return r;
    }
    private static Tranche t(int i, Page p, float x, float y, float w, float h, boolean e) { Tranche t = new Tranche(); t.page = i; t.fond = p.fond; float m = e ? 0 : Math.min(p.pas * 1.2f, 2); t.x = x; t.y = Math.max(0, y - m); t.w = w; t.h = Math.min(p.h - t.y, h + 2 * m); t.entiere = e; return t; }
}
