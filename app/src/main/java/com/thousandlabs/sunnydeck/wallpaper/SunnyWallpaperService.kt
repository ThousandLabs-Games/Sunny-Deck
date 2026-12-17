package com.thousandlabs.sunnydeck.wallpaper

import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.service.wallpaper.WallpaperService
import android.view.SurfaceHolder
import com.thousandlabs.sunnydeck.data.Prefs
import com.thousandlabs.sunnydeck.data.WallpaperStore
import java.io.File
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.sin

/**
 * Fond d'écran animé : diaporama des visuels importés avec fondu enchaîné,
 * zoom lent et effet de profondeur. Tout s'arrête dès qu'il n'est plus visible.
 */
class SunnyWallpaperService : WallpaperService() {

    override fun onCreateEngine(): Engine = SunnyEngine()

    private inner class SunnyEngine : Engine(), SharedPreferences.OnSharedPreferenceChangeListener {
        private val handler = Handler(Looper.getMainLooper())
        private val loader = Executors.newSingleThreadExecutor()
        private val prefs = Prefs.get(this@SunnyWallpaperService)
        private val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        private val matrix = Matrix()
        private val scene = SeaScene()
        private val drawRunnable = Runnable { drawFrame() }

        private var visible = false
        private var destroyed = false
        private var w = 0
        private var h = 0
        private var offsetX = 0.5f

        private var files: List<File> = emptyList()
        private var order = mutableListOf<Int>()
        private var pos = -1
        private var generation = 0
        private var seed = 0
        private var loading = false

        private var current: Bitmap? = null
        private var currentSeed = 0
        private var next: Bitmap? = null
        private var nextSeed = 0
        private var shownAt = 0L
        private var fadeStart = 0L

        override fun onCreate(surfaceHolder: SurfaceHolder) {
            super.onCreate(surfaceHolder)
            setOffsetNotificationsEnabled(true)
            prefs.registerOnSharedPreferenceChangeListener(this)
        }

        override fun onDestroy() {
            destroyed = true
            handler.removeCallbacks(drawRunnable)
            prefs.unregisterOnSharedPreferenceChangeListener(this)
            loader.shutdownNow()
            current?.recycle()
            next?.recycle()
            current = null
            next = null
            super.onDestroy()
        }

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            super.onSurfaceChanged(holder, format, width, height)
            val changed = width != w || height != h
            w = width
            h = height
            if (changed) reload() else drawFrame()
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            visible = false
            handler.removeCallbacks(drawRunnable)
            super.onSurfaceDestroyed(holder)
        }

        override fun onVisibilityChanged(isVisible: Boolean) {
            visible = isVisible
            if (isVisible) drawFrame() else handler.removeCallbacks(drawRunnable)
        }

        override fun onOffsetsChanged(
            xOffset: Float, yOffset: Float, xOffsetStep: Float, yOffsetStep: Float,
            xPixelOffset: Int, yPixelOffset: Int
        ) {
            offsetX = xOffset
            if (visible && !prefs.getBoolean(Prefs.WP_MOTION, true)) drawFrame()
        }

        override fun onSharedPreferenceChanged(p: SharedPreferences?, key: String?) {
            if (key == null || key == Prefs.WP_TICK) reload() else if (visible) drawFrame()
        }

        private fun reload() {
            generation++
            files = WallpaperStore.files(this@SunnyWallpaperService)
            order.clear()
            pos = -1
            loading = false
            val oldCurrent = current
            val oldNext = next
            current = null
            next = null
            fadeStart = 0L
            handler.post {
                oldCurrent?.recycle()
                oldNext?.recycle()
            }
            if (files.isNotEmpty() && w > 0) requestImage()
            drawFrame()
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

        private fun requestImage() {
            if (loading || destroyed || files.isEmpty() || w == 0) return
            if (current != null && (files.size < 2 || next != null)) return
            val file = files[nextIndex()]
            val gen = generation
            val tw = w
            val th = h
            loading = true
            try {
                loader.execute {
                    val bmp = try {
                        WallpaperStore.decodeFile(file, tw, th)
                    } catch (t: Throwable) {
                        null
                    }
                    handler.post {
                        if (destroyed || gen != generation) {
                            bmp?.recycle()
                            return@post
                        }
                        loading = false
                        if (bmp != null) {
                            if (current == null) {
                                current = bmp
                                currentSeed = seed++
                                shownAt = SystemClock.uptimeMillis()
                                requestImage()
                            } else {
                                next = bmp
                                nextSeed = seed++
                            }
                        }
                        if (visible) drawFrame()
                    }
                }
            } catch (t: Throwable) {
                loading = false
            }
        }

        private fun drawFrame() {
            handler.removeCallbacks(drawRunnable)
            if (destroyed) return
            val holder = surfaceHolder
            var canvas: Canvas? = null
            var delay = 1000L
            try {
                canvas = holder.lockCanvas()
                if (canvas != null) delay = render(canvas)
            } catch (t: Throwable) {
                // Surface indisponible : on réessaiera.
            } finally {
                if (canvas != null) {
                    try {
                        holder.unlockCanvasAndPost(canvas)
                    } catch (t: Throwable) {
                    }
                }
            }
            if (visible) handler.postDelayed(drawRunnable, delay)
        }

        private fun render(c: Canvas): Long {
            val now = SystemClock.uptimeMillis()
            val motion = prefs.getBoolean(Prefs.WP_MOTION, true)
            val parallax = prefs.getBoolean(Prefs.WP_PARALLAX, true)
            val interval = prefs.getInt(Prefs.WP_INTERVAL, 30) * 1000L
            val life = (interval + FADE).toFloat()

            val cur = current
            if (cur == null) {
                scene.draw(c, if (motion) now else 0L)
                return if (motion) FRAME else 2000L
            }

            if (fadeStart == 0L && next != null && now - shownAt >= interval) fadeStart = now
            c.drawColor(NAVY)
            drawImage(c, cur, (now - shownAt) / life, currentSeed, 255, motion, parallax)

            if (fadeStart > 0L) {
                val nb = next
                val t = ((now - fadeStart).toFloat() / FADE).coerceIn(0f, 1f)
                if (nb != null) drawImage(c, nb, (now - fadeStart) / life, nextSeed, (t * 255).toInt(), motion, parallax)
                if (t >= 1f) {
                    val old = current
                    current = next
                    currentSeed = nextSeed
                    next = null
                    shownAt = fadeStart
                    fadeStart = 0L
                    handler.post { old?.recycle() }
                    requestImage()
                }
                return FRAME
            }
            if (motion) return FRAME
            if (next == null) return 2000L
            return (interval - (now - shownAt)).coerceAtLeast(16L)
        }

        private fun drawImage(
            c: Canvas, b: Bitmap, progress: Float, s: Int, alpha: Int,
            motion: Boolean, parallax: Boolean
        ) {
            if (b.isRecycled) return
            val p = progress.coerceIn(0f, 1f)
            val cover = max(w.toFloat() / b.width, h.toFloat() / b.height)
            val zoom = if (!motion) 1.06f else if (s % 2 == 0) 1.06f + 0.08f * p else 1.14f - 0.08f * p
            val scale = cover * zoom
            val overflowX = b.width * scale - w
            val overflowY = b.height * scale - h
            val drift = if (motion) ((if (s % 4 < 2) p else 1f - p) - 0.5f) * 0.4f else 0f
            val fx = ((if (parallax) offsetX else 0.5f) + drift).coerceIn(0f, 1f)
            val fy = (0.5f + drift * 0.5f).coerceIn(0f, 1f)
            matrix.setScale(scale, scale)
            matrix.postTranslate(-overflowX * fx, -overflowY * fy)
            paint.alpha = alpha
            c.drawBitmap(b, matrix, paint)
        }

        /** Décor marin original, affiché tant qu'aucun visuel n'est importé. */
        private inner class SeaScene {
            private val bg = Paint()
            private val glow = Paint(Paint.ANTI_ALIAS_FLAG)
            private val sun = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = GOLD }
            private val wave = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
            private val path = Path()
            private var sizeKey = 0
            private val waveColors = intArrayOf(
                0xCC14467A.toInt(), 0xE60F3460.toInt(), 0xFF0B1E3A.toInt()
            )

            fun draw(c: Canvas, now: Long) {
                val cx = w * 0.5f
                val cy = h * 0.6f
                val r = w * 0.16f
                if (sizeKey != w * 10000 + h) {
                    sizeKey = w * 10000 + h
                    bg.shader = LinearGradient(
                        0f, 0f, 0f, h.toFloat(),
                        intArrayOf(NAVY, 0xFF1D4E89.toInt(), 0xFFE9A23B.toInt()),
                        floatArrayOf(0f, 0.55f, 0.72f), Shader.TileMode.CLAMP
                    )
                    glow.shader = RadialGradient(
                        cx, cy, r * 2.6f, 0x66F2B33D, 0x00F2B33D, Shader.TileMode.CLAMP
                    )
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
        private const val FADE = 1200L
        private val NAVY = 0xFF0B1E3A.toInt()
        private val GOLD = 0xFFF2B33D.toInt()
    }
}
