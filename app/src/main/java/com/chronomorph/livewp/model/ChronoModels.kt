package com.chronomorph.livewp.model

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import java.util.UUID

enum class MediaKind { IMAGE, GIF, VIDEO }

enum class TimeUnitOption(val label: String, val multiplierSeconds: Long) {
    SECONDS("Seconds", 1L),
    HOURS("Hours", 3_600L),
    DAYS("Days", 86_400L),
    WEEKS("Weeks", 604_800L)
}

data class MediaItem(
    val id: String = UUID.randomUUID().toString(),
    val uriString: String,
    val displayName: String,
    val kind: MediaKind,
    val sourceWidth: Int = 1080,
    val sourceHeight: Int = 1920,
    val enhanceQuality: Boolean = false
)

/**
 * Each element in a collage can have its own crop rectangle, transform,
 * sequence order, and independent loop duration/phase.
 */
data class CollageElement(
    val id: String = UUID.randomUUID().toString(),
    val slotIndex: Int,
    val mediaSequence: List<MediaItem> = emptyList(),
    val currentSequenceIndex: Int = 0,
    val cropLeft: Float = 0f,     // 0f..1f normalized crop bounds
    val cropTop: Float = 0f,
    val cropRight: Float = 1f,
    val cropBottom: Float = 1f,
    val offsetX: Float = 0f,      // Normalized screen offset (-1f..1f) for free-form / resize
    val offsetY: Float = 0f,
    val widthFraction: Float = 1f,
    val heightFraction: Float = 1f,
    val rotationDeg: Float = 0f,
    val zIndex: Int = 0,
    val independentLoopSec: Float = 6f, // Each collage item can loop on its own cycle
    val loopPhaseOffsetSec: Float = 0f,
    val effectIntensity: Float = 0f,
    val saturation: Float = 1f,
    val hueShiftDeg: Float = 0f
) {
    fun effectiveCropRight(): Float = cropRight.coerceIn(cropLeft + 0.05f, 1f)
    fun effectiveCropBottom(): Float = cropBottom.coerceIn(cropTop + 0.05f, 1f)
}

data class CollagePreset(
    val id: Int,
    val name: String,
    val isFreeForm: Boolean = false,
    val slots: List<NormalizedRect> // Normalized 0..1 boxes for structured layouts
)

data class NormalizedRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
)

enum class TransitionEffect(val displayName: String, val isGlitch: Boolean = false) {
    FADE("Crossfade"),
    SLIDE_LEFT("Slide Left"),
    SLIDE_RIGHT("Slide Right"),
    SLIDE_UP("Slide Up"),
    SLIDE_DOWN("Slide Down"),
    ZOOM_IN("Zoom In"),
    ZOOM_OUT("Zoom Out"),
    SPIN_ZOOM("Spin & Zoom"),
    WIPE_HORIZONTAL("Horizontal Wipe"),
    WIPE_VERTICAL("Vertical Wipe"),
    IRIS_EXPAND("Iris Expand"),
    FLIP_HORIZONTAL("Flip Horizontal"),
    FLIP_VERTICAL("Flip Vertical"),
    DISSOLVE_PIXEL("Pixel Dissolve"),
    BLUR_MORPH("Blur Morph"),
    GLITCH_RGB_SPLIT("Glitch: RGB Split", isGlitch = true),
    GLITCH_SCANLINE_TEAR("Glitch: Scanline Tear", isGlitch = true),
    GLITCH_BLOCK_SHIFT("Glitch: Block Shift", isGlitch = true),
    GLITCH_SIGNAL_DROP("Glitch: Signal Drop", isGlitch = true),
    GLITCH_CHROMATIC_PULSE("Glitch: Chromatic Pulse", isGlitch = true),
    PARALLAX_SHIFT("Parallax Shift"),
    PUSH_STACK("Push Stack"),
    REVEAL_CENTER("Center Reveal"),
    KALEIDO_SWIPE("Kaleido Swipe"),
    VORTEX_SWIRL("Vortex Swirl")
}

enum class PlaybackEffect(val displayName: String) {
    NONE("None"),
    GLITCH_CONTINUOUS("Glitch: Continuous Scan & RGB"),
    MATRIX_RAIN("Matrix Digital Rain"),
    CYBER_SCANLINES("Cyber Scanlines"),
    VIGNETTE_CINEMA("Cinema Vignette"),
    NEON_BLOOM("Neon Bloom"),
    THERMAL_SHIFT("Thermal Shift"),
    FILM_GRAIN("Analog Film Grain"),
    DUOTONE_PULSE("Duotone Pulse"),
    WAVE_RIPPLE("Water Ripple")
}

enum class DefaultThemePreset(val displayName: String, val description: String) {
    MATRIX_SHOWER("Matrix Number Shower", "Cascading green glyphs over dark obsidian with glitch accents"),
    CYBER_GRID("Cyberpunk Grid", "Neon cyan/magenta collage with RGB split transitions"),
    ZEN_CHRONO("Zen Chrono", "Calm slow-morphing atmospheric frames with soft vignette"),
    SOLAR_PULSE("Solar Pulse", "Warm high-contrast keyframed typography and dynamic wipes")
}

data class GradientMaskConfig(
    val enabled: Boolean = false,
    val startColor: Color = Color.Black.copy(alpha = 0.0f),
    val midColor: Color = Color(0xFF0EA5E9).copy(alpha = 0.25f),
    val endColor: Color = Color.Black.copy(alpha = 0xCC / 255f),
    val angleDeg: Float = 180f
)

/**
 * Keyframe supports changing text string, visual transforms, color/saturation/hue,
 * and effect intensity independently over time.
 */
data class KeyframeNode(
    val id: String = UUID.randomUUID().toString(),
    val timeSec: Float,
    val textOverride: String? = null,
    val posXFraction: Float = 0.5f,
    val posYFraction: Float = 0.5f,
    val scale: Float = 1f,
    val rotationDeg: Float = 0f,
    val color: Color = Color.White,
    val saturation: Float = 1f,
    val hueDeg: Float = 0f,
    val effectStrength: Float = 0.6f
)

data class AnimatedTextLayer(
    val id: String = UUID.randomUUID().toString(),
    val baseText: String = "ChronoMorph",
    val textEffectIndex: Int = 0,    // 0..29 (30 distinct text effects)
    val textAnimationIndex: Int = 0, // 0..49 (50 distinct text animations)
    val cycleDurationSec: Float = 6f, // Independent from universal wallpaper switch timer
    val fontSizeSp: Float = 32f,
    val baseColor: Color = Color.White,
    val saturation: Float = 1f,
    val hueDeg: Float = 0f,
    val posXFraction: Float = 0.5f,
    val posYFraction: Float = 0.5f,
    val keyframes: List<KeyframeNode> = listOf(
        KeyframeNode(timeSec = 0f, textOverride = "ChronoMorph", posXFraction = 0.5f, posYFraction = 0.35f),
        KeyframeNode(timeSec = 3f, textOverride = "Live & Morphing", posXFraction = 0.5f, posYFraction = 0.60f, saturation = 1.3f, hueDeg = 45f)
    )
)

data class WallpaperConfig(
    val collageId: Int = 1,
    val elements: List<CollageElement> = listOf(CollageElement(slotIndex = 0)),
    val switchIntervalValue: Long = 10L,
    val switchIntervalUnit: TimeUnitOption = TimeUnitOption.SECONDS, // Starts from 1s minimum
    val folderUriStrings: List<String> = emptyList(),
    val transitionEffect: TransitionEffect = TransitionEffect.GLITCH_RGB_SPLIT,
    val transitionDurationSec: Float = 0.8f,
    val playbackEffect: PlaybackEffect = PlaybackEffect.NONE,
    val playbackEffectIntensity: Float = 0.5f,
    val audioEnabled: Boolean = false,
    val audioUriString: String? = null,
    val audioVolume: Float = 0.7f,
    val enhanceAllQuality: Boolean = true, // Never drops quality; preserves or sharpens source
    val gradientMask: GradientMaskConfig = GradientMaskConfig(),
    val textLayers: List<AnimatedTextLayer> = emptyList(),
    val menuIconAlpha: Float = 0.85f, // Adjustable in Settings
    val activeThemePreset: DefaultThemePreset? = null
) {
    fun switchIntervalSeconds(): Long {
        val safeVal = switchIntervalValue.coerceAtLeast(1L)
        return (safeVal * switchIntervalUnit.multiplierSeconds).coerceAtLeast(1L)
    }
}
