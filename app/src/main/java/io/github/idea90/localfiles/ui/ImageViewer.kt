package io.github.idea90.localfiles.ui

import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.widget.ImageView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import io.github.idea90.localfiles.AppViewModel
import io.github.idea90.localfiles.Media
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val MAX_SIDE = 2560

@Composable
fun ImageViewer(vm: AppViewModel, items: List<Media>, start: Int) {
    val pager = rememberPagerState(initialPage = start.coerceIn(0, (items.size - 1).coerceAtLeast(0))) { items.size }
    var chrome by remember { mutableStateOf(true) }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        HorizontalPager(pager, Modifier.fillMaxSize(), beyondViewportPageCount = 1, key = { items[it].uri.toString() }) { page ->
            ZoomableImage(items[page], onTap = { chrome = !chrome })
        }
        if (chrome && items.isNotEmpty()) {
            val m = items[pager.currentPage.coerceIn(0, items.lastIndex)]
            Row(
                Modifier.fillMaxWidth().background(Color(0x88000000)).statusBarsPadding().padding(horizontal = 4.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { vm.pop() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Color.White) }
                Column(Modifier.weight(1f)) {
                    Text(m.name, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (items.size > 1) {
                        Text("${pager.currentPage + 1} of ${items.size}", color = Color(0xCCFFFFFF), style = MaterialTheme.typography.bodySmall)
                    }
                }
                IconButton(onClick = { vm.shareMedia(m) }) { Icon(Icons.Default.Share, "Share", tint = Color.White) }
                if (m.file != null) {
                    IconButton(onClick = { vm.openWith(m.file) }) { Icon(AppIcons.OpenWith, "Open with another app", tint = Color.White) }
                }
            }
        }
    }
}

private sealed interface Loaded {
    data object Loading : Loaded
    data object Failed : Loaded
    data class Ready(val drawable: Drawable) : Loaded
}

@Composable
private fun ZoomableImage(m: Media, onTap: () -> Unit) {
    val ctx = LocalContext.current
    val state by produceState<Loaded>(Loaded.Loading, m.uri) {
        value = withContext(Dispatchers.IO) {
            try {
                val src = ImageDecoder.createSource(ctx.contentResolver, m.uri)
                val d = ImageDecoder.decodeDrawable(src) { decoder, info, _ ->
                    val w = info.size.width
                    val h = info.size.height
                    var sample = 1
                    while (w / sample > MAX_SIDE || h / sample > MAX_SIDE) sample *= 2
                    if (sample > 1) decoder.setTargetSampleSize(sample)
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                }
                Loaded.Ready(d)
            } catch (e: Exception) {
                Loaded.Failed
            } catch (e: OutOfMemoryError) {
                Loaded.Failed
            }
        }
    }

    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var size by remember { mutableStateOf(IntSize.Zero) }

    fun clamp(o: Offset, s: Float): Offset {
        val maxX = (size.width * (s - 1f)) / 2f
        val maxY = (size.height * (s - 1f)) / 2f
        return Offset(o.x.coerceIn(-maxX, maxX), o.y.coerceIn(-maxY, maxY))
    }

    Box(
        Modifier.fillMaxSize()
            .onSizeChanged { size = it }
            .pointerInput(m.uri) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val fingers = event.changes.count { it.pressed }
                        if (fingers > 1 || scale > 1.01f) {
                            val newScale = (scale * event.calculateZoom()).coerceIn(1f, 8f)
                            offset = clamp(offset + event.calculatePan(), newScale)
                            scale = newScale
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                    if (scale < 1.01f) {
                        scale = 1f
                        offset = Offset.Zero
                    }
                }
            }
            .pointerInput(m.uri) {
                detectTapGestures(
                    onTap = { onTap() },
                    onDoubleTap = { tap ->
                        if (scale > 1.01f) {
                            scale = 1f
                            offset = Offset.Zero
                        } else {
                            val s = 2.5f
                            val center = Offset(size.width / 2f, size.height / 2f)
                            scale = s
                            offset = clamp((center - tap) * (s - 1f), s)
                        }
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        val layer = Modifier.fillMaxSize().graphicsLayer {
            scaleX = scale
            scaleY = scale
            translationX = offset.x
            translationY = offset.y
        }
        when (val s = state) {
            Loaded.Loading -> CircularProgressIndicator(color = Color.White)
            Loaded.Failed -> Text("This picture can't be shown", color = Color.White)
            is Loaded.Ready -> {
                val d = s.drawable
                if (d is AnimatedImageDrawable) {
                    DisposableEffect(d) {
                        d.start()
                        onDispose { d.stop() }
                    }
                    AndroidView(
                        factory = { c -> ImageView(c).apply { scaleType = ImageView.ScaleType.FIT_CENTER } },
                        update = { it.setImageDrawable(d) },
                        modifier = layer,
                    )
                } else if (d is BitmapDrawable && d.bitmap != null) {
                    val bmp = remember(d) { d.bitmap.asImageBitmap() }
                    Image(bmp, null, layer, contentScale = ContentScale.Fit)
                } else {
                    AndroidView(
                        factory = { c -> ImageView(c).apply { scaleType = ImageView.ScaleType.FIT_CENTER } },
                        update = { it.setImageDrawable(d) },
                        modifier = layer,
                    )
                }
            }
        }
    }
}
