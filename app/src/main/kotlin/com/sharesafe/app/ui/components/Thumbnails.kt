package com.sharesafe.app.ui.components

import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.sharesafe.app.data.image.ImageStore
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent

@EntryPoint
@InstallIn(SingletonComponent::class)
interface ImageStoreEntryPoint {
    fun imageStore(): ImageStore
}

/** Small shared cache for history thumbnails (~360 px, hardware bitmaps where possible). */
private val thumbCache = object : LruCache<String, Bitmap>(6 * 1024 * 1024) {
    override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount
}

@Composable
fun rememberImageStore(): ImageStore {
    val context = LocalContext.current.applicationContext
    return remember { EntryPointAccessors.fromApplication(context, ImageStoreEntryPoint::class.java).imageStore() }
}

@Composable
fun rememberThumbnailLoader(): (String) -> Bitmap? {
    val store = rememberImageStore()
    return remember(store) {
        { path: String ->
            thumbCache.get(path) ?: store.decodeThumbnail(path)?.also { thumbCache.put(path, it) }
        }
    }
}

/** A thumbnail already decoded for a list, if any: shown at once while the full image loads. */
fun cachedThumbnail(path: String): Bitmap? = thumbCache.get(path)

fun clearThumbnailCache() = thumbCache.evictAll()
