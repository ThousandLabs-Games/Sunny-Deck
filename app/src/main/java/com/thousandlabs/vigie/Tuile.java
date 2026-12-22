package com.thousandlabs.vigie;

import android.app.PendingIntent;
import android.content.Intent;
import android.os.Build;
import android.service.quicksettings.TileService;

/** Bouton « La Vigie » dans les réglages rapides. */
public class Tuile extends TileService {
    @Override public void onClick() { Intent i = new Intent(this, VigieActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); if (Build.VERSION.SDK_INT >= 34) startActivityAndCollapse(PendingIntent.getActivity(this, 9, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT)); else startActivityAndCollapse(i); }
}
