package com.chronomorph.livewp

import android.content.Context
import android.graphics.*
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.media.AudioAttributes
import android.media.ExifInterface
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.net.Uri
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.opengl.GLUtils
import android.os.Build
import android.util.Log
import android.view.Surface
import kotlin.math.max
import kotlin.math.min

object Loader {
    private const val TAG = "CMLoader"

    fun scaleFor(iw: Int, ih: Int, reqW: Int, reqH: Int, maxTex: Int): Float {
        var s = max(reqW.toFloat() / iw, reqH.toFloat() / ih)
        s = min(1f, s) // never upscale, never drop below what the target needs
        val cap = min(maxTex, 4096).toFloat() / max(iw, ih)
        return max(0.02f, min(s, cap))
    }

    fun decodeImage(ctx: Context, uri: Uri, reqW: Int, reqH: Int, maxTex: Int): Bitmap? {
        try {
            if (Build.VERSION.SDK_INT >= 28) {
                val src = ImageDecoder.createSource(ctx.contentResolver, uri)
                return ImageDecoder.decodeBitmap(src) { dec, info, _ ->
                    val iw = info.size.width; val ih = info.size.height
                    val s = scaleFor(iw, ih, reqW, reqH, maxTex)
                    if (s < 1f) dec.setTargetSize(max(1, (iw * s).toInt()), max(1, (ih * s).toInt()))
                    dec.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE)
                    dec.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB))
                }
            }
            val o = BitmapFactory.Options(); o.inJustDecodeBounds = true
            ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o) }
            if (o.outWidth <= 0) return null
            val s = scaleFor(o.outWidth, o.outHeight, reqW, reqH, maxTex)
            var sample = 1
            while (s * sample * 2f <= 1f) sample *= 2
            val o2 = BitmapFactory.Options(); o2.inSampleSize = sample; o2.inPreferredConfig = Bitmap.Config.ARGB_8888
            var bmp = ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o2) } ?: return null
            var deg = 0
            try {
                ctx.contentResolver.openInputStream(uri)?.use {
                    val ex = ExifInterface(it)
                    deg = when (ex.getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)) { 6 -> 90; 3 -> 180; 8 -> 270; else -> 0 }
                }
            } catch (_: Throwable) {}
            if (deg != 0) {
                val m = Matrix(); m.postRotate(deg.toFloat())
                val r = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
                if (r !== bmp) { bmp.recycle(); bmp = r }
            }
            return bmp
        } catch (t: Throwable) {
            Log.w(TAG, "decode failed $uri", t); return null
        }
    }

    fun videoFrame(ctx: Context, uri: Uri, maxSide: Int): Bitmap? {
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(ctx, uri)
            var b = r.getFrameAtTime(500_000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC) ?: r.getFrameAtTime(0)
            if (b != null && max(b.width, b.height) > maxSide) {
                val k = maxSide.toFloat() / max(b.width, b.height)
                val s = Bitmap.createScaledBitmap(b, max(1, (b.width * k).toInt()), max(1, (b.height * k).toInt()), true)
                if (s !== b) { b.recycle(); b = s }
            }
            b
        } catch (t: Throwable) { null } finally { try { r.release() } catch (_: Throwable) {} }
    }
}

abstract class Slot(val r: WpRenderer, val item: MediaItem, var reqW: Int, var reqH: Int) {
    var tex = 0
    var w = 1
    var h = 1
    @Volatile var ready = false
    open val reloadable: Boolean get() = false
    open fun update(now: Long) {}
    open fun setVolume(v: Float) {}
    open fun pause() {}
    open fun resume() {}
    abstract fun release(gl: Boolean)

    protected fun newTex(): Int {
        val a = IntArray(1)
        GLES20.glGenTextures(1, a, 0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, a[0])
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        return a[0]
    }
}

/** Static images, GIFs (animated on API 28+), video posters and procedural themes. */
class BitmapSlot(r: WpRenderer, item: MediaItem, reqW: Int, reqH: Int, private val poster: Boolean) : Slot(r, item, reqW, reqH) {
    @Volatile private var pending: Bitmap? = null
    @Volatile private var anim: Drawable? = null
    @Volatile private var failed = false
    @Volatile private var released = false
    private var animBmp: Bitmap? = null
    private var animCanvas: Canvas? = null
    private var theme: ThemePainter? = null
    private var lastDraw = 0L
    private var allocated = false
    override val reloadable: Boolean get() = item.kind == KIND_IMAGE || poster

    init {
        val uri = Uri.parse(item.uri)
        if (item.kind == KIND_THEME) {
            theme = ThemePainter(item.themeId, item.color)
            val sc = min(1f, 2400f / max(r.width, r.height))
            w = max(240, (r.width * sc).toInt()); h = max(240, (r.height * sc).toInt())
        } else {
            r.io.execute {
                try {
                    if (released) return@execute
                    if (poster) {
                        pending = Loader.videoFrame(r.ctx, uri, 1280)
                    } else if (item.kind == KIND_GIF && Build.VERSION.SDK_INT >= 28) {
                        val src = ImageDecoder.createSource(r.ctx.contentResolver, uri)
                        val d = ImageDecoder.decodeDrawable(src) { dec, info, _ ->
                            val iw = info.size.width; val ih = info.size.height
                            val s = Loader.scaleFor(iw, ih, reqW, reqH, r.maxTex)
                            if (s < 1f) dec.setTargetSize(max(1, (iw * s).toInt()), max(1, (ih * s).toInt()))
                        }
                        if (d is AnimatedImageDrawable) {
                            d.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
                            d.setCallback(object : Drawable.Callback {
                                override fun invalidateDrawable(who: Drawable) {}
                                override fun scheduleDrawable(who: Drawable, what: Runnable, `when`: Long) {}
                                override fun unscheduleDrawable(who: Drawable, what: Runnable) {}
                            })
                            d.start()
                            anim = d
                        } else {
                            pending = Loader.decodeImage(r.ctx, uri, reqW, reqH, r.maxTex)
                        }
                    } else {
                        pending = Loader.decodeImage(r.ctx, uri, reqW, reqH, r.maxTex)
                    }
                    if (pending == null && anim == null) failed = true
                } catch (t: Throwable) { failed = true }
            }
        }
    }

    override fun update(now: Long) {
        if (released || failed) return
        val pb = pending
        if (pb != null) {
            pending = null
            try {
                if (tex == 0) tex = newTex() else GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex)
                GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, pb, 0)
                w = pb.width; h = pb.height; ready = true
            } catch (t: Throwable) { failed = true }
            pb.recycle()
            return
        }
        val d = anim
        val th = theme
        if (d == null && th == null) return
        if (now - lastDraw < 33) return
        lastDraw = now
        try {
            if (animBmp == null) {
                val bw = if (d != null) max(1, d.intrinsicWidth) else w
                val bh = if (d != null) max(1, d.intrinsicHeight) else h
                animBmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
                animCanvas = Canvas(animBmp!!)
                w = bw; h = bh
                tex = newTex()
            }
            val b = animBmp!!; val c = animCanvas!!
            if (d != null) {
                b.eraseColor(Color.TRANSPARENT)
                d.setBounds(0, 0, b.width, b.height); d.draw(c)
            } else th!!.draw(c, b.width, b.height, now)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex)
            if (!allocated) { GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, b, 0); allocated = true }
            else GLUtils.texSubImage2D(GLES20.GL_TEXTURE_2D, 0, 0, 0, b)
            ready = true
        } catch (t: Throwable) { failed = true }
    }

    override fun release(gl: Boolean) {
        released = true
        try { (anim as? AnimatedImageDrawable)?.stop() } catch (_: Throwable) {}
        anim = null
        pending?.recycle(); pending = null
        animBmp?.recycle(); animBmp = null
        if (gl && tex != 0) { GLES20.glDeleteTextures(1, intArrayOf(tex), 0) }
        tex = 0; ready = false
    }
}

/** Plays a video into an external texture, then copies each frame to a regular 2D texture. */
class VideoSlot(r: WpRenderer, item: MediaItem) : Slot(r, item, 0, 0) {
    private var oes = 0
    private var st: SurfaceTexture? = null
    private var surf: Surface? = null
    private var fbo = 0
    private var mp: MediaPlayer? = null
    @Volatile private var frame = false
    @Volatile private var vw = 0
    @Volatile private var vh = 0
    @Volatile private var failed = false
    @Volatile private var released = false
    private var vol = -1f
    private val m = FloatArray(16)

    init {
        val a = IntArray(1)
        GLES20.glGenTextures(1, a, 0)
        oes = a[0]
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oes)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        val s = SurfaceTexture(oes)
        s.setOnFrameAvailableListener({ frame = true }, r.media)
        st = s
        val sf = Surface(s)
        surf = sf
        r.media.post {
            if (released) return@post
            try {
                val p = MediaPlayer()
                p.setSurface(sf)
                p.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MOVIE).build())
                p.setDataSource(r.ctx, Uri.parse(item.uri))
                p.isLooping = true
                p.setVolume(0f, 0f)
                p.setOnVideoSizeChangedListener { _, vw0, vh0 -> if (vw0 > 0 && vh0 > 0) { vw = vw0; vh = vh0 } }
                p.setOnPreparedListener { pl -> try { if (!released) pl.start() } catch (_: Throwable) { failed = true } }
                p.setOnErrorListener { _, _, _ -> failed = true; true }
                mp = p
                p.prepareAsync()
            } catch (t: Throwable) { failed = true }
        }
    }

    private fun makeFbo() {
        val k = min(1f, 1920f / max(vw, vh).toFloat())
        w = max(2, (vw * k).toInt()); h = max(2, (vh * k).toInt())
        tex = newTex()
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, w, h, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null)
        val f = IntArray(1)
        GLES20.glGenFramebuffers(1, f, 0)
        fbo = f[0]
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fbo)
        GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, tex, 0)
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
    }

    override fun update(now: Long) {
        if (released || failed) return
        val s = st ?: return
        try {
            if (fbo == 0 && vw > 0 && vh > 0) makeFbo()
            if (frame) {
                frame = false
                s.updateTexImage()
                if (fbo != 0) {
                    s.getTransformMatrix(m)
                    r.copyOes(oes, m, fbo, w, h)
                    ready = true
                }
            }
        } catch (t: Throwable) { failed = true }
    }

    override fun setVolume(v: Float) {
        if (v == vol) return
        vol = v
        val p = mp ?: return
        r.media.post { try { p.setVolume(v, v) } catch (_: Throwable) {} }
    }

    override fun pause() { val p = mp ?: return; r.media.post { try { if (p.isPlaying) p.pause() } catch (_: Throwable) {} } }
    override fun resume() { val p = mp ?: return; r.media.post { try { if (!p.isPlaying) p.start() } catch (_: Throwable) {} } }

    override fun release(gl: Boolean) {
        released = true
        val p = mp; mp = null
        val sf = surf; val s = st
        surf = null; st = null
        r.media.post {
            try { p?.stop() } catch (_: Throwable) {}
            try { p?.release() } catch (_: Throwable) {}
            try { sf?.release() } catch (_: Throwable) {}
            try { s?.release() } catch (_: Throwable) {}
        }
        if (gl) {
            if (fbo != 0) GLES20.glDeleteFramebuffers(1, intArrayOf(fbo), 0)
            if (tex != 0) GLES20.glDeleteTextures(1, intArrayOf(tex), 0)
            if (oes != 0) GLES20.glDeleteTextures(1, intArrayOf(oes), 0)
        }
        fbo = 0; tex = 0; oes = 0; ready = false
    }
}
