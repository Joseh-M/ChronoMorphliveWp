package com.chronomorph.livewp

import android.app.AlertDialog
import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter

/** Saves any uncaught exception so it can be shown on the next launch (no adb needed). */
class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Crash.install(this)
    }
}

object Crash {
    private fun file(ctx: Context) = File(ctx.applicationContext.filesDir, "crash.txt")

    fun install(ctx: Context) {
        val app = ctx.applicationContext
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            try {
                val sw = StringWriter(); e.printStackTrace(PrintWriter(sw))
                file(app).writeText("Thread: ${t.name}\n$sw")
            } catch (_: Throwable) {}
            prev?.uncaughtException(t, e)
        }
    }

    fun showPending(ctx: Context) {
        val f = file(ctx)
        if (!f.exists()) return
        val text = try { f.readText() } catch (_: Throwable) { return }
        f.delete()
        showText(ctx, "ChronoMorph crashed last time", text)
    }

    fun showText(ctx: Context, title: String, text: String) {
        val tv = TextView(ctx); tv.text = text; tv.textSize = 10f; tv.setTextIsSelectable(true); tv.setPadding(24, 24, 24, 24)
        val sc = ScrollView(ctx); sc.addView(tv)
        AlertDialog.Builder(ctx).setTitle(title).setView(sc)
            .setPositiveButton("Copy") { _, _ ->
                (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("crash", text))
                Toast.makeText(ctx, "Copied", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Close", null).show()
    }
}
