package com.chronomorph.livewp.models

import android.net.Uri
import com.google.gson.annotations.SerializedName

/**
 * Core configuration for a ChronoMorph live wallpaper session.
 * Serialized to SharedPreferences / DataStore for persistence across reboots.
 */
data class WallpaperConfig(
    val mediaItems: List<MediaItem> = emptyList(),
    val switchIntervalMs: Long = 10_000L, // default 10s, min 1000ms
    val timeUnit: TimeUnit = TimeUnit.SECONDS,
    val transitionType: TransitionType = TransitionType.FADE,
    val transitionDurationMs: Long = 800L,
    val enableAudio: Boolean = false,
    val audioVolume: Float = 0.5f,
    val loopMode: LoopMode = LoopMode.SEQUENTIAL,
    val collageMode: CollageType = CollageType.NONE,
    val qualityEnhance: QualityLevel = QualityLevel.ORIGINAL,
    val globalEffects: List<EffectInstance> = emptyList(),
    val textLayers: List<TextLayer> = emptyList(),
    val keyframeTracks: List<KeyframeTrack> = emptyList(),
    val gradientMask: GradientMask? = null,
    val themePreset: ThemePreset = ThemePreset.NONE,
    val menuOpacity: Float = 0.7f,
    val previewOpacity: Float = 1.0f
)

enum class TimeUnit { SECONDS, HOURS, DAYS, WEEKS }

enum class TransitionType {
    NONE, FADE, CROSSFADE, SLIDE_LEFT, SLIDE_RIGHT, SLIDE_UP, SLIDE_DOWN,
    ZOOM_IN, ZOOM_OUT, ROTATE, BLUR, GLITCH, PIXELATE, WIPE, CIRCLE_REVEAL,
    MORPH, DISSOLVE, PUSH, COVER, UNCOVER
    // Expandable to more
}

enum class LoopMode { SEQUENTIAL, RANDOM, SHUFFLE_ONCE, PING_PONG }

enum class CollageType {
    NONE, GRID_2X2, GRID_3X3, GRID_4X4, HORIZONTAL_SPLIT, VERTICAL_SPLIT,
    DIAGONAL, CIRCULAR, HEXAGON, FREEFORM,
    // Predefined 30 distinct styles - indexes 0-29 map to implementations
    PRESET_01, PRESET_02, PRESET_03, PRESET_04, PRESET_05,
    PRESET_06, PRESET_07, PRESET_08, PRESET_09, PRESET_10,
    PRESET_11, PRESET_12, PRESET_13, PRESET_14, PRESET_15,
    PRESET_16, PRESET_17, PRESET_18, PRESET_19, PRESET_20,
    PRESET_21, PRESET_22, PRESET_23, PRESET_24, PRESET_25,
    PRESET_26, PRESET_27, PRESET_28, PRESET_29, PRESET_30
}

enum class QualityLevel {
    ORIGINAL, // never drop
    ENHANCED_LIGHT,
    ENHANCED_MEDIUM,
    ENHANCED_HIGH,
    SUPER_RESOLUTION_PLACEHOLDER // future AI upscale hook
}

enum class ThemePreset {
    NONE, MATRIX_RAIN, NEON_CITY, AURORA, CYBERPUNK, MINIMAL_DARK,
    OCEAN_DEPTHS, FOREST_GLOW, SPACE_DUST, RETRO_WAVE, GOLDEN_HOUR
}

data class MediaItem(
    val id: String,
    val uri: String, // content:// or file://
    val type: MediaType,
    val displayName: String = "",
    val durationMs: Long = 0L, // for video/gif
    val order: Int = 0,
    val individualQuality: QualityLevel = QualityLevel.ORIGINAL,
    val individualEffects: List<EffectInstance> = emptyList(),
    val cropRect: FloatArray? = null, // left,top,right,bottom normalized 0-1
    val scale: Float = 1f,
    val rotation: Float = 0f,
    val offsetX: Float = 0f,
    val offsetY: Float = 0f
) {
    enum class MediaType { IMAGE, GIF, VIDEO, AUDIO }
}

data class EffectInstance(
    val type: EffectType,
    val intensity: Float = 1f, // 0-1 or param specific
    val params: Map<String, Float> = emptyMap(), // e.g. hue, saturation, blurRadius
    val enabled: Boolean = true
)

enum class EffectType {
    NONE, BRIGHTNESS, CONTRAST, SATURATION, HUE, BLUR, SHARPEN,
    VIGNETTE, NOISE, GLITCH, PIXELATE, EDGE_DETECT, POSTERIZE,
    COLOR_INVERT, SEPIA, MONOCHROME, DUOTONE, BLOOM, CHROMATIC_ABERRATION,
    // More can be added; 30+ distinct via combinations + params
    MATRIX_CODE_OVERLAY, SCANLINES, CRT, FILM_GRAIN, LENS_FLARE
}

data class TextLayer(
    val id: String,
    val text: String,
    val x: Float = 0.5f, // normalized
    val y: Float = 0.5f,
    val sizeSp: Float = 24f,
    val color: Long = 0xFFFFFFFF,
    val fontFamily: String = "sans-serif",
    val effect: TextEffectType = TextEffectType.NONE,
    val animation: TextAnimationType = TextAnimationType.NONE,
    val animationDurationMs: Long = 2000L,
    val keyframeEnabled: Boolean = false,
    val opacity: Float = 1f,
    val rotation: Float = 0f,
    val alignment: TextAlignment = TextAlignment.CENTER
)

enum class TextEffectType {
    NONE, SHADOW, OUTLINE, GLOW, GRADIENT_FILL, NEON, RETRO,
    GLITCH_TEXT, TYPEWRITER, WAVE, BOUNCE, FADE_CHARS,
    // 30 distinct
    METALLIC, GLASS, FIRE, ICE, ELECTRIC, SMOKE, PIXEL, HANDWRITTEN,
    COMIC, STAMP, EMBOSSED, DEBOSSED, RAINBOW, HOLOGRAM, MATRIX,
    CYBER, GOLD, SILVER, RUST, NEON_PINK, NEON_BLUE, NEON_GREEN,
    DISTORT, MIRROR, 3D_EXTRUDE, UNDERLINE_ANIM, STRIKETHROUGH_ANIM
}

enum class TextAnimationType {
    NONE, FADE_IN, FADE_OUT, SLIDE_IN_LEFT, SLIDE_IN_RIGHT, SLIDE_IN_UP, SLIDE_IN_DOWN,
    SCALE_UP, SCALE_DOWN, ROTATE_CW, ROTATE_CCW, BOUNCE, PULSE, SHAKE,
    TYPEWRITER, WAVE_Y, WAVE_X, FLIP, MORPH, GLITCH_ANIM,
    // ~50 total via params + these base
    SPARKLE, RAIN, FLOAT, ORBIT, PATH_FOLLOW, COLOR_CYCLE, SIZE_PULSE,
    BLUR_IN, BLUR_OUT, PIXELATE_IN, DISSOLVE, ASSEMBLE, EXPLODE,
    SWIRL, ZOOM_BOUNCE, ELASTIC, SPRING, DAMPED, PENDULUM, FIGURE8,
    HEARTBEAT, BREATHE, FLICKER, STROBE, SCAN, MATRIX_FALL, BINARY_RAIN
}

enum class TextAlignment { LEFT, CENTER, RIGHT }

data class KeyframeTrack(
    val id: String,
    val targetId: String, // media id or text layer id or "global"
    val property: KeyframeProperty,
    val keyframes: List<Keyframe> = emptyList()
)

enum class KeyframeProperty {
    OPACITY, SCALE, ROTATION, OFFSET_X, OFFSET_Y, HUE, SATURATION,
    BRIGHTNESS, CONTRAST, BLUR, TEXT_CONTENT, COLOR, INTENSITY
}

data class Keyframe(
    val timeMs: Long, // absolute or relative to layer start
    val value: Float,
    val stringValue: String? = null, // for TEXT_CONTENT
    val easing: Easing = Easing.LINEAR
)

enum class Easing { LINEAR, EASE_IN, EASE_OUT, EASE_IN_OUT, BOUNCE, ELASTIC }

data class GradientMask(
    val colors: List<Long> = listOf(0x00000000, 0xFF000000),
    val positions: List<Float> = listOf(0f, 1f),
    val angle: Float = 90f, // degrees
    val type: GradientType = GradientType.LINEAR
)

enum class GradientType { LINEAR, RADIAL, SWEEP }

/**
 * Utility to convert user-friendly time input to milliseconds.
 */
fun parseTimeToMs(value: Double, unit: TimeUnit): Long {
    val base = when (unit) {
        TimeUnit.SECONDS -> 1000.0
        TimeUnit.HOURS -> 3600_000.0
        TimeUnit.DAYS -> 86_400_000.0
        TimeUnit.WEEKS -> 604_800_000.0
    }
    return (value * base).toLong().coerceAtLeast(1000L) // min 1 second
}
