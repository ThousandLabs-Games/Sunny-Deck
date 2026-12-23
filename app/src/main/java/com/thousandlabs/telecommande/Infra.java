package com.thousandlabs.telecommande;

import android.content.Context;
import android.hardware.ConsumerIrManager;

/** L'émetteur infrarouge. Les codes sont transformés en durées par la partie native (cpp/infra.cpp). */
final class Infra {
    static final boolean PRETE;
    static { boolean b; try { System.loadLibrary("infra"); b = true; } catch (Throwable t) { b = false; } PRETE = b; }
    private static native int[] coder(String code);
    private static native String capacites(int protocole, int modele);

    static ConsumerIrManager emetteur(Context c) { return (ConsumerIrManager) c.getSystemService(Context.CONSUMER_IR_SERVICE); }
    static boolean disponible(Context c) { try { ConsumerIrManager m = emetteur(c); return PRETE && m != null && m.hasIrEmitter(); } catch (Throwable t) { return false; } }
    static synchronized String fonctions(int p, int m) { return PRETE ? capacites(p, m) : ""; }

    /** Envoie un code. Renvoie "" si tout va bien, sinon la raison. Bloque le temps de l'émission : jamais sur le fil principal. */
    static synchronized String envoyer(Context c, String code) {
        if (!disponible(c)) return "Ce téléphone n’a pas d’émetteur infrarouge.";
        try {
            int[] v = coder(code); if (v == null || v.length < 4) return "Code illisible.";
            int f = v[0]; ConsumerIrManager m = emetteur(c); ConsumerIrManager.CarrierFrequencyRange[] g = m.getCarrierFrequencies();
            if (g != null && g.length > 0) { int pres = f; long ecart = Long.MAX_VALUE; for (ConsumerIrManager.CarrierFrequencyRange r : g) { int x = Math.max(r.getMinFrequency(), Math.min(r.getMaxFrequency(), f)); if (Math.abs((long) x - f) < ecart) { ecart = Math.abs((long) x - f); pres = x; } } f = pres; }
            int[] d = new int[v.length - 1]; System.arraycopy(v, 1, d, 0, d.length); m.transmit(f, d); return "";
        } catch (Throwable t) { android.util.Log.w("SunnyDeck", "envoi", t); return "Le téléphone a refusé d’envoyer ce signal."; }
    }
}
