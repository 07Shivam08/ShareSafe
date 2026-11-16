package com.sharesafe.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.sharesafe.app.data.share.ShareHelper
import com.sharesafe.app.ui.AppRoot
import com.sharesafe.app.ui.Screen
import com.sharesafe.app.ui.theme.ShareSafeTheme
import dagger.hilt.android.AndroidEntryPoint

/**
 * PRD FR1: the share-menu entry. Opens straight into the review screen; when the user has shared
 * the safe copy (or backs out), it finishes and they are back in the app they came from.
 */
@AndroidEntryPoint
class ShareReceiverActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val uris = ShareHelper.incomingUris(intent)
        if (uris.isEmpty()) {
            finish()
            return
        }
        // Session id survives rotation (same intent), so analysis isn't restarted.
        val session = savedInstanceState?.getString(KEY_SESSION) ?: "share-${System.nanoTime()}"
        sessionId = session
        setContent {
            ShareSafeTheme {
                AppRoot(start = Screen.Review(session, uris, fromShare = true), onExit = ::finish)
            }
        }
    }

    private var sessionId: String? = null

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(KEY_SESSION, sessionId)
    }

    private companion object {
        const val KEY_SESSION = "session"
    }
}
