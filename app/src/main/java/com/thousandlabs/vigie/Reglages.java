package com.thousandlabs.vigie;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Typeface;

/** Réglages enregistrés sur le téléphone. */
final class Reglages {
    private Reglages() { }
    static SharedPreferences p(Context c) { return c.getSharedPreferences("vigie", Context.MODE_PRIVATE); }
    static boolean oui(Context c, String k) { return p(c).getBoolean(k, !(k.equals("images") || k.equals("remplir"))); }
    static int intervalle(Context c) { return Math.max(3, p(c).getInt("intervalle", 60)); }
    private static Typeface titre, texte, affiche;
    static Typeface titre(Context c) { if (titre == null) titre = Typeface.createFromAsset(c.getAssets(), "titre.ttf"); return titre; }
    static Typeface texte(Context c) { if (texte == null) texte = Typeface.createFromAsset(c.getAssets(), "texte.ttf"); return texte; }
    static Typeface affiche(Context c) { if (affiche == null) affiche = Typeface.createFromAsset(c.getAssets(), "affiche.ttf"); return affiche; }
}
