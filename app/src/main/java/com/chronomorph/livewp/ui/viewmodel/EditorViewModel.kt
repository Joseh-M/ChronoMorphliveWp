package com.chronomorph.livewp.ui.viewmodel

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.chronomorph.livewp.models.*
import com.google.gson.Gson
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

class EditorViewModel(application: Application) : AndroidViewModel(application) {

    private val gson = Gson()
    private val prefs = application.getSharedPreferences("chronomorph_prefs", Context.MODE_PRIVATE)

    data class UiState(
        val config: WallpaperConfig = WallpaperConfig(),
        val previewIndex: Int = 0,
        val isDirty: Boolean = false
    )

    private val _uiState = MutableStateFlow(UiState())
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    init {
        load()
    }

    private fun load() {
        viewModelScope.launch {
            try {
                val json = prefs.getString("wallpaper_config", null)
                if (json != null) {
                    val cfg = gson.fromJson(json, WallpaperConfig::class.java)
                    _uiState.update { it.copy(config = cfg) }
                }
            } catch (_: Exception) {}
        }
    }

    private fun persist(config: WallpaperConfig) {
        viewModelScope.launch {
            try {
                prefs.edit().putString("wallpaper_config", gson.toJson(config)).apply()
            } catch (_: Exception) {}
        }
    }

    private fun updateConfig(transform: (WallpaperConfig) -> WallpaperConfig) {
        _uiState.update { state ->
            val newConfig = transform(state.config)
            persist(newConfig)
            state.copy(config = newConfig, isDirty = true)
        }
    }

    fun addMedia(uri: Uri, type: MediaItem.MediaType) {
        val item = MediaItem(
            id = UUID.randomUUID().toString(),
            uri = uri.toString(),
            type = type,
            displayName = uri.lastPathSegment ?: "media",
            order = _uiState.value.config.mediaItems.size
        )
        updateConfig { it.copy(mediaItems = it.mediaItems + item) }
    }

    fun addFolderPlaceholder(treeUri: Uri) {
        // v1: just record the tree; full recursive scan can be added later with DocumentFile
        val item = MediaItem(
            id = UUID.randomUUID().toString(),
            uri = treeUri.toString(),
            type = MediaItem.MediaType.IMAGE,
            displayName = "Folder",
            order = _uiState.value.config.mediaItems.size
        )
        updateConfig { it.copy(mediaItems = it.mediaItems + item) }
    }

    fun removeMedia(id: String) {
        updateConfig { cfg ->
            cfg.copy(mediaItems = cfg.mediaItems.filter { it.id != id }
                .mapIndexed { idx, m -> m.copy(order = idx) })
        }
    }

    fun reorder(id: String, direction: Int) {
        updateConfig { cfg ->
            val list = cfg.mediaItems.sortedBy { it.order }.toMutableList()
            val idx = list.indexOfFirst { it.id == id }
            if (idx < 0) return@updateConfig cfg
            val newIdx = (idx + direction).coerceIn(0, list.lastIndex)
            if (newIdx == idx) return@updateConfig cfg
            val item = list.removeAt(idx)
            list.add(newIdx, item)
            cfg.copy(mediaItems = list.mapIndexed { i, m -> m.copy(order = i) })
        }
    }

    fun toggleEffect(type: EffectType) {
        updateConfig { cfg ->
            val existing = cfg.globalEffects.find { it.type == type }
            val newList = if (existing != null) {
                cfg.globalEffects.map {
                    if (it.type == type) it.copy(enabled = !it.enabled) else it
                }
            } else {
                cfg.globalEffects + EffectInstance(type = type, intensity = 0.6f, enabled = true)
            }
            cfg.copy(globalEffects = newList)
        }
    }

    fun setEffectIntensity(type: EffectType, intensity: Float) {
        updateConfig { cfg ->
            cfg.copy(globalEffects = cfg.globalEffects.map {
                if (it.type == type) it.copy(intensity = intensity) else it
            })
        }
    }

    fun addTextLayer(text: String) {
        val layer = TextLayer(
            id = UUID.randomUUID().toString(),
            text = text,
            x = 0.5f,
            y = 0.4f + (_uiState.value.config.textLayers.size * 0.08f).coerceAtMost(0.8f)
        )
        updateConfig { it.copy(textLayers = it.textLayers + layer) }
    }

    fun setTransition(type: TransitionType) {
        updateConfig { it.copy(transitionType = type) }
    }

    fun setTransitionDuration(ms: Long) {
        updateConfig { it.copy(transitionDurationMs = ms.coerceIn(100L, 5000L)) }
    }

    fun setCollage(type: CollageType) {
        updateConfig { it.copy(collageMode = type) }
    }

    fun setQuality(level: QualityLevel) {
        updateConfig { it.copy(qualityEnhance = level) }
    }

    fun setSwitchInterval(ms: Long, unit: TimeUnit) {
        updateConfig { it.copy(switchIntervalMs = ms.coerceAtLeast(1000L), timeUnit = unit) }
    }

    fun setTheme(preset: ThemePreset) {
        updateConfig { it.copy(themePreset = preset) }
    }

    fun setAudioEnabled(enabled: Boolean) {
        updateConfig { it.copy(enableAudio = enabled) }
    }

    fun setAudioVolume(vol: Float) {
        updateConfig { it.copy(audioVolume = vol.coerceIn(0f, 1f)) }
    }

    fun addSampleKeyframe() {
        val track = KeyframeTrack(
            id = UUID.randomUUID().toString(),
            targetId = "global",
            property = KeyframeProperty.OPACITY,
            keyframes = listOf(
                Keyframe(0L, 1f),
                Keyframe(2000L, 0.3f),
                Keyframe(4000L, 1f)
            )
        )
        updateConfig { it.copy(keyframeTracks = it.keyframeTracks + track) }
    }
}
