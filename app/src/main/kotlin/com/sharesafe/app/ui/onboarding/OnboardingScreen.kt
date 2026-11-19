package com.sharesafe.app.ui.onboarding

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.sharesafe.app.R
import com.sharesafe.app.ui.components.DocArt
import com.sharesafe.app.ui.components.DocIllustration
import com.sharesafe.app.ui.components.pressScale
import com.sharesafe.app.ui.components.rememberPressScale
import com.sharesafe.app.ui.components.rememberWindowInfo
import com.sharesafe.app.ui.theme.LocalReducedMotion
import com.sharesafe.app.ui.theme.Motion
import kotlinx.coroutines.launch

private data class Page(val art: DocArt, @StringRes val title: Int, @StringRes val body: Int)

private val pages = listOf(
    Page(DocArt.STAMPED, R.string.onboarding_what_title, R.string.onboarding_what_body),
    Page(DocArt.SHARE, R.string.onboarding_how_title, R.string.onboarding_how_body),
    Page(DocArt.SCAN, R.string.onboarding_privacy_title, R.string.onboarding_privacy_body),
)

/**
 * First run: three screens (what it does, how to share to it, the privacy promise). The first-run
 * screen is the one place outside the signature moment where a staggered entrance is allowed.
 */
@Composable
fun OnboardingScreen(onDone: () -> Unit) {
    val pager = rememberPagerState { pages.size }
    val scope = rememberCoroutineScope()
    val window = rememberWindowInfo()
    // Centred, at most 560dp wide: one readable column on tablets, edge to edge on phones.
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface).safeDrawingPadding(), contentAlignment = Alignment.Center) {
        Column(Modifier.fillMaxHeight().widthIn(max = 560.dp).padding(horizontal = 24.dp, vertical = if (window.short) 8.dp else 24.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDone) { Text(stringResource(R.string.onboarding_skip)) }
            }
            HorizontalPager(pager, Modifier.weight(1f)) { i ->
                val p = pages[i]
                val art: @Composable (Int) -> Unit = { size ->
                    Box(
                        Modifier.size(size.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHigh),
                        contentAlignment = Alignment.Center,
                    ) { DocIllustration(p.art, Modifier.size((size * 0.62f).dp), tiltDegrees = if (i % 2 == 0) -5f else 5f) }
                }
                if (window.short) {
                    // Landscape phone: illustration beside the text so nothing is pushed off the screen.
                    Row(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
                        Reveal(0) { art(96) }
                        Spacer(Modifier.width(24.dp))
                        Column(Modifier.weight(1f)) {
                            Reveal(1) { Text(stringResource(p.title), style = MaterialTheme.typography.headlineSmall) }
                            Spacer(Modifier.height(8.dp))
                            Reveal(2) { Text(stringResource(p.body), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        }
                    }
                } else {
                    Column(
                        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Reveal(0) { art(if (window.heightDp < 640) 128 else 168) }
                        Spacer(Modifier.height(if (window.heightDp < 640) 24.dp else 40.dp))
                        Reveal(1) { Text(stringResource(p.title), style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center) }
                        Spacer(Modifier.height(16.dp))
                        Reveal(2) {
                            Text(stringResource(p.body), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(vertical = if (window.short) 8.dp else 16.dp), horizontalArrangement = Arrangement.Center) {
                repeat(pages.size) { i -> PageDot(selected = i == pager.currentPage) }
            }
            val touch = remember { MutableInteractionSource() }
            Button(
                onClick = { if (pager.currentPage == pages.lastIndex) onDone() else scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } },
                interactionSource = touch,
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).pressScale(rememberPressScale(touch)),
            ) {
                Text(
                    stringResource(if (pager.currentPage == pages.lastIndex) R.string.onboarding_get_started else R.string.onboarding_next),
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }
    }
}

/** First-run entrance: each element arrives [order] x 70ms after the previous one. */
@Composable
private fun Reveal(order: Int, content: @Composable () -> Unit) {
    val reduced = LocalReducedMotion.current
    val visible = remember { MutableTransitionState(reduced).apply { targetState = true } }
    AnimatedVisibility(
        visibleState = visible,
        enter = fadeIn(tween(Motion.ENTER_MS, delayMillis = order * 70, easing = Motion.EmphasizedDecelerate)) +
            slideInVertically(tween(Motion.ENTER_MS, delayMillis = order * 70, easing = Motion.EmphasizedDecelerate)) { h -> h / 4 },
    ) { content() }
}

/** The current page's dot stretches into a bar (in-place size change: a spatial spring). */
@Composable
private fun PageDot(selected: Boolean) {
    val width by animateDpAsState(if (selected) 24.dp else 8.dp, Motion.spatial(), label = "dotWidth")
    val color = animateColorAsState(
        if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
        Motion.effects(), label = "dotColor",
    )
    Box(Modifier.padding(4.dp).height(8.dp).width(width).clip(CircleShape).drawBehind { drawRect(color.value) })
}
