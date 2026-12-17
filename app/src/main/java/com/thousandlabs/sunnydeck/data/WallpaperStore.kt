package com.thousandlabs.sunnydeck.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.RectF
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import java.io.File
import java.io.FileOutputStream

enum class VisualKind { IMAGE, GIF, VIDEO }

object WallpaperStore {

    fun dir(ctx: Context): File = File(ctx.filesDir, "wallpapers").apply { mkdirs() }

    fun kind(f: File): VisualKind = when (f.extension.lowercase()) {
        "gif" -> VisualKind.GIF
        "mp4" -> VisualKind.VIDEO
        else -> VisualKind.IMAGE
    }

    fun files(ctx: Context): List<File> =
        dir(ctx).listFiles { f -> f.isFile && f.extension.lowercase() in setOf("jpg", "gif", "mp4") }
            ?.sortedBy { it.name } ?: emptyList()

    /** Visuels cochés pour le fond d'écran. */
    fun active(ctx: Context): List<File> {
        val excluded = Prefs.list(Prefs.get(ctx), Prefs.WP_EXCLUDED).toSet()
        return files(ctx).filter { it.name !in excluded }
    }

    fun isActive(ctx: Context, f: File) = f.name !in Prefs.list(Prefs.get(ctx), Prefs.WP_EXCLUDED)

    fun setActive(ctx: Context, f: File, on: Boolean) {
        val p = Prefs.get(ctx)
        val ex = Prefs.list(p, Prefs.WP_EXCLUDED).toMutableSet()
        if (on) ex.remove(f.name) else ex.add(f.name)
        Prefs.setList(p, Prefs.WP_EXCLUDED, ex.toList())
        notifyChanged(ctx)
    }

    fun notifyChanged(ctx: Context) {
        Prefs.get(ctx).edit().putLong(Prefs.WP_TICK, System.currentTimeMillis()).apply()
    }

    /** Zone choisie de l'image (valeurs de 0 à 1), ou null pour un recadrage centré. */
    fun crop(ctx: Context, f: File): RectF? {
        val s = Prefs.get(ctx).getString("crop_" + f.name, null) ?: return null
        val v = s.split(",").mapNotNull { it.toFloatOrNull() }
        return if (v.size == 4) RectF(v[0], v[1], v[2], v[3]) else null
    }

    fun setCrop(ctx: Context, f: File, r: RectF?) {
        val e = Prefs.get(ctx).edit()
        if (r == null) e.remove("crop_" + f.name) else e.putString("crop_" + f.name, "${r.left},${r.top},${r.right},${r.bottom}")
        e.apply()
        notifyChanged(ctx)
    }

    fun delete(ctx: Context, f: File) {
        f.delete()
        setCrop(ctx, f, null)
        val p = Prefs.get(ctx)
        Prefs.setList(p, Prefs.WP_EXCLUDED, Prefs.list(p, Prefs.WP_EXCLUDED) - f.name)
        notifyChanged(ctx)
    }

    /** Importe une image, un GIF ou une vidéo choisis par l'utilisateur. */
    fun import(ctx: Context, uri: Uri, index: Int): Boolean = try {
        val mime = ctx.contentResolver.getType(uri) ?: ""
        val base = "wp_${System.currentTimeMillis()}_$index"
        when {
            mime == "image/gif" -> copy(ctx, uri, File(dir(ctx), "$base.gif"))
            mime.startsWith("video/") -> copy(ctx, uri, File(dir(ctx), "$base.mp4"))
            else -> {
                val bmp = decodeUri(ctx, uri, 2400)
                if (bmp == null) {
                    false
                } else {
                    FileOutputStream(File(dir(ctx), "$base.jpg")).use { bmp.compress(Bitmap.CompressFormat.JPEG, 92, it) }
                    bmp.recycle()
                    true
                }
            }
        }
    } catch (t: Throwable) {
        false
    }

    private fun copy(ctx: Context, uri: Uri, out: File): Boolean {
        ctx.contentResolver.openInputStream(uri)?.use { input -> out.outputStream().use { input.copyTo(it) } } ?: return false
        return out.length() > 0
    }

    private fun decodeUri(ctx: Context, uri: Uri, maxSide: Int): Bitmap? {
        if (Build.VERSION.SDK_INT >= 28) {
            val source = ImageDecoder.createSource(ctx.contentResolver, uri)
            return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                val w = info.size.width
                val h = info.size.height
                val scale = maxOf(w, h).toFloat() / maxSide
                if (scale > 1f) decoder.setTargetSize((w / scale).toInt(), (h / scale).toInt())
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        return ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
    }

    /** Lit une image enregistrée à une taille proche de celle demandée. */
    fun decodeFile(file: File, reqW: Int, reqH: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= reqW && bounds.outHeight / (sample * 2) >= reqH) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeFile(file.absolutePath, opts)
    }

    /** Miniature (première image pour un GIF ou une vidéo). */
    fun thumbnail(file: File, reqW: Int, reqH: Int): Bitmap? = try {
        if (kind(file) == VisualKind.VIDEO) {
            val r = MediaMetadataRetriever()
            try {
                r.setDataSource(file.absolutePath)
                r.getFrameAtTime(0)?.let { Bitmap.createScaledBitmap(it, reqW * 2, (reqW * 2f * it.height / it.width).toInt().coerceAtLeast(1), true) }
            } finally {
                r.release()
            }
        } else {
            decodeFile(file, reqW, reqH)
        }
    } catch (t: Throwable) {
        null
    }

    /** Zone source à afficher pour un écran de taille w × h. */
    fun sourceRect(imgW: Int, imgH: Int, crop: RectF?, screenW: Int, screenH: Int): RectF {
        val ratio = screenW.toFloat() / screenH
        val base = if (crop != null) {
            RectF(crop.left * imgW, crop.top * imgH, crop.right * imgW, crop.bottom * imgH)
        } else {
            RectF(0f, 0f, imgW.toFloat(), imgH.toFloat())
        }
        // Ramène la zone au format de l'écran, centrée, sans déformer l'image.
        val bw = base.width()
        val bh = base.height()
        return if (bw / bh > ratio) {
            val nw = bh * ratio
            val l = base.left + (bw - nw) / 2f
            RectF(l, base.top, l + nw, base.bottom)
        } else {
            val nh = bw / ratio
            val t = base.top + (bh - nh) / 2f
            RectF(base.left, t, base.right, t + nh)
        }
    }
}
