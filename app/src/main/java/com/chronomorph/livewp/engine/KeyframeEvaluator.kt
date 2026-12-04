package com.chronomorph.livewp.engine

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.IntOffset
import com.chronomorph.livewp.model.AnimatedTextLayer
import com.chronomorph.livewp.model.KeyframeNode
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

data class EvaluatedTextState(
    val text: String,
    val offsetPx: IntOffset,
    val scale: Float,
    val rotationDeg: Float,
    val color: Color,
    val saturation: Float,
    val hueDeg: Float,
    val effectStrength: Float
)

object KeyframeEvaluator {

    fun evaluate(
        layer: AnimatedTextLayer,
        elapsedSec: Float,
        canvasWidthPx: Int,
        canvasHeightPx: Int
    ): EvaluatedTextState {
        val cycle = layer.cycleDurationSec.coerceAtLeast(0.5f)
        val localTime = elapsedSec % cycle

        val sorted = layer.keyframes.sortedBy { it.timeSec }
        val kfState: KeyframeNode = if (sorted.isEmpty()) {
            KeyframeNode(
                timeSec = 0f,
                textOverride = layer.baseText,
                posXFraction = layer.posXFraction,
                posYFraction = layer.posYFraction,
                color = layer.baseColor,
                saturation = layer.saturation,
                hueDeg = layer.hueDeg
            )
        } else if (sorted.size == 1 || localTime <= sorted.first().timeSec) {
            sorted.first()
        } else if (localTime >= sorted.last().timeSec) {
            sorted.last()
        } else {
            val idx = sorted.indexOfFirst { it.timeSec >= localTime }.coerceAtLeast(1)
            val prev = sorted[idx - 1]
            val next = sorted[idx]
            val span = (next.timeSec - prev.timeSec).coerceAtLeast(0.001f)
            val t = ((localTime - prev.timeSec) / span).coerceIn(0f, 1f)

            KeyframeNode(
                timeSec = localTime,
                textOverride = if (t < 0.5f) prev.textOverride else next.textOverride,
                posXFraction = lerpFloat(prev.posXFraction, next.posXFraction, t),
                posYFraction = lerpFloat(prev.posYFraction, next.posYFraction, t),
                scale = lerpFloat(prev.scale, next.scale, t),
                rotationDeg = lerpFloat(prev.rotationDeg, next.rotationDeg, t),
                color = lerp(prev.color, next.color, t),
                saturation = lerpFloat(prev.saturation, next.saturation, t),
                hueDeg = lerpFloat(prev.hueDeg, next.hueDeg, t),
                effectStrength = lerpFloat(prev.effectStrength, next.effectStrength, t)
            )
        }

        val resolvedText = kfState.textOverride?.takeIf { it.isNotBlank() } ?: layer.baseText
        val animPhase = (localTime / cycle) * 2f * PI.toFloat()

        // Apply one of 50 distinct animation motion profiles on top of keyframe state
        val animIdx = layer.textAnimationIndex.mod(Catalogs.textAnimations.size)
        val (extraDx, extraDy, extraScale, extraRot) = when (animIdx % 10) {
            0 -> Quad(0f, sin(animPhase) * 24f, 1f + 0.06f * sin(animPhase), 0f)
            1 -> Quad(cos(animPhase) * 28f, sin(animPhase * 2f) * 12f, 1f, 0f)
            2 -> Quad(0f, 0f, 1f + 0.14f * sin(animPhase * 2f), 0f)
            3 -> Quad(0f, 0f, 1f, sin(animPhase) * 9f)
            4 -> Quad(sin(animPhase * 6f) * 5f, cos(animPhase * 5f) * 4f, 1f, 0f)
            5 -> Quad(cos(animPhase) * 35f, sin(animPhase) * 35f, 1f + 0.05f * cos(animPhase), sin(animPhase) * 6f)
            6 -> Quad(0f, -sin(animPhase) * 30f, 1f + 0.08f * cos(animPhase), 0f)
            7 -> Quad(sin(animPhase * 2f) * 20f, 0f, 1f, cos(animPhase) * 12f)
            8 -> Quad(0f, cos(animPhase * 3f) * 16f, 1f + 0.1f * sin(animPhase * 3f), 0f)
            else -> Quad(sin(animPhase) * 18f, cos(animPhase * 2f) * 18f, 1f + 0.07f * sin(animPhase), sin(animPhase * 2f) * 5f)
        }

        val centerX = (kfState.posXFraction * canvasWidthPx) + extraDx
        val centerY = (kfState.posYFraction * canvasHeightPx) + extraDy

        return EvaluatedTextState(
            text = resolvedText,
            offsetPx = IntOffset(
                x = (centerX - canvasWidthPx * 0.5f).roundToInt(),
                y = (centerY - canvasHeightPx * 0.5f).roundToInt()
            ),
            scale = (kfState.scale * extraScale).coerceIn(0.25f, 4f),
            rotationDeg = kfState.rotationDeg + extraRot,
            color = kfState.color,
            saturation = kfState.saturation,
            hueDeg = kfState.hueDeg,
            effectStrength = kfState.effectStrength
        )
    }

    private fun lerpFloat(a: Float, b: Float, t: Float): Float = a + (b - a) * t

    private data class Quad(val dx: Float, val dy: Float, val scale: Float, val rot: Float)
}
