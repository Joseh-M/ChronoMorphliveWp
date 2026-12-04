package com.chronomorph.livewp.engine

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.chronomorph.livewp.model.AnimatedTextLayer
import com.chronomorph.livewp.model.CollageElement
import com.chronomorph.livewp.model.DefaultThemePreset
import com.chronomorph.livewp.model.GradientMaskConfig
import com.chronomorph.livewp.model.KeyframeNode
import com.chronomorph.livewp.model.PlaybackEffect
import com.chronomorph.livewp.model.TransitionEffect
import com.chronomorph.livewp.model.WallpaperConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import org.json.JSONObject

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "chronomorph_prefs")

object WallpaperRepository {

    private val KEY_CONFIG_JSON = stringPreferencesKey("wallpaper_config_json")

    private val _configFlow = MutableStateFlow(WallpaperConfig())
    val configFlow: StateFlow<WallpaperConfig> = _configFlow.asStateFlow()

    fun observe(context: Context): Flow<WallpaperConfig> = _configFlow

    suspend fun loadInitial(context: Context) {
        context.dataStore.data.collect { prefs ->
            val raw = prefs[KEY_CONFIG_JSON]
            if (!raw.isNullOrBlank()) {
                runCatching { parseConfig(raw) }.getOrNull()?.let { parsed ->
                    _configFlow.value = parsed
                }
            }
        }
    }

    suspend fun saveConfig(context: Context, updated: WallpaperConfig) {
        _configFlow.value = updated
        context.dataStore.edit { prefs ->
            prefs[KEY_CONFIG_JSON] = serializeConfig(updated)
        }
    }

    fun updateInMemory(transform: (WallpaperConfig) -> WallpaperConfig) {
        _configFlow.update(transform)
    }

    fun applyDefaultTheme(preset: DefaultThemePreset) {
        when (preset) {
            DefaultThemePreset.MATRIX_SHOWER -> {
                _configFlow.update { cur ->
                    cur.copy(
                        activeThemePreset = preset,
                        playbackEffect = PlaybackEffect.MATRIX_RAIN,
                        playbackEffectIntensity = 0.85f,
                        transitionEffect = TransitionEffect.GLITCH_SCANLINE_TEAR,
                        gradientMask = GradientMaskConfig(
                            enabled = true,
                            startColor = Color(0xFF001A08).copy(alpha = 0.25f),
                            midColor = Color(0xFF00FF66).copy(alpha = 0.12f),
                            endColor = Color(0xFF020904).copy(alpha = 0.75f),
                            angleDeg = 180f
                        ),
                        textLayers = listOf(
                            AnimatedTextLayer(
                                baseText = "0101 CHRONO 1010",
                                textEffectIndex = 7,
                                textAnimationIndex = 13,
                                cycleDurationSec = 5f,
                                baseColor = Color(0xFF22C55E),
                                keyframes = listOf(
                                    KeyframeNode(0f, "WAKE UP NEO // CHRONO", 0.5f, 0.30f, color = Color(0xFF4ADE80)),
                                    KeyframeNode(2.5f, "10110100101110", 0.5f, 0.65f, color = Color(0xFF22C55E))
                                )
                            )
                        )
                    )
                }
            }
            DefaultThemePreset.CYBER_GRID -> {
                _configFlow.update { cur ->
                    cur.copy(
                        activeThemePreset = preset,
                        collageId = 4,
                        playbackEffect = PlaybackEffect.CYBER_SCANLINES,
                        transitionEffect = TransitionEffect.GLITCH_RGB_SPLIT,
                        playbackEffectIntensity = 0.65f
                    )
                }
            }
            DefaultThemePreset.ZEN_CHRONO -> {
                _configFlow.update { cur ->
                    cur.copy(
                        activeThemePreset = preset,
                        collageId = 1,
                        playbackEffect = PlaybackEffect.VIGNETTE_CINEMA,
                        transitionEffect = TransitionEffect.BLUR_MORPH,
                        playbackEffectIntensity = 0.45f
                    )
                }
            }
            DefaultThemePreset.SOLAR_PULSE -> {
                _configFlow.update { cur ->
                    cur.copy(
                        activeThemePreset = preset,
                        collageId = 5,
                        playbackEffect = PlaybackEffect.NEON_BLOOM,
                        transitionEffect = TransitionEffect.IRIS_EXPAND,
                        playbackEffectIntensity = 0.6f
                    )
                }
            }
        }
    }

    fun applyCollagePreset(collageId: Int) {
        val preset = Catalogs.collagePresets.find { it.id == collageId } ?: return
        _configFlow.update { cur ->
            val existingMedia = cur.elements.flatMap { it.mediaSequence }
            val newElements = preset.slots.mapIndexed { idx, rect ->
                val old = cur.elements.getOrNull(idx)
                val assignedMedia = old?.mediaSequence?.ifEmpty {
                    existingMedia.filterIndexed { mIdx, _ -> mIdx % preset.slots.size == idx }.ifEmpty { existingMedia }
                } ?: existingMedia

                CollageElement(
                    id = old?.id ?: "el_${preset.id}_$idx",
                    slotIndex = idx,
                    mediaSequence = assignedMedia,
                    cropLeft = old?.cropLeft ?: 0f,
                    cropTop = old?.cropTop ?: 0f,
                    cropRight = old?.cropRight ?: 1f,
                    cropBottom = old?.cropBottom ?: 1f,
                    offsetX = rect.left,
                    offsetY = rect.top,
                    widthFraction = (rect.right - rect.left).coerceAtLeast(0.1f),
                    heightFraction = (rect.bottom - rect.top).coerceAtLeast(0.1f),
                    zIndex = idx,
                    independentLoopSec = old?.independentLoopSec ?: (4f + idx * 2f)
                )
            }
            cur.copy(collageId = preset.id, elements = newElements)
        }
    }

    fun moveSequenceItem(elementIndex: Int, fromIndex: Int, toIndex: Int) {
        _configFlow.update { cur ->
            val list = cur.elements.toMutableList()
            val el = list.getOrNull(elementIndex) ?: return@update cur
            val seq = el.mediaSequence.toMutableList()
            if (fromIndex !in seq.indices || toIndex !in seq.indices) return@update cur
            val moved = seq.removeAt(fromIndex)
            seq.add(toIndex, moved)
            list[elementIndex] = el.copy(mediaSequence = seq)
            cur.copy(elements = list)
        }
    }

    private fun serializeConfig(cfg: WallpaperConfig): String = JSONObject().apply {
        put("collageId", cfg.collageId)
        put("switchIntervalValue", cfg.switchIntervalValue.coerceAtLeast(1L))
        put("switchIntervalUnit", cfg.switchIntervalUnit.name)
        put("transitionEffect", cfg.transitionEffect.name)
        put("transitionDurationSec", cfg.transitionDurationSec)
        put("playbackEffect", cfg.playbackEffect.name)
        put("playbackEffectIntensity", cfg.playbackEffectIntensity)
        put("audioEnabled", cfg.audioEnabled)
        put("enhanceAllQuality", cfg.enhanceAllQuality)
        put("menuIconAlpha", cfg.menuIconAlpha)
        put("folderUris", JSONArray(cfg.folderUriStrings))
        put("activeThemePreset", cfg.activeThemePreset?.name ?: "")
    }.toString()

    private fun parseConfig(raw: String): WallpaperConfig {
        val obj = JSONObject(raw)
        val unit = runCatching {
            com.chronomorph.livewp.model.TimeUnitOption.valueOf(obj.optString("switchIntervalUnit", "SECONDS"))
        }.getOrDefault(com.chronomorph.livewp.model.TimeUnitOption.SECONDS)

        val trans = runCatching {
            TransitionEffect.valueOf(obj.optString("transitionEffect", TransitionEffect.GLITCH_RGB_SPLIT.name))
        }.getOrDefault(TransitionEffect.GLITCH_RGB_SPLIT)

        val pb = runCatching {
            PlaybackEffect.valueOf(obj.optString("playbackEffect", PlaybackEffect.NONE.name))
        }.getOrDefault(PlaybackEffect.NONE)

        val themeName = obj.optString("activeThemePreset", "")
        val theme = if (themeName.isNotBlank()) {
            runCatching { DefaultThemePreset.valueOf(themeName) }.getOrNull()
        } else null

        val foldersArr = obj.optJSONArray("folderUris") ?: JSONArray()
        val folders = (0 until foldersArr.length()).mapNotNull { foldersArr.optString(it, null) }

        return WallpaperConfig(
            collageId = obj.optInt("collageId", 1),
            switchIntervalValue = obj.optLong("switchIntervalValue", 10L).coerceAtLeast(1L),
            switchIntervalUnit = unit,
            folderUriStrings = folders,
            transitionEffect = trans,
            transitionDurationSec = obj.optDouble("transitionDurationSec", 0.8).toFloat().coerceIn(0.1f, 5f),
            playbackEffect = pb,
            playbackEffectIntensity = obj.optDouble("playbackEffectIntensity", 0.5).toFloat().coerceIn(0f, 1f),
            audioEnabled = obj.optBoolean("audioEnabled", false),
            enhanceAllQuality = obj.optBoolean("enhanceAllQuality", true),
            menuIconAlpha = obj.optDouble("menuIconAlpha", 0.85).toFloat().coerceIn(0.15f, 1f),
            activeThemePreset = theme
        )
    }
}
