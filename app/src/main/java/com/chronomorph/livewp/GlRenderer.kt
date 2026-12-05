package com.chronomorph.livewp

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.GLUtils
import android.os.BatteryManager
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.util.Log
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.Random
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

private class Prog(vs: String, fs: String) {
    val id: Int
    private val locs = HashMap<String, Int>()

    init {
        val v = compile(GLES20.GL_VERTEX_SHADER, vs)
        val f = compile(GLES20.GL_FRAGMENT_SHADER, fs)
        id = GLES20.glCreateProgram()
        GLES20.glAttachShader(id, v)
        GLES20.glAttachShader(id, f)
        GLES20.glBindAttribLocation(id, 0, "aPos")
        GLES20.glLinkProgram(id)
        val ok = IntArray(1)
        GLES20.glGetProgramiv(id, GLES20.GL_LINK_STATUS, ok, 0)
        if (ok[0] == 0) throw RuntimeException("link failed: " + GLES20.glGetProgramInfoLog(id))
    }

    private fun compile(type: Int, src: String): Int {
        val s = GLES20.glCreateShader(type)
        GLES20.glShaderSource(s, src)
        GLES20.glCompileShader(s)
        val ok = IntArray(1)
        GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, ok, 0)
        if (ok[0] == 0) throw RuntimeException("compile failed: " + GLES20.glGetShaderInfoLog(s))
        return s
    }

    fun u(n: String): Int = locs.getOrPut(n) { GLES20.glGetUniformLocation(id, n) }
}

class WpRenderer(val ctx: Context, val isPreview: Boolean) : GLSurfaceView.Renderer {
    companion object {
        private const val TAG = "CMRender"
        private const val MAX_VIDEOS = 4
    }

    val io: ExecutorService = Executors.newFixedThreadPool(2)
    private val mediaThread = HandlerThread("cm-media").also { it.start() }
    val media = Handler(mediaThread.looper)

    @Volatile private var pending: Config? = null
    @Volatile var scrollX = 0.5f
    @Volatile var kfScrub = -1L
    @Volatile private var jumpReq = false
    @Volatile var width = 1
    @Volatile var height = 1
    @Volatile var maxTex = 4096

    private var cur: Config = Config.default()
    private var order = IntArray(0)
    private var ev = KfEval(cur)
    private var timeOffset = 0L
    private val slots = ConcurrentHashMap<String, Slot>()
    private val used = HashSet<String>()

    private var mainProg: Prog? = null
    private var fxProg: Prog? = null
    private var sceneTex = 0
    private var sceneFbo = 0
    private var sceneOk = false
    var onError: ((String) -> Unit)? = null
    private var lastReported = ""
    private val ui = Handler(android.os.Looper.getMainLooper())

    private fun report(msg: String) {
        Log.e(TAG, msg)
        if (msg == lastReported) return
        lastReported = msg
        ui.post { onError?.invoke(msg) }
    }
    private var maskProg: Prog? = null
    private var overlayProg: Prog? = null
    private var oesProg: Prog? = null
    private val quad: FloatBuffer = ByteBuffer.allocateDirect(8 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().also {
        it.put(floatArrayOf(0f, 0f, 1f, 0f, 0f, 1f, 1f, 1f)); it.position(0)
    }

    private var ovBmp: Bitmap? = null
    private var ovCanvas: Canvas? = null
    private var ovTex = 0
    private var ovAlloc = false
    private val textPainter = TextPainter()
    private val xfA = FloatArray(4)
    private val xfB = FloatArray(4)
    private val single = Cell(0f, 0f, 1f, 1f)
    private var lastFrameNs = 0L
    private var lowBatt = false
    private var lastBattCheck = 0L
    private var shuffledFor = -1

    fun setConfig(c: Config) { pending = c }
    fun skipNext() { jumpReq = true }
    fun previewTransition() { jumpReq = true }

    fun pauseMedia() { for (s in slots.values) s.pause() }
    fun resumeMedia() { for (s in slots.values) s.resume() }

    fun shutdown() {
        for (s in slots.values) s.release(false)
        slots.clear()
        io.shutdownNow()
        media.post { mediaThread.quitSafely() }
    }

    // ---------------------------------------------------------------- GL lifecycle

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        for (s in slots.values) s.release(false)
        slots.clear(); used.clear()
        ovTex = 0; ovAlloc = false
        sceneTex = 0; sceneFbo = 0; sceneOk = false
        mainProg = try { Prog(Shaders.VERT, Shaders.CELL_FRAG) } catch (t: Throwable) { report("Cell shader failed: " + t.message); null }
        fxProg = try { Prog(Shaders.VERT, Shaders.FX_FRAG) } catch (t: Throwable) { report("Effects shader failed: " + t.message); null }
        maskProg = try { Prog(Shaders.VERT, Shaders.MASK_FRAG) } catch (t: Throwable) { report("Mask shader failed: " + t.message); null }
        overlayProg = try { Prog(Shaders.VERT, Shaders.OVERLAY_FRAG) } catch (t: Throwable) { report("Overlay shader failed: " + t.message); null }
        oesProg = try { Prog(Shaders.OES_VERT, Shaders.OES_FRAG) } catch (t: Throwable) { report("Video shader failed: " + t.message); null }
        val a = IntArray(1)
        GLES20.glGetIntegerv(GLES20.GL_MAX_TEXTURE_SIZE, a, 0)
        maxTex = if (a[0] > 0) a[0] else 2048
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
    }

    override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) {
        width = max(1, w); height = max(1, h)
        GLES20.glViewport(0, 0, width, height)
        ovBmp?.recycle(); ovBmp = null; ovCanvas = null; ovAlloc = false
        if (ovTex != 0) { GLES20.glDeleteTextures(1, intArrayOf(ovTex), 0); ovTex = 0 }
        makeScene(width, height)
    }

    private fun makeScene(w: Int, h: Int) {
        try {
            if (sceneFbo != 0) GLES20.glDeleteFramebuffers(1, intArrayOf(sceneFbo), 0)
            if (sceneTex != 0) GLES20.glDeleteTextures(1, intArrayOf(sceneTex), 0)
            sceneTex = newTexture()
            GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, w, h, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null)
            val f = IntArray(1)
            GLES20.glGenFramebuffers(1, f, 0)
            sceneFbo = f[0]
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, sceneFbo)
            GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, sceneTex, 0)
            val st = GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER)
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
            sceneOk = st == GLES20.GL_FRAMEBUFFER_COMPLETE
            if (!sceneOk) report("Offscreen buffer incomplete (status $st). Effects disabled.")
        } catch (t: Throwable) { sceneOk = false; report("Offscreen buffer failed: " + t.message) }
    }

    override fun onDrawFrame(gl: GL10?) {
        limitFps()
        try { frame() } catch (t: Throwable) { report("Frame error: " + Log.getStackTraceString(t)) }
    }

    private fun limitFps() {
        val c = cur
        var fps = c.fps.coerceIn(5, 60)
        val now = SystemClock.elapsedRealtime()
        if (c.batterySaver && now - lastBattCheck > 30_000L) {
            lastBattCheck = now
            try {
                val i: Intent? = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
                if (i != null) {
                    val lvl = i.getIntExtra(BatteryManager.EXTRA_LEVEL, 100); val sc = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
                    val st = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
                    val charging = st == BatteryManager.BATTERY_STATUS_CHARGING || st == BatteryManager.BATTERY_STATUS_FULL
                    lowBatt = !charging && lvl * 100f / max(1, sc) < 20f
                }
            } catch (_: Throwable) {}
        }
        if (c.batterySaver && lowBatt) fps = min(fps, 15)
        val target = 1_000_000_000L / fps
        val wait = target - (System.nanoTime() - lastFrameNs)
        if (wait > 1_000_000L) try { Thread.sleep(wait / 1_000_000L) } catch (_: InterruptedException) {}
        lastFrameNs = System.nanoTime()
    }

    // ---------------------------------------------------------------- config

    private fun applyConfig(c: Config) {
        cur = c
        ev = KfEval(c)
        val n = c.items.size
        order = IntArray(n) { it }
        if (c.shuffle && n > 1) {
            val rnd = Random(c.seed)
            for (i in n - 1 downTo 1) { val j = rnd.nextInt(i + 1); val t = order[i]; order[i] = order[j]; order[j] = t }
        }
    }

    private fun jumpToTransition(wall: Long, c: Config) {
        val interval = c.intervalMs()
        val tm = max(1L, min(c.transMs, interval))
        val t = max(0L, wall - c.startEpoch + timeOffset)
        val phase = t % interval
        val target = max(0L, interval - tm - 200L)
        timeOffset += if (phase <= target) target - phase else (interval - phase) + target
    }

    // ---------------------------------------------------------------- slots

    private fun getSlot(item: MediaItem, rw: Int, rh: Int): Slot? {
        val key = item.key()
        used.add(key)
        var s = slots[key]
        if (s != null && s.reloadable && (rw > s.reqW || rh > s.reqH)) { slots.remove(key); s.release(true); s = null }
        if (s == null) {
            s = try {
                if (item.kind == KIND_VIDEO) {
                    if (slots.values.count { it is VideoSlot } < MAX_VIDEOS) VideoSlot(this, item) else BitmapSlot(this, item, rw, rh, true)
                } else BitmapSlot(this, item, rw, rh, false)
            } catch (t: Throwable) { Log.w(TAG, "slot create failed", t); null }
            if (s == null) return null
            slots[key] = s
        }
        return s
    }

    private fun sweep() {
        val it = slots.entries.iterator()
        while (it.hasNext()) {
            val e = it.next()
            if (!used.contains(e.key)) { e.value.release(true); it.remove() }
        }
        used.clear()
    }

    fun newTexture(): Int {
        val a = IntArray(1)
        GLES20.glGenTextures(1, a, 0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, a[0])
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        return a[0]
    }

    fun copyOes(oes: Int, mat: FloatArray, fbo: Int, w: Int, h: Int) {
        val p = oesProg ?: return
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fbo)
        GLES20.glViewport(0, 0, w, h)
        GLES20.glDisable(GLES20.GL_BLEND)
        GLES20.glUseProgram(p.id)
        GLES20.glUniformMatrix4fv(p.u("uMat"), 1, false, mat, 0)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oes)
        GLES20.glUniform1i(p.u("uTex"), 0)
        drawQuad()
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
    }

    private fun drawQuad() {
        GLES20.glEnableVertexAttribArray(0)
        GLES20.glVertexAttribPointer(0, 2, GLES20.GL_FLOAT, false, 0, quad)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
    }

    // ---------------------------------------------------------------- frame

    private fun fitTransform(out: FloatArray, fit: Int, cw: Float, ch: Float, iw: Float, ih: Float, zoom: Float, px: Float, py: Float) {
        val ca = cw / ch; val ia = iw / ih
        var sx = 1f; var sy = 1f
        when (fit) {
            0 -> if (ia > ca) sx = ca / ia else sy = ia / ca
            1 -> if (ia > ca) sy = ia / ca else sx = ca / ia
            else -> {}
        }
        sx /= zoom; sy /= zoom
        out[0] = sx; out[1] = sy
        out[2] = 0.5f - 0.5f * sx + px * 0.5f * kotlin.math.abs(1f - sx)
        out[3] = 0.5f - 0.5f * sy + py * 0.5f * kotlin.math.abs(1f - sy)
    }

    private fun col4(p: Prog, name: String, c: Int, premulBorder: Boolean = false) {
        GLES20.glUniform4f(p.u(name), Color.red(c) / 255f, Color.green(c) / 255f, Color.blue(c) / 255f, Color.alpha(c) / 255f)
    }

    private fun frame() {
        val np = pending
        if (np != null) { pending = null; applyConfig(np) }
        val c = cur
        val W = width; val H = height
        val wall = System.currentTimeMillis()
        if (jumpReq) { jumpReq = false; jumpToTransition(wall, c) }
        val interval = c.intervalMs()
        val tt = max(0L, wall - c.startEpoch + timeOffset)
        val idx = tt / interval
        val phase = tt % interval
        val tm = max(1L, min(c.transMs, interval))
        var prog = if (phase >= interval - tm) (phase - (interval - tm)).toFloat() / tm.toFloat() else 0f
        prog = prog.coerceIn(0f, 1f)
        val elapsed = SystemClock.elapsedRealtime()
        val ts = (elapsed % 3_600_000L) / 1000f
        ev.t = if (kfScrub >= 0L) kfScrub else elapsed % c.kfMs

        val n = c.items.size
        val cells: List<Cell> = if (c.cells.isEmpty()) listOf(single) else c.cells
        val collage = c.cells.isNotEmpty()
        val gp = if (collage) c.gap * min(W, H) / 2f else 0f

        // ---- choose and request slots
        val cnt = cells.size
        val slotA = arrayOfNulls<Slot>(cnt)
        val slotB = arrayOfNulls<Slot>(cnt)
        val itemA = arrayOfNulls<MediaItem>(cnt)
        val itemB = arrayOfNulls<MediaItem>(cnt)
        if (n > 0) {
            for (pass in 0..1) {
                for (k in 0 until cnt) {
                    val cell = cells[k]
                    val cw = max(4f, cell.w * W - 2 * gp); val ch = max(4f, cell.h * H - 2 * gp)
                    val zf = max(1f, max(c.zoom, if (c.kenBurns || c.parallax > 0f) 1.25f else 1f))
                    val rw = (((cw * zf) / 64f).toInt() + 1) * 64; val rh = (((ch * zf) / 64f).toInt() + 1) * 64
                    val ia: Int; val ib: Int
                    if (cell.media in 0 until n) { ia = cell.media; ib = ia }
                    else { ia = order[((idx + k) % n).toInt()]; ib = order[((idx + k + 1) % n).toInt()] }
                    if (pass == 0) { itemA[k] = c.items[ia]; slotA[k] = getSlot(c.items[ia], rw, rh) }
                    else if (ib != ia) { itemB[k] = c.items[ib]; slotB[k] = getSlot(c.items[ib], rw, rh) }
                }
            }
        }
        sweep()

        // ---- primary slot audio
        var primary: Slot? = null
        if (cnt > 0) primary = if (prog < 0.5f) slotA[0] else (slotB[0] ?: slotA[0])
        for (s in slots.values) {
            s.update(elapsed)
            s.setVolume(if (c.videoAudio && s === primary) 1f else 0f)
        }

        // ---- draw cells (into the offscreen scene when effects are available)
        val mp = mainProg
        val fp = fxProg
        val useScene = sceneOk && fp != null
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, if (useScene) sceneFbo else 0)
        GLES20.glViewport(0, 0, W, H)
        GLES20.glClearColor(Color.red(c.bg) / 255f, Color.green(c.bg) / 255f, Color.blue(c.bg) / 255f, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA)

        val hue = ev.n("g", "hue", c.hue); val sat = ev.n("g", "sat", c.sat)
        val bright = ev.n("g", "bright", c.bright); val contrast = ev.n("g", "contrast", c.contrast)
        val blur = ev.n("g", "blur", c.blur); val vig = ev.n("g", "vignette", c.vignette)
        val glitch = ev.n("g", "glitch", c.glitch)
        var zoom = ev.n("g", "zoom", c.zoom)
        var panX = c.panX
        var panY = c.panY
        if (c.kenBurns) { val kb = ts * 0.15f; zoom *= 1.1f + 0.08f * sin(kb); panX += 0.6f * sin(kb * 0.7f); panY += 0.4f * cos(kb * 0.5f) }
        if (c.parallax > 0f) { zoom = max(zoom, 1f + 0.2f * c.parallax); panX += (scrollX - 0.5f) * 2f * c.parallax }

        if (mp != null && n > 0) {
            GLES20.glUseProgram(mp.id)
            col4(mp, "uBorder", c.borderColor)
            col4(mp, "uBg", c.bg)
            GLES20.glUniform1f(mp.u("uTime"), ts % 600f)
            GLES20.glUniform1i(mp.u("uTexA"), 0)
            GLES20.glUniform1i(mp.u("uTexB"), 1)

            var trType = c.trans
            if (c.transRandom) { val hsh = ((idx * 2654435761L) ushr 7) and 0x7fffffffL; trType = 1 + (hsh % (TRANSITIONS.size - 1)).toInt() }
            val radiusPx = if (collage) c.radius * min(W, H) * 0.25f else 0f
            val borderPx = if (collage) c.border * min(W, H) * 0.03f else 0f

            for (k in 0 until cnt) {
                val a = slotA[k] ?: continue
                if (!a.ready) continue
                val cell = cells[k]
                val cx = cell.x * W + gp; val cy = cell.y * H + gp
                val cw = max(4f, cell.w * W - 2 * gp); val ch = max(4f, cell.h * H - 2 * gp)
                var b = slotB[k]
                var p = prog
                if (b == null || !b.ready) { b = a; p = 0f }
                val itA = itemA[k]!!; val itB = itemB[k] ?: itA
                val fit = if (collage) cell.fit else c.fit
                fitTransform(xfA, fit, cw, ch, a.w.toFloat(), a.h.toFloat(), zoom, panX, panY)
                fitTransform(xfB, fit, cw, ch, b.w.toFloat(), b.h.toFloat(), zoom, panX, panY)
                GLES20.glUniform4f(mp.u("uRect"), cx / W, cy / H, cw / W, ch / H)
                GLES20.glUniform4f(mp.u("uXfA"), xfA[0], xfA[1], xfA[2], xfA[3])
                GLES20.glUniform4f(mp.u("uXfB"), xfB[0], xfB[1], xfB[2], xfB[3])
                // global sharpen + per-file enhance + automatic crispness boost for images shown above native size
                val upA = cw / max(1f, a.w * xfA[0]); val upB = cw / max(1f, b.w * xfB[0])
                val autoA = if (itA.kind == KIND_THEME) 0f else ((upA - 1.05f) * 0.5f).coerceIn(0f, 0.45f)
                val autoB = if (itB.kind == KIND_THEME) 0f else ((upB - 1.05f) * 0.5f).coerceIn(0f, 0.45f)
                GLES20.glUniform1f(mp.u("uEnhA"), c.sharpen + (if (c.enhanceAll) max(itA.enhance, 0.6f) else itA.enhance) + autoA)
                GLES20.glUniform1f(mp.u("uEnhB"), c.sharpen + (if (c.enhanceAll) max(itB.enhance, 0.6f) else itB.enhance) + autoB)
                GLES20.glUniform4f(mp.u("uInvSz"), 1f / a.w, 1f / a.h, 1f / b.w, 1f / b.h)
                GLES20.glUniform1f(mp.u("uProg"), p)
                GLES20.glUniform1i(mp.u("uTrans"), trType)
                GLES20.glUniform1f(mp.u("uAspect"), cw / ch)
                GLES20.glUniform4f(mp.u("uCell"), cw, ch, radiusPx, borderPx)
                GLES20.glActiveTexture(GLES20.GL_TEXTURE0); GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, a.tex)
                GLES20.glActiveTexture(GLES20.GL_TEXTURE1); GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, b.tex)
                drawQuad()
            }
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        }

        // ---- effects pass: scene -> screen
        if (useScene && fp != null) {
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
            GLES20.glViewport(0, 0, W, H)
            GLES20.glDisable(GLES20.GL_BLEND)
            GLES20.glUseProgram(fp.id)
            GLES20.glUniform4f(fp.u("uRect"), 0f, 0f, 1f, 1f)
            GLES20.glUniform1f(fp.u("uTime"), ts % 600f)
            GLES20.glUniform1f(fp.u("uAspect"), W.toFloat() / H.toFloat())
            GLES20.glUniform2f(fp.u("uRes"), W.toFloat(), H.toFloat())
            GLES20.glUniform4f(fp.u("uAdj"), (hue * PI / 180.0).toFloat(), sat, bright, contrast)
            GLES20.glUniform4f(fp.u("uFx1"), blur, vig, c.grain, c.sepia)
            GLES20.glUniform4f(fp.u("uFx2"), c.gray, c.poster, c.pixel, c.scan)
            GLES20.glUniform4f(fp.u("uFx3"), c.chroma, c.wave, glitch, 0f)
            GLES20.glUniform1i(fp.u("uScene"), 0)
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, sceneTex)
            drawQuad()
            GLES20.glEnable(GLES20.GL_BLEND)
        }

        // ---- gradient mask
        val mk = maskProg
        if (c.maskOn && mk != null) {
            GLES20.glUseProgram(mk.id)
            GLES20.glUniform4f(mk.u("uRect"), 0f, 0f, 1f, 1f)
            col4(mk, "uC1", ev.c("g", "maskC1", c.maskC1)); col4(mk, "uC2", ev.c("g", "maskC2", c.maskC2))
            GLES20.glUniform1f(mk.u("uAng"), (ev.n("g", "maskAng", c.maskAngle) * PI / 180.0).toFloat())
            GLES20.glUniform1f(mk.u("uPos"), c.maskPos)
            GLES20.glUniform1f(mk.u("uOp"), ev.n("g", "maskOp", c.maskOpacity))
            GLES20.glUniform1f(mk.u("uRadial"), if (c.maskRadial) 1f else 0f)
            drawQuad()
        }

        // ---- text overlay
        val op = overlayProg
        if (c.texts.isNotEmpty() && op != null) drawText(c, op, W, H, wall - c.startEpoch + timeOffset, ts)
    }

    private fun drawText(c: Config, op: Prog, W: Int, H: Int, nowMs: Long, ts: Float) {
        val sc = min(1f, 1920f / max(W, H).toFloat())
        val ow = max(2, (W * sc).toInt()); val oh = max(2, (H * sc).toInt())
        var bmp = ovBmp
        if (bmp == null || bmp.width != ow || bmp.height != oh) {
            bmp?.recycle()
            bmp = Bitmap.createBitmap(ow, oh, Bitmap.Config.ARGB_8888)
            ovBmp = bmp; ovCanvas = Canvas(bmp); ovAlloc = false
        }
        val cv = ovCanvas ?: return
        bmp.eraseColor(Color.TRANSPARENT)
        textPainter.draw(cv, ow, oh, c, ev, max(0L, nowMs), ts)
        if (ovTex == 0) ovTex = newTexture()
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, ovTex)
        if (!ovAlloc) { GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bmp, 0); ovAlloc = true }
        else GLUtils.texSubImage2D(GLES20.GL_TEXTURE_2D, 0, 0, 0, bmp)
        GLES20.glUseProgram(op.id)
        GLES20.glUniform4f(op.u("uRect"), 0f, 0f, 1f, 1f)
        GLES20.glUniform1i(op.u("uTex"), 0)
        drawQuad()
    }
}
