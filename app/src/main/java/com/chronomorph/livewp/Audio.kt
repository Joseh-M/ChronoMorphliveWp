package com.chronomorph.livewp

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.util.Log

/** Plays an optional looping audio track behind the wallpaper. Call from the main thread. */
class AudioController(private val ctx: Context) {
    private var mp: MediaPlayer? = null
    private var uri = ""
    private var prepared = false
    private var wantPlay = false
    private var vol = 0.6f

    fun sync(cfg: Config, active: Boolean) {
        val want = cfg.audioOn && cfg.audioUri.isNotEmpty() && active
        vol = cfg.audioVol
        if (!want) { wantPlay = false; pause(); if (!cfg.audioOn || cfg.audioUri.isEmpty()) stop(); return }
        wantPlay = true
        if (mp == null || uri != cfg.audioUri) {
            stop()
            try {
                val p = MediaPlayer()
                p.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                p.setDataSource(ctx, Uri.parse(cfg.audioUri))
                p.isLooping = true
                p.setVolume(vol, vol)
                p.setOnPreparedListener { prepared = true; if (wantPlay) try { it.start() } catch (_: Throwable) {} }
                p.setOnErrorListener { _, _, _ -> prepared = false; true }
                prepared = false
                p.prepareAsync()
                mp = p; uri = cfg.audioUri
            } catch (t: Throwable) { Log.w("CMAudio", "audio failed", t); mp = null }
        } else {
            try {
                mp?.setVolume(vol, vol)
                if (prepared && mp?.isPlaying == false) mp?.start()
            } catch (_: Throwable) {}
        }
    }

    fun pause() { try { if (prepared && mp?.isPlaying == true) mp?.pause() } catch (_: Throwable) {} }

    fun stop() {
        try { mp?.stop() } catch (_: Throwable) {}
        try { mp?.release() } catch (_: Throwable) {}
        mp = null; prepared = false; uri = ""
    }
}
