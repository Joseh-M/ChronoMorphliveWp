package com.chronomorph.livewp

import android.graphics.*
import java.util.Random
import kotlin.math.*

class ThemeInfo(val id: Int, val name: String, val color: Int)

object Themes {
    val all = listOf(
        ThemeInfo(0, "Matrix Rain", 0xFF00FF66.toInt()),
        ThemeInfo(0, "Matrix Blue", 0xFF3DA5FF.toInt()),
        ThemeInfo(0, "Matrix Red", 0xFFFF3B3B.toInt()),
        ThemeInfo(1, "Binary Rain", 0xFF22D3EE.toInt()),
        ThemeInfo(2, "Starfield", 0xFFFFFFFF.toInt()),
        ThemeInfo(3, "Synthwave", 0xFFFF2BD6.toInt()),
        ThemeInfo(4, "Aurora", 0xFF4DFFB0.toInt()),
        ThemeInfo(5, "Bokeh", 0xFFFFC857.toInt()),
        ThemeInfo(6, "Fireflies", 0xFFD7FF5A.toInt()),
        ThemeInfo(7, "Snowfall", 0xFFFFFFFF.toInt())
    )
}

/** Draws procedural animated backgrounds onto a persistent bitmap canvas. */
class ThemePainter(private val id: Int, private val color: Int) {
    private val rnd = Random(42)
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private var last = 0L
    private var w = 0
    private var h = 0
    private var cols = 0
    private var cell = 16f
    private var head = FloatArray(0)
    private var spd = FloatArray(0)
    private var px = FloatArray(0)
    private var py = FloatArray(0)
    private var pz = FloatArray(0)
    private var glow: Bitmap? = null

    private val glyphs = "0123456789ABCDEFZ:.=*+-<>ｱｲｳｴｵｶｷｸｹｺｻｼｽｾｿﾀﾁﾂﾃﾅﾆﾇﾈﾊﾋﾎﾏﾐﾑﾒﾓﾔﾕﾖﾗﾘﾙﾚﾛﾜﾝ"

    private fun setup(width: Int, height: Int) {
        w = width; h = height
        when (id) {
            0, 1 -> {
                cell = max(12f, w / 34f)
                cols = (w / cell).toInt() + 1
                head = FloatArray(cols) { -rnd.nextFloat() * (h / cell) }
                spd = FloatArray(cols) { 8f + rnd.nextFloat() * 18f }
            }
            2, 5, 6, 7 -> {
                val n = if (id == 2) 220 else if (id == 5) 26 else if (id == 6) 40 else 140
                px = FloatArray(n) { if (id == 2) rnd.nextFloat() - 0.5f else rnd.nextFloat() }
                py = FloatArray(n) { if (id == 2) rnd.nextFloat() - 0.5f else rnd.nextFloat() }
                pz = FloatArray(n) { rnd.nextFloat() }
            }
        }
        if (id == 6) {
            val b = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
            val c = Canvas(b); val q = Paint(Paint.ANTI_ALIAS_FLAG)
            q.shader = RadialGradient(32f, 32f, 32f, intArrayOf(Color.WHITE, Color.argb(90, 255, 255, 255), 0), floatArrayOf(0f, .35f, 1f), Shader.TileMode.CLAMP)
            c.drawCircle(32f, 32f, 32f, q); glow = b
        }
    }

    fun draw(c: Canvas, width: Int, height: Int, now: Long) {
        if (width != w || height != h) { setup(width, height); c.drawColor(Color.BLACK) }
        val dt = if (last == 0L) 0.033f else ((now - last) / 1000f).coerceIn(0.001f, 0.1f)
        last = now
        val t = now / 1000f
        when (id) {
            0 -> rain(c, dt, false)
            1 -> rain(c, dt, true)
            2 -> stars(c, dt)
            3 -> synth(c, t)
            4 -> aurora(c, t)
            5 -> bokeh(c, dt)
            6 -> fireflies(c, dt, t)
            7 -> snow(c, dt)
            else -> c.drawColor(Color.BLACK)
        }
    }

    private fun rain(c: Canvas, dt: Float, binary: Boolean) {
        p.style = Paint.Style.FILL; p.shader = null
        p.color = Color.argb(34, 0, 0, 0)
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
        p.textSize = cell; p.textAlign = Paint.Align.CENTER; p.typeface = Typeface.MONOSPACE
        for (i in 0 until cols) {
            val prev = head[i].toInt()
            head[i] += spd[i] * dt
            val cur = head[i].toInt()
            for (r in prev + 1..cur) {
                if (r < 0 || r * cell > h + cell) continue
                val ch = if (binary) (if (rnd.nextBoolean()) "1" else "0") else glyphs[rnd.nextInt(glyphs.length)].toString()
                val x = i * cell + cell / 2f; val y = (r + 1) * cell
                // bright head and a dimmer glyph one row up
                p.color = Color.argb(150, Color.red(color), Color.green(color), Color.blue(color))
                c.drawText(ch, x, y - cell, p)
                p.color = Color.argb(255, min(255, Color.red(color) + 170), min(255, Color.green(color) + 170), min(255, Color.blue(color) + 170))
                c.drawText(ch, x, y, p)
            }
            if (head[i] * cell > h + rnd.nextFloat() * h * 1.5f) { head[i] = -rnd.nextFloat() * 20f; spd[i] = 8f + rnd.nextFloat() * 18f }
        }
    }

    private fun stars(c: Canvas, dt: Float) {
        c.drawColor(0xFF03030A.toInt()); p.style = Paint.Style.FILL; p.shader = null
        val cx = w / 2f; val cy = h / 2f; val m = max(w, h).toFloat()
        for (i in px.indices) {
            pz[i] -= dt * 0.35f
            if (pz[i] <= 0.02f) { px[i] = rnd.nextFloat() - 0.5f; py[i] = rnd.nextFloat() - 0.5f; pz[i] = 1f }
            val k = 1f / pz[i]
            val sx = cx + px[i] * m * 0.12f * k
            val sy = cy + py[i] * m * 0.12f * k
            val a = ((1f - pz[i]) * 255).toInt().coerceIn(40, 255)
            p.color = Color.argb(a, 255, 255, 255)
            c.drawCircle(sx, sy, max(0.8f, (1f - pz[i]) * 3.2f), p)
        }
    }

    private fun synth(c: Canvas, t: Float) {
        p.shader = LinearGradient(0f, 0f, 0f, h * 0.55f, intArrayOf(0xFF0B0221.toInt(), 0xFF5B1B7A.toInt(), 0xFFFF4E8A.toInt()), null, Shader.TileMode.CLAMP)
        p.style = Paint.Style.FILL; c.drawRect(0f, 0f, w.toFloat(), h * 0.55f, p)
        p.shader = LinearGradient(0f, h * 0.3f, 0f, h * 0.55f, intArrayOf(0xFFFFE066.toInt(), 0xFFFF2BD6.toInt()), null, Shader.TileMode.CLAMP)
        c.drawCircle(w / 2f, h * 0.38f, w * 0.26f, p)
        p.shader = null; p.color = 0xFF0B0221.toInt(); c.drawRect(0f, h * 0.55f, w.toFloat(), h.toFloat(), p)
        p.style = Paint.Style.STROKE; p.strokeWidth = max(1.5f, w / 360f); p.color = color
        val hz = h * 0.55f
        for (i in -12..12) c.drawLine(w / 2f + i * w * 0.03f, hz, w / 2f + i * w * 0.30f, h.toFloat(), p)
        val ph = (t * 0.5f) % 1f
        for (i in 0 until 14) {
            val z = (i + ph) / 14f; val y = hz + (h - hz) * z * z
            c.drawLine(0f, y, w.toFloat(), y, p)
        }
        p.style = Paint.Style.FILL
    }

    private fun aurora(c: Canvas, t: Float) {
        c.drawColor(0xFF020A14.toInt()); p.style = Paint.Style.FILL
        val n = 48; val sw = w / n.toFloat() + 1f
        for (layer in 0 until 3) {
            val base = Color.rgb(
                (Color.red(color) * (1f - layer * 0.3f)).toInt(), (Color.green(color) * (1f - layer * 0.2f)).toInt(),
                min(255, Color.blue(color) + layer * 60)
            )
            for (i in 0 until n) {
                val x = i * sw
                val hgt = h * (0.28f + 0.14f * sin(t * 0.6f + i * 0.21f + layer * 1.7f) + 0.08f * sin(t * 0.9f + i * 0.07f))
                val top = h * (0.12f + layer * 0.08f) + 20f * sin(t * 0.4f + i * 0.13f + layer)
                p.shader = LinearGradient(0f, top, 0f, top + hgt, intArrayOf(0, Color.argb(120, Color.red(base), Color.green(base), Color.blue(base)), 0), floatArrayOf(0f, 0.4f, 1f), Shader.TileMode.CLAMP)
                c.drawRect(x, top, x + sw, top + hgt, p)
            }
        }
        p.shader = null
    }

    private fun bokeh(c: Canvas, dt: Float) {
        c.drawColor(0xFF0A0812.toInt()); p.style = Paint.Style.FILL; p.shader = null
        for (i in px.indices) {
            py[i] -= dt * (0.01f + pz[i] * 0.03f)
            if (py[i] < -0.2f) { py[i] = 1.2f; px[i] = rnd.nextFloat() }
            val r = (0.04f + pz[i] * 0.09f) * w
            p.color = Color.argb(60 + (pz[i] * 70).toInt(), Color.red(color), Color.green(color), Color.blue(color))
            c.drawCircle(px[i] * w, py[i] * h, r, p)
        }
    }

    private fun fireflies(c: Canvas, dt: Float, t: Float) {
        c.drawColor(0xFF050A06.toInt()); val g = glow ?: return
        p.shader = null; p.style = Paint.Style.FILL
        for (i in px.indices) {
            px[i] += sin(t * 0.7f + i) * dt * 0.02f; py[i] += cos(t * 0.5f + i * 1.7f) * dt * 0.02f - dt * 0.004f
            if (py[i] < -0.1f) py[i] = 1.1f
            if (px[i] < -0.1f) px[i] = 1.1f else if (px[i] > 1.1f) px[i] = -0.1f
            val s = w * (0.03f + pz[i] * 0.05f)
            val a = (0.5f + 0.5f * sin(t * (1f + pz[i] * 2f) + i)).coerceIn(0f, 1f)
            p.colorFilter = PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN); p.alpha = (a * 255).toInt()
            c.drawBitmap(g, null, RectF(px[i] * w - s, py[i] * h - s, px[i] * w + s, py[i] * h + s), p)
        }
        p.colorFilter = null; p.alpha = 255
    }

    private fun snow(c: Canvas, dt: Float) {
        c.drawColor(0xFF0B1220.toInt()); p.style = Paint.Style.FILL; p.shader = null
        for (i in px.indices) {
            py[i] += dt * (0.05f + pz[i] * 0.12f)
            px[i] += sin(py[i] * 8f + i) * dt * 0.02f
            if (py[i] > 1.05f) { py[i] = -0.05f; px[i] = rnd.nextFloat() }
            p.color = Color.argb(120 + (pz[i] * 135).toInt(), 255, 255, 255)
            c.drawCircle(px[i] * w, py[i] * h, max(1.2f, (0.3f + pz[i]) * w / 150f), p)
        }
    }
}
