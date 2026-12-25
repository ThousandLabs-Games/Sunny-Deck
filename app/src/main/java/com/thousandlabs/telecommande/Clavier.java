package com.thousandlabs.telecommande;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Traduit un texte en touches de clavier Bluetooth, selon la disposition réglée sur l'écran. Java pur. */
final class Clavier {
    static final int MAJ = 2, ALTGR = 64;
    /** Clavier, souris et touches multimédias dans un seul appareil : rapports 1, 2 et 3. */
    static final byte[] DESCRIPTION = o(0x05,1,0x09,6,0xA1,1,0x85,1,0x05,7,0x19,0xE0,0x29,0xE7,0x15,0,0x25,1,0x75,1,0x95,8,0x81,2,0x75,8,0x95,1,0x81,1,0x05,7,0x19,0,0x29,0x73,0x15,0,0x25,0x73,0x75,8,0x95,6,0x81,0,0xC0,
        0x05,1,0x09,2,0xA1,1,0x85,2,0x09,1,0xA1,0,0x05,9,0x19,1,0x29,3,0x15,0,0x25,1,0x75,1,0x95,3,0x81,2,0x75,5,0x95,1,0x81,1,0x05,1,0x09,0x30,0x09,0x31,0x09,0x38,0x15,0x81,0x25,0x7F,0x75,8,0x95,3,0x81,6,0xC0,0xC0,
        0x05,0x0C,0x09,1,0xA1,1,0x85,3,0x15,0,0x26,0xFF,3,0x19,0,0x2A,0xFF,3,0x75,16,0x95,1,0x81,0,0xC0);
    private static byte[] o(int... v) { byte[] b = new byte[v.length]; for (int i = 0; i < v.length; i++) b[i] = (byte) v[i]; return b; }
    private static final Map<Character, int[]> Q = new HashMap<>(), A = new HashMap<>();
    private static void rang(Map<Character, int[]> m, String simple, String maj, int[] t) { for (int i = 0; i < t.length; i++) { if (simple.charAt(i) != '\0') m.put(simple.charAt(i), new int[]{0, t[i]}); if (maj.charAt(i) != '\0') m.put(maj.charAt(i), new int[]{MAJ, t[i]}); } }
    static {
        int[] chiffres = {30, 31, 32, 33, 34, 35, 36, 37, 38, 39, 45, 46}; for (char c = 'a'; c <= 'z'; c++) { int t = 4 + c - 'a'; Q.put(c, new int[]{0, t}); Q.put(Character.toUpperCase(c), new int[]{MAJ, t}); int z = c == 'a' ? 20 : c == 'q' ? 4 : c == 'z' ? 26 : c == 'w' ? 29 : c == 'm' ? 51 : t; A.put(c, new int[]{0, z}); A.put(Character.toUpperCase(c), new int[]{MAJ, z}); }
        rang(Q, "1234567890-=", "!@#$%^&*()_+", chiffres); rang(Q, "[]\\;'`,./", "{}|:\"~<>?", new int[]{47, 48, 49, 51, 52, 53, 54, 55, 56});
        rang(A, "&é\"'(-è_çà)=", "1234567890°+", chiffres); rang(A, "$ù*,;:!<", "£%µ?./§>", new int[]{48, 52, 50, 16, 54, 55, 56, 100});
        String alt = "~#{[|`\\^@]}"; for (int i = 0; i < alt.length(); i++) A.put(alt.charAt(i), new int[]{ALTGR, 31 + i > 39 ? 45 + (31 + i - 40) : 31 + i}); A.put('€', new int[]{ALTGR, 8});
        for (Map<Character, int[]> m : java.util.Arrays.asList(Q, A)) { m.put(' ', new int[]{0, 44}); m.put('\n', new int[]{0, 40}); m.put('\t', new int[]{0, 43}); }
    }
    /** Suite de {modificateurs, touche}. Un caractère impossible est remplacé par sa lettre sans accent, sinon ignoré. */
    static List<int[]> touches(String s, boolean azerty) {
        List<int[]> r = new ArrayList<>(); Map<Character, int[]> m = azerty ? A : Q; s = s.replace('’', '\'').replace('‘', '\'').replace('«', '"').replace('»', '"').replace("…", "...").replace('–', '-').replace('—', '-').replace('\u00a0', ' ').replace('\u202f', ' ').replace("œ", "oe").replace("Œ", "OE");
        for (char c : s.toCharArray()) {
            int[] k = m.get(c); if (k != null) { r.add(k); if (azerty && (c == '~' || c == '`')) r.add(m.get(' ')); continue; } String d = Normalizer.normalize(String.valueOf(c), Normalizer.Form.NFD); int[] b = m.get(d.charAt(0)); if (b == null) continue;
            if (azerty && d.length() > 1 && (d.charAt(1) == '\u0302' || d.charAt(1) == '\u0308')) r.add(new int[]{d.charAt(1) == '\u0308' ? MAJ : 0, 47}); r.add(b);
        }
        return r;
    }
    /** Touches nommées : {rapport, modificateurs, code}. */
    static int[] nommee(String n) {
        switch (n) {
            case "entree": return new int[]{1, 0, 40}; case "echap": return new int[]{1, 0, 41}; case "effacer": return new int[]{1, 0, 42}; case "tab": return new int[]{1, 0, 43};
            case "suivant": return new int[]{1, 0, 78}; case "precedent": return new int[]{1, 0, 75}; case "droite": return new int[]{1, 0, 79}; case "gauche": return new int[]{1, 0, 80}; case "bas": return new int[]{1, 0, 81}; case "haut": return new int[]{1, 0, 82};
            case "presenter": return new int[]{1, 0, 62}; case "plein": return new int[]{1, 0, 68}; case "noir": return new int[]{1, 0, 5}; case "applis": return new int[]{1, 4, 43}; case "demarrer": return new int[]{1, 8, 0}; case "fermer": return new int[]{1, 4, 61}; case "copier": return new int[]{1, 1, 6}; case "coller": return new int[]{1, 1, 25};
            case "retour": return new int[]{3, 0, 0x224}; case "accueil": return new int[]{3, 0, 0x223}; case "lecture": return new int[]{3, 0, 0xCD}; case "piste+": return new int[]{3, 0, 0xB5}; case "piste-": return new int[]{3, 0, 0xB6}; case "vol+": return new int[]{3, 0, 0xE9}; case "vol-": return new int[]{3, 0, 0xEA}; case "muet": return new int[]{3, 0, 0xE2};
            default: return null;
        }
    }
}
