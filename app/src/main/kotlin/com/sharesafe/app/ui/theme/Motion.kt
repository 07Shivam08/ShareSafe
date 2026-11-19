package com.sharesafe.app.ui.theme

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Motion tokens. Four kinds of motion only (android-ui-craft motion budget):
 *  feedback (springs) · transitions (emphasized tweens; in-place springs) · status (loops that stop)
 *  · the one signature moment (scan and stamp on the Review screen).
 */
object Motion {
    // M3 emphasized easing family: entering, leaving and content swaps.
    val Emphasized = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    val EmphasizedDecelerate = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
    val EmphasizedAccelerate = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)
    const val ENTER_MS = 400
    const val EXIT_MS = 200
    const val SWAP_MS = 300

    fun <T> enter(): FiniteAnimationSpec<T> = tween(ENTER_MS, easing = EmphasizedDecelerate)
    fun <T> exit(): FiniteAnimationSpec<T> = tween(EXIT_MS, easing = EmphasizedAccelerate)
    fun <T> swap(): FiniteAnimationSpec<T> = tween(SWAP_MS, easing = Emphasized)

    /** Feedback: press squish and release. Small overshoot. */
    fun <T> press(): SpringSpec<T> = spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMedium)
    /** In-place size or position changes. No visible bounce. */
    fun <T> spatial(): SpringSpec<T> = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow)
    /** Playful pop: feedback pops and the signature moment only. */
    fun <T> playful(): SpringSpec<T> = spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMediumLow)
    /** Alpha and colour of something that stays on screen. Never bounces. */
    fun <T> effects(): SpringSpec<T> = spring(dampingRatio = 1f, stiffness = Spring.StiffnessMedium)
}

/** True when the user turned on "Remove animations". Provided by [ShareSafeTheme]. */
val LocalReducedMotion = staticCompositionLocalOf { false }

fun Context.isReducedMotion(): Boolean =
    Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
