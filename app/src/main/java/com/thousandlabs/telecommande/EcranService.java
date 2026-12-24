package com.thousandlabs.telecommande;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;

/** Garde l'affichage en marche quand le téléphone est en veille, avec un bouton pour l'arrêter. */
public class EcranService extends Service {
    private PowerManager.WakeLock eveil; private WifiManager.WifiLock wifi;

    private static Notification avis(Context c, String canal, String titre, String texte) {
        NotificationManager m = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE); m.createNotificationChannel(new NotificationChannel("ecran", "Affichage en cours", NotificationManager.IMPORTANCE_LOW)); m.createNotificationChannel(new NotificationChannel("demande", "Demandes des écrans", NotificationManager.IMPORTANCE_HIGH)); int f = PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT;
        return new Notification.Builder(c, canal).setSmallIcon(R.drawable.w_tv).setContentTitle(titre).setContentText(texte).setOngoing(canal.equals("ecran")).setAutoCancel(true).setContentIntent(PendingIntent.getActivity(c, 41, new Intent(c, MainActivity.class).putExtra("onglet", "ecran").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), f))
            .addAction(new Notification.Action.Builder(null, "Arrêter", PendingIntent.getService(c, 42, new Intent(c, EcranService.class).setAction("arreter"), f)).build()).build();
    }
    /** Prévient si un écran attend une réponse alors que l'appli n'est pas affichée. */
    static void demande(Context c, String nom, int num) { if (MainActivity.visible) return; try { ((NotificationManager) c.getSystemService(NOTIFICATION_SERVICE)).notify(8, avis(c, "demande", "Autoriser cet écran ?", nom + ", numéro " + num + ". Touchez pour répondre.")); } catch (RuntimeException e) { /* notifications refusées */ } }

    @Override public int onStartCommand(Intent i, int f, int id) {
        try { Notification n = avis(this, "ecran", "Affichage sur grand écran", "Touchez pour revenir à la commande."); if (Build.VERSION.SDK_INT >= 29) startForeground(7, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE); else startForeground(7, n); } catch (RuntimeException e) { stopSelf(); return START_NOT_STICKY; }
        if (i != null && "arreter".equals(i.getAction()) || !Ecran.UN.actif()) { Ecran.UN.arreter(); stopSelf(); return START_NOT_STICKY; }
        if (eveil == null) { eveil = ((PowerManager) getSystemService(POWER_SERVICE)).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "sunnydeck:ecran"); eveil.acquire(6 * 3600000L); wifi = ((WifiManager) getApplicationContext().getSystemService(WIFI_SERVICE)).createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "sunnydeck:ecran"); wifi.acquire(); }
        return START_NOT_STICKY;
    }
    @Override public void onTaskRemoved(Intent i) { Ecran.UN.arreter(); stopSelf(); }
    @Override public void onDestroy() { if (eveil != null && eveil.isHeld()) eveil.release(); if (wifi != null && wifi.isHeld()) wifi.release(); ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).cancel(8); super.onDestroy(); }
    @Override public IBinder onBind(Intent i) { return null; }
}
