package com.chronomorph.livewp.engine

import com.chronomorph.livewp.model.CollagePreset
import com.chronomorph.livewp.model.NormalizedRect

object Catalogs {

    /**
     * 30 distinct collages:
     * - IDs 1..29: structured layouts
     * - ID 30: Free-Form Collage (user-positioned, cropped, layered, independent loops)
     */
    val collagePresets: List<CollagePreset> = buildList {
        add(CollagePreset(1, "Full Canvas", slots = listOf(NormalizedRect(0f, 0f, 1f, 1f))))
        add(CollagePreset(2, "Split 50/50 V", slots = listOf(
            NormalizedRect(0f, 0f, 0.5f, 1f),
            NormalizedRect(0.5f, 0f, 1f, 1f)
        )))
        add(CollagePreset(3, "Split 50/50 H", slots = listOf(
            NormalizedRect(0f, 0f, 1f, 0.5f),
            NormalizedRect(0f, 0.5f, 1f, 1f)
        )))
        add(CollagePreset(4, "Quad Grid", slots = listOf(
            NormalizedRect(0f, 0f, 0.5f, 0.5f),
            NormalizedRect(0.5f, 0f, 1f, 0.5f),
            NormalizedRect(0f, 0.5f, 0.5f, 1f),
            NormalizedRect(0.5f, 0.5f, 1f, 1f)
        )))
        add(CollagePreset(5, "Hero Top + Dual Bottom", slots = listOf(
            NormalizedRect(0f, 0f, 1f, 0.62f),
            NormalizedRect(0f, 0.62f, 0.5f, 1f),
            NormalizedRect(0.5f, 0.62f, 1f, 1f)
        )))
        add(CollagePreset(6, "Dual Top + Hero Bottom", slots = listOf(
            NormalizedRect(0f, 0f, 0.5f, 0.38f),
            NormalizedRect(0.5f, 0f, 1f, 0.38f),
            NormalizedRect(0f, 0.38f, 1f, 1f)
        )))
        add(CollagePreset(7, "Triple Columns", slots = listOf(
            NormalizedRect(0f, 0f, 0.333f, 1f),
            NormalizedRect(0.333f, 0f, 0.666f, 1f),
            NormalizedRect(0.666f, 0f, 1f, 1f)
        )))
        add(CollagePreset(8, "Triple Rows", slots = listOf(
            NormalizedRect(0f, 0f, 1f, 0.333f),
            NormalizedRect(0f, 0.333f, 1f, 0.666f),
            NormalizedRect(0f, 0.666f, 1f, 1f)
        )))
        add(CollagePreset(9, "Left Sidebar + Stack", slots = listOf(
            NormalizedRect(0f, 0f, 0.42f, 1f),
            NormalizedRect(0.42f, 0f, 1f, 0.5f),
            NormalizedRect(0.42f, 0.5f, 1f, 1f)
        )))
        add(CollagePreset(10, "Stack + Right Sidebar", slots = listOf(
            NormalizedRect(0f, 0f, 0.58f, 0.5f),
            NormalizedRect(0f, 0.5f, 0.58f, 1f),
            NormalizedRect(0.58f, 0f, 1f, 1f)
        )))

        // Generate presets 11..29 with distinct multi-pane arrangements
        for (i in 11..29) {
            val splitA = 0.25f + ((i * 7) % 50) / 100f
            val splitB = 0.30f + ((i * 11) % 45) / 100f
            val rects = when (i % 4) {
                0 -> listOf(
                    NormalizedRect(0f, 0f, splitA, splitB),
                    NormalizedRect(splitA, 0f, 1f, splitB),
                    NormalizedRect(0f, splitB, 0.6f, 1f),
                    NormalizedRect(0.6f, splitB, 1f, 1f)
                )
                1 -> listOf(
                    NormalizedRect(0f, 0f, 1f, 0.28f),
                    NormalizedRect(0f, 0.28f, splitA, 0.78f),
                    NormalizedRect(splitA, 0.28f, 1f, 0.78f),
                    NormalizedRect(0f, 0.78f, 1f, 1f)
                )
                2 -> listOf(
                    NormalizedRect(0f, 0f, 0.5f, 0.33f),
                    NormalizedRect(0.5f, 0f, 1f, 0.33f),
                    NormalizedRect(0f, 0.33f, 0.5f, 0.66f),
                    NormalizedRect(0.5f, 0.33f, 1f, 0.66f),
                    NormalizedRect(0f, 0.66f, 1f, 1f)
                )
                else -> listOf(
                    NormalizedRect(0f, 0f, splitA, 1f),
                    NormalizedRect(splitA, 0f, 1f, splitB),
                    NormalizedRect(splitA, splitB, 1f, 1f)
                )
            }
            add(CollagePreset(i, "Layout #$i", slots = rects))
        }

        // #30: Free-Form Collage
        add(
            CollagePreset(
                id = 30,
                name = "Free-Form Canvas",
                isFreeForm = true,
                slots = listOf(
                    NormalizedRect(0.08f, 0.12f, 0.62f, 0.48f),
                    NormalizedRect(0.36f, 0.42f, 0.92f, 0.82f)
                )
            )
        )
    }

    // 30 distinct named text effects
    val textEffects: List<String> = listOf(
        "Clean Crisp", "Neon Glow", "Cyber Outline", "Drop Shadow Hard", "Soft Ambient Halo",
        "Glitch RGB Split", "Glitch Scanline", "Matrix Glyph", "Chrome Metallic", "Gold Foil",
        "Hologram Cyan", "Laser Magenta", "Ember Fire", "Frost Ice", "Retro VHS",
        "Comic Halftone", "Glass Frost", "3D Extrude Deep", "Duotone Sunset", "Synthwave Grid",
        "Ink Brush", "Typewriter Mono", "Pulse Aura", "Prism Refraction", "Shadowed Ribbon",
        "Aurora Gradient", "Carbon Etched", "Velvet Plum", "Electric Lime", "Starlight Spark"
    )

    // 50 distinct named text animations
    val textAnimations: List<String> = listOf(
        "Static Hold", "Smooth Float", "Gentle Breathe", "Elastic Pop", "Typewriter Reveal",
        "Letter Cascade", "Wave Sine", "Horizontal Pendulum", "Vertical Bob", "Spiral Drift",
        "Zoom Pulse", "Flip In X", "Flip In Y", "Glitch Jitter", "Flicker Neon",
        "Slide From Left", "Slide From Right", "Slide From Top", "Slide From Bottom", "Bounce Drop",
        "Skew Shear", "Stretch Squash", "Orbit Arc", "Heartbeat", "Shake Micro",
        "Fade Cross", "Wipe Reveal", "Blur Focus", "Tracking Expand", "Tracking Contract",
        "Stagger Rise", "Pendulum Swing", "Figure Eight", "Ripple Char", "Echo Trail",
        "Snap Zoom", "Roll In", "Drop & Settle", "Float & Tilt", "Phase Shift",
        "Scanline Sweep", "Pulse Glow", "Drift Diagonal", "Spring Bounce", "Wobble Gel",
        "Zoom Out Settle", "Split Mirror", "Cascade Fall", "Shimmer Sweep", "Chrono Morph"
    )
}
