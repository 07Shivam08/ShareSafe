package com.sharesafe.app

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.sharesafe.app.data.share.ShareHelper
import com.sharesafe.app.ui.navigation.AppRoot
import com.sharesafe.app.ui.navigation.Screen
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
        // Debug builds accept our own FileProvider links so the adb test harness can inject images.
        val uris = ShareHelper.incomingUris(intent, ownAuthority = "$packageName.fileprovider", allowOwn = BuildConfig.DEBUG)
        if (uris.isEmpty()) {
            Toast.makeText(this, R.string.share_nothing_to_open, Toast.LENGTH_SHORT).show()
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
