package com.chronomorph.livewp

import android.content.Context
import android.graphics.Color
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.math.roundToInt

/** Persists the wallpaper configuration and broadcasts changes to the live wallpaper engine (same process). */
object Store {
    private const val PREFS = "chronomorph"
    val listeners = CopyOnWriteArrayList<(Config) -> Unit>()

    fun load(ctx: Context): Config {
        val s = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("config", null)
        return (if (s != null) Config.parse(s) else null) ?: Config.default()
    }

    fun save(ctx: Context, cfg: Config) {
        try {
            ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putString("config", cfg.toJson().toString()).apply()
        } catch (_: Throwable) {
        }
    }

    fun publish(cfg: Config) {
        val copy = cfg.deepCopy()
        for (l in listeners) l(copy)
    }

    // ---- app (UI) settings ----
    fun menuAlpha(ctx: Context): Float = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getFloat("menuAlpha", 0.85f)
    fun setMenuAlpha(ctx: Context, v: Float) { ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putFloat("menuAlpha", v).apply() }
    fun nightMode(ctx: Context): Int = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt("night", 2) // 0 system, 1 light, 2 dark
    fun setNightMode(ctx: Context, v: Int) { ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt("night", v).apply() }
    fun seenHint(ctx: Context): Boolean = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("hint", false)
    fun setSeenHint(ctx: Context) { ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("hint", true).apply() }
}

object Ease {
    fun apply(e: Int, x: Float): Float = when (e) {
        1 -> x * x
        2 -> 1f - (1f - x) * (1f - x)
        3 -> x * x * (3f - 2f * x)
        4 -> 0f // hold
        else -> x
    }
    val names = listOf("Linear", "Ease In", "Ease Out", "Smooth", "Hold")
}

object KF {
    fun num(tr: Track, t: Long, def: Double): Double {
        val k = tr.keys
        if (k.isEmpty()) return def
        if (t <= k.first().t) return k.first().v
        if (t >= k.last().t) return k.last().v
        for (i in 0 until k.size - 1) {
            val a = k[i]; val b = k[i + 1]
            if (t >= a.t && t <= b.t) {
                val x = if (b.t == a.t) 1f else (t - a.t).toFloat() / (b.t - a.t).toFloat()
                return a.v + (b.v - a.v) * Ease.apply(a.ease, x)
            }
        }
        return def
    }

    fun color(tr: Track, t: Long, def: Int): Int {
        val k = tr.keys
        if (k.isEmpty()) return def
        if (t <= k.first().t) return k.first().v.toLong().toInt()
        if (t >= k.last().t) return k.last().v.toLong().toInt()
        for (i in 0 until k.size - 1) {
            val a = k[i]; val b = k[i + 1]
            if (t >= a.t && t <= b.t) {
                val x = Ease.apply(a.ease, if (b.t == a.t) 1f else (t - a.t).toFloat() / (b.t - a.t).toFloat())
                val ca = a.v.toLong().toInt(); val cb = b.v.toLong().toInt()
                return Color.argb(
                    lerp(Color.alpha(ca), Color.alpha(cb), x), lerp(Color.red(ca), Color.red(cb), x),
                    lerp(Color.green(ca), Color.green(cb), x), lerp(Color.blue(ca), Color.blue(cb), x)
                )
            }
        }
        return def
    }

    fun text(tr: Track, t: Long, def: String): String {
        val k = tr.keys
        if (k.isEmpty()) return def
        var r = k.first().s
        for (key in k) { if (key.t <= t) r = key.s else break }
        return r
    }

    private fun lerp(a: Int, b: Int, x: Float): Int = (a + (b - a) * x).roundToInt().coerceIn(0, 255)
}

/** Evaluates keyframe tracks of one config at a given loop time. */
class KfEval(cfg: Config) {
    private val map = HashMap<String, Track>()
    var t: Long = 0L

    init { for (tr in cfg.tracks) if (tr.keys.isNotEmpty()) map[tr.target + ":" + tr.prop] = tr }

    val any: Boolean get() = map.isNotEmpty()
    fun n(target: String, prop: String, def: Float): Float {
        val tr = map["$target:$prop"] ?: return def
        return KF.num(tr, t, def.toDouble()).toFloat()
    }
    fun c(target: String, prop: String, def: Int): Int {
        val tr = map["$target:$prop"] ?: return def
        return KF.color(tr, t, def)
    }
    fun s(target: String, prop: String, def: String): String {
        val tr = map["$target:$prop"] ?: return def
        return KF.text(tr, t, def)
    }
}

/** Describes every property that can be keyframed. */
class KfProp(val prop: String, val label: String, val min: Float, val max: Float, val type: Int) // type 0 number, 1 colour, 2 text

object KfProps {
    val global = listOf(
        KfProp("hue", "Hue", -180f, 180f, 0), KfProp("sat", "Saturation", 0f, 2f, 0),
        KfProp("bright", "Brightness", -0.5f, 0.5f, 0), KfProp("contrast", "Contrast", 0.5f, 1.8f, 0),
        KfProp("blur", "Blur", 0f, 1f, 0), KfProp("zoom", "Zoom", 1f, 3f, 0),
        KfProp("glitch", "Glitch", 0f, 1f, 0), KfProp("vignette", "Vignette", 0f, 1f, 0),
        KfProp("maskOp", "Mask opacity", 0f, 1f, 0), KfProp("maskAng", "Mask angle", 0f, 360f, 0),
        KfProp("maskC1", "Mask colour 1", 0f, 0f, 1), KfProp("maskC2", "Mask colour 2", 0f, 0f, 1)
    )
    val text = listOf(
        KfProp("text", "Text", 0f, 0f, 2), KfProp("color", "Colour", 0f, 0f, 1), KfProp("color2", "Colour 2", 0f, 0f, 1),
        KfProp("size", "Size", 0.02f, 0.4f, 0), KfProp("x", "Position X", 0f, 1f, 0), KfProp("y", "Position Y", 0f, 1f, 0),
        KfProp("rot", "Rotation", -180f, 180f, 0), KfProp("opacity", "Opacity", 0f, 1f, 0)
    )

    fun find(track: Track): KfProp? = (if (track.target == "g") global else text).firstOrNull { it.prop == track.prop }

    /** Base (non-animated) value of the property in the config. */
    fun base(cfg: Config, track: Track): Double {
        if (track.target == "g") return when (track.prop) {
            "hue" -> cfg.hue.toDouble(); "sat" -> cfg.sat.toDouble(); "bright" -> cfg.bright.toDouble()
            "contrast" -> cfg.contrast.toDouble(); "blur" -> cfg.blur.toDouble(); "zoom" -> cfg.zoom.toDouble()
            "glitch" -> cfg.glitch.toDouble(); "vignette" -> cfg.vignette.toDouble()
            "maskOp" -> cfg.maskOpacity.toDouble(); "maskAng" -> cfg.maskAngle.toDouble()
            "maskC1" -> cfg.maskC1.toLong().toDouble(); "maskC2" -> cfg.maskC2.toLong().toDouble()
            else -> 0.0
        }
        val id = track.target.removePrefix("t:").toIntOrNull() ?: return 0.0
        val l = cfg.texts.firstOrNull { it.id == id } ?: return 0.0
        return when (track.prop) {
            "color" -> l.color.toLong().toDouble(); "color2" -> l.color2.toLong().toDouble()
            "size" -> l.size.toDouble(); "x" -> l.x.toDouble(); "y" -> l.y.toDouble()
            "rot" -> l.rot.toDouble(); "opacity" -> l.opacity.toDouble()
            else -> 0.0
        }
    }

    fun label(cfg: Config, track: Track): String {
        val p = find(track)?.label ?: track.prop
        if (track.target == "g") return p
        val id = track.target.removePrefix("t:").toIntOrNull()
        val idx = cfg.texts.indexOfFirst { it.id == id }
        return "T${idx + 1} $p"
    }
}
