package com.sharesafe.app.ui.navigation

import androidx.compose.runtime.mutableStateListOf
import androidx.lifecycle.ViewModel

/**
 * Tiny back stack instead of a navigation library: six screens don't need one, and it keeps the
 * APK and startup lighter. Lives in a ViewModel so it survives rotation.
 */
class NavState : ViewModel() {
    val stack = mutableStateListOf<Screen>()
    val current: Screen? get() = stack.lastOrNull()

    fun init(start: Screen) { if (stack.isEmpty()) stack += start }
    fun push(s: Screen) { stack += s }
    fun pop(): Boolean = if (stack.size > 1) { stack.removeAt(stack.lastIndex); true } else false
    fun replaceAll(s: Screen) { stack.clear(); stack += s }
}
