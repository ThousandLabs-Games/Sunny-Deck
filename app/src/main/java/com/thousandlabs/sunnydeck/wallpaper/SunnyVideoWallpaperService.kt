package com.thousandlabs.sunnydeck.wallpaper

import android.content.SharedPreferences
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import android.service.wallpaper.WallpaperService
import android.view.SurfaceHolder
import com.thousandlabs.sunnydeck.data.Prefs
import com.thousandlabs.sunnydeck.data.VisualKind
import com.thousandlabs.sunnydeck.data.WallpaperStore
import java.io.File

/** Fond d'écran vidéo : lit en boucle, sans son, les vidéos cochées (une à la fois). */
class SunnyVideoWallpaperService : WallpaperService() {

    override fun onCreateEngine(): Engine = VideoEngine()

    private inner class VideoEngine : Engine(), SharedPreferences.OnSharedPreferenceChangeListener {
        private val handler = Handler(Looper.getMainLooper())
        private val prefs = Prefs.get(this@SunnyVideoWallpaperService)
        private var player: MediaPlayer? = null
        private var files: List<File> = emptyList()
        private var index = 0
        private var visible = false
        private var surfaceReady = false
        private val changeRunnable = Runnable { nextVideo() }

        override fun onCreate(surfaceHolder: SurfaceHolder) {
            super.onCreate(surfaceHolder)
            prefs.registerOnSharedPreferenceChangeListener(this)
            files = list()
        }

        override fun onDestroy() {
            prefs.unregisterOnSharedPreferenceChangeListener(this)
            handler.removeCallbacks(changeRunnable)
            stop()
            super.onDestroy()
        }

        private fun list() = WallpaperStore.active(this@SunnyVideoWallpaperService).filter { WallpaperStore.kind(it) == VisualKind.VIDEO }

        override fun onSurfaceCreated(holder: SurfaceHolder) {
            super.onSurfaceCreated(holder)
            surfaceReady = true
            play()
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            surfaceReady = false
            handler.removeCallbacks(changeRunnable)
            stop()
            super.onSurfaceDestroyed(holder)
        }

        override fun onVisibilityChanged(isVisible: Boolean) {
            visible = isVisible
            try {
                if (isVisible) player?.start() else player?.pause()
            } catch (t: Throwable) {
            }
            if (isVisible) schedule() else handler.removeCallbacks(changeRunnable)
        }

        override fun onSharedPreferenceChanged(p: SharedPreferences?, key: String?) {
            if (key == null || key == Prefs.WP_TICK) {
                files = list()
                index = 0
                play()
            } else {
                schedule()
            }
        }

        private fun schedule() {
            handler.removeCallbacks(changeRunnable)
            if (!visible || files.size < 2 || !prefs.getBoolean(Prefs.WP_CHANGE, true)) return
            val interval = prefs.getLong(Prefs.WP_INTERVAL + "_s", 30L).coerceAtLeast(3L) * 1000L
            handler.postDelayed(changeRunnable, interval)
        }

        private fun nextVideo() {
            if (files.isEmpty()) return
            index = if (prefs.getBoolean(Prefs.WP_SHUFFLE, true) && files.size > 2) {
                var n: Int
                do { n = files.indices.random() } while (n == index)
                n
            } else {
                (index + 1) % files.size
            }
            play()
        }

        private fun play() {
            stop()
            if (!surfaceReady || files.isEmpty()) return
            val f = files[index.coerceIn(0, files.size - 1)]
            try {
                val mp = MediaPlayer()
                mp.setSurface(surfaceHolder.surface)
                mp.setDataSource(f.absolutePath)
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
                stop()
            }
            schedule()
        }

        private fun stop() {
            try {
                player?.release()
            } catch (t: Throwable) {
            }
            player = null
        }
    }
}
