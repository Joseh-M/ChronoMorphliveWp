package com.chronomorph.livewp

import android.graphics.*
import kotlin.math.*

class Xf {
    var a = 1f; var dx = 0f; var dy = 0f; var sx = 1f; var sy = 1f; var rot = 0f; var skew = 0f
    fun reset() { a = 1f; dx = 0f; dy = 0f; sx = 1f; sy = 1f; rot = 0f; skew = 0f }
}

object TextAnim {
    val names = listOf(
        "None", "Fade In", "From Left", "From Right", "From Below", "From Above", "Zoom In", "Zoom Out", "Rotate In", "Bounce In",
        "Typewriter", "Wave", "Shake", "Pulse", "Flip X", "Flip Y", "Spiral In", "Drop In", "Rise Up", "Swing",
        "Jitter", "Blink", "Glitch", "Neon Flicker", "Elastic", "Rubber Band", "Tada", "Wobble", "Jello", "Heartbeat",
        "Float", "Spin", "Scatter In", "Cascade", "Reveal Left", "Reveal Right", "Unfold", "Rain", "Fall Out", "Vortex",
        "Stretch In", "Squash", "Skew In", "Pop", "Zig-Zag", "Orbit", "Breathing", "Zoom Away", "Cannon", "Dissolve"
    )

    private fun eo(x: Float): Float { val y = 1f - x; return 1f - y * y * y }
    private fun back(x: Float): Float { val c1 = 1.70158f; val c3 = c1 + 1f; val y = x - 1f; return 1f + c3 * y * y * y + c1 * y * y }
    private fun bounce(x0: Float): Float {
        var x = x0; val n1 = 7.5625f; val d1 = 2.75f
        return if (x < 1f / d1) n1 * x * x
        else if (x < 2f / d1) { x -= 1.5f / d1; n1 * x * x + 0.75f }
        else if (x < 2.5f / d1) { x -= 2.25f / d1; n1 * x * x + 0.9375f }
        else { x -= 2.625f / d1; n1 * x * x + 0.984375f }
    }
    private fun elastic(x: Float): Float = if (x <= 0f) 0f else if (x >= 1f) 1f else (2.0.pow(-10.0 * x) * sin((x * 10.0 - 0.75) * (2.0 * PI / 3.0)) + 1.0).toFloat()
    private fun hash(a: Int, b: Int): Float { val s = sin(a * 12.9898 + b * 78.233) * 43758.5453; return (s - floor(s)).toFloat() }
    private fun stg(p: Float, f: Float, spread: Float): Float = (p * (1f + spread) - f * spread).coerceIn(0f, 1f)

    fun eval(id: Int, p: Float, i: Int, n: Int, ts: Float, o: Xf) {
        o.reset()
        val f = if (n <= 1) 0f else i.toFloat() / (n - 1).toFloat()
        val q = stg(p, f, 0.6f)
        val e = eo(q)
        val pi = PI.toFloat()
        when (id) {
            0 -> {}
            1 -> o.a = q
            2 -> { o.a = q; o.dx = -(1f - e) * 1.5f }
            3 -> { o.a = q; o.dx = (1f - e) * 1.5f }
            4 -> { o.a = q; o.dy = (1f - e) * 1.5f }
            5 -> { o.a = q; o.dy = -(1f - e) * 1.5f }
            6 -> { val s = back(q); o.a = min(1f, q * 2f); o.sx = s; o.sy = s }
            7 -> { val s = 1f + (1f - e) * 3f; o.a = q; o.sx = s; o.sy = s }
            8 -> { o.a = q; o.rot = -(1f - e) * 180f; o.sx = e; o.sy = e }
            9 -> { o.a = min(1f, q * 4f); o.dy = -(1f - bounce(q)) * 2f }
            10 -> o.a = if (i < p * n) 1f else 0f
            11 -> { o.dy = sin(ts * 4f + i * 0.6f) * 0.18f; o.a = stg(p, f, 0.5f) }
            12 -> { o.dx = sin(ts * 40f + i * 3f) * 0.04f; o.dy = cos(ts * 47f + i) * 0.04f }
            13 -> { val s = 1f + 0.12f * sin(ts * 5f); o.sx = s; o.sy = s }
            14 -> { o.a = q; o.sx = e }
            15 -> { o.a = q; o.sy = e }
            16 -> { val ang = (1f - e) * 4f * pi; o.dx = cos(ang) * (1f - e) * 2f; o.dy = sin(ang) * (1f - e) * 2f; o.a = q; o.sx = e; o.sy = e }
            17 -> { o.a = if (q > 0f) 1f else 0f; o.dy = -(1f - bounce(q)) * 3f }
            18 -> { val qq = stg(p, f, 0.9f); o.a = qq; o.dy = (1f - eo(qq)) * 1.0f }
            19 -> o.rot = sin(ts * 3f + i * 0.4f) * 12f
            20 -> { val t = floor(ts * 20f).toInt(); o.dx = (hash(i, t) - 0.5f) * 0.06f; o.dy = (hash(i + 7, t) - 0.5f) * 0.06f }
            21 -> o.a = if (sin(ts * 6f) > 0f) 1f else 0.15f
            22 -> {
                val t = floor(ts * 12f).toInt(); val r = hash(i, t)
                if (r > 0.82f) { o.dx = (r - 0.9f) * 1.2f; o.skew = (r - 0.9f) * 2f; o.a = 0.8f }
            }
            23 -> o.a = if (hash(floor(ts * 15f).toInt(), i % 3) > 0.25f) 1f else 0.25f
            24 -> { val s = elastic(q); o.sx = s; o.sy = s; o.a = min(1f, q * 3f) }
            25 -> { val k = sin(q * pi * 3f) * (1f - q); o.sx = 1f + 0.4f * k; o.sy = 1f - 0.3f * k }
            26 -> { val k = 1f - q; o.sx = 1f + 0.2f * sin(q * pi * 2f) * k; o.sy = o.sx; o.rot = sin(q * pi * 8f) * k * 8f }
            27 -> { val k = 1f - q; o.dx = sin(q * pi * 6f) * k * 0.3f; o.rot = sin(q * pi * 6f) * k * 12f }
            28 -> o.skew = sin(ts * 8f + i * 0.3f) * 0.25f
            29 -> { val s = 1f + 0.18f * sin(ts * 5f).coerceAtLeast(0f).pow(8); o.sx = s; o.sy = s }
            30 -> { o.dy = sin(ts * 1.6f + i * 0.3f) * 0.1f; o.dx = cos(ts * 1.2f + i * 0.2f) * 0.03f }
            31 -> { o.rot = e * 360f; o.a = q }
            32 -> { val k = 1f - e; o.dx = (hash(i, 1) - 0.5f) * 4f * k; o.dy = (hash(i, 2) - 0.5f) * 4f * k; o.rot = (hash(i, 3) - 0.5f) * 180f * k; o.a = q }
            33 -> { val qq = stg(p, f, 2f); o.dy = -(1f - eo(qq)) * 2f; o.a = qq }
            34 -> { o.a = if (f <= p) 1f else 0f; o.dx = -(1f - eo(stg(p, f, 0.3f))) * 0.5f }
            35 -> { o.a = if ((1f - f) <= p) 1f else 0f; o.dx = (1f - eo(stg(p, 1f - f, 0.3f))) * 0.5f }
            36 -> { o.sy = e; o.a = q }
            37 -> { val st = hash(i, 3) * 0.6f; val q2 = ((p - st) / 0.4f).coerceIn(0f, 1f); o.dy = -(1f - q2) * 5f; o.a = if (q2 > 0f) 1f else 0f }
            38 -> { val qq = stg(p, f, 0.8f); o.dy = qq * qq * 4f; o.a = 1f - qq; o.rot = qq * 30f * (hash(i, 4) - 0.5f) }
            39 -> { val k = 1f - e; o.rot = k * 540f; o.sx = e; o.sy = e; o.dx = cos(k * 3f * pi) * k; o.dy = sin(k * 3f * pi) * k; o.a = q }
            40 -> { o.sx = 1f + (1f - e) * 3f; o.a = q }
            41 -> { o.sy = 0.2f + 0.8f * bounce(q); o.a = min(1f, q * 4f) }
            42 -> { o.skew = (1f - e) * 1.2f; o.a = q; o.dx = -(1f - e) }
            43 -> { val s = back(q); o.sx = s; o.sy = s }
            44 -> { o.dx = (if (i % 2 == 0) -1f else 1f) * (1f - e) * 2f; o.a = q }
            45 -> { o.dx = cos(ts * 2f + i * 0.5f) * 0.15f; o.dy = sin(ts * 2f + i * 0.5f) * 0.15f }
            46 -> o.a = 0.45f + 0.55f * (0.5f + 0.5f * sin(ts * 2.2f))
            47 -> { val qq = stg(p, f, 0.6f); val s = 1f + qq * 2f; o.sx = s; o.sy = s; o.a = 1f - qq }
            48 -> { o.dx = -(1f - e) * 3f; o.dy = (1f - e) * 3f; o.sx = e; o.sy = e; o.rot = -(1f - e) * 90f }
            49 -> o.a = ((p * 1.3f - hash(i, 5)) * 4f).coerceIn(0f, 1f)
        }
    }
}

object TextFx {
    val effectNames = listOf(
        "Plain", "Soft Shadow", "Hard Shadow", "Outline", "Double Outline", "Neon Glow", "Neon Duo", "Gradient", "Rainbow", "Chrome",
        "Gold", "Fire", "Ice", "Emboss", "Engraved", "Retro 3D", "Long Shadow", "RGB Glitch", "Hollow", "Dashed",
        "Comic", "Glass", "Halo", "Outline Glow", "Sunset", "Matrix", "Cyberpunk", "Vintage", "Candy", "Shimmer"
    )
    val fontNames = listOf("Sans", "Serif", "Mono", "Condensed", "Cursive", "Casual")

    fun typeface(font: Int, bold: Boolean, italic: Boolean): Typeface {
        val fam = when (font) { 0 -> "sans-serif"; 1 -> "serif"; 2 -> "monospace"; 3 -> "sans-serif-condensed"; 4 -> "cursive"; else -> "casual" }
        val style = if (bold && italic) Typeface.BOLD_ITALIC else if (bold) Typeface.BOLD else if (italic) Typeface.ITALIC else Typeface.NORMAL
        return Typeface.create(fam, style)
    }

    private fun mul(col: Int, a: Float): Int = (Color.alpha(col) * a.coerceIn(0f, 1f)).toInt().let { Color.argb(it, Color.red(col), Color.green(col), Color.blue(col)) }
    private fun dark(col: Int, k: Float): Int = Color.argb(Color.alpha(col), (Color.red(col) * k).toInt(), (Color.green(col) * k).toInt(), (Color.blue(col) * k).toInt())

    private fun reset(p: Paint) {
        p.shader = null; p.maskFilter = null; p.pathEffect = null; p.clearShadowLayer(); p.style = Paint.Style.FILL; p.strokeWidth = 0f
    }
    private fun fill(c: Canvas, p: Paint, s: String, col: Int, a: Float, dx: Float = 0f, dy: Float = 0f) {
        p.style = Paint.Style.FILL; p.color = mul(col, a); c.drawText(s, dx, dy, p)
    }
    private fun stroke(c: Canvas, p: Paint, s: String, col: Int, w: Float, a: Float, dx: Float = 0f, dy: Float = 0f) {
        p.style = Paint.Style.STROKE; p.strokeWidth = w; p.strokeJoin = Paint.Join.ROUND; p.color = mul(col, a); c.drawText(s, dx, dy, p); p.style = Paint.Style.FILL
    }
    private fun glow(c: Canvas, p: Paint, s: String, col: Int, r: Float, a: Float) {
        p.maskFilter = BlurMaskFilter(max(1f, r), BlurMaskFilter.Blur.NORMAL); fill(c, p, s, col, a); p.maskFilter = null
    }
    private fun grad(c: Canvas, p: Paint, s: String, size: Float, cols: IntArray, pos: FloatArray?, a: Float) {
        p.shader = LinearGradient(0f, -size * 0.85f, 0f, size * 0.2f, cols, pos, Shader.TileMode.CLAMP)
        p.style = Paint.Style.FILL; p.color = Color.argb((255 * a).toInt(), 255, 255, 255); c.drawText(s, 0f, 0f, p); p.shader = null
    }

    /** Draws one glyph string at the origin (baseline y = 0, centred horizontally). */
    fun drawGlyph(c: Canvas, p: Paint, s: String, ef: Int, size: Float, c1: Int, c2: Int, a: Float, ts: Float, idx: Int) {
        reset(p)
        val u = size * 0.06f
        when (ef) {
            0 -> fill(c, p, s, c1, a)
            1 -> { p.setShadowLayer(size * 0.12f, size * 0.04f, size * 0.06f, mul(0xFF000000.toInt(), 0.6f * a)); fill(c, p, s, c1, a) }
            2 -> { fill(c, p, s, 0xFF000000.toInt(), a, u, u); fill(c, p, s, c1, a) }
            3 -> { stroke(c, p, s, 0xFF000000.toInt(), size * 0.12f, a); fill(c, p, s, c1, a) }
            4 -> { stroke(c, p, s, c2, size * 0.22f, a); stroke(c, p, s, 0xFF000000.toInt(), size * 0.11f, a); fill(c, p, s, c1, a) }
            5 -> { glow(c, p, s, c1, size * 0.35f, a); glow(c, p, s, c1, size * 0.15f, a); fill(c, p, s, Color.WHITE, a) }
            6 -> { glow(c, p, s, c2, size * 0.4f, a); glow(c, p, s, c1, size * 0.14f, a); fill(c, p, s, Color.WHITE, a) }
            7 -> grad(c, p, s, size, intArrayOf(c1, c2), null, a)
            8 -> { val hsv = floatArrayOf(((idx * 28f + ts * 80f) % 360f + 360f) % 360f, 0.85f, 1f); fill(c, p, s, Color.HSVToColor(hsv), a) }
            9 -> { grad(c, p, s, size, intArrayOf(0xFFFFFFFF.toInt(), 0xFF8EA0B5.toInt(), 0xFF2B3445.toInt(), 0xFFB8C7D9.toInt(), 0xFFFFFFFF.toInt()), floatArrayOf(0f, 0.45f, 0.5f, 0.55f, 1f), a); stroke(c, p, s, 0xFF1A2030.toInt(), size * 0.02f, a) }
            10 -> { p.setShadowLayer(size * 0.08f, 0f, size * 0.04f, mul(0xFF000000.toInt(), 0.5f * a)); grad(c, p, s, size, intArrayOf(0xFFFFF3B0.toInt(), 0xFFFFD34D.toInt(), 0xFFB8860B.toInt(), 0xFFFFE07A.toInt()), floatArrayOf(0f, 0.4f, 0.6f, 1f), a) }
            11 -> { glow(c, p, s, 0xFFFF6A00.toInt(), size * 0.35f, a); grad(c, p, s, size, intArrayOf(0xFFFFF176.toInt(), 0xFFFF9800.toInt(), 0xFFE53935.toInt()), null, a) }
            12 -> { glow(c, p, s, 0xFF4FC3F7.toInt(), size * 0.3f, a); grad(c, p, s, size, intArrayOf(0xFFFFFFFF.toInt(), 0xFF81D4FA.toInt(), 0xFF0288D1.toInt()), null, a) }
            13 -> { fill(c, p, s, Color.WHITE, 0.9f * a, -u * 0.4f, -u * 0.4f); fill(c, p, s, Color.BLACK, 0.6f * a, u * 0.4f, u * 0.4f); fill(c, p, s, c1, a) }
            14 -> { fill(c, p, s, Color.BLACK, 0.7f * a, -u * 0.4f, -u * 0.4f); fill(c, p, s, Color.WHITE, 0.5f * a, u * 0.4f, u * 0.4f); fill(c, p, s, dark(c1, 0.8f), a) }
            15 -> { for (k in 12 downTo 1) fill(c, p, s, dark(c1, 0.45f), a, k * size * 0.012f, k * size * 0.012f); fill(c, p, s, c1, a) }
            16 -> { for (k in 1..36) fill(c, p, s, c2, 0.5f * a, k * size * 0.01f, k * size * 0.01f); fill(c, p, s, c1, a) }
            17 -> {
                val j = sin(ts * 40f + idx) * size * 0.03f; val off = size * 0.03f + abs(j)
                fill(c, p, s, 0xFFFF0040.toInt(), 0.9f * a, -off, 0f); fill(c, p, s, 0xFF00E5FF.toInt(), 0.9f * a, off, 0f); fill(c, p, s, c1, 0.85f * a)
            }
            18 -> stroke(c, p, s, c1, size * 0.06f, a)
            19 -> { p.pathEffect = DashPathEffect(floatArrayOf(size * 0.08f, size * 0.05f), 0f); stroke(c, p, s, c1, size * 0.05f, a) }
            20 -> { fill(c, p, s, Color.BLACK, a, size * 0.07f, size * 0.07f); stroke(c, p, s, Color.BLACK, size * 0.16f, a); fill(c, p, s, c1, a) }
            21 -> { fill(c, p, s, c1, 0.35f * a); stroke(c, p, s, Color.WHITE, size * 0.03f, 0.9f * a) }
            22 -> { glow(c, p, s, c1, size * 0.6f, a); glow(c, p, s, c1, size * 0.3f, a); fill(c, p, s, c1, a) }
            23 -> { stroke(c, p, s, c2, size * 0.1f, a); glow(c, p, s, c2, size * 0.3f, a); fill(c, p, s, c1, a) }
            24 -> grad(c, p, s, size, intArrayOf(0xFFFFD452.toInt(), 0xFFFF6B6B.toInt(), 0xFF7A2CBF.toInt()), null, a)
            25 -> { glow(c, p, s, 0xFF00FF66.toInt(), size * 0.25f, a); fill(c, p, s, 0xFFB6FFCB.toInt(), a) }
            26 -> { fill(c, p, s, 0xFF00F0FF.toInt(), a, -u * 0.8f, 0f); fill(c, p, s, 0xFFFF2BD6.toInt(), a, u * 0.8f, 0f); fill(c, p, s, Color.WHITE, 0.95f * a) }
            27 -> { fill(c, p, s, 0xFF3B2A1A.toInt(), 0.8f * a, u * 0.6f, u * 0.6f); fill(c, p, s, 0xFFF1E0B5.toInt(), a) }
            28 -> { p.shader = LinearGradient(0f, 0f, size * 0.25f, size * 0.25f, intArrayOf(0xFFFF7EB6.toInt(), 0xFFFFFFFF.toInt()), null, Shader.TileMode.REPEAT); p.color = Color.argb((255 * a).toInt(), 255, 255, 255); c.drawText(s, 0f, 0f, p); p.shader = null; stroke(c, p, s, 0xFFD6336C.toInt(), size * 0.025f, a) }
            29 -> {
                val hx = ((ts * 0.7f + idx * 0.12f) % 1.6f - 0.3f) * size
                p.shader = LinearGradient(hx - size * 0.4f, 0f, hx + size * 0.4f, 0f, intArrayOf(c1, Color.WHITE, c1), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
                p.color = Color.argb((255 * a).toInt(), 255, 255, 255); c.drawText(s, 0f, 0f, p); p.shader = null
            }
            else -> fill(c, p, s, c1, a)
        }
        reset(p)
    }

    fun drawPreview(c: Canvas, w: Int, h: Int, ef: Int, c1: Int, c2: Int) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG); p.textAlign = Paint.Align.CENTER
        p.typeface = typeface(0, true, false); val size = h * 0.55f; p.textSize = size
        c.save(); c.translate(w / 2f, h * 0.68f)
        drawGlyph(c, p, "Aa", ef, size, c1, c2, 1f, 0.5f, 0)
        c.restore()
    }
}

/** Draws all text layers (with effects, animations and keyframes) onto a canvas. */
class TextPainter {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val xf = Xf()
    private val adv = FloatArray(512)

    fun draw(c: Canvas, w: Int, h: Int, cfg: Config, ev: KfEval, nowMs: Long, ts: Float) {
        for (layer in cfg.texts) {
            val id = "t:${layer.id}"
            val text = ev.s(id, "text", layer.text)
            if (text.isEmpty()) continue
            val tt = nowMs - layer.delayMs
            if (tt < 0) continue
            val size = ev.n(id, "size", layer.size) * w
            if (size < 2f) continue
            val c1 = ev.c(id, "color", layer.color)
            val c2 = ev.c(id, "color2", layer.color2)
            val cx = ev.n(id, "x", layer.x) * w
            val cy = ev.n(id, "y", layer.y) * h
            val opacity = ev.n(id, "opacity", layer.opacity)
            val rot = ev.n(id, "rot", layer.rot)
            val animMs = max(1L, layer.animMs)
            val cyc = animMs + max(0L, layer.holdMs)
            val local = if (layer.loop) tt % cyc else min(tt, cyc)
            val p = (local.toFloat() / animMs.toFloat()).coerceIn(0f, 1f)

            paint.typeface = TextFx.typeface(layer.font, layer.bold, layer.italic)
            paint.textSize = size
            paint.textAlign = Paint.Align.CENTER
            val lines = text.split("\n")
            val lineH = size * 1.2f
            val total = lines.sumOf { it.length }.coerceAtLeast(1)
            var idx = 0
            c.save()
            c.rotate(rot, cx, cy)
            val top = cy - (lines.size * lineH) / 2f + lineH * 0.8f
            for ((li, line) in lines.withIndex()) {
                val chars = line.toCharArray()
                val n = min(chars.size, adv.size)
                var width = 0f
                for (k in 0 until n) { adv[k] = paint.measureText(chars, k, 1) + layer.spacing * size; width += adv[k] }
                var x = cx - width / 2f
                val y = top + li * lineH
                for (k in 0 until n) {
                    val ch = chars[k]
                    val centre = x + adv[k] / 2f
                    x += adv[k]
                    if (ch == ' ') { idx++; continue }
                    TextAnim.eval(layer.anim, p, idx, total, ts, xf)
                    if (xf.a <= 0.003f) { idx++; continue }
                    c.save()
                    c.translate(centre + xf.dx * size, y + xf.dy * size)
                    if (xf.rot != 0f) c.rotate(xf.rot)
                    if (xf.sx != 1f || xf.sy != 1f) c.scale(xf.sx, xf.sy)
                    if (xf.skew != 0f) c.skew(xf.skew, 0f)
                    TextFx.drawGlyph(c, paint, ch.toString(), layer.effect, size, c1, c2, (xf.a * opacity).coerceIn(0f, 1f), ts, idx)
                    c.restore()
                    idx++
                }
            }
            c.restore()
        }
    }
}
