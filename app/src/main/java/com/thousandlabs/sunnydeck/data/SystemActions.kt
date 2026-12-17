package com.thousandlabs.sunnydeck.data

import android.annotation.SuppressLint
import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.PowerManager
import android.provider.AlarmClock
import android.provider.Settings
import android.widget.Toast
import com.thousandlabs.sunnydeck.wallpaper.SunnyWallpaperService

object SystemActions {

    @Suppress("DEPRECATION")
    fun isDefaultHome(ctx: Context): Boolean {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val info = ctx.packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
        return info?.activityInfo?.packageName == ctx.packageName
    }

    fun isLiveWallpaperActive(ctx: Context): Boolean = try {
        WallpaperManager.getInstance(ctx).wallpaperInfo?.packageName == ctx.packageName
    } catch (t: Throwable) {
        false
    }

    /** Vrai si c'est le fond vidéo de Sunny Deck qui est appliqué. */
    fun isVideoWallpaperActive(ctx: Context): Boolean = try {
        WallpaperManager.getInstance(ctx).wallpaperInfo?.serviceName?.endsWith("SunnyVideoWallpaperService") == true
    } catch (t: Throwable) {
        false
    }

    fun isBatteryExempt(ctx: Context): Boolean {
        val pm = ctx.getSystemService(Context.POWER_SERVICE) as PowerManager
        return pm.isIgnoringBatteryOptimizations(ctx.packageName)
    }

    fun openHomeSettings(ctx: Context) {
        if (!start(ctx, Intent(Settings.ACTION_HOME_SETTINGS))) {
            if (!start(ctx, Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))) {
                start(ctx, Intent(Settings.ACTION_SETTINGS))
            }
        }
    }

    fun applyLiveWallpaper(ctx: Context, video: Boolean = false) {
        val cn = if (video) {
            ComponentName(ctx, com.thousandlabs.sunnydeck.wallpaper.SunnyVideoWallpaperService::class.java)
        } else {
            ComponentName(ctx, SunnyWallpaperService::class.java)
        }
        val direct = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER)
            .putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, cn)
        if (!start(ctx, direct)) {
            if (!start(ctx, Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER))) {
                toast(ctx, "Impossible d'ouvrir le choix du fond d'écran sur ce téléphone.")
            }
        }
    }

    @SuppressLint("BatteryLife")
    fun requestBatteryExemption(ctx: Context) {
        val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${ctx.packageName}"))
        if (!start(ctx, intent)) start(ctx, Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
    }

    fun openAppDetails(ctx: Context, pkg: String) {
        start(ctx, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg")))
    }

    fun uninstall(ctx: Context, pkg: String) {
        start(ctx, Intent(Intent.ACTION_DELETE, Uri.parse("package:$pkg")))
    }

    fun openAlarms(ctx: Context) {
        start(ctx, Intent(AlarmClock.ACTION_SHOW_ALARMS))
    }

    fun openUrl(ctx: Context, url: String) {
        start(ctx, Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }

    fun openSystemWallpapers(ctx: Context) {
        start(ctx, Intent.createChooser(Intent(Intent.ACTION_SET_WALLPAPER), "Fond d'écran"))
    }

    @SuppressLint("WrongConstant")
    fun expandNotifications(ctx: Context) {
        try {
            val service = ctx.getSystemService("statusbar") ?: return
            Class.forName("android.app.StatusBarManager").getMethod("expandNotificationsPanel").invoke(service)
        } catch (t: Throwable) {
            // Non pris en charge par ce téléphone : on ignore.
        }
    }

    fun start(ctx: Context, intent: Intent): Boolean = try {
        if (ctx !is android.app.Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ctx.startActivity(intent)
        true
    } catch (t: Throwable) {
        false
    }

    fun toast(ctx: Context, text: String) {
        Toast.makeText(ctx, text, Toast.LENGTH_LONG).show()
    }
}
