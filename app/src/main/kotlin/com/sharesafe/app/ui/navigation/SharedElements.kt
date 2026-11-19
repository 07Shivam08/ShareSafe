package com.sharesafe.app.ui.navigation

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import com.sharesafe.app.ui.theme.LocalReducedMotion

/** The shared-transition scope around all screens, and the current screen's animation scope. */
val LocalSharedScope = staticCompositionLocalOf<SharedTransitionScope?> { null }
val LocalScreenScope = staticCompositionLocalOf<AnimatedVisibilityScope?> { null }

/** Key for a history image, so its thumbnail can grow into the detail screen. */
fun historyImageKey(id: Long) = "history-image-$id"

/**
 * A transition, not decoration: the same picture on two screens moves between them instead of
 * jumping. Off with reduced motion (the screen crossfade alone remains).
 */
@Composable
fun Modifier.sharedImage(key: Any): Modifier {
    val shared = LocalSharedScope.current ?: return this
    val screen = LocalScreenScope.current ?: return this
    if (LocalReducedMotion.current) return this
    return with(shared) { this@sharedImage.sharedElement(rememberSharedContentState(key), screen) }
}
