package com.thousandlabs.sunnydeck.data

import android.content.Context
import android.net.Uri
import org.json.JSONObject
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** Sauvegarde complète (réglages, applis épinglées, visuels) dans un seul fichier. */
object Backup {

    fun export(ctx: Context, uri: Uri): Boolean = try {
        ctx.contentResolver.openOutputStream(uri)?.use { os ->
            ZipOutputStream(os).use { zip ->
                zip.putNextEntry(ZipEntry("settings.json"))
                zip.write(prefsToJson(ctx).toByteArray(Charsets.UTF_8))
                zip.closeEntry()
                val home = File(ctx.filesDir, "home_layout.json")
                if (home.exists()) {
                    zip.putNextEntry(ZipEntry("home_layout.json"))
                    home.inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                }
                WallpaperStore.files(ctx).forEach { f ->
                    zip.putNextEntry(ZipEntry("wallpapers/${f.name}"))
                    f.inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                }
            }
        } != null
    } catch (t: Throwable) {
        false
    }

    fun restore(ctx: Context, uri: Uri): Boolean {
        val tmp = File(ctx.cacheDir, "restore").apply { deleteRecursively(); mkdirs() }
        try {
            var settings: String? = null
            var home: ByteArray? = null
            ctx.contentResolver.openInputStream(uri)?.use { ins ->
                ZipInputStream(ins).use { zip ->
                    var entry = zip.nextEntry
                    while (entry != null) {
                        if (!entry.isDirectory) {
                            if (entry.name == "home_layout.json") {
                                home = zip.readBytes()
                            } else if (entry.name == "settings.json") {
                                settings = zip.readBytes().toString(Charsets.UTF_8)
                            } else if (entry.name.startsWith("wallpapers/")) {
                                val name = File(entry.name).name
                                if (name.endsWith(".jpg") || name.endsWith(".gif") || name.endsWith(".mp4")) {
                                    File(tmp, name).outputStream().use { zip.copyTo(it) }
                                }
                            }
                        }
                        entry = zip.nextEntry
                    }
                }
            }
            val json = settings ?: return false
            applyJson(ctx, json)
            home?.let { File(ctx.filesDir, "home_layout.json").writeBytes(it) }
            val dir = WallpaperStore.dir(ctx)
            dir.listFiles()?.forEach { it.delete() }
            tmp.listFiles()?.forEach { it.copyTo(File(dir, it.name), overwrite = true) }
            WallpaperStore.notifyChanged(ctx)
            return true
        } catch (t: Throwable) {
            return false
        } finally {
            tmp.deleteRecursively()
        }
    }

    private fun prefsToJson(ctx: Context): String {
        val root = JSONObject()
        for ((key, value) in Prefs.get(ctx).all) {
            val item = JSONObject()
            when (value) {
                is Boolean -> item.put("t", "b").put("v", value)
                is Int -> item.put("t", "i").put("v", value)
                is Long -> item.put("t", "l").put("v", value)
                is Float -> item.put("t", "f").put("v", value.toDouble())
                is String -> item.put("t", "s").put("v", value)
                else -> continue
            }
            root.put(key, item)
        }
        return root.toString()
    }

    private fun applyJson(ctx: Context, json: String) {
        val root = JSONObject(json)
        val editor = Prefs.get(ctx).edit().clear()
        val keys = root.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val item = root.optJSONObject(key) ?: continue
            when (item.optString("t")) {
                "b" -> editor.putBoolean(key, item.optBoolean("v"))
                "i" -> editor.putInt(key, item.optInt("v"))
                "l" -> editor.putLong(key, item.optLong("v"))
                "f" -> editor.putFloat(key, item.optDouble("v").toFloat())
                "s" -> editor.putString(key, item.optString("v"))
            }
        }
        editor.apply()
    }
}
