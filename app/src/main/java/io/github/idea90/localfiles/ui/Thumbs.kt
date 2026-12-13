package io.github.idea90.localfiles.ui

import android.graphics.Bitmap
import android.media.ThumbnailUtils
import android.util.LruCache
import android.util.Size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import io.github.idea90.localfiles.data.Kind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Collections

/** Small previews for the file list, made on the phone and kept in memory. */
object Thumbs {
    private val cache = object : LruCache<String, Bitmap>((Runtime.getRuntime().maxMemory() / 8).toInt()) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }
    private val failed: MutableSet<String> = Collections.synchronizedSet(HashSet())

    @OptIn(ExperimentalCoroutinesApi::class)
    private val io = Dispatchers.IO.limitedParallelism(4)

    private fun key(f: File) = "${f.path}:${f.lastModified()}"

    fun cached(f: File): Bitmap? = cache.get(key(f))

    suspend fun load(f: File, kind: Kind, px: Int): Bitmap? {
        val k = key(f)
        cache.get(k)?.let { return it }
        if (k in failed) return null
        return withContext(io) {
            val size = Size(px, px)
            val bmp = try {
                when (kind) {
                    Kind.Image -> ThumbnailUtils.createImageThumbnail(f, size, null)
                    Kind.Video -> ThumbnailUtils.createVideoThumbnail(f, size, null)
                    Kind.Audio -> ThumbnailUtils.createAudioThumbnail(f, size, null)
                    else -> null
                }
            } catch (e: Exception) {
                null
            }
            if (bmp == null) failed += k else cache.put(k, bmp)
            bmp
        }
    }
}

@Composable
fun rememberThumb(f: File, kind: Kind, px: Int): State<ImageBitmap?> =
    produceState(Thumbs.cached(f)?.asImageBitmap(), f, f.lastModified()) {
        if (value == null && (kind == Kind.Image || kind == Kind.Video || kind == Kind.Audio)) {
            value = Thumbs.load(f, kind, px)?.asImageBitmap()
        }
    }
