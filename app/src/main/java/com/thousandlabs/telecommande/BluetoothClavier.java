package com.thousandlabs.telecommande;

import android.annotation.SuppressLint;
import android.annotation.TargetApi;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothClass;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothHidDevice;
import android.bluetooth.BluetoothHidDeviceAppSdpSettings;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothProfile;
import android.content.Context;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Le téléphone se présente comme un clavier et une souris Bluetooth ordinaires : rien à installer en face. Android 9 et après. */
@TargetApi(28) @SuppressLint("MissingPermission")
final class BluetoothClavier {
    private final Context c; private final Runnable signal; private final BluetoothAdapter a; private BluetoothHidDevice h; private volatile BluetoothDevice lie; private volatile boolean pret, voulu; volatile String err = "", etat = ""; private final ExecutorService fil = Executors.newSingleThreadExecutor();
    boolean azerty;
    BluetoothClavier(Context c, Runnable signal) { this.c = c.getApplicationContext(); this.signal = signal; BluetoothManager m = (BluetoothManager) c.getSystemService(Context.BLUETOOTH_SERVICE); a = m == null ? null : m.getAdapter(); }
    boolean present() { return a != null; } boolean allume() { return a != null && a.isEnabled(); } boolean pret() { return pret; } boolean connecte() { return lie != null; }
    String nom() { try { return a.getName(); } catch (RuntimeException e) { return "ce téléphone"; } }
    String ecran() { BluetoothDevice d = lie; if (d == null) return ""; String n = d.getName(); return n == null ? "Écran" : n; }
    /** Appareils déjà associés : ordinateurs et écrans d'abord. */
    List<String[]> connus() { List<String[]> r = new ArrayList<>(); try { for (BluetoothDevice d : a.getBondedDevices()) { BluetoothClass k = d.getBluetoothClass(); int g = k == null ? 0 : k.getMajorDeviceClass(); if (g == BluetoothClass.Device.Major.WEARABLE || g == BluetoothClass.Device.Major.PERIPHERAL || g == BluetoothClass.Device.Major.AUDIO_VIDEO && k.getDeviceClass() != BluetoothClass.Device.AUDIO_VIDEO_VIDEO_DISPLAY_AND_LOUDSPEAKER) continue; r.add(new String[]{d.getAddress(), d.getName() == null ? d.getAddress() : d.getName()}); } } catch (RuntimeException e) { /* pas d'autorisation */ } return r; }

    void demarrer() {
        err = ""; voulu = true; if (pret || !allume()) { signal.run(); return; } if (h != null) { inscrire(); return; }
        boolean ok; try { ok = a.getProfileProxy(c, new BluetoothProfile.ServiceListener() {
            public void onServiceConnected(int p, BluetoothProfile x) { h = (BluetoothHidDevice) x; if (voulu) inscrire(); }
            public void onServiceDisconnected(int p) { h = null; pret = false; lie = null; signal.run(); }
        }, BluetoothProfile.HID_DEVICE); } catch (RuntimeException e) { ok = false; }
        if (!ok) { err = "absent"; signal.run(); }
    }
    private void inscrire() {
        boolean ok; try { ok = h.registerApp(new BluetoothHidDeviceAppSdpSettings("Sunny Deck", "Clavier et souris", "Thousand Labs", BluetoothHidDevice.SUBCLASS1_COMBO, Clavier.DESCRIPTION), null, null, fil, new BluetoothHidDevice.Callback() {
            @Override public void onAppStatusChanged(BluetoothDevice d, boolean r) { pret = r; if (!r) lie = null; signal.run(); }
            @Override public void onConnectionStateChanged(BluetoothDevice d, int e) { if (e == BluetoothProfile.STATE_CONNECTED) { lie = d; etat = ""; } else if (e == BluetoothProfile.STATE_DISCONNECTED) { if (d.equals(lie)) lie = null; else if (lie == null && !etat.isEmpty()) etat = "echec"; } signal.run(); }
            @Override public void onGetReport(BluetoothDevice d, byte type, byte id, int n) { h.replyReport(d, type, id, new byte[id == 1 ? 8 : id == 2 ? 4 : 2]); }
        }); } catch (RuntimeException e) { ok = false; }
        if (!ok) { err = "absent"; signal.run(); }
    }
    void connecter(String adresse) { if (!pret) return; etat = "attente"; signal.run(); try { if (lie != null) h.disconnect(lie); if (!h.connect(a.getRemoteDevice(adresse))) etat = "echec"; } catch (RuntimeException e) { etat = "echec"; } signal.run(); }
    void arreter() { voulu = false; try { if (h != null) { if (lie != null) h.disconnect(lie); h.unregisterApp(); a.closeProfileProxy(BluetoothProfile.HID_DEVICE, h); } } catch (RuntimeException e) { /* Bluetooth coupé */ } h = null; pret = false; lie = null; etat = ""; signal.run(); }

    private void envoyer(int id, byte... b) { BluetoothDevice d = lie; if (d != null && h != null) h.sendReport(d, id, b); }
    private static byte pas(int v) { return (byte) Math.max(-127, Math.min(127, v)); }
    void souris(int bouton, int dx, int dy, int roue) { do { envoyer(2, (byte) bouton, pas(dx), pas(dy), pas(roue)); dx -= pas(dx); dy -= pas(dy); roue -= pas(roue); } while (dx != 0 || dy != 0 || roue != 0); }
    void clic(int bouton) { envoyer(2, (byte) bouton, (byte) 0, (byte) 0, (byte) 0); Moteur.dormir(25); envoyer(2, (byte) 0, (byte) 0, (byte) 0, (byte) 0); }
    private void touche(int mod, int k) { envoyer(1, (byte) mod, (byte) 0, (byte) k, (byte) 0, (byte) 0, (byte) 0, (byte) 0, (byte) 0); Moteur.dormir(12); envoyer(1, new byte[8]); Moteur.dormir(8); }
    void texte(String s) { for (int[] k : Clavier.touches(s, azerty)) touche(k[0], k[1]); }
    void nommee(String n) { int[] k = Clavier.nommee(n); if (k == null) return; if (k[0] == 1) touche(k[1], k[2]); else { envoyer(3, (byte) k[2], (byte) (k[2] >> 8)); Moteur.dormir(20); envoyer(3, (byte) 0, (byte) 0); } }
}
