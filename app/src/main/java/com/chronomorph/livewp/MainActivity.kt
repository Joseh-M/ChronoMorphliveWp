package com.chronomorph.livewp

import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.opengl.GLSurfaceView
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat

class MainActivity : AppCompatActivity() {
    lateinit var ui: Ui
    lateinit var cfg: Config
    lateinit var renderer: WpRenderer
    lateinit var cellEditor: CellEditorView
    lateinit var panels: Panels
    private lateinit var glView: GLSurfaceView
    private lateinit var root: FrameLayout
    private lateinit var panel: LinearLayout
    private lateinit var panelTitle: TextView
    private lateinit var panelBody: FrameLayout
    private lateinit var bar: HorizontalScrollView
    private lateinit var topBar: LinearLayout
    private lateinit var stack: LinearLayout
    private lateinit var audio: AudioController
    private val handler = Handler(Looper.getMainLooper())
    private val barButtons = LinkedHashMap<String, TextView>()
    var openPanel = ""
    private var uiHidden = false
    var maxPanelH = 0

    private val pushR = Runnable {
        renderer.setConfig(cfg.deepCopy())
        audio.sync(cfg, true)
        Store.publish(cfg)
    }
    private val saveR = Runnable { Store.save(this, cfg) }

    private val pickFiles = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris -> addUris(uris) }
    private val pickFolder = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri -> if (uri != null) addFolder(uri) }
    private val pickAudioFile = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Throwable) {}
            cfg.audioUri = uri.toString(); cfg.audioName = queryName(uri); cfg.audioOn = true
            changed(); refreshPanel()
        }
    }
    private val exportCfg = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) try {
            contentResolver.openOutputStream(uri)?.use { it.write(cfg.toJson().toString(2).toByteArray()) }
            toast("Backup saved")
        } catch (e: Throwable) { toast("Could not save backup") }
    }
    private val importCfg = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) try {
            val s = contentResolver.openInputStream(uri)?.use { String(it.readBytes()) } ?: ""
            val c = Config.parse(s)
            if (c == null) toast("Not a valid ChronoMorph backup") else { cfg = c; cellEditor.cells = cfg.cells; changed(); refreshPanel(); toast("Backup restored") }
        } catch (e: Throwable) { toast("Could not read backup") }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        AppCompatDelegate.setDefaultNightMode(
            when (Store.nightMode(this)) { 1 -> AppCompatDelegate.MODE_NIGHT_NO; 2 -> AppCompatDelegate.MODE_NIGHT_YES; else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM }
        )
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val dark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        ui = Ui(this, dark)
        cfg = Store.load(this)
        audio = AudioController(applicationContext)
        maxPanelH = (resources.displayMetrics.heightPixels * 0.46f).toInt()

        root = FrameLayout(this)
        root.setBackgroundColor(Color.BLACK)
        glView = GLSurfaceView(this)
        glView.setEGLContextClientVersion(2)
        glView.setEGLConfigChooser(8, 8, 8, 0, 0, 0)
        glView.holder.setFormat(android.graphics.PixelFormat.RGBX_8888)
        glView.preserveEGLContextOnPause = true
        renderer = WpRenderer(applicationContext, true)
        renderer.setConfig(cfg.deepCopy())
        var errShown = false
        renderer.onError = { msg -> if (!errShown) { errShown = true; Crash.showText(this, "ChronoMorph graphics error (please screenshot)", msg) } }
        glView.setRenderer(renderer)
        glView.renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
        glView.setOnClickListener { onPreviewTap() }
        root.addView(glView, FrameLayout.LayoutParams(-1, -1))

        cellEditor = CellEditorView(this, ui)
        cellEditor.cells = cfg.cells
        cellEditor.visibility = View.GONE
        cellEditor.onChanged = { changed() }
        cellEditor.onSelect = { panels.onCellSelected(it) }
        root.addView(cellEditor, FrameLayout.LayoutParams(-1, -1))

        panels = Panels(this)
        buildTopBar()
        buildBottom()
        setContentView(root)

        ViewCompat.setOnApplyWindowInsetsListener(root) { _, insets ->
            val sb = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime())
            val top = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            stack.setPadding(0, 0, 0, sb.bottom)
            topBar.setPadding(ui.dp(12), top.top + ui.dp(8), ui.dp(12), 0)
            insets
        }
        Crash.showPending(this)
        if (!Store.seenHint(this)) { Store.setSeenHint(this); toast("Tap a menu icon below to start. Tap the preview to hide the controls.") }
    }

    override fun onResume() {
        super.onResume()
        glView.onResume(); renderer.resumeMedia(); audio.sync(cfg, true)
    }

    override fun onPause() {
        renderer.pauseMedia(); glView.onPause(); audio.pause()
        handler.removeCallbacks(saveR); Store.save(this, cfg)
        panels.stopPlay()
        super.onPause()
    }

    override fun onDestroy() {
        audio.stop(); renderer.shutdown()
        super.onDestroy()
    }

    fun toast(s: String) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show() }

    /** Call after every edit; pushes to the preview and the live wallpaper and saves, debounced. */
    fun changed() {
        handler.removeCallbacks(pushR); handler.postDelayed(pushR, 25)
        handler.removeCallbacks(saveR); handler.postDelayed(saveR, 600)
    }

    fun restartSequence() { cfg.startEpoch = System.currentTimeMillis(); changed() }

    // ------------------------------------------------------------------ layout

    private fun buildTopBar() {
        topBar = LinearLayout(this)
        topBar.orientation = LinearLayout.HORIZONTAL
        topBar.gravity = Gravity.END
        val eye = TextView(this); eye.text = "👁"; eye.textSize = 17f; eye.gravity = Gravity.CENTER
        eye.background = ui.round(0x80000000.toInt(), 22)
        eye.setOnClickListener { setUiHidden(true) }
        topBar.addView(eye, LinearLayout.LayoutParams(ui.dp(44), ui.dp(44)).also { it.rightMargin = ui.dp(8) })
        val set = TextView(this); set.text = "Set wallpaper"; set.setTextColor(Color.WHITE); set.textSize = 13f
        set.setTypeface(set.typeface, android.graphics.Typeface.BOLD); set.gravity = Gravity.CENTER
        set.setPadding(ui.dp(18), 0, ui.dp(18), 0)
        set.background = ui.round(ui.accent, 22)
        set.setOnClickListener { setWallpaper() }
        topBar.addView(set, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ui.dp(44)))
        root.addView(topBar, FrameLayout.LayoutParams(-1, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP))
    }

    private fun buildBottom() {
        stack = LinearLayout(this); stack.orientation = LinearLayout.VERTICAL
        panel = LinearLayout(this); panel.orientation = LinearLayout.VERTICAL
        val r = ui.dp(22).toFloat()
        panel.background = GradientDrawable().also { it.setColor(ui.panelBg); it.cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f) }
        panel.visibility = View.GONE
        val head = LinearLayout(this); head.orientation = LinearLayout.HORIZONTAL; head.gravity = Gravity.CENTER_VERTICAL
        head.setPadding(ui.dp(18), ui.dp(12), ui.dp(10), ui.dp(4))
        panelTitle = ui.tv("", 16f, ui.fg, true)
        head.addView(panelTitle, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val close = ui.tv("✕", 18f, ui.sub); close.setPadding(ui.dp(14), ui.dp(6), ui.dp(14), ui.dp(6))
        close.setOnClickListener { closePanel() }
        head.addView(close)
        panel.addView(head)
        panelBody = FrameLayout(this)
        panel.addView(panelBody, LinearLayout.LayoutParams(-1, ViewGroup.LayoutParams.WRAP_CONTENT))
        stack.addView(panel, LinearLayout.LayoutParams(-1, ViewGroup.LayoutParams.WRAP_CONTENT))

        bar = HorizontalScrollView(this); bar.isHorizontalScrollBarEnabled = false
        val row = LinearLayout(this); row.orientation = LinearLayout.HORIZONTAL; row.gravity = Gravity.CENTER
        row.setPadding(ui.dp(10), ui.dp(8), ui.dp(10), ui.dp(8))
        val items = listOf(
            Triple("media", "🖼", "Media"), Triple("timing", "⏱", "Timing"), Triple("look", "🎨", "Look"), Triple("collage", "▦", "Collage"),
            Triple("text", "Aa", "Text"), Triple("keys", "◆", "Keyframes"), Triple("audio", "♪", "Audio"), Triple("themes", "✨", "Themes"),
            Triple("mask", "◐", "Mask"), Triple("settings", "⚙", "Settings")
        )
        for ((id, glyph, name) in items) {
            val b = TextView(this); b.text = glyph; b.textSize = 16f; b.gravity = Gravity.CENTER
            b.setTextColor(Color.WHITE); b.contentDescription = name
            b.background = ui.round(0x99000000.toInt(), 20)
            b.setOnClickListener { togglePanel(id) }
            barButtons[id] = b
            row.addView(b, LinearLayout.LayoutParams(ui.dp(42), ui.dp(42)).also { it.setMargins(ui.dp(5), 0, ui.dp(5), 0) })
        }
        bar.addView(row)
        applyBarAlpha(Store.menuAlpha(this))
        stack.addView(bar, LinearLayout.LayoutParams(-1, ViewGroup.LayoutParams.WRAP_CONTENT))
        root.addView(stack, FrameLayout.LayoutParams(-1, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM))
    }

    fun applyBarAlpha(a: Float) { for (b in barButtons.values) b.alpha = a }

    // ------------------------------------------------------------------ panels

    fun togglePanel(id: String) { if (openPanel == id) closePanel() else showPanel(id, true) }

    fun refreshPanel() { if (openPanel.isNotEmpty()) showPanel(openPanel, false) }

    fun showPanel(id: String, animate: Boolean) {
        val wasOpen = openPanel.isNotEmpty()
        if (openPanel == "keys" && id != "keys") panels.stopPlay()
        openPanel = id
        for ((k, b) in barButtons) b.background = ui.round(if (k == id) ui.accent else 0x99000000.toInt(), 20)
        panelTitle.text = when (id) {
            "media" -> "Media & order"; "timing" -> "Timing & transitions"; "look" -> "Look & effects"; "collage" -> "Collage"
            "text" -> "Text"; "keys" -> "Keyframes"; "audio" -> "Audio"; "themes" -> "Themes"; "mask" -> "Gradient mask"; else -> "Settings"
        }
        val content: View = try { panels.build(id) } catch (t: Throwable) {
            TextView(this).also {
                it.text = "Panel error (please screenshot this):\n\n" + android.util.Log.getStackTraceString(t)
                it.setTextColor(ui.fg); it.textSize = 10f; it.setTextIsSelectable(true); it.setPadding(ui.dp(14), ui.dp(8), ui.dp(14), ui.dp(14))
            }
        }
        panelBody.removeAllViews()
        if (id == "media") panelBody.addView(content, FrameLayout.LayoutParams(-1, maxPanelH))
        else {
            val sc = MaxHScroll(this, maxPanelH)
            sc.addView(content)
            panelBody.addView(sc, FrameLayout.LayoutParams(-1, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        renderer.kfScrub = if (id == "keys") panels.kfT else -1L
        cellEditor.visibility = if (id == "collage" && panels.editCells) View.VISIBLE else View.GONE
        panel.visibility = View.VISIBLE
        if (animate && !wasOpen) {
            panel.alpha = 0f
            panel.post { panel.translationY = panel.height.toFloat(); panel.alpha = 1f; panel.animate().translationY(0f).setDuration(240).start() }
        } else { panel.translationY = 0f; panel.alpha = 1f }
    }

    fun closePanel() {
        if (openPanel.isEmpty()) return
        panels.stopPlay()
        openPanel = ""
        renderer.kfScrub = -1L
        cellEditor.visibility = View.GONE
        for (b in barButtons.values) b.background = ui.round(0x99000000.toInt(), 20)
        panel.animate().translationY(panel.height.toFloat()).setDuration(200).withEndAction {
            if (openPanel.isEmpty()) panel.visibility = View.GONE
        }.start()
    }

    fun setCellEditorVisible(v: Boolean) { cellEditor.visibility = if (v) View.VISIBLE else View.GONE; cellEditor.cells = cfg.cells; cellEditor.invalidate() }

    private fun onPreviewTap() {
        if (openPanel.isNotEmpty()) closePanel() else setUiHidden(!uiHidden)
    }

    private fun setUiHidden(h: Boolean) {
        uiHidden = h
        val v = if (h) View.GONE else View.VISIBLE
        bar.visibility = v; topBar.visibility = v
        if (h) toast("Tap the preview to show the controls")
    }

    // ------------------------------------------------------------------ actions

    fun setWallpaper() {
        try {
            val wm = WallpaperManager.getInstance(this)
            val mine = ComponentName(this, LiveWallpaperService::class.java)
            if (wm.wallpaperInfo?.component == mine) { toast("ChronoMorph is already your wallpaper. Changes apply live."); return }
            val i = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER)
            i.putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, mine)
            startActivity(i)
        } catch (e: Throwable) {
            try { startActivity(Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER)) } catch (e2: Throwable) { toast("Open your launcher's wallpaper settings and pick ChronoMorph.") }
        }
    }

    fun launchFiles() { pickFiles.launch(arrayOf("image/*", "video/*")) }
    fun launchFolder() { pickFolder.launch(null) }
    fun launchAudio() { pickAudioFile.launch(arrayOf("audio/*")) }
    fun launchExport() { exportCfg.launch("chronomorph-backup.json") }
    fun launchImport() { importCfg.launch(arrayOf("application/json", "text/plain", "*/*")) }

    fun kindOf(mime: String, name: String): Int? =
        if (mime == "image/gif" || name.endsWith(".gif", true)) KIND_GIF
        else if (mime.startsWith("image/")) KIND_IMAGE
        else if (mime.startsWith("video/")) KIND_VIDEO
        else null

    fun queryName(uri: Uri): String {
        try {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) return it.getString(0) ?: "" }
        } catch (_: Throwable) {}
        return uri.lastPathSegment ?: "file"
    }

    private fun addUris(uris: List<Uri>) {
        var added = 0
        for (u in uris) {
            try { contentResolver.takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Throwable) {}
            val name = queryName(u)
            val k = kindOf(contentResolver.getType(u) ?: "", name) ?: continue
            cfg.items.add(MediaItem(u.toString(), k, name)); added++
        }
        if (added > 0) {
            dropDefaultTheme(); toast("Added $added file(s)"); changed(); refreshPanel()
        }
    }

    private fun addFolder(tree: Uri) {
        try { contentResolver.takePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Throwable) {}
        toast("Scanning folder…")
        renderer.io.execute {
            val out = ArrayList<MediaItem>()
            try { listTree(tree, DocumentsContract.getTreeDocumentId(tree), 0, out) } catch (_: Throwable) {}
            out.sortBy { it.name.lowercase() }
            runOnUiThread {
                if (out.isEmpty()) toast("No images, GIFs or videos found in that folder")
                else { cfg.items.addAll(out); dropDefaultTheme(); toast("Added ${out.size} files"); changed(); refreshPanel() }
            }
        }
    }

    private fun listTree(tree: Uri, docId: String, depth: Int, out: MutableList<MediaItem>) {
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, docId)
        contentResolver.query(
            children,
            arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_MIME_TYPE, DocumentsContract.Document.COLUMN_DISPLAY_NAME),
            null, null, null
        )?.use { c ->
            while (c.moveToNext()) {
                val id = c.getString(0); val mime = c.getString(1) ?: ""; val name = c.getString(2) ?: ""
                if (mime == DocumentsContract.Document.MIME_TYPE_DIR) { if (depth < 3) listTree(tree, id, depth + 1, out) }
                else {
                    val k = kindOf(mime, name) ?: continue
                    out.add(MediaItem(DocumentsContract.buildDocumentUriUsingTree(tree, id).toString(), k, name))
                }
            }
        }
    }

    /** The built-in Matrix theme is only a starter: remove it once real files are added. */
    private fun dropDefaultTheme() {
        if (cfg.items.size > 1 && cfg.items.first().uri == "theme:matrix" && cfg.items.first().kind == KIND_THEME && cfg.items.any { it.kind != KIND_THEME }) cfg.items.removeAt(0)
    }

    fun resetAll() {
        cfg = Config.default(); cellEditor.cells = cfg.cells; changed(); refreshPanel(); toast("Reset to defaults")
    }

    fun recreateForTheme() { Store.save(this, cfg); recreate() }
}
