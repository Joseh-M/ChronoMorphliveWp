package com.chronomorph.livewp.engine

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.sp
import com.chronomorph.livewp.model.CollageElement
import com.chronomorph.livewp.model.MediaKind
import com.chronomorph.livewp.model.PlaybackEffect
import com.chronomorph.livewp.model.WallpaperConfig
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

@Composable
fun ChronoLiveCanvas(
    config: WallpaperConfig,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val textMeasurer = rememberTextMeasurer()

    var elapsedSec by remember { mutableFloatStateOf(0f) }

    // Smooth ~60fps clock for real-time preview, independent collage loops, effects & keyframes
    LaunchedEffect(Unit) {
        val frameMs = 16L
        while (true) {
            delay(frameMs)
            elapsedSec += frameMs / 1000f
        }
    }

    // Cache loaded bitmaps safely without downscaling when quality enhancement is active
    val bitmapCache = remember { mutableMapOf<String, Bitmap>() }
    val activeUris = remember(config.elements) {
        config.elements.flatMap { it.mediaSequence }.map { it.uriString }.distinct().take(16)
    }

    LaunchedEffect(activeUris) {
        activeUris.forEach { uriStr ->
            if (!bitmapCache.containsKey(uriStr)) {
                runCatching {
                    val uri = Uri.parse(uriStr)
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        val opts = BitmapFactory.Options().apply {
                            // Never drop quality below source dimensions
                            inSampleSize = 1
                            inPreferredConfig = Bitmap.Config.ARGB_8888
                        }
                        BitmapFactory.decodeStream(stream, null, opts)
                    }
                }.getOrNull()?.let { bmp ->
                    bitmapCache[uriStr] = bmp
                }
            }
        }
    }

    var canvasSize by remember { mutableStateOf(IntSize(1080, 1920)) }

    Canvas(modifier = modifier) {
        canvasSize = IntSize(size.width.roundToInt().coerceAtLeast(1), size.height.roundToInt().coerceAtLeast(1))

        // Base dark obsidian background
        drawRect(color = Color(0xFF070A12), topLeft = Offset.Zero, size = size)

        val sortedElements = config.elements.sortedBy { it.zIndex }

        sortedElements.forEachIndexed { idx, element ->
            drawCollageElement(
                element = element,
                elementIndex = idx,
                config = config,
                elapsedSec = elapsedSec,
                bitmaps = bitmapCache
            )
        }

        // Playback effects (Matrix rain, glitch scanlines, vignette, bloom, etc.)
        if (config.playbackEffect != PlaybackEffect.NONE) {
            drawPlaybackEffect(config, elapsedSec)
        }

        // Customizable gradient mask
        if (config.gradientMask.enabled) {
            val angleRad = (config.gradientMask.angleDeg * PI / 180.0).toFloat()
            val endX = size.width * 0.5f + cos(angleRad) * size.width * 0.5f
            val endY = size.height * 0.5f + sin(angleRad) * size.height * 0.5f
            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(
                        config.gradientMask.startColor,
                        config.gradientMask.midColor,
                        config.gradientMask.endColor
                    ),
                    start = Offset(size.width * 0.5f - (endX - size.width * 0.5f), size.height * 0.5f - (endY - size.height * 0.5f)),
                    end = Offset(endX, endY)
                ),
                topLeft = Offset.Zero,
                size = size
            )
        }

        // Animated text layers driven by keyframes & independent cycle times
        config.textLayers.forEach { layer ->
            val eval = KeyframeEvaluator.evaluate(
                layer = layer,
                elapsedSec = elapsedSec,
                canvasWidthPx = canvasSize.width,
                canvasHeightPx = canvasSize.height
            )
            val measured = textMeasurer.measure(
                text = eval.text,
                style = TextStyle(
                    color = eval.color,
                    fontSize = (layer.fontSizeSp * eval.scale).sp,
                    fontWeight = FontWeight.Bold
                )
            )
            withTransform({
                rotate(
                    degrees = eval.rotationDeg,
                    pivot = Offset(
                        x = size.width * 0.5f + eval.offsetPx.x,
                        y = size.height * 0.5f + eval.offsetPx.y
                    )
                )
            }) {
                drawText(
                    textLayoutResult = measured,
                    topLeft = Offset(
                        x = (size.width * 0.5f + eval.offsetPx.x) - measured.size.width * 0.5f,
                        y = (size.height * 0.5f + eval.offsetPx.y) - measured.size.height * 0.5f
                    )
                )
            }
        }
    }
}

private fun DrawScope.drawCollageElement(
    element: CollageElement,
    elementIndex: Int,
    config: WallpaperConfig,
    elapsedSec: Float,
    bitmaps: Map<String, Bitmap>
) {
    val boxLeft = (element.offsetX * size.width).coerceIn(0f, size.width)
    val boxTop = (element.offsetY * size.height).coerceIn(0f, size.height)
    val boxWidth = (element.widthFraction * size.width).coerceAtLeast(24f)
    val boxHeight = (element.heightFraction * size.height).coerceAtLeast(24f)

    // Each element has its own independent loop duration & phase offset
    val loopSec = element.independentLoopSec.coerceAtLeast(0.5f)
    val elemTime = (elapsedSec + element.loopPhaseOffsetSec) % loopSec
    val loopProgress = elemTime / loopSec

    // Also compute universal wallpaper switch index for folder/sequence cycling
    val universalSec = config.switchIntervalSeconds().coerceAtLeast(1L)
    val universalStep = (elapsedSec / universalSec).toLong()

    val mediaList = element.mediaSequence
    val activeMedia = if (mediaList.isNotEmpty()) {
        val chosenIndex = ((element.currentSequenceIndex + universalStep + (loopProgress * mediaList.size).toInt()) % mediaList.size).toInt()
        mediaList[chosenIndex.coerceIn(0, mediaList.lastIndex)]
    } else null

    val bmp = activeMedia?.let { bitmaps[it.uriString] }

    withTransform({
        clipRect(left = boxLeft, top = boxTop, right = boxLeft + boxWidth, bottom = boxTop + boxHeight)
        rotate(degrees = element.rotationDeg, pivot = Offset(boxLeft + boxWidth * 0.5f, boxTop + boxHeight * 0.5f))
    }) {
        if (bmp != null) {
            val cropL = (element.cropLeft * bmp.width).roundToInt().coerceIn(0, (bmp.width - 1).coerceAtLeast(0))
            val cropT = (element.cropTop * bmp.height).roundToInt().coerceIn(0, (bmp.height - 1).coerceAtLeast(0))
            val cropR = (element.effectiveCropRight() * bmp.width).roundToInt().coerceIn(cropL + 1, bmp.width)
            val cropB = (element.effectiveCropBottom() * bmp.height).roundToInt().coerceIn(cropT + 1, bmp.height)

            val matrix = ColorMatrix().apply {
                setToSaturation(element.saturation)
            }

            // Transition progress pulse near boundaries of the independent loop
            val transDur = config.transitionDurationSec.coerceAtLeast(0.1f)
            val inTransition = elemTime < transDur
            val transitionShiftX = if (inTransition && config.transitionEffect.isGlitch) {
                sin(elapsedSec * 65f + elementIndex) * 18f * (1f - elemTime / transDur)
            } else 0f

            drawImage(
                image = bmp.asImageBitmap(),
                srcOffset = IntOffset(cropL, cropT),
                srcSize = IntSize(cropR - cropL, cropB - cropT),
                dstOffset = IntOffset((boxLeft + transitionShiftX).roundToInt(), boxTop.roundToInt()),
                dstSize = IntSize(boxWidth.roundToInt(), boxHeight.roundToInt()),
                colorFilter = ColorFilter.colorMatrix(matrix)
            )
        } else {
            // Styled placeholder panel so collage geometry & independent loop pulse are always visible
            val hueShift = (loopProgress * 360f + elementIndex * 45f) % 360f
            val baseColor = when (activeMedia?.kind) {
                MediaKind.VIDEO -> Color(0xFF132238)
                MediaKind.GIF -> Color(0xFF1F1635)
                MediaKind.IMAGE -> Color(0xFF102A24)
                null -> Color(0xFF111827).copy(alpha = 0.85f + 0.1f * sin(loopProgress * 2f * PI.toFloat()))
            }
            drawRect(
                color = baseColor,
                topLeft = Offset(boxLeft, boxTop),
                size = Size(boxWidth, boxHeight)
            )
            // Subtle accent bar showing independent loop progress
            drawRect(
                color = Color(0xFF38BDF8).copy(alpha = 0.45f),
                topLeft = Offset(boxLeft, boxTop + boxHeight - 6f),
                size = Size(boxWidth * loopProgress, 6f)
            )
            val _keep = hueShift
        }

        // Subtle collage border
        drawRect(
            color = Color.White.copy(alpha = 0.14f),
            topLeft = Offset(boxLeft, boxTop),
            size = Size(boxWidth, boxHeight),
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.5f)
        )
    }
}

private fun DrawScope.drawPlaybackEffect(config: WallpaperConfig, elapsedSec: Float) {
    val intensity = config.playbackEffectIntensity.coerceIn(0f, 1f)
    when (config.playbackEffect) {
        PlaybackEffect.MATRIX_RAIN -> {
            val rng = Random((elapsedSec * 12f).toLong())
            val cols = (size.width / 28f).toInt().coerceAtLeast(8)
            for (c in 0 until cols) {
                val x = c * 28f + 6f
                val headY = (((elapsedSec * (180f + (c % 5) * 45f)) + c * 97f) % (size.height + 240f)) - 120f
                for (trail in 0..7) {
                    val y = headY - trail * 24f
                    if (y in 0f..size.height) {
                        val alpha = ((1f - trail / 8f) * intensity * 0.9f).coerceIn(0f, 1f)
                        val glyphColor = if (trail == 0) Color(0xFFBBF7D0).copy(alpha = alpha)
                        else Color(0xFF22C55E).copy(alpha = alpha)
                        drawRect(
                            color = glyphColor,
                            topLeft = Offset(x, y),
                            size = Size(10f, 16f)
                        )
                        val _r = rng.nextInt()
                    }
                }
            }
        }
        PlaybackEffect.GLITCH_CONTINUOUS -> {
            val bands = 8
            for (b in 0 until bands) {
                val y = ((b * 173f + elapsedSec * 210f) % size.height)
                val shift = sin(elapsedSec * 50f + b) * 26f * intensity
                drawRect(
                    color = Color(0xFF00FFFF).copy(alpha = 0.14f * intensity),
                    topLeft = Offset(shift, y),
                    size = Size(size.width, 12f)
                )
                drawRect(
                    color = Color(0xFFFF0055).copy(alpha = 0.14f * intensity),
                    topLeft = Offset(-shift, y + 6f),
                    size = Size(size.width, 10f)
                )
            }
        }
        PlaybackEffect.CYBER_SCANLINES -> {
            var y = 0f
            while (y < size.height) {
                drawLine(
                    color = Color.Black.copy(alpha = 0.28f * intensity),
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 2f
                )
                y += 8f
            }
        }
        PlaybackEffect.VIGNETTE_CINEMA -> {
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.65f * intensity)),
                    center = Offset(size.width * 0.5f, size.height * 0.5f),
                    radius = maxOf(size.width, size.height) * 0.72f
                ),
                topLeft = Offset.Zero,
                size = size
            )
        }
        else -> {
            drawRect(
                color = Color(0xFF38BDF8).copy(alpha = 0.08f * intensity),
                topLeft = Offset.Zero,
                size = size
            )
        }
    }
}
