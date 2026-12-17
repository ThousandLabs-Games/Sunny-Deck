package com.thousandlabs.sunnydeck.wallpaper

import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.AnimatedImageDrawable
import android.media.MediaPlayer
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.service.wallpaper.WallpaperService
import android.view.SurfaceHolder
import com.thousandlabs.sunnydeck.data.Prefs
import com.thousandlabs.sunnydeck.data.VisualKind
import com.thousandlabs.sunnydeck.data.WallpaperStore
import java.io.File
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.sin

/**
 * Fond d'écran Sunny Deck : images (recadrage centré ou choisi, sans déformation),
 * GIF et vidéos animés, rotation à l'intervalle voulu. Tout s'arrête quand il n'est plus visible.
 */
class SunnyWallpaperService : WallpaperService() {

    override fun onCreateEngine(): Engine = SunnyEngine()

    private sealed class Slide {
        class Image(val bmp: Bitmap, val crop: RectF?) : Slide()
        class Gif(val drawable: AnimatedImageDrawable, val crop: RectF?) : Slide()
        class Video(val file: File) : Slide()
    }

    private inner class SunnyEngine : Engine(), SharedPreferences.OnSharedPreferenceChangeListener {
        private val handler = Handler(Looper.getMainLooper())
        private val loader = Executors.newSingleThreadExecutor()
        private val prefs = Prefs.get(this@SunnyWallpaperService)
        private val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        private val scene = SeaScene()
        private val tickRunnable = Runnable { tick() }

        private var visible = false
        private var destroyed = false
        private var w = 0
        private var h = 0
        private var offsetX = 0.5f

        private var files: List<File> = emptyList()
        private var order = mutableListOf<Int>()
        private var pos = -1
        private var generation = 0
        private var loading = false

        private var current: Slide? = null
        private var next: Slide? = null
        private var shownAt = 0L
        private var fadeStart = 0L
        private var player: MediaPlayer? = null

        override fun onCreate(surfaceHolder: SurfaceHolder) {
            super.onCreate(surfaceHolder)
            setOffsetNotificationsEnabled(true)
            prefs.registerOnSharedPreferenceChangeListener(this)
        }

        override fun onDestroy() {
            destroyed = true
            handler.removeCallbacks(tickRunnable)
            prefs.unregisterOnSharedPreferenceChangeListener(this)
            loader.shutdownNow()
            stopVideo()
            release(current)
            release(next)
            current = null
            next = null
            super.onDestroy()
        }

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            super.onSurfaceChanged(holder, format, width, height)
            val changed = width != w || height != h
            w = width
            h = height
            if (changed) reload() else tick()
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            visible = false
            handler.removeCallbacks(tickRunnable)
            stopVideo()
            super.onSurfaceDestroyed(holder)
        }

        override fun onVisibilityChanged(isVisible: Boolean) {
            visible = isVisible
            val p = player
            if (isVisible) {
                if (current is Slide.Video && p == null) startVideo()
                try {
                    p?.start()
                } catch (t: Throwable) {
                }
                tick()
            } else {
                try {
                    p?.pause()
                } catch (t: Throwable) {
                }
                handler.removeCallbacks(tickRunnable)
            }
        }

        override fun onOffsetsChanged(
            xOffset: Float, yOffset: Float, xOffsetStep: Float, yOffsetStep: Float,
            xPixelOffset: Int, yPixelOffset: Int,
        ) {
            offsetX = xOffset
            if (visible && prefs.getBoolean(Prefs.WP_PARALLAX, false)) tick()
        }

        override fun onSharedPreferenceChanged(p: SharedPreferences?, key: String?) {
            if (key == null || key == Prefs.WP_TICK) reload() else if (visible) tick()
        }

        // ------------------------------------------------------------ chargement

        private fun release(s: Slide?) {
            when (s) {
                is Slide.Image -> handler.post { s.bmp.recycle() }
                is Slide.Gif -> try {
                    s.drawable.stop()
                } catch (t: Throwable) {
                }
                else -> {}
            }
        }

        private fun reload() {
            generation++
            stopVideo()
            files = WallpaperStore.active(this@SunnyWallpaperService).filter { WallpaperStore.kind(it) != VisualKind.VIDEO }
            order.clear()
            pos = -1
            loading = false
            release(current)
            release(next)
            current = null
            next = null
            fadeStart = 0L
            if (files.isNotEmpty() && w > 0) requestSlide()
            tick()
        }

        private fun nextIndex(): Int {
            if (files.size <= 1) return 0
            if (prefs.getBoolean(Prefs.WP_SHUFFLE, true)) {
                if (order.isEmpty()) order = files.indices.shuffled().toMutableList()
                return order.removeAt(0).coerceIn(0, files.size - 1)
            }
            pos = (pos + 1) % files.size
            return pos
        }

        private fun decode(file: File): Slide? {
            val crop = WallpaperStore.crop(this@SunnyWallpaperService, file)
            return when (WallpaperStore.kind(file)) {
                VisualKind.VIDEO -> null
                VisualKind.GIF -> {
                    if (Build.VERSION.SDK_INT >= 28) {
                        val d = ImageDecoder.decodeDrawable(ImageDecoder.createSource(file))
                        if (d is AnimatedImageDrawable) Slide.Gif(d, crop)
                        else WallpaperStore.decodeFile(file, w, h)?.let { Slide.Image(it, crop) }
                    } else {
                        WallpaperStore.decodeFile(file, w, h)?.let { Slide.Image(it, crop) }
                    }
                }
                VisualKind.IMAGE -> WallpaperStore.decodeFile(file, w, h)?.let { Slide.Image(it, crop) }
            }
        }

        private fun requestSlide() {
            if (loading || destroyed || files.isEmpty() || w == 0) return
            if (current != null && (files.size < 2 || next != null)) return
            val file = files[nextIndex()]
            val gen = generation
            loading = true
            try {
                loader.execute {
                    val slide = try {
                        decode(file)
                    } catch (t: Throwable) {
                        null
                    }
                    handler.post {
                        if (destroyed || gen != generation) {
                            release(slide)
                            return@post
                        }
                        loading = false
                        if (slide != null) {
                            if (slide is Slide.Gif) slide.drawable.start()
                            if (current == null) {
                                current = slide
                                shownAt = SystemClock.uptimeMillis()
                                if (slide is Slide.Video) startVideo()
                                requestSlide()
                            } else {
                                next = slide
                            }
                        }
                        if (visible) tick()
                    }
                }
            } catch (t: Throwable) {
                loading = false
            }
        }

        // ------------------------------------------------------------ vidéo

        private fun startVideo() {
            val v = current as? Slide.Video ?: return
            stopVideo()
            try {
                val mp = MediaPlayer()
                mp.setSurface(surfaceHolder.surface)
                mp.setDataSource(v.file.absolutePath)
                mp.isLooping = true
                mp.setVolume(0f, 0f)
                mp.setOnPreparedListener {
                    try {
                        it.setVideoScalingMode(MediaPlayer.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING)
                        if (visible) it.start()
                    } catch (t: Throwable) {
                    }
                }
                mp.prepareAsync()
                player = mp
            } catch (t: Throwable) {
                stopVideo()
            }
        }

        private fun stopVideo() {
            try {
                player?.release()
            } catch (t: Throwable) {
            }
            player = null
        }

        // ------------------------------------------------------------ boucle

        private fun advance(now: Long) {
            val old = current
            if (old is Slide.Video) stopVideo()
            current = next
            next = null
            shownAt = now
            fadeStart = 0L
            release(old)
            if (current is Slide.Video) startVideo()
            requestSlide()
        }

        private fun tick() {
            handler.removeCallbacks(tickRunnable)
            if (destroyed) return
            val now = SystemClock.uptimeMillis()
            val change = prefs.getBoolean(Prefs.WP_CHANGE, true)
            val interval = prefs.getLong(Prefs.WP_INTERVAL + "_s", 30L).coerceAtLeast(3L) * 1000L
            val due = change && next != null && now - shownAt >= interval
            val fade = prefs.getBoolean(Prefs.WP_FADE, true)

            if (current is Slide.Video) {
                if (due) advance(now) else {
                    if (visible && change && next != null) handler.postDelayed(tickRunnable, (interval - (now - shownAt)).coerceAtLeast(200L))
                    return
                }
                if (current is Slide.Video) {
                    if (visible) handler.postDelayed(tickRunnable, interval)
                    return
                }
            } else if (due) {
                if (next is Slide.Video || !fade) advance(now)
                else if (fadeStart == 0L) fadeStart = now
                if (current is Slide.Video) {
                    if (visible) handler.postDelayed(tickRunnable, interval)
                    return
                }
            }

            var delay = 1000L
            var canvas: Canvas? = null
            try {
                canvas = surfaceHolder.lockCanvas()
                if (canvas != null) delay = render(canvas, now, interval, change)
            } catch (t: Throwable) {
            } finally {
                if (canvas != null) {
                    try {
                        surfaceHolder.unlockCanvasAndPost(canvas)
                    } catch (t: Throwable) {
                    }
                }
            }
            if (visible) handler.postDelayed(tickRunnable, delay)
        }

        private fun render(c: Canvas, now: Long, interval: Long, change: Boolean): Long {
            val motion = prefs.getBoolean(Prefs.WP_MOTION, false)
            val cur = current
            if (cur == null) {
                scene.draw(c, now)
                return if (files.isEmpty()) FRAME else 500L
            }
            c.drawColor(NAVY)
            val life = (interval + FADE).toFloat()
            drawSlide(c, cur, ((now - shownAt) / life).coerceIn(0f, 1f), 255, motion)
            if (fadeStart > 0L) {
                val nb = next
                val t = ((now - fadeStart).toFloat() / FADE).coerceIn(0f, 1f)
                if (nb != null) drawSlide(c, nb, 0f, (t * 255).toInt(), motion)
                if (t >= 1f) advance(now)
                return FRAME
            }
            if (cur is Slide.Gif || motion) return FRAME
            if (!change || next == null) return 5000L
            return (interval - (now - shownAt)).coerceAtLeast(16L)
        }

        private fun drawSlide(c: Canvas, s: Slide, progress: Float, alpha: Int, motion: Boolean) {
            when (s) {
                is Slide.Image -> {
                    if (s.bmp.isRecycled) return
                    val src = source(s.bmp.width, s.bmp.height, s.crop, motion, progress)
                    paint.alpha = alpha
                    c.drawBitmap(s.bmp, Rect(src.left.toInt(), src.top.toInt(), src.right.toInt(), src.bottom.toInt()), Rect(0, 0, w, h), paint)
                }
                is Slide.Gif -> {
                    val d = s.drawable
                    val iw = d.intrinsicWidth
                    val ih = d.intrinsicHeight
                    if (iw <= 0 || ih <= 0) return
                    val src = source(iw, ih, s.crop, motion, progress)
                    val scale = w / src.width()
                    c.save()
                    c.scale(scale, scale)
                    c.translate(-src.left, -src.top)
                    d.setBounds(0, 0, iw, ih)
                    d.alpha = alpha
                    d.draw(c)
                    c.restore()
                }
                is Slide.Video -> {}
            }
        }

        /** Zone de l'image affichée : recadrage choisi ou centré, au format exact de l'écran. */
        private fun source(iw: Int, ih: Int, crop: RectF?, motion: Boolean, p: Float): RectF {
            val base = WallpaperStore.sourceRect(iw, ih, crop, w, h)
            if (crop == null && prefs.getBoolean(Prefs.WP_PARALLAX, false)) {
                // Défilement avec les pages : on se déplace dans la largeur disponible.
                val free = iw - base.width()
                if (free > 1f) {
                    val l = free * offsetX
                    base.offsetTo(l, base.top)
                }
            }
            if (motion) {
                val z = 1f - 0.08f * p
                val cx = base.centerX()
                val cy = base.centerY()
                val hw = base.width() * z / 2f
                val hh = base.height() * z / 2f
                return RectF(cx - hw, cy - hh, cx + hw, cy + hh)
            }
            return base
        }

        /** Décor marin original, affiché tant qu'aucun visuel n'est choisi. */
        private inner class SeaScene {
            private val bg = Paint()
            private val glow = Paint(Paint.ANTI_ALIAS_FLAG)
            private val sun = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = GOLD }
            private val wave = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
            private val path = Path()
            private var sizeKey = 0
            private val waveColors = intArrayOf(0xCC14467A.toInt(), 0xE60F3460.toInt(), 0xFF0B1E3A.toInt())

            fun draw(c: Canvas, now: Long) {
                val cx = w * 0.5f
                val cy = h * 0.6f
                val r = w * 0.16f
                if (sizeKey != w * 10000 + h) {
                    sizeKey = w * 10000 + h
                    bg.shader = LinearGradient(
                        0f, 0f, 0f, h.toFloat(),
                        intArrayOf(NAVY, 0xFF1D4E89.toInt(), 0xFFE9A23B.toInt()),
                        floatArrayOf(0f, 0.55f, 0.72f), Shader.TileMode.CLAMP,
                    )
                    glow.shader = RadialGradient(cx, cy, r * 2.6f, 0x66F2B33D, 0x00F2B33D, Shader.TileMode.CLAMP)
                }
                c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bg)
                c.drawCircle(cx, cy, r * 2.6f, glow)
                c.drawCircle(cx, cy, r, sun)
                val t = now / 1000f
                for (i in 0..2) {
                    val base = h * (0.66f + i * 0.09f)
                    val amp = h * 0.01f * (3 - i)
                    val len = w / (1.1f + i * 0.5f)
                    val phase = t * (0.5f + i * 0.3f) * (if (i % 2 == 0) 1f else -1f)
                    path.reset()
                    path.moveTo(0f, h.toFloat())
                    path.lineTo(0f, base)
                    var x = 0f
                    while (x <= w + 10f) {
                        path.lineTo(x, base + amp * sin(x / len * 2f * PI.toFloat() + phase))
                        x += 10f
                    }
                    path.lineTo(w.toFloat(), h.toFloat())
                    path.close()
                    wave.color = waveColors[i]
                    c.drawPath(path, wave)
                }
            }
        }
    }

    companion object {
        private const val FRAME = 40L
        private const val FADE = 900L
        private val NAVY = 0xFF0B1E3A.toInt()
        private val GOLD = 0xFFF2B33D.toInt()
    }
}
