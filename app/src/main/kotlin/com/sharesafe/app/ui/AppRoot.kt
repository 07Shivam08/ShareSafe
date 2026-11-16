package com.sharesafe.app.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sharesafe.app.ui.benchmark.BenchmarkScreen
import com.sharesafe.app.ui.benchmark.BenchmarkViewModel
import com.sharesafe.app.ui.history.HistoryDetailScreen
import com.sharesafe.app.ui.history.HistoryScreen
import com.sharesafe.app.ui.home.HomeScreen
import com.sharesafe.app.ui.onboarding.OnboardingScreen
import com.sharesafe.app.ui.review.ReviewScreen
import com.sharesafe.app.ui.review.ReviewViewModel
import com.sharesafe.app.ui.settings.SettingsScreen

sealed interface Screen {
    data object Home : Screen
    data class Review(val session: String, val uris: List<Uri>, val fromShare: Boolean) : Screen
    data object Settings : Screen
    data object History : Screen
    data class HistoryDetail(val id: Long) : Screen
    data object Benchmark : Screen
}

/**
 * Tiny back stack instead of a navigation library: six screens don't need one, and it keeps the
 * APK and startup lighter. Lives in a ViewModel so it survives rotation.
 */
class NavState : ViewModel() {
    val stack = mutableStateListOf<Screen>()
    fun init(start: Screen) { if (stack.isEmpty()) stack += start }
    fun push(s: Screen) { stack += s }
    fun pop(): Boolean = if (stack.size > 1) { stack.removeAt(stack.lastIndex); true } else false
    fun replaceAll(s: Screen) { stack.clear(); stack += s }
}

@Composable
fun AppRoot(start: Screen, onExit: () -> Unit) {
    val nav: NavState = viewModel()
    nav.init(start)
    val app: AppViewModel = hiltViewModel()
    val settings by app.settings.collectAsStateWithLifecycle()
    val s = settings ?: return // first frame: DataStore not read yet (a few ms)

    val current = nav.stack.lastOrNull() ?: return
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

    AnimatedContent(
        targetState = current,
        transitionSpec = {
            val forward = nav.stack.size > 1 && targetState == nav.stack.last()
            (slideInHorizontally { if (forward) it / 6 else -it / 6 } + fadeIn()) togetherWith
                (slideOutHorizontally { if (forward) -it / 6 else it / 6 } + fadeOut())
        },
        label = "nav",
        modifier = Modifier.fillMaxSize(),
    ) { screen ->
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
                Screen.History -> HistoryScreen(app, onBack = { back() }, onOpen = { nav.push(Screen.HistoryDetail(it)) })
                is Screen.HistoryDetail -> HistoryDetailScreen(app, screen.id, onBack = { back() })
                Screen.Benchmark -> BenchmarkScreen(hiltViewModel<BenchmarkViewModel>(), onBack = { back() })
            }
        }
    }
}
