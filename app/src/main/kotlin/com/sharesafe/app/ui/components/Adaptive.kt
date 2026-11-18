package com.sharesafe.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sharesafe.app.ui.theme.Spacing

/**
 * The current window size in dp, from the configuration (so it follows rotation, split-screen and
 * foldables). One place decides layout for every phone (5"–7"), tablets and landscape.
 *
 * Typical sizes:  5.0" phone 360×640 · 6.1" 392×851 · 6.7" 412×915 · 7" tablet 600×960 ·
 * 10" tablet 800×1280 (portrait) / 1280×800 (landscape) · phone landscape ≈ 851×392.
 */
data class WindowInfo(val widthDp: Int, val heightDp: Int) {
    /** Image next to the controls instead of above them: landscape phones and wide tablets. */
    val twoPane: Boolean get() = (widthDp > heightDp && widthDp >= 560) || widthDp >= 840

    /** Little vertical room (landscape phone): use smaller illustrations and tighter spacing. */
    val short: Boolean get() = heightDp < 480

    /**
     * Side padding that keeps reading width at most [MAX_CONTENT] on tablets and landscape, so lines
     * never stretch across a 10" screen; plain [Spacing.Gutter] on phones.
     */
    val gutter: Dp get() = maxOf(Spacing.Gutter, ((widthDp - MAX_CONTENT) / 2).dp)

    companion object {
        const val MAX_CONTENT = 640
    }
}

@Composable
fun rememberWindowInfo(): WindowInfo {
    val c = LocalConfiguration.current
    return remember(c.screenWidthDp, c.screenHeightDp) { WindowInfo(c.screenWidthDp, c.screenHeightDp) }
}

/**
 * Translucent band behind the system navigation bar. With 3-button navigation, content that
 * scrolls under the buttons otherwise looks like it overlaps them.
 */
@Composable
fun NavBarScrim(modifier: Modifier = Modifier) {
    Spacer(
        modifier
            .fillMaxWidth()
            .windowInsetsBottomHeight(WindowInsets.navigationBars)
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.92f)),
    )
}
