package com.thousandlabs.vigie;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.media.AudioManager;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.os.BatteryManager;
import android.os.Build;
import android.os.SystemClock;
import android.view.KeyEvent;
import java.text.SimpleDateFormat;
import java.util.*;

/** Heure, batterie, musique. */
final class Infos {
    private Infos() { }
    static int minute() { Calendar c = Calendar.getInstance(); return c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE); }
    static String date() { String s = new SimpleDateFormat("EEEE d MMMM", Locale.FRENCH).format(new Date()); return s.substring(0, 1).toUpperCase(Locale.FRENCH) + s.substring(1); }
    static void batterie(Context c, Decor.Etat e) {
        Intent i = c.getApplicationContext().registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED)); if (i == null) return;
        int s = i.getIntExtra(BatteryManager.EXTRA_STATUS, 0), max = Math.max(1, i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)); e.niveau = Math.round(i.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) * 100f / max); boolean pleine = s == BatteryManager.BATTERY_STATUS_FULL || e.niveau >= 100; e.charge = s == BatteryManager.BATTERY_STATUS_CHARGING || pleine; long ms = -1;
        if (e.charge && !pleine && Build.VERSION.SDK_INT >= 28) try { Object r = BatteryManager.class.getMethod("computeChargeTimeRemaining").invoke(c.getSystemService(Context.BATTERY_SERVICE)); ms = ((Long) r).longValue(); } catch (Exception x) { ms = -1; }
        long m = (ms + 59999) / 60000; e.batterie = e.niveau + " %"; e.detail = pleine ? "arrivée à bon port" : !e.charge ? "sur batterie" : ms <= 0 ? "en charge" : m < 60 ? "pleine dans " + m + " min" : "pleine dans " + m / 60 + " h " + String.format(Locale.US, "%02d", m % 60);
    }
    static void musique(Context c, Decor.Etat e) {
        e.musique = ((AudioManager) c.getSystemService(Context.AUDIO_SERVICE)).isMusicActive(); e.titre = "";
        try { List<MediaController> l = ((MediaSessionManager) c.getSystemService(Context.MEDIA_SESSION_SERVICE)).getActiveSessions(new ComponentName(c, Titres.class)); if (!l.isEmpty()) { MediaMetadata m = l.get(0).getMetadata(); if (m != null) { String t = m.getString(MediaMetadata.METADATA_KEY_TITLE), a = m.getString(MediaMetadata.METADATA_KEY_ARTIST); e.titre = t == null ? "" : a == null || a.isEmpty() || a.startsWith("<") || t.contains(a) ? t : a + " - " + t; } } } catch (SecurityException x) { e.titre = ""; /* accès aux titres non accordé : les boutons marchent quand même */ }
    }
    static void touche(Context c, int bouton) { int k = bouton == 0 ? KeyEvent.KEYCODE_MEDIA_PREVIOUS : bouton == 1 ? KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE : KeyEvent.KEYCODE_MEDIA_NEXT; AudioManager a = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE); long t = SystemClock.uptimeMillis(); a.dispatchMediaKeyEvent(new KeyEvent(t, t, KeyEvent.ACTION_DOWN, k, 0)); a.dispatchMediaKeyEvent(new KeyEvent(t, t, KeyEvent.ACTION_UP, k, 0)); }
}
