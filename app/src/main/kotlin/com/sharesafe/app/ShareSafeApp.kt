package com.sharesafe.app

import android.app.Application
import android.content.ComponentCallbacks2
import com.sharesafe.app.data.image.ImageStore
import com.sharesafe.app.data.ml.MlEngines
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class ShareSafeApp : Application() {

    @Inject lateinit var mlEngines: MlEngines
    @Inject lateinit var imageStore: ImageStore

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        // Leftovers from a session that was killed: originals must never linger.
        appScope.launch { imageStore.cleanStaleFiles() }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        // App went to the background, or the phone is short on memory: drop the ML models
        // (tens of MB of native buffers). They reload in ~100 ms the next time they are needed.
        @Suppress("DEPRECATION")
        if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN ||
            level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW ||
            level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL
        ) {
            mlEngines.releaseAll()
        }
    }
}
