package com.thousandlabs.telecommande;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Notes du présentateur d'un PowerPoint, une par diapositive, dans l'ordre de la présentation. Java pur. */
final class Notes {
    private Notes() {}
    private static final Pattern REL = Pattern.compile("<Relationship\\b[^>]*>"), ID = Pattern.compile("\\bId=\"([^\"]*)\""), CIBLE = Pattern.compile("\\bTarget=\"([^\"]*)\""),
            DIAPO = Pattern.compile("<p:sldId\\b[^>]*\\br:id=\"([^\"]*)\""), FORME = Pattern.compile("(?s)<p:sp>.*?</p:sp>"), PARA = Pattern.compile("(?s)<a:p>.*?</a:p>|<a:p/>"), TEXTE = Pattern.compile("(?s)<a:t(?:\\s[^>]*)?>(.*?)</a:t>|<a:br/>");

    /** null si le fichier n'a aucune note. */
    static String[] lire(File f) {
        try (ZipFile z = new ZipFile(f)) {
            String pres = txt(z, "ppt/presentation.xml"); if (pres == null) return null;
            Map<String, String> r = liens(z, "ppt/", "presentation.xml"); List<String> l = new ArrayList<>(); boolean une = false;
            Matcher m = DIAPO.matcher(pres);
            while (m.find() && l.size() < 2000) {
                String d = r.get(m.group(1)), n = ""; if (d == null) { l.add(""); continue; }
                int c = d.lastIndexOf('/') + 1;
                for (String x : liens(z, d.substring(0, c), d.substring(c)).values()) if (x.contains("notesSlides/")) { n = texte(txt(z, x)); break; }
                if (!n.isEmpty()) une = true; l.add(n);
            }
            return une ? l.toArray(new String[0]) : null;
        } catch (Throwable e) { return null; }
    }
    private static Map<String, String> liens(ZipFile z, String dossier, String nom) throws java.io.IOException {
        Map<String, String> r = new HashMap<>(); String s = txt(z, dossier + "_rels/" + nom + ".rels"); if (s == null) return r;
        Matcher m = REL.matcher(s);
        while (m.find()) { Matcher i = ID.matcher(m.group()), t = CIBLE.matcher(m.group()); if (i.find() && t.find()) r.put(i.group(1), chemin(dossier, t.group(1))); }
        return r;
    }
    static String chemin(String dossier, String cible) {
        String p = cible.startsWith("/") ? cible.substring(1) : dossier + cible; List<String> l = new ArrayList<>();
        for (String x : p.split("/")) { if (x.equals("..")) { if (!l.isEmpty()) l.remove(l.size() - 1); } else if (!x.isEmpty() && !x.equals(".")) l.add(x); }
        StringBuilder b = new StringBuilder(); for (String x : l) b.append(b.length() > 0 ? "/" : "").append(x); return b.toString();
    }
    /** Texte de la zone « notes » (placeholder body) seulement : ni l'image de la diapo, ni son numéro. */
    static String texte(String xml) {
        if (xml == null) return ""; StringBuilder b = new StringBuilder(); Matcher f = FORME.matcher(xml);
        while (f.find()) {
            String s = f.group(); if (!s.contains("type=\"body\"")) continue; Matcher p = PARA.matcher(s);
            while (p.find()) { StringBuilder q = new StringBuilder(); Matcher t = TEXTE.matcher(p.group()); while (t.find()) q.append(t.group(1) == null ? "\n" : t.group(1)); if (b.length() > 0) b.append('\n'); b.append(q); }
        }
        String r = entites(b.toString()).trim(); return r.length() > 4000 ? r.substring(0, 4000) + "…" : r;
    }
    private static String entites(String s) {
        Matcher m = Pattern.compile("&(#x[0-9a-fA-F]+|#[0-9]+|amp|lt|gt|quot|apos);").matcher(s); StringBuffer b = new StringBuffer();
        while (m.find()) { String e = m.group(1), r; try { r = e.startsWith("#x") ? new String(Character.toChars(Integer.parseInt(e.substring(2), 16))) : e.startsWith("#") ? new String(Character.toChars(Integer.parseInt(e.substring(1)))) : e.equals("amp") ? "&" : e.equals("lt") ? "<" : e.equals("gt") ? ">" : e.equals("quot") ? "\"" : "'"; } catch (Exception x) { r = ""; } m.appendReplacement(b, Matcher.quoteReplacement(r)); }
        m.appendTail(b); return b.toString();
    }
    private static String txt(ZipFile z, String nom) throws java.io.IOException {
        ZipEntry e = z.getEntry(nom); if (e == null || e.getSize() > 8 << 20) return null;
        try (InputStream i = z.getInputStream(e)) { ByteArrayOutputStream o = new ByteArrayOutputStream(); byte[] b = new byte[8192]; int n, t = 0; while ((n = i.read(b)) > 0 && (t += n) <= 8 << 20) o.write(b, 0, n); return o.toString("UTF-8"); }
    }
}
