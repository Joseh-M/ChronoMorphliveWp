package com.chronomorph.livewp

import android.app.AlertDialog
import android.content.Context
import android.graphics.*
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java.util.concurrent.Executors
import kotlin.math.max

object Thumbs {
    private val cache = LruCache<String, Bitmap>(120)
    private val pool = Executors.newFixedThreadPool(2)

    fun load(ctx: Context, item: MediaItem, iv: ImageView) {
        val key = item.key()
        iv.tag = key
        val hit = cache.get(key)
        if (hit != null) { iv.setImageBitmap(hit); return }
        iv.setImageDrawable(null)
        pool.execute {
            val b: Bitmap? = try {
                when (item.kind) {
                    KIND_THEME -> Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).also {
                        val c = Canvas(it); c.drawColor(0xFF05080A.toInt())
                        val p = Paint(); p.color = item.color
                        for (i in 0 until 6) for (j in 0 until 5) { p.alpha = 255 - j * 45; c.drawRect(i * 10f + 3f, j * 12f + (i % 3) * 4f, i * 10f + 9f, j * 12f + 9f + (i % 3) * 4f, p) }
                    }
                    KIND_VIDEO -> Loader.videoFrame(ctx, android.net.Uri.parse(item.uri), 160)
                    else -> Loader.decodeImage(ctx, android.net.Uri.parse(item.uri), 160, 160, 1024)
                }
            } catch (t: Throwable) { null }
            if (b != null) { cache.put(key, b); iv.post { if (iv.tag == key) iv.setImageBitmap(b) } }
        }
    }
}

class MediaAdapter(
    private val ui: Ui, private val ctx: Context, private val items: MutableList<MediaItem>,
    private val onChange: () -> Unit, private val startDrag: (RecyclerView.ViewHolder) -> Unit
) : RecyclerView.Adapter<MediaAdapter.VH>() {

    class VH(val root: LinearLayout, val handle: TextView, val thumb: ImageView, val name: TextView, val sub: TextView, val enh: TextView, val del: TextView) : RecyclerView.ViewHolder(root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val root = LinearLayout(ctx); root.orientation = LinearLayout.HORIZONTAL; root.gravity = Gravity.CENTER_VERTICAL
        root.setPadding(ui.dp(4), ui.dp(5), ui.dp(4), ui.dp(5))
        root.layoutParams = RecyclerView.LayoutParams(-1, ViewGroup.LayoutParams.WRAP_CONTENT)
        val handle = ui.tv("≡", 24f, ui.sub); handle.setPadding(ui.dp(10), ui.dp(6), ui.dp(10), ui.dp(6))
        val thumb = ImageView(ctx); thumb.scaleType = ImageView.ScaleType.CENTER_CROP; thumb.background = ui.round(ui.chipBg, 10)
        thumb.clipToOutline = true; thumb.outlineProvider = android.view.ViewOutlineProvider.BACKGROUND
        val col = ui.vbox(); val name = ui.tv("", 13f, ui.fg, true); name.maxLines = 1; name.ellipsize = android.text.TextUtils.TruncateAt.MIDDLE
        val sub = ui.tv("", 11f, ui.sub); col.addView(name); col.addView(sub)
        val enh = ui.tv("✨", 18f, ui.sub); enh.setPadding(ui.dp(10), ui.dp(6), ui.dp(8), ui.dp(6))
        val del = ui.tv("✕", 16f, ui.sub); del.setPadding(ui.dp(8), ui.dp(6), ui.dp(8), ui.dp(6))
        root.addView(handle); root.addView(thumb, LinearLayout.LayoutParams(ui.dp(52), ui.dp(52)).also { it.setMargins(ui.dp(2), 0, ui.dp(10), 0) })
        root.addView(col, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)); root.addView(enh); root.addView(del)
        val vh = VH(root, handle, thumb, name, sub, enh, del)
        handle.setOnTouchListener { _, e -> if (e.actionMasked == MotionEvent.ACTION_DOWN) startDrag(vh); false }
        return vh
    }

    override fun onBindViewHolder(h: VH, pos: Int) {
        val it = items[pos]
        h.name.text = if (it.name.isEmpty()) "Untitled" else it.name
        h.sub.text = "${pos + 1} · " + when (it.kind) { KIND_IMAGE -> "Image"; KIND_GIF -> "GIF"; KIND_VIDEO -> "Video"; else -> "Theme" }
        h.enh.setTextColor(if (it.enhance > 0f) ui.accent2 else ui.sub)
        h.enh.alpha = if (it.enhance > 0f) 1f else 0.5f
        Thumbs.load(ctx, it, h.thumb)
        h.enh.setOnClickListener {
            val p = h.bindingAdapterPosition
            if (p != RecyclerView.NO_POSITION) { items[p].enhance = if (items[p].enhance > 0f) 0f else 0.7f; notifyItemChanged(p); onChange() }
        }
        h.del.setOnClickListener {
            val p = h.bindingAdapterPosition
            if (p != RecyclerView.NO_POSITION) { items.removeAt(p); notifyItemRemoved(p); onChange() }
        }
    }

    override fun getItemCount(): Int = items.size
}

class Panels(private val a: MainActivity) {
    private val ui: Ui get() = a.ui
    private val cfg: Config get() = a.cfg
    private val h = Handler(Looper.getMainLooper())

    var kfT = 0L
    var editCells = false
    private var textSel = 0
    private var kfTrack: Track? = null
    private var kfKey: Key? = null
    private var playing = false
    private var timeline: TimelineView? = null
    private var playBtn: TextView? = null
    private var valueBox: LinearLayout? = null
    private var cellSel = -1
    private var cellTools: LinearLayout? = null
    private var themeReplace = false

    private val tick = object : Runnable {
        override fun run() {
            if (!playing) return
            kfT += 33
            if (kfT > cfg.kfMs) kfT = 0
            a.renderer.kfScrub = kfT
            timeline?.playhead = kfT; timeline?.invalidate()
            h.postDelayed(this, 33)
        }
    }

    fun stopPlay() { playing = false; h.removeCallbacks(tick); playBtn?.text = "▶ Play" }

    fun build(id: String): View = when (id) {
        "media" -> media(); "timing" -> timing(); "look" -> look(); "collage" -> collage(); "text" -> text()
        "keys" -> keys(); "audio" -> audio(); "themes" -> themes(); "mask" -> mask(); else -> settings()
    }

    // ------------------------------------------------------------------ helpers

    private fun page(): LinearLayout = ui.vbox().also { it.setPadding(ui.dp(14), ui.dp(2), ui.dp(14), ui.dp(16)) }
    private fun add(box: LinearLayout, v: View, top: Int = 8) { box.addView(v, ui.lp(t = top)) }
    private fun scroller(v: View): HorizontalScrollView = HorizontalScrollView(a).also { it.isHorizontalScrollBarEnabled = false; it.addView(v) }
    private fun cols(): Int = max(3, ((a.resources.displayMetrics.widthPixels / a.resources.displayMetrics.density) - 60).toInt() / 90)

    private fun gridOf(cols: Int, views: List<View>, fill: Boolean = false): LinearLayout {
        val g = ui.vbox()
        var i = 0
        while (i < views.size) {
            val r = LinearLayout(a); r.orientation = LinearLayout.HORIZONTAL
            for (j in 0 until cols) {
                val v = views.getOrNull(i + j)
                val cell = FrameLayout(a)
                if (v != null) cell.addView(v, FrameLayout.LayoutParams(if (fill) -1 else ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
                r.addView(cell, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).also { it.setMargins(ui.dp(2), ui.dp(2), ui.dp(2), ui.dp(2)) })
            }
            g.addView(r); i += cols
        }
        return g
    }

    private fun colorButton(label: String, get: () -> Int, withAlpha: Boolean, onSet: (Int) -> Unit, onKey: (() -> Unit)? = null): View {
        val r = ui.hbox()
        val sw = View(a); sw.background = ui.round(get(), 8, 1, 0x66888888)
        r.addView(sw, LinearLayout.LayoutParams(ui.dp(26), ui.dp(26)).also { it.rightMargin = ui.dp(8) })
        val t = ui.tv(label, 13f)
        r.addView(t, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        if (onKey != null) { val k = ui.tv("◆", 18f, ui.accent2); k.setPadding(ui.dp(10), ui.dp(4), ui.dp(4), ui.dp(4)); k.setOnClickListener { onKey() }; r.addView(k) }
        r.setPadding(0, ui.dp(5), 0, ui.dp(5))
        r.setOnClickListener {
            Dialogs.color(a, ui, get(), withAlpha) { c -> onSet(c); sw.background = ui.round(c, 8, 1, 0x66888888); a.changed() }
        }
        return r
    }

    private fun params(list: List<Param>): View = ui.paramPicker(list) { p -> openKeys("g", p.kf ?: "", p.get().toDouble()) }

    private fun fmtNum(d: Double): String = if (d == Math.floor(d)) d.toLong().toString() else d.toString()

    // ------------------------------------------------------------------ media

    private fun media(): View {
        val box = ui.vbox(); box.setPadding(ui.dp(14), ui.dp(2), ui.dp(14), ui.dp(8))
        val row = ui.hbox()
        row.addView(ui.button("＋ Files") { a.launchFiles() }, ui.lp(w = ViewGroup.LayoutParams.WRAP_CONTENT, r = 6))
        row.addView(ui.button("＋ Folder", false) { a.launchFolder() }, ui.lp(w = ViewGroup.LayoutParams.WRAP_CONTENT, r = 6))
        val rv = RecyclerView(a); rv.layoutManager = LinearLayoutManager(a)
        lateinit var adapter: MediaAdapter
        row.addView(ui.chip("A–Z") { _ -> cfg.items.sortBy { it.name.lowercase() }; adapter.notifyDataSetChanged(); a.changed() }, ui.lp(w = ViewGroup.LayoutParams.WRAP_CONTENT, r = 6))
        row.addView(ui.chip("Reverse") { _ -> cfg.items.reverse(); adapter.notifyDataSetChanged(); a.changed() }, ui.lp(w = ViewGroup.LayoutParams.WRAP_CONTENT, r = 6))
        row.addView(ui.chip("Shuffle") { _ -> cfg.items.shuffle(); adapter.notifyDataSetChanged(); a.changed() }, ui.lp(w = ViewGroup.LayoutParams.WRAP_CONTENT, r = 6))
        box.addView(scroller(row))
        box.addView(ui.toggle("✨ Enhance quality of all files", cfg.enhanceAll) { cfg.enhanceAll = it; a.changed() }, ui.lp(t = 2))
        box.addView(ui.hint("${cfg.items.size} item(s) — hold ≡ and drag to reorder. ✨ enhances a single file, ✕ removes it."))
        var helper: ItemTouchHelper? = null
        adapter = MediaAdapter(ui, a, cfg.items, { a.changed() }, { vh -> helper?.startDrag(vh) })
        val cb = object : ItemTouchHelper.SimpleCallback(ItemTouchHelper.UP or ItemTouchHelper.DOWN, 0) {
            override fun onMove(r: RecyclerView, vh: RecyclerView.ViewHolder, t: RecyclerView.ViewHolder): Boolean {
                val from = vh.bindingAdapterPosition; val to = t.bindingAdapterPosition
                if (from < 0 || to < 0) return false
                val it = cfg.items.removeAt(from); cfg.items.add(to, it)
                adapter.notifyItemMoved(from, to); return true
            }
            override fun onSwiped(vh: RecyclerView.ViewHolder, d: Int) {}
            override fun isLongPressDragEnabled(): Boolean = false
            override fun clearView(r: RecyclerView, vh: RecyclerView.ViewHolder) { super.clearView(r, vh); a.changed(); adapter.notifyDataSetChanged() }
        }
        val ith = ItemTouchHelper(cb); helper = ith; ith.attachToRecyclerView(rv)
        rv.adapter = adapter
        box.addView(rv, LinearLayout.LayoutParams(-1, 0, 1f))
        return box
    }

    // ------------------------------------------------------------------ timing

    private fun timing(): View {
        val box = page()
        val s1 = ui.vbox()
        val r = ui.hbox()
        val f = ui.field("10", fmtNum(cfg.interval), number = true) { s ->
            val d = s.toDoubleOrNull()
            if (d != null && d > 0) { cfg.interval = d; a.restartSequence() }
        }
        r.addView(f, LinearLayout.LayoutParams(ui.dp(90), ViewGroup.LayoutParams.WRAP_CONTENT).also { it.rightMargin = ui.dp(8) })
        r.addView(ui.chipRow(UNIT_NAMES, cfg.unit) { cfg.unit = it; a.restartSequence() }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        s1.addView(r)
        s1.addView(ui.hint("Switch to the next file every… (minimum 1 second; supports seconds, minutes, hours, days and weeks)"))
        s1.addView(ui.toggle("Shuffle order", cfg.shuffle) { cfg.shuffle = it; a.changed() })
        s1.addView(ui.button("Restart sequence", false) { a.restartSequence() }, ui.lp(w = ViewGroup.LayoutParams.WRAP_CONTENT, t = 4))
        add(box, ui.section("Switch timer", true, s1))

        val s2 = ui.vbox()
        val chips = ArrayList<TextView>()
        TRANSITIONS.forEachIndexed { i, n ->
            val c = ui.chip(n, i == cfg.trans && !cfg.transRandom) { _ ->
                cfg.trans = i; cfg.transRandom = false
                chips.forEachIndexed { j, v -> ui.styleChip(v, j == i) }
                a.changed(); a.renderer.previewTransition()
            }
            chips.add(c)
        }
        s2.addView(gridOf(3, chips, true))
        s2.addView(ui.slider("Transition duration", 100f, 5000f, cfg.transMs.toFloat(), { "%.1fs".format(it / 1000f) }) { cfg.transMs = it.toLong(); a.changed() }, ui.lp(t = 8))
        s2.addView(ui.toggle("Random transition each switch", cfg.transRandom) { cfg.transRandom = it; a.changed() })
        s2.addView(ui.button("▶ Test transition") { a.renderer.previewTransition() }, ui.lp(w = ViewGroup.LayoutParams.WRAP_CONTENT, t = 4))
        add(box, ui.section("Transition (${TRANSITIONS.size} styles)", true, s2))
        return box
    }

    // ------------------------------------------------------------------ look

    private fun look(): View {
        val box = page()
        val rs = ui.vbox()
        rs.addView(ui.chipRow(listOf("Fill", "Fit", "Stretch"), cfg.fit) { cfg.fit = it; a.changed() })
        rs.addView(params(listOf(
            Param("Zoom", 1f, 4f, 1f, { cfg.zoom }, { cfg.zoom = it; a.changed() }, "zoom"),
            Param("Pan X", -1f, 1f, 0f, { cfg.panX }, { cfg.panX = it; a.changed() }),
            Param("Pan Y", -1f, 1f, 0f, { cfg.panY }, { cfg.panY = it; a.changed() }),
            Param("Parallax", 0f, 1f, 0f, { cfg.parallax }, { cfg.parallax = it; a.changed() })
        )), ui.lp(t = 8))
        rs.addView(ui.toggle("Slow zoom & drift (Ken Burns)", cfg.kenBurns) { cfg.kenBurns = it; a.changed() })
        add(box, ui.section("Resize", true, rs))

        val cs = ui.vbox()
        cs.addView(params(listOf(
            Param("Hue", -180f, 180f, 0f, { cfg.hue }, { cfg.hue = it; a.changed() }, "hue", { "%.0f°".format(it) }),
            Param("Saturation", 0f, 2f, 1f, { cfg.sat }, { cfg.sat = it; a.changed() }, "sat"),
            Param("Brightness", -0.5f, 0.5f, 0f, { cfg.bright }, { cfg.bright = it; a.changed() }, "bright"),
            Param("Contrast", 0.5f, 1.8f, 1f, { cfg.contrast }, { cfg.contrast = it; a.changed() }, "contrast"),
            Param("Sepia", 0f, 1f, 0f, { cfg.sepia }, { cfg.sepia = it; a.changed() }),
            Param("Grayscale", 0f, 1f, 0f, { cfg.gray }, { cfg.gray = it; a.changed() }),
            Param("Posterize", 0f, 1f, 0f, { cfg.poster }, { cfg.poster = it; a.changed() })
        )))
        add(box, ui.section("Colour", false, cs))

        val es = ui.vbox()
        es.addView(params(listOf(
            Param("Blur", 0f, 1f, 0f, { cfg.blur }, { cfg.blur = it; a.changed() }, "blur"),
            Param("Vignette", 0f, 1f, 0f, { cfg.vignette }, { cfg.vignette = it; a.changed() }, "vignette"),
            Param("Glitch", 0f, 1f, 0f, { cfg.glitch }, { cfg.glitch = it; a.changed() }, "glitch"),
            Param("Film grain", 0f, 1f, 0f, { cfg.grain }, { cfg.grain = it; a.changed() }),
            Param("Pixelate", 0f, 1f, 0f, { cfg.pixel }, { cfg.pixel = it; a.changed() }),
            Param("Scanlines", 0f, 1f, 0f, { cfg.scan }, { cfg.scan = it; a.changed() }),
            Param("Chromatic", 0f, 1f, 0f, { cfg.chroma }, { cfg.chroma = it; a.changed() }),
            Param("Wave", 0f, 1f, 0f, { cfg.wave }, { cfg.wave = it; a.changed() })
        )))
        add(box, ui.section("Effects (live)", false, es))

        val qs = ui.vbox()
        qs.addView(params(listOf(Param("Sharpen / clarity overlay", 0f, 1f, 0f, { cfg.sharpen }, { cfg.sharpen = it; a.changed() }))))
        qs.addView(ui.toggle("Enhance all files", cfg.enhanceAll) { cfg.enhanceAll = it; a.changed() })
        qs.addView(ui.hint("Enhancement only sharpens — images are decoded at full needed resolution and never downscaled below what the screen shows. Enhance single files with ✨ in Media."))
        add(box, ui.section("Quality enhance", false, qs))
        return box
    }

    // ------------------------------------------------------------------ collage

    fun onCellSelected(i: Int) { cellSel = i; fillCellTools() }

    private fun collage(): View {
        val box = page()
        val c = cols()
        val tiles = ArrayList<TileView>()
        fun pick(id: Int) {
            cfg.collage = id
            cfg.cells = if (id == 0) mutableListOf() else Collages.layout(id)
            cellSel = -1; a.cellEditor.cells = cfg.cells; a.cellEditor.selected = -1
            tiles.forEachIndexed { i, t -> t.sel = (if (i == 0) 0 else if (i == tiles.size - 1) Collages.FREEFORM else i) == id }
            a.changed(); fillCellTools()
            a.cellEditor.invalidate()
        }
        fun layoutTile(label: String, id: Int, cells: List<Cell>): TileView {
            val t = TileView(a, ui, label) { cv, w, hh ->
                val p = Paint(Paint.ANTI_ALIAS_FLAG); p.color = ui.fg; p.alpha = 150
                for (cell in cells) cv.drawRoundRect(RectF(cell.x * w + 2, cell.y * hh + 2, (cell.x + cell.w) * w - 2, (cell.y + cell.h) * hh - 2), 4f, 4f, p)
            }
            t.sel = cfg.collage == id
            t.setOnClickListener { pick(id) }
            return t
        }
        tiles.add(layoutTile("None", 0, listOf(Cell(0f, 0f, 1f, 1f))))
        for (i in 1..30) tiles.add(layoutTile(Collages.names[i - 1], i, Collages.layout(i)))
        tiles.add(layoutTile("Free-form", Collages.FREEFORM, Collages.layout(Collages.FREEFORM)))
        add(box, ui.section("Layouts (30 + free-form)", true, gridOf(c, tiles)))

        val st = ui.vbox()
        st.addView(ui.paramPicker(listOf(
            Param("Gap", 0f, 0.08f, 0.01f, { cfg.gap }, { cfg.gap = it; a.changed() }),
            Param("Corner radius", 0f, 1f, 0f, { cfg.radius }, { cfg.radius = it; a.changed() }),
            Param("Border", 0f, 1f, 0f, { cfg.border }, { cfg.border = it; a.changed() })
        )))
        st.addView(colorButton("Border colour", { cfg.borderColor }, false, { cfg.borderColor = it }))
        st.addView(colorButton("Background colour", { cfg.bg }, false, { cfg.bg = it }))
        add(box, ui.section("Style", false, st))

        val ed = ui.vbox()
        ed.addView(ui.toggle("Edit cells on the preview (drag to move, corner to resize)", editCells) {
            editCells = it; a.setCellEditorVisible(it && openingCollage())
        })
        val tools = ui.vbox(); cellTools = tools
        ed.addView(tools)
        add(box, ui.section("Customise cells", true, ed))
        fillCellTools()
        return box
    }

    private fun openingCollage() = a.openPanel == "collage" && cfg.cells.isNotEmpty()

    private fun fillCellTools() {
        val t = cellTools ?: return
        t.removeAllViews()
        if (cfg.cells.isEmpty()) { t.addView(ui.hint("Choose a layout or Free-form first.")); return }
        val row = ui.hbox()
        row.addView(ui.chip("＋ Cell") { _ ->
            cfg.cells.add(Cell(0.3f, 0.3f, 0.4f, 0.3f)); cellSel = cfg.cells.size - 1; a.cellEditor.selected = cellSel; cfg.collage = Collages.FREEFORM
            a.changed(); a.cellEditor.invalidate(); fillCellTools()
        }, ui.lp(w = ViewGroup.LayoutParams.WRAP_CONTENT, r = 6))
        row.addView(ui.chip("Duplicate") { _ ->
            cfg.cells.getOrNull(cellSel)?.let { cfg.cells.add(Cell(it.x + 0.04f, it.y + 0.04f, it.w, it.h, it.fit, it.media)); cellSel = cfg.cells.size - 1; a.cellEditor.selected = cellSel }
            a.changed(); a.cellEditor.invalidate(); fillCellTools()
        }, ui.lp(w = ViewGroup.LayoutParams.WRAP_CONTENT, r = 6))
        row.addView(ui.chip("Delete") { _ ->
            if (cfg.cells.size > 1 && cellSel in cfg.cells.indices) { cfg.cells.removeAt(cellSel); cellSel = -1; a.cellEditor.selected = -1 }
            a.changed(); a.cellEditor.invalidate(); fillCellTools()
        }, ui.lp(w = ViewGroup.LayoutParams.WRAP_CONTENT, r = 6))
        row.addView(ui.chip("To front") { _ ->
            if (cellSel in cfg.cells.indices) { val c = cfg.cells.removeAt(cellSel); cfg.cells.add(c); cellSel = cfg.cells.size - 1; a.cellEditor.selected = cellSel }
            a.changed(); a.cellEditor.invalidate()
        }, ui.lp(w = ViewGroup.LayoutParams.WRAP_CONTENT, r = 6))
        row.addView(ui.chip("To back") { _ ->
            if (cellSel in cfg.cells.indices) { val c = cfg.cells.removeAt(cellSel); cfg.cells.add(0, c); cellSel = 0; a.cellEditor.selected = 0 }
            a.changed(); a.cellEditor.invalidate()
        }, ui.lp(w = ViewGroup.LayoutParams.WRAP_CONTENT))
        t.addView(scroller(row))
        val cell = cfg.cells.getOrNull(cellSel)
        if (cell == null) { t.addView(ui.hint("Tap a cell on the preview to select it.")); return }
        t.addView(ui.tv("Cell ${cellSel + 1} selected", 13f, ui.fg, true), ui.lp(t = 8))
        t.addView(ui.chipRow(listOf("Fill", "Fit", "Stretch"), cell.fit) { cell.fit = it; a.changed() }, ui.lp(t = 4))
        val label = if (cell.media in cfg.items.indices) "Media: ${cfg.items[cell.media].name.ifEmpty { "item ${cell.media + 1}" }}" else "Media: auto (rotates through your files)"
        t.addView(ui.button(label, false) {
            val names = ArrayList<String>(); names.add("Auto (rotates)")
            cfg.items.forEachIndexed { i, m -> names.add("${i + 1}. ${m.name}") }
            AlertDialog.Builder(a).setTitle("Assign media to cell").setItems(names.toTypedArray()) { _, w -> cell.media = w - 1; a.changed(); fillCellTools() }.show()
        }, ui.lp(w = ViewGroup.LayoutParams.WRAP_CONTENT, t = 6))
    }

    // ------------------------------------------------------------------ text

    private fun text(): View {
        val box = page()
        val texts = cfg.texts
        if (textSel >= texts.size) textSel = texts.size - 1
        val head = ui.hbox()
        val names = texts.mapIndexed { i, l -> "T${i + 1}: " + l.text.replace("\n", " ").take(10) }
        if (names.isNotEmpty()) head.addView(ui.chipRow(names, textSel) { textSel = it; a.refreshPanel() }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        else head.addView(View(a), LinearLayout.LayoutParams(0, 1, 1f))
        head.addView(ui.button("＋ Text") {
            val l = TextLayer(cfg.nextTextId++); l.text = "Hello"; cfg.texts.add(l); textSel = cfg.texts.size - 1; a.changed(); a.refreshPanel()
        })
        box.addView(head)
        val L = texts.getOrNull(textSel)
        if (L == null) { box.addView(ui.hint("Add a text layer: 30 effects, 50 animations, own timing and keyframes (even changing the words)."), ui.lp(t = 8)); return box }
        val id = "t:${L.id}"

        val s1 = ui.vbox()
        s1.addView(ui.field("Your text", L.text, multiline = true) { L.text = it; a.changed() })
        s1.addView(params2(id, listOf(
            Param("Size", 0.02f, 0.4f, 0.1f, { L.size }, { L.size = it; a.changed() }, "size"),
            Param("Position X", 0f, 1f, 0.5f, { L.x }, { L.x = it; a.changed() }, "x"),
            Param("Position Y", 0f, 1f, 0.5f, { L.y }, { L.y = it; a.changed() }, "y"),
            Param("Rotation", -180f, 180f, 0f, { L.rot }, { L.rot = it; a.changed() }, "rot", { "%.0f°".format(it) }),
            Param("Opacity", 0f, 1f, 1f, { L.opacity }, { L.opacity = it; a.changed() }, "opacity"),
            Param("Letter spacing", -0.1f, 0.5f, 0f, { L.spacing }, { L.spacing = it; a.changed() })
        )), ui.lp(t = 8))
        s1.addView(colorButton("Colour", { L.color }, true, { L.color = it }, { openKeys(id, "color", L.color.toLong().toDouble()) }))
        s1.addView(colorButton("Colour 2 (gradients / glows)", { L.color2 }, true, { L.color2 = it }, { openKeys(id, "color2", L.color2.toLong().toDouble()) }))
        s1.addView(ui.chipRow(TextFx.fontNames, L.font) { L.font = it; a.changed() }, ui.lp(t = 6))
        s1.addView(ui.toggle("Bold", L.bold) { L.bold = it; a.changed() })
        s1.addView(ui.toggle("Italic", L.italic) { L.italic = it; a.changed() })
        s1.addView(ui.button("◆ Change the words over time", false) { openKeys(id, "text", 0.0, L.text) }, ui.lp(w = ViewGroup.LayoutParams.WRAP_CONTENT, t = 6))
        s1.addView(ui.button("Delete this text", false) { cfg.texts.remove(L); textSel = 0; a.changed(); a.refreshPanel() }, ui.lp(w = ViewGroup.LayoutParams.WRAP_CONTENT, t = 6))
        add(box, ui.section("Content & style", true, s1))

        val tiles = ArrayList<TileView>()
        for (i in TextFx.effectNames.indices) {
            val t = TileView(a, ui, TextFx.effectNames[i]) { cv, w, hh -> TextFx.drawPreview(cv, w, hh, i, L.color, L.color2) }
            t.sel = L.effect == i
            t.setOnClickListener { L.effect = i; tiles.forEachIndexed { j, v -> v.sel = j == i }; a.changed() }
            tiles.add(t)
        }
        add(box, ui.section("Effect (${tiles.size} styles)", false, gridOf(cols(), tiles)))

        val an = ui.vbox()
        val chips = ArrayList<TextView>()
        TextAnim.names.forEachIndexed { i, n ->
            chips.add(ui.chip(n, L.anim == i) { _ ->
                L.anim = i; chips.forEachIndexed { j, v -> ui.styleChip(v, j == i) }; a.changed(); a.restartSequence()
            })
        }
        an.addView(gridOf(3, chips, true))
        an.addView(ui.slider("Animation length", 0.2f, 10f, L.animMs / 1000f, { "%.1fs".format(it) }) { L.animMs = (it * 1000).toLong(); a.changed() }, ui.lp(t = 8))
        an.addView(ui.slider("Hold before repeat", 0f, 30f, L.holdMs / 1000f, { "%.1fs".format(it) }) { L.holdMs = (it * 1000).toLong(); a.changed() })
        an.addView(ui.slider("Start delay", 0f, 20f, L.delayMs / 1000f, { "%.1fs".format(it) }) { L.delayMs = (it * 1000).toLong(); a.changed() })
        an.addView(ui.toggle("Repeat", L.loop) { L.loop = it; a.changed() })
        an.addView(ui.hint("Text timing is independent of the wallpaper switch timer."))
        an.addView(ui.button("▶ Replay") { a.restartSequence() }, ui.lp(w = ViewGroup.LayoutParams.WRAP_CONTENT, t = 4))
        add(box, ui.section("Animation (${TextAnim.names.size - 1} styles)", false, an))
        return box
    }

    private fun params2(target: String, list: List<Param>): View =
        ui.paramPicker(list) { p -> openKeys(target, p.kf ?: "", p.get().toDouble()) }

    // ------------------------------------------------------------------ keyframes

    fun openKeys(target: String, prop: String, value: Double, s: String = "") {
        if (prop.isEmpty()) return
        var t = cfg.tracks.firstOrNull { it.target == target && it.prop == prop }
        if (t == null) { t = Track(target, prop); cfg.tracks.add(t) }
        kfTrack = t
        val ex = t.keys.firstOrNull { it.t == kfT }
        if (ex == null) {
            val k = Key(kfT, value, s, 3); t.keys.add(k); t.sort(); kfKey = k
        } else kfKey = ex
        a.changed(); a.showPanel("keys", true)
    }

    private fun keys(): View {
        val box = page()
        val tracks = cfg.tracks
        if (kfTrack != null && !tracks.contains(kfTrack!!)) { kfTrack = null; kfKey = null }
        if (kfTrack == null && tracks.isNotEmpty()) kfTrack = tracks[0]
        add(box, ui.hint("Pick a property, press ＋ Key to drop a keyframe at the red playhead, drag diamonds to move them, long-press one to delete. Drag the ruler to scrub — the preview follows in real time."), 0)
        add(box, ui.slider("Loop length", 2f, 60f, cfg.kfMs / 1000f, { "%.0fs".format(it) }) {
            cfg.kfMs = (it * 1000).toLong().coerceAtLeast(2000L); timeline?.durationMs = cfg.kfMs; if (kfT > cfg.kfMs) kfT = cfg.kfMs; timeline?.invalidate(); a.changed()
        })
        val tr = ui.hbox()
        tracks.forEachIndexed { i, t ->
            val c = ui.chip(KfProps.label(cfg, t), t === kfTrack) { _ -> kfTrack = t; kfKey = null; a.refreshPanel() }
            tr.addView(c, ui.lp(w = ViewGroup.LayoutParams.WRAP_CONTENT, r = 6))
        }
        tr.addView(ui.button("＋ Track") { addTrackDialog() }, ui.lp(w = ViewGroup.LayoutParams.WRAP_CONTENT))
        add(box, scroller(tr))
        val track = kfTrack
        if (track == null) { add(box, ui.hint("No tracks yet. Press ＋ Track, or tap ◆ next to any slider or colour.")); return box }
        val prop = KfProps.find(track)
        val tl = TimelineView(a, ui)
        tl.track = track; tl.durationMs = cfg.kfMs; tl.playhead = kfT; tl.selected = kfKey; tl.propType = prop?.type ?: 0
        timeline = tl
        tl.onPlayhead = { t -> kfT = t; a.renderer.kfScrub = t }
        tl.onSelect = { k -> kfKey = k; fillValue() }
        tl.onChanged = { a.changed() }
        tl.onDelete = { k -> track.keys.remove(k); if (kfKey === k) kfKey = null; tl.selected = kfKey; tl.invalidate(); fillValue(); a.changed() }
        add(box, tl)
        val ctl = ui.hbox()
        val pb = ui.button(if (playing) "⏸ Pause" else "▶ Play") {
            playing = !playing
            if (playing) h.post(tick) else stopPlay()
            playBtn?.text = if (playing) "⏸ Pause" else "▶ Play"
        }
        playBtn = pb
        ctl.addView(pb, ui.lp(w = ViewGroup.LayoutParams.WRAP_CONTENT, r = 6))
        ctl.addView(ui.button("＋ Key") { addKeyAtPlayhead(track) }, ui.lp(w = ViewGroup.LayoutParams.WRAP_CONTENT, r = 6))
        ctl.addView(ui.button("Delete key", false) {
            val k = kfKey
            if (k != null) { track.keys.remove(k); kfKey = null; tl.selected = null; tl.invalidate(); fillValue(); a.changed() }
        }, ui.lp(w = ViewGroup.LayoutParams.WRAP_CONTENT, r = 6))
        ctl.addView(ui.button("Remove track", false) { cfg.tracks.remove(track); kfTrack = null; kfKey = null; a.changed(); a.refreshPanel() }, ui.lp(w = ViewGroup.LayoutParams.WRAP_CONTENT))
        add(box, scroller(ctl))
        val vb = ui.vbox(); valueBox = vb
        add(box, vb)
        fillValue()
        return box
    }

    private fun addKeyAtPlayhead(track: Track) {
        val type = KfProps.find(track)?.type ?: 0
        val base = KfProps.base(cfg, track)
        val ex = track.keys.firstOrNull { it.t == kfT }
        val key: Key
        if (ex != null) key = ex
        else {
            key = when (type) {
                2 -> {
                    val lid = track.target.removePrefix("t:").toIntOrNull()
                    val def = cfg.texts.firstOrNull { it.id == lid }?.text ?: ""
                    Key(kfT, 0.0, if (track.keys.isEmpty()) def else KF.text(track, kfT, def), 3)
                }
                1 -> Key(kfT, if (track.keys.isEmpty()) base else KF.color(track, kfT, base.toLong().toInt()).toLong().toDouble(), "", 3)
                else -> Key(kfT, if (track.keys.isEmpty()) base else KF.num(track, kfT, base), "", 3)
            }
            track.keys.add(key); track.sort()
        }
        kfKey = key; timeline?.selected = key; timeline?.invalidate(); fillValue(); a.changed()
    }

    private fun fillValue() {
        val vb = valueBox ?: return
        vb.removeAllViews()
        val track = kfTrack ?: return
        val key = kfKey
        if (key == null) { vb.addView(ui.hint("Select a keyframe (diamond) to edit its value and easing.")); return }
        val prop = KfProps.find(track)
        when (prop?.type ?: 0) {
            1 -> {
                val sw = colorButton("Colour at this keyframe", { key.v.toLong().toInt() }, track.prop.startsWith("maskC") || track.prop.startsWith("color"),
                    { key.v = it.toLong().toDouble(); timeline?.invalidate() })
                vb.addView(sw)
            }
            2 -> vb.addView(ui.field("Words at this keyframe", key.s, multiline = true) { key.s = it; timeline?.invalidate(); a.changed() })
            else -> {
                val p = prop ?: KfProp(track.prop, track.prop, 0f, 1f, 0)
                vb.addView(ui.slider(p.label + " at this keyframe", p.min, p.max, key.v.toFloat(), { "%.2f".format(it) }) { key.v = it.toDouble(); timeline?.invalidate(); a.changed() })
            }
        }
        vb.addView(ui.chipRow(Ease.names, key.ease) { key.ease = it; a.changed() }, ui.lp(t = 6))
    }

    private fun addTrackDialog() {
        val labels = ArrayList<String>(); val ids = ArrayList<Pair<String, String>>()
        KfProps.global.forEach { labels.add("Global · ${it.label}"); ids.add("g" to it.prop) }
        cfg.texts.forEachIndexed { i, l -> KfProps.text.forEach { labels.add("Text ${i + 1} · ${it.label}"); ids.add("t:${l.id}" to it.prop) } }
        AlertDialog.Builder(a).setTitle("Animate which property?").setItems(labels.toTypedArray()) { _, w ->
            val (tg, pr) = ids[w]
            var t = cfg.tracks.firstOrNull { it.target == tg && it.prop == pr }
            if (t == null) { t = Track(tg, pr); cfg.tracks.add(t) }
            kfTrack = t; kfKey = null; a.changed(); a.refreshPanel()
        }.show()
    }

    // ------------------------------------------------------------------ audio

    private fun audio(): View {
        val box = page()
        add(box, ui.toggle("Play background audio", cfg.audioOn) { cfg.audioOn = it; a.changed() }, 0)
        add(box, ui.button(if (cfg.audioUri.isEmpty()) "Choose audio file" else "♪ ${cfg.audioName}") { a.launchAudio() })
        add(box, ui.slider("Volume", 0f, 1f, cfg.audioVol, { "%.0f%%".format(it * 100) }) { cfg.audioVol = it; a.changed() })
        add(box, ui.toggle("Play sound of videos (current file)", cfg.videoAudio) { cfg.videoAudio = it; a.changed() })
        add(box, ui.hint("Videos are silent by default. Audio plays only while the wallpaper is visible."))
        return box
    }

    // ------------------------------------------------------------------ themes

    private fun themes(): View {
        val box = page()
        add(box, ui.chipRow(listOf("Add to my files", "Use only this"), if (themeReplace) 1 else 0) { themeReplace = it == 1 }, 0)
        val tiles = Themes.all.map { info ->
            TileView(a, ui, info.name) { cv, w, hh ->
                val p = Paint(Paint.ANTI_ALIAS_FLAG); p.color = 0xFF05080A.toInt(); cv.drawRoundRect(RectF(0f, 0f, w.toFloat(), hh.toFloat()), 10f, 10f, p)
                p.color = info.color
                for (i in 0 until 7) for (j in 0 until 5) { p.alpha = 255 - j * 48; cv.drawRect(i * (w / 7f) + 3f, j * (hh / 6f) + (i % 3) * 5f, i * (w / 7f) + w / 7f - 3f, j * (hh / 6f) + hh / 6f - 2f + (i % 3) * 5f, p) }
            }.also { t ->
                t.setOnClickListener {
                    val item = MediaItem("theme:${info.name}", KIND_THEME, info.name, 0f, info.id, info.color)
                    if (themeReplace) cfg.items = mutableListOf(item) else cfg.items.add(item)
                    a.changed(); a.toast(if (themeReplace) "${info.name} is now your wallpaper" else "${info.name} added")
                }
            }
        }
        add(box, gridOf(cols(), tiles))
        add(box, ui.hint("Themes are generated live (no files needed) and can be mixed with your photos, GIFs and videos."))
        return box
    }

    // ------------------------------------------------------------------ mask

    private fun mask(): View {
        val box = page()
        add(box, ui.toggle("Gradient mask on", cfg.maskOn) { cfg.maskOn = it; a.changed() }, 0)
        add(box, ui.chipRow(listOf("Bottom fade", "Top fade", "Vignette", "Tint"), -1) {
            cfg.maskOn = true
            when (it) {
                0 -> { cfg.maskC1 = 0x00000000; cfg.maskC2 = 0xCC000000.toInt(); cfg.maskAngle = 90f; cfg.maskRadial = false; cfg.maskPos = 0.5f }
                1 -> { cfg.maskC1 = 0x00000000; cfg.maskC2 = 0xCC000000.toInt(); cfg.maskAngle = 270f; cfg.maskRadial = false; cfg.maskPos = 0.5f }
                2 -> { cfg.maskC1 = 0x00000000; cfg.maskC2 = 0xDD000000.toInt(); cfg.maskRadial = true; cfg.maskPos = 0.55f }
                else -> { cfg.maskC1 = 0x887C5CFF.toInt(); cfg.maskC2 = 0x8822D3EE.toInt(); cfg.maskAngle = 45f; cfg.maskRadial = false; cfg.maskPos = 0.5f }
            }
            a.changed(); a.refreshPanel()
        })
        add(box, colorButton("Start colour (alpha supported)", { cfg.maskC1 }, true, { cfg.maskC1 = it }, { openKeys("g", "maskC1", cfg.maskC1.toLong().toDouble()) }))
        add(box, colorButton("End colour (alpha supported)", { cfg.maskC2 }, true, { cfg.maskC2 = it }, { openKeys("g", "maskC2", cfg.maskC2.toLong().toDouble()) }))
        add(box, params(listOf(
            Param("Angle", 0f, 360f, 90f, { cfg.maskAngle }, { cfg.maskAngle = it; a.changed() }, "maskAng", { "%.0f°".format(it) }),
            Param("Midpoint", 0f, 1f, 0.5f, { cfg.maskPos }, { cfg.maskPos = it; a.changed() }),
            Param("Opacity", 0f, 1f, 1f, { cfg.maskOpacity }, { cfg.maskOpacity = it; a.changed() }, "maskOp")
        )))
        add(box, ui.toggle("Radial gradient", cfg.maskRadial) { cfg.maskRadial = it; a.changed() })
        return box
    }

    // ------------------------------------------------------------------ settings

    private fun settings(): View {
        val box = page()
        val ap = ui.vbox()
        ap.addView(ui.slider("Menu icon transparency", 0.2f, 1f, Store.menuAlpha(a), { "%.0f%%".format(it * 100) }) { Store.setMenuAlpha(a, it); a.applyBarAlpha(it) })
        ap.addView(ui.tv("Theme", 12f, ui.sub), ui.lp(t = 8))
        ap.addView(ui.chipRow(listOf("System", "Light", "Dark"), Store.nightMode(a)) { Store.setNightMode(a, it); a.recreateForTheme() })
        add(box, ui.section("Appearance", true, ap), 0)

        val pf = ui.vbox()
        pf.addView(ui.tv("Frame rate", 12f, ui.sub))
        val fpsList = listOf(15, 24, 30, 60)
        pf.addView(ui.chipRow(fpsList.map { "$it fps" }, fpsList.indexOf(cfg.fps).coerceAtLeast(0)) { cfg.fps = fpsList[it]; a.changed() })
        pf.addView(ui.toggle("Battery saver (15 fps under 20%)", cfg.batterySaver) { cfg.batterySaver = it; a.changed() })
        pf.addView(ui.toggle("Double-tap the wallpaper to skip", cfg.tapSkip) { cfg.tapSkip = it; a.changed() })
        add(box, ui.section("Performance & gestures", true, pf))

        val bk = ui.vbox()
        bk.addView(ui.button("Export backup", false) { a.launchExport() }, ui.lp(w = ViewGroup.LayoutParams.WRAP_CONTENT))
        bk.addView(ui.button("Import backup", false) { a.launchImport() }, ui.lp(w = ViewGroup.LayoutParams.WRAP_CONTENT, t = 6))
        bk.addView(ui.button("Reset everything", false) {
            AlertDialog.Builder(a).setTitle("Reset everything?").setMessage("Your files list, effects, text and keyframes will be cleared.")
                .setPositiveButton("Reset") { _, _ -> a.resetAll() }.setNegativeButton("Cancel", null).show()
        }, ui.lp(w = ViewGroup.LayoutParams.WRAP_CONTENT, t = 6))
        add(box, ui.section("Backup", false, bk))

        val ab = ui.vbox()
        ab.addView(ui.tv("ChronoMorphliveWp 1.0.0", 14f, ui.fg, true))
        ab.addView(ui.hint("No ads. No tracking. No internet access. Your files never leave your device."))
        ab.addView(ui.hint("Tip: after tapping Set wallpaper, every change you make here applies live."))
        add(box, ui.section("About", false, ab))
        return box
    }
}
