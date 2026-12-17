package com.thousandlabs.sunnydeck.launcher

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.MediaStore
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap

data class AppEntry(
    val key: String,
    val label: String,
    val pkg: String,
    val component: ComponentName,
    val category: String = "Autres",
)

object AppRepo {

    @Suppress("DEPRECATION")
    fun load(ctx: Context): List<AppEntry> {
        val pm = ctx.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(intent, 0).map { ri ->
            val cn = ComponentName(ri.activityInfo.packageName, ri.activityInfo.name)
            AppEntry(cn.flattenToShortString(), ri.loadLabel(pm).toString(), cn.packageName, cn, categoryOf(ri.activityInfo.applicationInfo))
        }.distinctBy { it.key }.sortedBy { it.label.lowercase() }
    }

    private fun categoryOf(ai: android.content.pm.ApplicationInfo): String = when (ai.category) {
        android.content.pm.ApplicationInfo.CATEGORY_GAME -> "Jeux"
        android.content.pm.ApplicationInfo.CATEGORY_SOCIAL -> "Communication"
        android.content.pm.ApplicationInfo.CATEGORY_AUDIO -> "Musique"
        android.content.pm.ApplicationInfo.CATEGORY_VIDEO -> "Divertissement"
        android.content.pm.ApplicationInfo.CATEGORY_IMAGE -> "Photographie"
        android.content.pm.ApplicationInfo.CATEGORY_NEWS -> "Actualités et lecture"
        android.content.pm.ApplicationInfo.CATEGORY_MAPS -> "Cartes"
        android.content.pm.ApplicationInfo.CATEGORY_PRODUCTIVITY -> "Productivité"
        else -> "Autres"
    }

    /** Dock proposé au premier lancement : téléphone, messages, navigateur, appareil photo. */
    @Suppress("DEPRECATION")
    fun defaultDock(ctx: Context, apps: List<AppEntry>): List<String> {
        val pm = ctx.packageManager
        val intents = listOf(
            Intent(Intent.ACTION_DIAL),
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MESSAGING),
            Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com")),
            Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA),
        )
        val result = mutableListOf<String>()
        for (i in intents) {
            val pkg = pm.resolveActivity(i, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName ?: continue
            if (pkg == "android") continue
            val app = apps.firstOrNull { it.pkg == pkg } ?: continue
            if (app.key !in result) result += app.key
        }
        return result
    }
}

object IconCache {
    private val cache = LruCache<String, ImageBitmap>(300)

    fun peek(key: String): ImageBitmap? = cache.get(key)

    fun load(ctx: Context, entry: AppEntry): ImageBitmap? = try {
        val drawable = ctx.packageManager.getActivityIcon(entry.component)
        val bmp = drawable.toBitmap(144, 144).asImageBitmap()
        cache.put(entry.key, bmp)
        bmp
    } catch (t: Throwable) {
        null
    }
}
