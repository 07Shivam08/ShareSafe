package com.sharesafe.app.ui.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.CompositionLocalProvider
import com.sharesafe.app.ui.theme.LocalReducedMotion
import com.sharesafe.app.ui.theme.Motion
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.sharesafe.app.ui.components.NavBarScrim
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sharesafe.app.ui.AppViewModel
import com.sharesafe.app.ui.benchmark.BenchmarkScreen
import com.sharesafe.app.ui.benchmark.BenchmarkViewModel
import com.sharesafe.app.ui.history.HistoryDetailScreen
import com.sharesafe.app.ui.history.HistoryScreen
import com.sharesafe.app.ui.home.HomeScreen
import com.sharesafe.app.ui.onboarding.OnboardingScreen
import com.sharesafe.app.ui.review.ReviewScreen
import com.sharesafe.app.ui.review.ReviewViewModel
import com.sharesafe.app.ui.settings.SettingsScreen

@Composable
fun AppRoot(start: Screen, onExit: () -> Unit) {
    val nav: NavState = viewModel()
    nav.init(start)
    val app: AppViewModel = hiltViewModel()
    val settings by app.settings.collectAsStateWithLifecycle()
    val s = settings ?: return // first frame: DataStore not read yet (a few ms)

    val current = nav.current ?: return
    val launchedFromShare = start is Screen.Review

    // Onboarding only for people who open the app itself, never in the middle of a share.
    if (!s.onboardingDone && !launchedFromShare) {
        OnboardingScreen(onDone = app::finishOnboarding)
        return
    }

    val review: ReviewViewModel = hiltViewModel()
    fun back() {
        if (current is Screen.Review) review.discard()
        if (!nav.pop()) onExit()
    }
    BackHandler { back() }

    val reduced = LocalReducedMotion.current
    SharedTransitionLayout {
    AnimatedContent(
        targetState = current,
        transitionSpec = {
            // Screens enter with emphasized deceleration and a short slide; the old one just fades
            // out quickly. Reduced motion: a crossfade only.
            if (reduced) {
                fadeIn(Motion.swap()) togetherWith fadeOut(Motion.swap())
            } else {
                val forward = nav.stack.size > 1 && targetState == nav.stack.last()
                (fadeIn(Motion.enter()) + slideInHorizontally(Motion.enter()) { w -> if (forward) w / 10 else -w / 10 }) togetherWith
                    fadeOut(Motion.exit())
            }
        },
        label = "nav",
        modifier = Modifier.fillMaxSize(),
    ) { screen ->
        CompositionLocalProvider(LocalSharedScope provides this@SharedTransitionLayout, LocalScreenScope provides this) {
        Box(Modifier.fillMaxSize()) {
            when (screen) {
                Screen.Home -> HomeScreen(
                    vm = app,
                    onImagesPicked = { nav.push(Screen.Review("pick-${System.nanoTime()}", it, fromShare = false)) },
                    onSettings = { nav.push(Screen.Settings) },
                    onHistory = { nav.push(Screen.History) },
                    onHistoryItem = { nav.push(Screen.HistoryDetail(it)) },
                )
                is Screen.Review -> ReviewScreen(
                    vm = review,
                    session = screen.session,
                    uris = screen.uris,
                    onClose = { back() },
                    onFinished = {
                        review.discard()
                        if (screen.fromShare) onExit() else nav.replaceAll(Screen.Home)
                    },
                )
                Screen.Settings -> SettingsScreen(app, onBack = { back() }, onBenchmark = { nav.push(Screen.Benchmark) })
                Screen.History -> HistoryScreen(
                    app,
                    onBack = { back() },
                    onOpen = { nav.push(Screen.HistoryDetail(it)) },
                    onImagesPicked = { nav.push(Screen.Review("pick-${System.nanoTime()}", it, fromShare = false)) },
                )
                is Screen.HistoryDetail -> HistoryDetailScreen(app, screen.id, onBack = { back() })
                Screen.Benchmark -> BenchmarkScreen(hiltViewModel<BenchmarkViewModel>(), onBack = { back() })
            }
            // Scrolling screens: shade the strip behind the system navigation buttons.
            if (screen.scrollsUnderNavBar) {
                NavBarScrim(Modifier.align(Alignment.BottomCenter))
            }
        }
        }
    }
    }
}
