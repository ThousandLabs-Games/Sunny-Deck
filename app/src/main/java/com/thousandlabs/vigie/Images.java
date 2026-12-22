package com.thousandlabs.vigie;

import android.content.Context;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.media.ExifInterface;
import android.net.Uri;
import android.provider.OpenableColumns;
import java.io.*;
import java.util.*;

/** Copies réduites des images choisies : elles s'affichent vite et les originaux ne sont jamais modifiés. */
final class Images {
    private Images() { }
    static File dossier(Context c) { File d = new File(c.getFilesDir(), "images"); d.mkdirs(); return d; }
    static List<File> liste(Context c) {
        File[] f = dossier(c).listFiles(); List<File> l = new ArrayList<File>(); if (f != null) for (File x : f) if (x.getName().endsWith(".webp")) l.add(x);
        Collections.sort(l); return l;
    }
    /** Lit une image en ne chargeant que la taille utile. */
    static Bitmap lire(File f, int max) {
        BitmapFactory.Options o = new BitmapFactory.Options(); o.inJustDecodeBounds = true; BitmapFactory.decodeFile(f.getPath(), o);
        o.inSampleSize = 1; while (Math.max(o.outWidth, o.outHeight) / (o.inSampleSize * 2) >= max) o.inSampleSize *= 2; o.inJustDecodeBounds = false; o.inPreferredConfig = Bitmap.Config.RGB_565;
        try { return BitmapFactory.decodeFile(f.getPath(), o); } catch (OutOfMemoryError e) { return null; }
    }
    /** Reprend les images déjà importées dans l'ancien Sunny Deck, pour ne pas avoir à les choisir de nouveau. */
    static int reprendre(Context c) {
        File[] v = new File(c.getFilesDir(), "wallpapers").listFiles(); if (v == null) return 0; Arrays.sort(v); int n = 0, i = 0;
        for (File f : v) if (f.getName().endsWith(".jpg") && importer(c, Uri.fromFile(f), i++)) { f.delete(); n++; }
        return n;
    }
    static boolean importer(Context c, Uri u, int rang) {
        File tmp = new File(c.getCacheDir(), "import.tmp");
        try {
            InputStream in = c.getContentResolver().openInputStream(u); if (in == null) return false; OutputStream out = new FileOutputStream(tmp); byte[] b = new byte[65536]; int n; try { while ((n = in.read(b)) > 0) out.write(b, 0, n); } finally { in.close(); out.close(); }
            BitmapFactory.Options o = new BitmapFactory.Options(); o.inJustDecodeBounds = true; BitmapFactory.decodeFile(tmp.getPath(), o); if (o.outWidth <= 0) return false;
            o.inSampleSize = 1; while (Math.max(o.outWidth, o.outHeight) / (o.inSampleSize * 2) >= 1280) o.inSampleSize *= 2; o.inJustDecodeBounds = false; Bitmap m = BitmapFactory.decodeFile(tmp.getPath(), o); if (m == null) return false;
            float k = Math.min(1f, 1280f / Math.max(m.getWidth(), m.getHeight())); int rot = 0;
            try { int e = new ExifInterface(tmp.getPath()).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1); rot = e == 6 ? 90 : e == 3 ? 180 : e == 8 ? 270 : 0; } catch (Exception e) { rot = 0; }
            if (k < 1 || rot != 0) { Matrix x = new Matrix(); x.postScale(k, k); x.postRotate(rot); Bitmap z = Bitmap.createBitmap(m, 0, 0, m.getWidth(), m.getHeight(), x, true); if (z != m) m.recycle(); m = z; }
            String id = Long.toString(System.currentTimeMillis(), 36) + String.format(Locale.US, "%03d", rang); File f = new File(dossier(c), id + ".webp"); OutputStream w = new FileOutputStream(f); boolean ok; try { ok = m.compress(Bitmap.CompressFormat.WEBP, 86, w); } finally { w.close(); } m.recycle(); if (!ok) { f.delete(); return false; }
            Reglages.p(c).edit().putString("n_" + f.getName(), nom(c, u)).apply(); return true;
        } catch (Exception e) { return false; } catch (OutOfMemoryError e) { return false; } finally { tmp.delete(); }
    }
    private static String nom(Context c, Uri u) {
        if ("file".equals(u.getScheme())) return "Pirate";
        String s = ""; Cursor q = null; try { q = c.getContentResolver().query(u, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null); if (q != null && q.moveToFirst()) s = q.getString(0); } catch (Exception e) { s = ""; } finally { if (q != null) q.close(); }
        if (s == null) s = ""; s = s.replaceAll("\\.[A-Za-z0-9]{2,5}$", "").replaceAll("[_-]+", " ").trim();
        return s.length() > 22 || s.matches(".*\\d{4,}.*") || s.isEmpty() ? "Pirate" : s;
    }
    static void supprimer(Context c, File f) { f.delete(); Reglages.p(c).edit().remove("n_" + f.getName()).remove("p_" + f.getName()).apply(); }
}
