package com.chronomorph.livewp

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import androidx.appcompat.widget.SwitchCompat
import android.content.res.ColorStateList

/** A slider-driven parameter. */
class Param(
    val name: String, val min: Float, val max: Float, val def: Float,
    val get: () -> Float, val set: (Float) -> Unit,
    val kf: String? = null,
    val fmt: (Float) -> String = { String.format("%.2f", it) }
)

class MaxHScroll(ctx: Context, private val maxH: Int) : ScrollView(ctx) {
    override fun onMeasure(w: Int, h: Int) {
        super.onMeasure(w, MeasureSpec.makeMeasureSpec(maxH, MeasureSpec.AT_MOST))
    }
}

class Ui(val ctx: Context, val dark: Boolean) {
    val fg = if (dark) 0xFFF2F3F8.toInt() else 0xFF14161F.toInt()
    val sub = if (dark) 0xFFA3A7B7.toInt() else 0xFF5B6070.toInt()
    val accent = 0xFF7C5CFF.toInt()
    val accent2 = 0xFF22D3EE.toInt()
    val chipBg = if (dark) 0x33FFFFFF else 0x1A000000
    val cardBg = if (dark) 0x26FFFFFF else 0x14000000
    val panelBg = if (dark) 0xB3101018.toInt() else 0xB3FFFFFF.toInt()

    fun dp(v: Int): Int = (v * ctx.resources.displayMetrics.density + 0.5f).toInt()

    fun round(color: Int, r: Int, stroke: Int = 0, strokeColor: Int = 0): GradientDrawable =
        GradientDrawable().apply { setColor(color); cornerRadius = dp(r).toFloat(); if (stroke > 0) setStroke(dp(stroke), strokeColor) }

    fun lp(w: Int = ViewGroup.LayoutParams.MATCH_PARENT, h: Int = ViewGroup.LayoutParams.WRAP_CONTENT, l: Int = 0, t: Int = 0, r: Int = 0, b: Int = 0) =
        LinearLayout.LayoutParams(w, h).also { it.setMargins(dp(l), dp(t), dp(r), dp(b)) }

    fun tv(text: String, sp: Float = 14f, color: Int = fg, bold: Boolean = false): TextView = TextView(ctx).also {
        it.text = text; it.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp); it.setTextColor(color)
        if (bold) it.setTypeface(it.typeface, Typeface.BOLD)
    }

    fun vbox(pad: Int = 0): LinearLayout = LinearLayout(ctx).also { it.orientation = LinearLayout.VERTICAL; it.setPadding(dp(pad), dp(pad), dp(pad), dp(pad)) }
    fun hbox(): LinearLayout = LinearLayout(ctx).also { it.orientation = LinearLayout.HORIZONTAL; it.gravity = Gravity.CENTER_VERTICAL }

    fun styleChip(v: TextView, sel: Boolean) {
        v.background = round(if (sel) accent else chipBg, 16)
        v.setTextColor(if (sel) Color.WHITE else fg)
    }

    fun chip(text: String, sel: Boolean = false, onClick: (TextView) -> Unit): TextView = tv(text, 12f).also {
        it.setPadding(dp(12), dp(7), dp(12), dp(7)); styleChip(it, sel)
        it.setOnClickListener { _ -> onClick(it) }
    }

    fun button(text: String, filled: Boolean = true, onClick: () -> Unit): TextView = tv(text, 13f, if (filled) Color.WHITE else fg, true).also {
        it.gravity = Gravity.CENTER; it.setPadding(dp(14), dp(9), dp(14), dp(9))
        it.background = round(if (filled) accent else chipBg, 18)
        it.setOnClickListener { onClick() }
    }

    /** Horizontally scrolling chip row with single selection. */
    fun chipRow(items: List<String>, selected: Int, onSelect: (Int) -> Unit): HorizontalScrollView {
        val sv = HorizontalScrollView(ctx); sv.isHorizontalScrollBarEnabled = false
        val row = hbox(); sv.addView(row)
        val chips = ArrayList<TextView>()
        items.forEachIndexed { i, s ->
            val c = chip(s, i == selected) { _ ->
                chips.forEachIndexed { j, v -> styleChip(v, j == i) }
                onSelect(i)
            }
            chips.add(c); row.addView(c, lp(w = ViewGroup.LayoutParams.WRAP_CONTENT, r = 6, t = 2, b = 2))
        }
        return sv
    }

    /** Collapsible card section. */
    fun section(title: String, open: Boolean, content: View): View {
        val card = vbox(); card.background = round(cardBg, 14)
        val head = hbox(); head.setPadding(dp(14), dp(11), dp(14), dp(11))
        val t = tv(title, 14f, fg, true); head.addView(t, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val arrow = tv(if (open) "▾" else "▸", 16f, sub); head.addView(arrow)
        val body = vbox(); body.setPadding(dp(14), 0, dp(14), dp(12)); body.addView(content)
        body.visibility = if (open) View.VISIBLE else View.GONE
        head.setOnClickListener {
            val show = body.visibility != View.VISIBLE
            body.visibility = if (show) View.VISIBLE else View.GONE
            arrow.text = if (show) "▾" else "▸"
        }
        card.addView(head); card.addView(body)
        return card
    }

    fun tint(sb: SeekBar) {
        sb.progressTintList = ColorStateList.valueOf(accent)
        sb.thumbTintList = ColorStateList.valueOf(accent2)
        sb.progressBackgroundTintList = ColorStateList.valueOf(chipBg)
    }

    fun slider(title: String, min: Float, max: Float, value: Float, fmt: (Float) -> String, onChange: (Float) -> Unit): View {
        val box = vbox()
        val row = hbox()
        val t = tv(title, 12f, sub); val v = tv(fmt(value), 12f, fg, true)
        row.addView(t, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)); row.addView(v)
        val sb = SeekBar(ctx); sb.max = 1000; tint(sb)
        sb.progress = (((value - min) / (max - min)) * 1000f).toInt().coerceIn(0, 1000)
        sb.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, p: Int, user: Boolean) {
                if (!user) return
                val f = min + (max - min) * p / 1000f
                v.text = fmt(f); onChange(f)
            }
            override fun onStartTrackingTouch(s: SeekBar?) {}
            override fun onStopTrackingTouch(s: SeekBar?) {}
        })
        box.addView(row); box.addView(sb)
        return box
    }

    fun toggle(label: String, on: Boolean, onChange: (Boolean) -> Unit): View {
        val s = SwitchCompat(ctx); s.text = label; s.isChecked = on; s.setTextColor(fg)
        s.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        s.setPadding(0, dp(4), 0, dp(4))
        s.setOnCheckedChangeListener { _, b -> onChange(b) }
        return s
    }

    /**
     * Chips that reveal one shared slider (compact "buttons that trigger sliders").
     * [onKey] is invoked when the ◆ button is pressed for a keyframable parameter.
     */
    fun paramPicker(params: List<Param>, onKey: ((Param) -> Unit)? = null): View {
        val box = vbox()
        val slot = vbox()
        var selIdx = 0
        fun show(i: Int) {
            selIdx = i
            slot.removeAllViews()
            val p = params[i]
            val row = hbox()
            val sl = slider(p.name, p.min, p.max, p.get(), p.fmt) { p.set(it) }
            row.addView(sl, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            val reset = tv("↺", 20f, sub); reset.setPadding(dp(10), dp(4), dp(6), dp(4))
            reset.setOnClickListener { p.set(p.def); show(selIdx) }
            row.addView(reset)
            if (p.kf != null && onKey != null) {
                val k = tv("◆", 18f, accent2); k.setPadding(dp(8), dp(4), dp(4), dp(4))
                k.setOnClickListener { onKey(p) }
                row.addView(k)
            }
            slot.addView(row)
        }
        box.addView(chipRow(params.map { it.name }, 0) { show(it) })
        box.addView(slot, lp(t = 6))
        show(0)
        return box
    }

    fun field(hint: String, text: String, number: Boolean = false, multiline: Boolean = false, onChange: (String) -> Unit): EditText {
        val e = EditText(ctx); e.setText(text); e.hint = hint
        e.setTextColor(fg); e.setHintTextColor(sub); e.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        e.background = round(chipBg, 12); e.setPadding(dp(12), dp(8), dp(12), dp(8))
        e.inputType = if (number) (InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
        else if (multiline) (InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE) else InputType.TYPE_CLASS_TEXT
        e.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) { onChange(s?.toString() ?: "") }
        })
        return e
    }

    fun hint(text: String): TextView = tv(text, 11f, sub).also { it.setPadding(0, dp(4), 0, dp(4)) }
}
