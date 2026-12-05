package com.chronomorph.livewp

import android.content.Context
import android.opengl.GLSurfaceView
import android.os.Handler
import android.os.Looper
import android.service.wallpaper.WallpaperService
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.SurfaceHolder

class LiveWallpaperService : WallpaperService() {
    override fun onCreateEngine(): Engine = GLEngine()

    inner class GLEngine : Engine() {
        private var glView: GLView? = null
        private var renderer: WpRenderer? = null
        private var audio: AudioController? = null
        private var cfg: Config = Config.default()
        private var visibleNow = false
        private var detector: GestureDetector? = null
        private val main = Handler(Looper.getMainLooper())

        private val listener: (Config) -> Unit = { c ->
            cfg = c
            renderer?.setConfig(c)
            main.post { audio?.sync(c, visibleNow) }
        }

        inner class GLView(ctx: Context) : GLSurfaceView(ctx) {
            override fun getHolder(): SurfaceHolder = surfaceHolder
            fun destroy() { super.onDetachedFromWindow() }
        }

        override fun onCreate(surfaceHolder: SurfaceHolder) {
            super.onCreate(surfaceHolder)
            surfaceHolder.setFormat(android.graphics.PixelFormat.RGBX_8888)
            val app = applicationContext
            cfg = Store.load(app)
            val r = WpRenderer(app, false)
            r.setConfig(cfg.deepCopy())
            renderer = r
            audio = AudioController(app)
            val v = GLView(this@LiveWallpaperService)
            v.setEGLContextClientVersion(2)
            v.setEGLConfigChooser(8, 8, 8, 0, 0, 0)
            v.setRenderer(r)
            v.renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
            glView = v
            Store.listeners.add(listener)
            setTouchEventsEnabled(true)
            detector = GestureDetector(app, object : GestureDetector.SimpleOnGestureListener() {
                override fun onDoubleTap(e: MotionEvent): Boolean {
                    if (cfg.tapSkip) renderer?.skipNext()
                    return true
                }
            })
        }

        override fun onVisibilityChanged(visible: Boolean) {
            super.onVisibilityChanged(visible)
            visibleNow = visible
            if (visible) {
                cfg = Store.load(applicationContext)
                renderer?.setConfig(cfg.deepCopy())
                glView?.onResume()
                renderer?.resumeMedia()
            } else {
                renderer?.pauseMedia()
                glView?.onPause()
            }
            audio?.sync(cfg, visible)
        }

        override fun onOffsetsChanged(xOffset: Float, yOffset: Float, xStep: Float, yStep: Float, xPixels: Int, yPixels: Int) {
            renderer?.scrollX = xOffset
        }

        override fun onTouchEvent(event: MotionEvent) {
            detector?.onTouchEvent(event)
        }

        override fun onDestroy() {
            Store.listeners.remove(listener)
            audio?.stop()
            renderer?.pauseMedia()
            glView?.destroy()
            renderer?.shutdown()
            glView = null; renderer = null
            super.onDestroy()
        }
    }
}
