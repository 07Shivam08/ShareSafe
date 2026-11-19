package com.sharesafe.app.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import com.sharesafe.app.ui.theme.LocalReducedMotion
import com.sharesafe.app.ui.theme.Motion

/*
 * Shared motion pieces (android-ui-craft motion.md recipes). Each one has a reduced-motion branch.
 */

/** Feedback: the press squish. Read the result in `graphicsLayer {}` (see [pressScale]). */
@Composable
fun rememberPressScale(interaction: InteractionSource, pressedScale: Float = 0.96f): State<Float> {
    val pressed by interaction.collectIsPressedAsState()
    val reduced = LocalReducedMotion.current
    return animateFloatAsState(if (pressed && !reduced) pressedScale else 1f, Motion.press(), label = "press")
}

/** Applies a press scale in the draw phase (no recomposition per frame). */
fun Modifier.pressScale(scale: State<Float>): Modifier = graphicsLayer {
    scaleX = scale.value
    scaleY = scale.value
}

/** A number whose digits roll when it changes; plain text with reduced motion. */
@Composable
fun RollingNumber(value: Int, style: TextStyle, modifier: Modifier = Modifier, color: Color = Color.Unspecified) {
    val digits = value.toString()
    val tabular = style.copy(fontFeatureSettings = "tnum")
    if (LocalReducedMotion.current) {
        Text(digits, style = tabular, color = color, modifier = modifier)
        return
    }
    Row(modifier.clearAndSetSemantics { contentDescription = digits }) {
        digits.forEachIndexed { i, ch ->
            key(digits.length - i) { // keyed from the right: units stay units when the number grows
                AnimatedContent(
                    targetState = ch,
                    transitionSpec = {
                        val up = targetState > initialState
                        (slideInVertically(Motion.swap()) { h -> if (up) h else -h } + fadeIn(Motion.swap())) togetherWith
                            (slideOutVertically(Motion.swap()) { h -> if (up) -h else h } + fadeOut(Motion.swap())) using
                            SizeTransform(clip = true)
                    },
                    label = "digit",
                ) { d -> Text(d.toString(), style = tabular, color = color) }
            }
        }
    }
}

/** Time for the scan line to travel from the top of the image to the bottom (or back). */
const val SWEEP_HALF_MS = 800

/** Status: 0..1..0 position of the scan line. Compose it only while scanning, so it stops. */
@Composable
fun rememberSweep(periodMs: Int = SWEEP_HALF_MS): State<Float> =
    rememberInfiniteTransition(label = "sweep").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(periodMs, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "sweepPos",
    )

/** Draws the scan line with its soft glow band across [area] at [position] (0 = top, 1 = bottom). */
fun DrawScope.drawScanLine(area: Rect, position: Float, color: Color, glowPx: Float, linePx: Float) {
    val y = area.top + position * area.height
    drawRect(
        Brush.verticalGradient(
            0f to Color.Transparent, 0.5f to color.copy(alpha = 0.22f), 1f to Color.Transparent,
            startY = y - glowPx, endY = y + glowPx,
        ),
        topLeft = Offset(area.left, y - glowPx),
        size = Size(area.width, 2 * glowPx),
    )
    drawLine(color, Offset(area.left, y), Offset(area.right, y), strokeWidth = linePx)
}

/** Signature choreography: one clock for many items; item i starts at i * [stepMs]. */
class StaggerTimeline(val count: Int, val stepMs: Int = 45, val itemMs: Int = 380, maxSlots: Int = 12) {
    private val lastSlot = minOf(count, maxSlots) - 1 // items past the cap land together
    val totalMs: Int = if (count == 0) 0 else lastSlot * stepMs + itemMs
    fun progress(clockMs: Float, i: Int): Float =
        ((clockMs - minOf(i, lastSlot) * stepMs) / itemMs).coerceIn(0f, 1f)
    fun landed(clockMs: Float): Int = (0 until count).count { progress(clockMs, it) >= LANDED }

    companion object {
        const val LANDED = 0.6f
        val Easing = LinearEasing
    }
}

/** Haptics in one place, so every screen uses the same moments (android-ui-craft motion.md). */
fun HapticFeedback.toggle(on: Boolean) = performHapticFeedback(if (on) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)
