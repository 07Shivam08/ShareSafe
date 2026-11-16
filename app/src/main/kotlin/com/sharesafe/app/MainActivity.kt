package com.sharesafe.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.sharesafe.app.ui.AppRoot
import com.sharesafe.app.ui.Screen
import com.sharesafe.app.ui.theme.ShareSafeTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            ShareSafeTheme {
                AppRoot(start = Screen.Home, onExit = ::finish)
            }
        }
    }
}
