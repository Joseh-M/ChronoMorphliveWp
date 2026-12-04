package com.chronomorph.livewp

import android.app.AlertDialog
import android.content.Context
import android.graphics.*
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import android.widget.LinearLayout
import android.widget.SeekBar
import android.view.ViewGroup
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Draggable keyframe timeline: tap ruler to scrub, drag diamonds to move keys, long-press a key to delete. */
class TimelineView(ctx: Context, private val ui: Ui) : View(ctx) {
    var track: Track? = null
    var durationMs = 10_000L
    var playhead = 0L
    var selected: Key? = null
    var propType = 0
    var onPlayhead: (Long) -> Unit = {}
    var onSelect: (Key?) -> Unit = {}
    var onChanged: () -> Unit = {}
    var onDelete: (Key) -> Unit = {}

    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pad = ui.dp(18).toFloat()
    private val rulerH = ui.dp(26).toFloat()
    private var dragKey: Key? = null
    private var dragHead = false
    private var moved = false
    private val handler = Handler(Looper.getMainLooper())
    private var longPress: Runnable? = null

    private fun xOf(t: Long) = pad + (t.toFloat() / durationMs) * (width - 2 * pad)
    private fun tOf(x: Float) = (((x - pad) / (width - 2 * pad)).coerceIn(0f, 1f) * durationMs).toLong()

    override fun onMeasure(w: Int, h: Int) {
        setMeasuredDimension(MeasureSpec.getSize(w), ui.dp(118))
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        p.style = Paint.Style.FILL; p.color = ui.chipBg
        c.drawRoundRect(RectF(0f, 0f, w, h), ui.dp(12).toFloat(), ui.dp(12).toFloat(), p)
        // ruler
        p.textSize = ui.dp(10).toFloat(); p.color = ui.sub; p.textAlign = Paint.Align.CENTER
        val stepS = if (durationMs <= 12_000L) 1 else if (durationMs <= 30_000L) 5 else 10
        var s = 0
        while (s * 1000L <= durationMs) {
            val x = xOf(s * 1000L)
            p.strokeWidth = 1f; c.drawLine(x, rulerH - ui.dp(6), x, rulerH, p)
            c.drawText("${s}s", x, rulerH - ui.dp(9), p)
            s += stepS
        }
        // lane
        val ly = (rulerH + h) / 2f + ui.dp(4)
        p.color = ui.sub; p.alpha = 90; p.strokeWidth = ui.dp(2).toFloat(); c.drawLine(pad, ly, w - pad, ly, p); p.alpha = 255
        val tr = track
        if (tr != null) {
            val keys = tr.keys
            for (i in 0 until keys.size - 1) {
                p.color = ui.accent; p.alpha = 120; c.drawLine(xOf(keys[i].t), ly, xOf(keys[i + 1].t), ly, p); p.alpha = 255
            }
            for (k in keys) {
                val x = xOf(k.t); val r = ui.dp(10).toFloat()
                val path = Path(); path.moveTo(x, ly - r); path.lineTo(x + r, ly); path.lineTo(x, ly + r); path.lineTo(x - r, ly); path.close()
                p.style = Paint.Style.FILL
                p.color = if (propType == 1) k.v.toLong().toInt() or 0xFF000000.toInt() else if (k === selected) ui.accent2 else ui.accent
                c.drawPath(path, p)
                if (k === selected) { p.style = Paint.Style.STROKE; p.strokeWidth = ui.dp(2).toFloat(); p.color = Color.WHITE; c.drawPath(path, p); p.style = Paint.Style.FILL }
                p.color = ui.fg; p.textSize = ui.dp(10).toFloat(); p.textAlign = Paint.Align.CENTER
                val label = when (propType) { 1 -> ""; 2 -> k.s.take(6); else -> String.format("%.2f", k.v) }
                c.drawText(label, x, ly + r + ui.dp(13), p)
            }
        }
        // playhead
        val hx = xOf(playhead)
        p.color = 0xFFFF5252.toInt(); p.strokeWidth = ui.dp(2).toFloat(); p.style = Paint.Style.FILL
        c.drawLine(hx, rulerH - ui.dp(2), hx, h - ui.dp(4), p)
        val tri = Path(); tri.moveTo(hx - ui.dp(7), 0f); tri.lineTo(hx + ui.dp(7), 0f); tri.lineTo(hx, ui.dp(10).toFloat()); tri.close()
        c.drawPath(tri, p)
    }

    private fun hitKey(x: Float, y: Float): Key? {
        val tr = track ?: return null
        if (y < rulerH) return null
        var best: Key? = null; var bd = ui.dp(26).toFloat()
        for (k in tr.keys) { val d = abs(xOf(k.t) - x); if (d < bd) { bd = d; best = k } }
        return best
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        parent?.requestDisallowInterceptTouchEvent(true)
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                moved = false
                val k = hitKey(e.x, e.y)
                if (k != null) {
                    dragKey = k; selected = k; onSelect(k)
                    val r = Runnable { if (!moved) { dragKey = null; onDelete(k) } }
                    longPress = r; handler.postDelayed(r, 650)
                } else {
                    dragHead = true; playhead = tOf(e.x); onPlayhead(playhead)
                }
                invalidate()
            }
            MotionEvent.ACTION_MOVE -> {
                val dk = dragKey
                if (dk != null) {
                    if (abs(xOf(dk.t) - e.x) > ui.dp(4)) { moved = true; longPress?.let { handler.removeCallbacks(it) } }
                    if (moved) { dk.t = tOf(e.x); playhead = dk.t; onPlayhead(playhead); onChanged() }
                } else if (dragHead) { playhead = tOf(e.x); onPlayhead(playhead) }
                invalidate()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                longPress?.let { handler.removeCallbacks(it) }
                if (dragKey != null && moved) { track?.sort(); onChanged() }
                dragKey = null; dragHead = false
                invalidate()
            }
        }
        return true
    }
}

/** Overlay for editing collage cells (move / resize / select) directly on top of the preview. */
class CellEditorView(ctx: Context, private val ui: Ui) : View(ctx) {
    var cells: MutableList<Cell> = mutableListOf()
    var selected = -1
    var onChanged: () -> Unit = {}
    var onSelect: (Int) -> Unit = {}

    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private var mode = 0 // 0 none, 1 move, 2 resize
    private var lx = 0f
    private var ly = 0f
    private val handleR = ui.dp(16).toFloat()

    private fun snap(v: Float): Float {
        val s = Math.round(v * 20f) / 20f
        return if (abs(v - s) < 0.012f) s else v
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        for ((i, cell) in cells.withIndex()) {
            val r = RectF(cell.x * w, cell.y * h, (cell.x + cell.w) * w, (cell.y + cell.h) * h)
            val sel = i == selected
            p.style = Paint.Style.FILL; p.color = if (sel) 0x337C5CFF else 0x14FFFFFF; c.drawRoundRect(r, 6f, 6f, p)
            p.style = Paint.Style.STROKE; p.strokeWidth = ui.dp(if (sel) 3 else 1).toFloat()
            p.color = if (sel) 0xFF22D3EE.toInt() else 0xAAFFFFFF.toInt(); c.drawRoundRect(r, 6f, 6f, p)
            p.style = Paint.Style.FILL; p.color = Color.WHITE; p.textSize = ui.dp(13).toFloat(); p.textAlign = Paint.Align.LEFT
            c.drawText("${i + 1}", r.left + ui.dp(8), r.top + ui.dp(20), p)
            if (sel) { p.color = 0xFF22D3EE.toInt(); c.drawCircle(r.right, r.bottom, handleR * 0.6f, p) }
        }
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        val w = width.toFloat(); val h = height.toFloat()
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                mode = 0
                val s = cells.getOrNull(selected)
                if (s != null && abs(e.x - (s.x + s.w) * w) < handleR && abs(e.y - (s.y + s.h) * h) < handleR) mode = 2
                else {
                    var hit = -1
                    for (i in cells.indices.reversed()) {
                        val c = cells[i]
                        if (e.x >= c.x * w && e.x <= (c.x + c.w) * w && e.y >= c.y * h && e.y <= (c.y + c.h) * h) { hit = i; break }
                    }
                    selected = hit; onSelect(hit)
                    if (hit >= 0) mode = 1
                }
                lx = e.x; ly = e.y; invalidate()
            }
            MotionEvent.ACTION_MOVE -> {
                val c = cells.getOrNull(selected) ?: return true
                val dx = (e.x - lx) / w; val dy = (e.y - ly) / h
                if (mode == 1) {
                    c.x = snap((c.x + dx).coerceIn(-0.05f, 1.05f - c.w)); c.y = snap((c.y + dy).coerceIn(-0.05f, 1.05f - c.h))
                    lx = e.x; ly = e.y
                } else if (mode == 2) {
                    c.w = snap(max(0.08f, min(1.1f - c.x, c.w + dx))); c.h = snap(max(0.08f, min(1.1f - c.y, c.h + dy)))
                    lx = e.x; ly = e.y
                }
                onChanged(); invalidate()
            }
            MotionEvent.ACTION_UP -> { mode = 0 }
        }
        return true
    }
}

object Dialogs {
    fun color(ctx: Context, ui: Ui, initial: Int, withAlpha: Boolean, onPick: (Int) -> Unit) {
        var cur = initial
        val box = ui.vbox(16)
        val swatch = View(ctx); swatch.background = ui.round(cur, 12)
        box.addView(swatch, ui.lp(h = ui.dp(44), b = 10))
        val presets = intArrayOf(
            0xFFFFFFFF.toInt(), 0xFF000000.toInt(), 0xFFFF3B30.toInt(), 0xFFFF9500.toInt(), 0xFFFFCC00.toInt(), 0xFF34C759.toInt(),
            0xFF00C7BE.toInt(), 0xFF22D3EE.toInt(), 0xFF007AFF.toInt(), 0xFF7C5CFF.toInt(), 0xFFAF52DE.toInt(), 0xFFFF2D92.toInt(),
            0xFF00FF66.toInt(), 0xFFFFD34D.toInt(), 0xFFFF4DCB.toInt(), 0x00000000
        )
        val bars = ArrayList<SeekBar>()
        fun refresh(fromBars: Boolean) {
            swatch.background = ui.round(cur, 12)
            if (!fromBars) {
                bars[0].progress = Color.alpha(cur); bars[1].progress = Color.red(cur); bars[2].progress = Color.green(cur); bars[3].progress = Color.blue(cur)
            }
        }
        val grid = LinearLayout(ctx); grid.orientation = LinearLayout.HORIZONTAL
        val rows = LinearLayout(ctx); rows.orientation = LinearLayout.VERTICAL
        var row = LinearLayout(ctx)
        presets.forEachIndexed { i, col ->
            if (i % 8 == 0) { row = LinearLayout(ctx); rows.addView(row) }
            val v = View(ctx); v.background = ui.round(if (col == 0) 0x33888888 else col, 10, 1, 0x55888888)
            v.setOnClickListener { cur = if (col == 0 && withAlpha) 0 else if (col == 0) Color.BLACK else col; refresh(false) }
            row.addView(v, LinearLayout.LayoutParams(ui.dp(34), ui.dp(34)).also { it.setMargins(ui.dp(3), ui.dp(3), ui.dp(3), ui.dp(3)) })
        }
        box.addView(rows)
        val names = listOf("A", "R", "G", "B")
        for (i in 0..3) {
            if (i == 0 && !withAlpha) { bars.add(SeekBar(ctx)); continue }
            val r = ui.hbox(); r.addView(ui.tv(names[i], 12f, ui.sub), LinearLayout.LayoutParams(ui.dp(20), ViewGroup.LayoutParams.WRAP_CONTENT))
            val sb = SeekBar(ctx); sb.max = 255; ui.tint(sb)
            sb.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, user: Boolean) {
                    if (!user) return
                    cur = Color.argb(if (withAlpha) bars[0].progress else 255, bars[1].progress, bars[2].progress, bars[3].progress); refresh(true)
                }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
            bars.add(sb); r.addView(sb, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)); box.addView(r)
        }
        if (!withAlpha) cur = cur or 0xFF000000.toInt()
        refresh(false)
        AlertDialog.Builder(ctx).setView(box).setPositiveButton("OK") { _, _ -> onPick(cur) }.setNegativeButton("Cancel", null).show()
    }
}

/** Small tile that draws a collage layout, a text effect, or a transition thumbnail. */
class TileView(ctx: Context, private val ui: Ui, private val label: String, private val painter: (Canvas, Int, Int) -> Unit) : View(ctx) {
    var sel = false
        set(v) { field = v; invalidate() }
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onMeasure(w: Int, h: Int) { setMeasuredDimension(ui.dp(84), ui.dp(92)) }

    override fun onDraw(c: Canvas) {
        val w = width; val h = height
        p.style = Paint.Style.FILL; p.color = if (sel) ui.accent else ui.chipBg
        c.drawRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), ui.dp(12).toFloat(), ui.dp(12).toFloat(), p)
        c.save(); c.translate(ui.dp(6).toFloat(), ui.dp(6).toFloat())
        painter(c, w - ui.dp(12), h - ui.dp(34))
        c.restore()
        p.color = if (sel) Color.WHITE else ui.fg; p.textSize = ui.dp(10).toFloat(); p.textAlign = Paint.Align.CENTER
        c.drawText(label.take(14), w / 2f, h - ui.dp(9).toFloat(), p)
    }
}
