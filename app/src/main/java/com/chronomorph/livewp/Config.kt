package com.chronomorph.livewp

import android.graphics.Color
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.max

const val KIND_IMAGE = 0
const val KIND_GIF = 1
const val KIND_VIDEO = 2
const val KIND_THEME = 3

val UNIT_NAMES = listOf("sec", "min", "hrs", "days", "weeks")
val UNIT_MS = longArrayOf(1_000L, 60_000L, 3_600_000L, 86_400_000L, 604_800_000L)

val TRANSITIONS = listOf(
    "Cut", "Crossfade", "Push Left", "Push Right", "Push Up", "Push Down",
    "Cover Left", "Uncover Left", "Zoom In", "Zoom Out", "Wipe →", "Wipe ←",
    "Wipe ↓", "Wipe ↑", "Circle", "Diamond", "Radial", "Dissolve",
    "Pixelate", "Glitch", "RGB Split", "Blur Fade", "Swirl", "Ripple",
    "Checkerboard", "Blinds", "Flash", "Through Black", "Spin Zoom", "Split Open"
)

private fun JSONObject.fl(k: String, d: Float): Float = optDouble(k, d.toDouble()).toFloat()
private fun JSONObject.p(k: String, v: Float): JSONObject = put(k, v.toDouble())

class MediaItem(
    var uri: String,
    var kind: Int,
    var name: String = "",
    var enhance: Float = 0f,
    var themeId: Int = 0,
    var color: Int = 0xFF00FF66.toInt()
) {
    fun key(): String = "$kind|$uri|$themeId|$color"

    fun toJson(): JSONObject = JSONObject().put("u", uri).put("k", kind).put("n", name)
        .p("e", enhance).put("t", themeId).put("c", color)

    companion object {
        fun from(o: JSONObject) = MediaItem(
            o.optString("u"), o.optInt("k"), o.optString("n"), o.fl("e", 0f),
            o.optInt("t"), o.optInt("c", 0xFF00FF66.toInt())
        )
    }
}

class Cell(var x: Float, var y: Float, var w: Float, var h: Float, var fit: Int = 0, var media: Int = -1) {
    fun copy() = Cell(x, y, w, h, fit, media)
    fun toJson(): JSONObject = JSONObject().p("x", x).p("y", y).p("w", w).p("h", h).put("f", fit).put("m", media)

    companion object {
        fun from(o: JSONObject) = Cell(o.fl("x", 0f), o.fl("y", 0f), o.fl("w", 1f), o.fl("h", 1f), o.optInt("f"), o.optInt("m", -1))
    }
}

class Key(var t: Long, var v: Double, var s: String = "", var ease: Int = 3) {
    fun toJson(): JSONObject = JSONObject().put("t", t).put("v", v).put("s", s).put("e", ease)

    companion object {
        fun from(o: JSONObject) = Key(o.optLong("t"), o.optDouble("v"), o.optString("s"), o.optInt("e", 3))
    }
}

class Track(var target: String, var prop: String, val keys: MutableList<Key> = mutableListOf()) {
    fun sort() { keys.sortBy { it.t } }
    fun toJson(): JSONObject = JSONObject().put("tg", target).put("p", prop)
        .put("k", JSONArray().also { a -> keys.forEach { a.put(it.toJson()) } })

    companion object {
        fun from(o: JSONObject): Track {
            val t = Track(o.optString("tg"), o.optString("p"))
            val a = o.optJSONArray("k")
            if (a != null) for (i in 0 until a.length()) t.keys.add(Key.from(a.getJSONObject(i)))
            t.sort()
            return t
        }
    }
}

class TextLayer(var id: Int) {
    var text = "Hello"
    var size = 0.10f
    var color = Color.WHITE
    var color2 = 0xFFFF4DCB.toInt()
    var x = 0.5f
    var y = 0.5f
    var rot = 0f
    var opacity = 1f
    var spacing = 0f
    var effect = 5
    var anim = 1
    var animMs = 1500L
    var holdMs = 2500L
    var delayMs = 0L
    var loop = true
    var font = 0
    var bold = true
    var italic = false

    fun toJson(): JSONObject = JSONObject().put("id", id).put("text", text).p("size", size)
        .put("color", color).put("color2", color2).p("x", x).p("y", y).p("rot", rot)
        .p("op", opacity).p("sp", spacing).put("fx", effect).put("an", anim)
        .put("am", animMs).put("hm", holdMs).put("dm", delayMs).put("loop", loop)
        .put("font", font).put("bold", bold).put("italic", italic)

    companion object {
        fun from(o: JSONObject): TextLayer {
            val t = TextLayer(o.optInt("id"))
            t.text = o.optString("text", "Hello"); t.size = o.fl("size", 0.1f)
            t.color = o.optInt("color", Color.WHITE); t.color2 = o.optInt("color2", 0xFFFF4DCB.toInt())
            t.x = o.fl("x", 0.5f); t.y = o.fl("y", 0.5f); t.rot = o.fl("rot", 0f)
            t.opacity = o.fl("op", 1f); t.spacing = o.fl("sp", 0f)
            t.effect = o.optInt("fx", 5); t.anim = o.optInt("an", 1)
            t.animMs = o.optLong("am", 1500L); t.holdMs = o.optLong("hm", 2500L); t.delayMs = o.optLong("dm", 0L)
            t.loop = o.optBoolean("loop", true); t.font = o.optInt("font"); t.bold = o.optBoolean("bold", true)
            t.italic = o.optBoolean("italic", false)
            return t
        }
    }
}

class Config {
    var items = mutableListOf<MediaItem>()

    // timing
    var interval = 10.0
    var unit = 0
    var shuffle = false
    var seed = 7L
    var trans = 1
    var transMs = 900L
    var transRandom = false
    var startEpoch = System.currentTimeMillis()

    // resize
    var fit = 0
    var zoom = 1f
    var panX = 0f
    var panY = 0f
    var parallax = 0f
    var kenBurns = false

    // colour
    var hue = 0f
    var sat = 1f
    var bright = 0f
    var contrast = 1f
    var sepia = 0f
    var gray = 0f
    var poster = 0f

    // effects
    var blur = 0f
    var vignette = 0f
    var grain = 0f
    var pixel = 0f
    var scan = 0f
    var chroma = 0f
    var wave = 0f
    var glitch = 0f

    // enhance
    var sharpen = 0f
    var enhanceAll = false

    // gradient mask
    var maskOn = false
    var maskC1 = 0x00000000
    var maskC2 = 0xCC000000.toInt()
    var maskAngle = 90f
    var maskPos = 0.5f
    var maskRadial = false
    var maskOpacity = 1f

    // collage
    var collage = 0
    var cells = mutableListOf<Cell>()
    var gap = 0.01f
    var radius = 0f
    var border = 0f
    var borderColor = Color.WHITE
    var bg = Color.BLACK

    // text & keyframes
    var texts = mutableListOf<TextLayer>()
    var nextTextId = 1
    var tracks = mutableListOf<Track>()
    var kfMs = 10_000L

    // audio
    var audioUri = ""
    var audioName = ""
    var audioOn = false
    var audioVol = 0.6f
    var videoAudio = false

    // system
    var fps = 30
    var tapSkip = false
    var batterySaver = true

    fun intervalMs(): Long = max(1000L, (interval * UNIT_MS[unit]).toLong())

    fun deepCopy(): Config = fromJson(toJson())

    fun toJson(): JSONObject {
        val o = JSONObject()
        o.put("items", JSONArray().also { a -> items.forEach { a.put(it.toJson()) } })
        o.put("interval", interval).put("unit", unit).put("shuffle", shuffle).put("seed", seed)
        o.put("trans", trans).put("transMs", transMs).put("transRandom", transRandom).put("start", startEpoch)
        o.put("fit", fit).p("zoom", zoom).p("panX", panX).p("panY", panY).p("parallax", parallax).put("kb", kenBurns)
        o.p("hue", hue).p("sat", sat).p("bright", bright).p("contrast", contrast)
        o.p("sepia", sepia).p("gray", gray).p("poster", poster)
        o.p("blur", blur).p("vignette", vignette).p("grain", grain).p("pixel", pixel)
        o.p("scan", scan).p("chroma", chroma).p("wave", wave).p("glitch", glitch)
        o.p("sharpen", sharpen).put("enhAll", enhanceAll)
        o.put("maskOn", maskOn).put("mc1", maskC1).put("mc2", maskC2).p("mAng", maskAngle)
        o.p("mPos", maskPos).put("mRad", maskRadial).p("mOp", maskOpacity)
        o.put("collage", collage).put("cells", JSONArray().also { a -> cells.forEach { a.put(it.toJson()) } })
        o.p("gap", gap).p("radius", radius).p("border", border).put("bcol", borderColor).put("bg", bg)
        o.put("texts", JSONArray().also { a -> texts.forEach { a.put(it.toJson()) } }).put("nextText", nextTextId)
        o.put("tracks", JSONArray().also { a -> tracks.forEach { a.put(it.toJson()) } }).put("kfMs", kfMs)
        o.put("aUri", audioUri).put("aName", audioName).put("aOn", audioOn).p("aVol", audioVol).put("vAudio", videoAudio)
        o.put("fps", fps).put("tap", tapSkip).put("batt", batterySaver)
        return o
    }

    companion object {
        fun default(): Config {
            val c = Config()
            c.items.add(MediaItem("theme:matrix", KIND_THEME, "Matrix Rain", themeId = 0))
            return c
        }

        fun fromJson(o: JSONObject): Config {
            val c = Config()
            o.optJSONArray("items")?.let { a -> for (i in 0 until a.length()) c.items.add(MediaItem.from(a.getJSONObject(i))) }
            c.interval = o.optDouble("interval", 10.0); c.unit = o.optInt("unit").coerceIn(0, 4)
            c.shuffle = o.optBoolean("shuffle"); c.seed = o.optLong("seed", 7L)
            c.trans = o.optInt("trans", 1).coerceIn(0, TRANSITIONS.size - 1)
            c.transMs = o.optLong("transMs", 900L); c.transRandom = o.optBoolean("transRandom")
            c.startEpoch = o.optLong("start", System.currentTimeMillis())
            c.fit = o.optInt("fit"); c.zoom = o.fl("zoom", 1f); c.panX = o.fl("panX", 0f); c.panY = o.fl("panY", 0f)
            c.parallax = o.fl("parallax", 0f); c.kenBurns = o.optBoolean("kb")
            c.hue = o.fl("hue", 0f); c.sat = o.fl("sat", 1f); c.bright = o.fl("bright", 0f); c.contrast = o.fl("contrast", 1f)
            c.sepia = o.fl("sepia", 0f); c.gray = o.fl("gray", 0f); c.poster = o.fl("poster", 0f)
            c.blur = o.fl("blur", 0f); c.vignette = o.fl("vignette", 0f); c.grain = o.fl("grain", 0f)
            c.pixel = o.fl("pixel", 0f); c.scan = o.fl("scan", 0f); c.chroma = o.fl("chroma", 0f)
            c.wave = o.fl("wave", 0f); c.glitch = o.fl("glitch", 0f)
            c.sharpen = o.fl("sharpen", 0f); c.enhanceAll = o.optBoolean("enhAll")
            c.maskOn = o.optBoolean("maskOn"); c.maskC1 = o.optInt("mc1", 0); c.maskC2 = o.optInt("mc2", 0xCC000000.toInt())
            c.maskAngle = o.fl("mAng", 90f); c.maskPos = o.fl("mPos", 0.5f); c.maskRadial = o.optBoolean("mRad")
            c.maskOpacity = o.fl("mOp", 1f)
            c.collage = o.optInt("collage")
            o.optJSONArray("cells")?.let { a -> for (i in 0 until a.length()) c.cells.add(Cell.from(a.getJSONObject(i))) }
            c.gap = o.fl("gap", 0.01f); c.radius = o.fl("radius", 0f); c.border = o.fl("border", 0f)
            c.borderColor = o.optInt("bcol", Color.WHITE); c.bg = o.optInt("bg", Color.BLACK)
            o.optJSONArray("texts")?.let { a -> for (i in 0 until a.length()) c.texts.add(TextLayer.from(a.getJSONObject(i))) }
            c.nextTextId = o.optInt("nextText", c.texts.size + 1)
            o.optJSONArray("tracks")?.let { a -> for (i in 0 until a.length()) c.tracks.add(Track.from(a.getJSONObject(i))) }
            c.kfMs = o.optLong("kfMs", 10_000L).coerceAtLeast(1000L)
            c.audioUri = o.optString("aUri"); c.audioName = o.optString("aName"); c.audioOn = o.optBoolean("aOn")
            c.audioVol = o.fl("aVol", 0.6f); c.videoAudio = o.optBoolean("vAudio")
            c.fps = o.optInt("fps", 30); c.tapSkip = o.optBoolean("tap"); c.batterySaver = o.optBoolean("batt", true)
            return c
        }

        fun parse(s: String): Config? = try { fromJson(JSONObject(s)) } catch (e: Exception) { null }
    }
}
