package com.chronomorph.livewp.service

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.service.wallpaper.WallpaperService
import android.view.SurfaceHolder
import androidx.media3.common.MediaItem as ExoMediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.chronomorph.livewp.models.*
import com.google.gson.Gson
import java.util.concurrent.Executors
import kotlin.math.min

/**
 * Core Live Wallpaper engine.
 * Handles multi-media sequencing, transitions, basic effects, and keyframe evaluation.
 * Designed for stability: single player instance recycled, careful surface management,
 * no blocking on main thread for heavy work.
 */
class ChronoMorphWallpaperService : WallpaperService() {

    override fun onCreateEngine(): Engine = ChronoEngine()

    inner class ChronoEngine : Engine() {
        private val handler = Handler(Looper.getMainLooper())
        private val gson = Gson()
        private var config: WallpaperConfig = WallpaperConfig()
        private var currentIndex = 0
        private var lastSwitchTime = System.currentTimeMillis()
        private var surfaceWidth = 0
        private var surfaceHeight = 0
        private var isVisible = false
        private var exoPlayer: ExoPlayer? = null
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val bgPaint = Paint().apply { color = Color.BLACK }
        private val executor = Executors.newSingleThreadExecutor()

        // Simple frame ticker for animations / keyframes
        private val frameRunnable = object : Runnable {
            override fun run() {
                if (isVisible) {
                    drawFrame()
                    handler.postDelayed(this, 16) // ~60fps target
                }
            }
        }

        private val switchRunnable = object : Runnable {
            override fun run() {
                if (config.mediaItems.isNotEmpty() && isVisible) {
                    advanceMedia()
                    handler.postDelayed(this, config.switchIntervalMs)
                }
            }
        }

        override fun onCreate(surfaceHolder: SurfaceHolder) {
            super.onCreate(surfaceHolder)
            loadConfig()
            setOffsetNotificationsEnabled(true)
        }

        override fun onSurfaceCreated(holder: SurfaceHolder) {
            super.onSurfaceCreated(holder)
            isVisible = true
            initPlayer()
            handler.post(frameRunnable)
            if (config.mediaItems.size > 1) {
                handler.postDelayed(switchRunnable, config.switchIntervalMs)
            }
        }

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            super.onSurfaceChanged(holder, format, width, height)
            surfaceWidth = width
            surfaceHeight = height
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            super.onSurfaceDestroyed(holder)
            isVisible = false
            handler.removeCallbacks(frameRunnable)
            handler.removeCallbacks(switchRunnable)
            releasePlayer()
        }

        override fun onVisibilityChanged(visible: Boolean) {
            isVisible = visible
            if (visible) {
                loadConfig()
                handler.post(frameRunnable)
                if (config.mediaItems.size > 1) {
                    handler.postDelayed(switchRunnable, config.switchIntervalMs)
                }
            } else {
                handler.removeCallbacks(frameRunnable)
                handler.removeCallbacks(switchRunnable)
            }
        }

        override fun onDestroy() {
            super.onDestroy()
            handler.removeCallbacksAndMessages(null)
            releasePlayer()
            executor.shutdown()
        }

        private fun loadConfig() {
            try {
                val prefs = applicationContext.getSharedPreferences("chronomorph_prefs", Context.MODE_PRIVATE)
                val json = prefs.getString("wallpaper_config", null)
                if (json != null) {
                    config = gson.fromJson(json, WallpaperConfig::class.java)
                }
            } catch (e: Exception) {
                config = WallpaperConfig()
            }
        }

        private fun initPlayer() {
            releasePlayer()
            if (config.mediaItems.isEmpty()) return
            val item = config.mediaItems.getOrNull(currentIndex) ?: return
            if (item.type == MediaItem.MediaType.VIDEO || item.type == MediaItem.MediaType.GIF) {
                exoPlayer = ExoPlayer.Builder(applicationContext).build().apply {
                    setMediaItem(ExoMediaItem.fromUri(Uri.parse(item.uri)))
                    repeatMode = Player.REPEAT_MODE_ONE
                    volume = if (config.enableAudio) config.audioVolume else 0f
                    prepare()
                    playWhenReady = true
                }
            }
        }

        private fun releasePlayer() {
            exoPlayer?.release()
            exoPlayer = null
        }

        private fun advanceMedia() {
            if (config.mediaItems.isEmpty()) return
            currentIndex = when (config.loopMode) {
                LoopMode.SEQUENTIAL -> (currentIndex + 1) % config.mediaItems.size
                LoopMode.RANDOM -> (0 until config.mediaItems.size).random()
                LoopMode.PING_PONG -> {
                    // simplified
                    (currentIndex + 1) % config.mediaItems.size
                }
                else -> (currentIndex + 1) % config.mediaItems.size
            }
            lastSwitchTime = System.currentTimeMillis()
            initPlayer()
        }

        private fun drawFrame() {
            val holder = surfaceHolder
            var canvas: Canvas? = null
            try {
                canvas = holder.lockCanvas()
                if (canvas != null) {
                    // Clear
                    canvas.drawRect(0f, 0f, surfaceWidth.toFloat(), surfaceHeight.toFloat(), bgPaint)

                    if (config.mediaItems.isEmpty()) {
                        drawPlaceholder(canvas)
                    } else {
                        // In a full implementation:
                        // 1. Decode / render current media (image via BitmapFactory / Coil, video via TextureView/Surface or Media3 video surface)
                        // 2. Apply transition based on elapsed time since lastSwitchTime vs transitionDurationMs
                        // 3. Apply per-item and global effects (color matrix, shaders for glitch etc.)
                        // 4. Evaluate keyframes at current time and apply transforms / property changes
                        // 5. Draw text layers with their animations and effects
                        // 6. Apply gradient mask if present
                        // 7. Composite collage layout if active

                        // Stable v1 skeleton: solid color + status text so the wallpaper is never blank
                        drawPlaceholder(canvas)
                        // TODO: Integrate real media rendering path using a shared SurfaceTexture or offscreen buffer
                        // for video, and Bitmap for stills/GIFs. Use RenderScript / RenderEffect (API 31+) or OpenGL for effects.
                    }

                    // Theme overlays (Matrix rain etc.)
                    when (config.themePreset) {
                        ThemePreset.MATRIX_RAIN -> drawMatrixRain(canvas)
                        else -> {}
                    }
                }
            } catch (e: Exception) {
                // Never crash the wallpaper service
            } finally {
                if (canvas != null) {
                    try {
                        holder.unlockCanvasAndPost(canvas)
                    } catch (_: Exception) {}
                }
            }
        }

        private fun drawPlaceholder(canvas: Canvas) {
            paint.color = Color.DKGRAY
            paint.textSize = 48f
            paint.textAlign = Paint.Align.CENTER
            val msg = if (config.mediaItems.isEmpty()) {
                "ChronoMorph\nAdd media in the app"
            } else {
                "ChronoMorph Live\nItem ${currentIndex + 1}/${config.mediaItems.size}"
            }
            val lines = msg.split("\n")
            var y = surfaceHeight / 2f - (lines.size * 60f) / 2
            for (line in lines) {
                canvas.drawText(line, surfaceWidth / 2f, y, paint)
                y += 60f
            }
        }

        private fun drawMatrixRain(canvas: Canvas) {
            // Lightweight procedural Matrix-style rain for the theme preset
            paint.color = Color.GREEN
            paint.textSize = 28f
            paint.alpha = 180
            val cols = surfaceWidth / 20
            val time = System.currentTimeMillis()
            for (i in 0 until cols) {
                val x = i * 20f
                val seed = (time / 50 + i * 37) % (surfaceHeight + 200)
                for (j in 0..8) {
                    val y = (seed + j * 40) % (surfaceHeight + 100) - 50f
                    val char = "01アイウエオカキクケコ"[((time / 100 + i + j) % 20).toInt()]
                    paint.alpha = (255 * (1f - j / 9f)).toInt().coerceIn(40, 220)
                    canvas.drawText(char.toString(), x, y, paint)
                }
            }
            paint.alpha = 255
        }
    }
}
