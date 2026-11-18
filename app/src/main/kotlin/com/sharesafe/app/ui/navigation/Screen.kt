package com.sharesafe.app.ui.navigation

import android.net.Uri

/** Every destination in the app. Arguments travel with the destination, so screens never share globals. */
sealed interface Screen {
    data object Home : Screen
    data class Review(val session: String, val uris: List<Uri>, val fromShare: Boolean) : Screen
    data object Settings : Screen
    data object History : Screen
    data class HistoryDetail(val id: Long) : Screen
    data object Benchmark : Screen

    /** Screens with a long scrolling list that runs under the system navigation buttons. */
    val scrollsUnderNavBar: Boolean get() = this == Home || this == Settings || this == History || this == Benchmark
}
