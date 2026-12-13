package io.github.idea90.localfiles.ui

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import io.github.idea90.localfiles.AppViewModel
import io.github.idea90.localfiles.Media
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Draws PDF pages with Android's own PDF renderer. One page at a time, as the renderer requires. */
private class PdfDoc(val fd: ParcelFileDescriptor) {
    private val renderer = PdfRenderer(fd)
    private val lock = Mutex()
    val count: Int = renderer.pageCount
    /** Width over height for each page, read once so the list can lay out before pages are drawn. */
    val ratios: FloatArray = FloatArray(count) { i ->
        renderer.openPage(i).use { p -> if (p.height > 0) p.width.toFloat() / p.height else 0.707f }
    }
    private val cache = object : LruCache<Int, Bitmap>(64 * 1024 * 1024) {
        override fun sizeOf(key: Int, value: Bitmap) = value.byteCount
    }
    @Volatile private var closed = false

    suspend fun page(i: Int, width: Int): Bitmap? {
        cache.get(i)?.let { if (it.width >= width) return it }
        return lock.withLock {
            if (closed) return@withLock null
            withContext(Dispatchers.IO) {
                renderer.openPage(i).use { p ->
                    val h = (width / ratios[i]).toInt().coerceAtLeast(1)
                    val bmp = Bitmap.createBitmap(width, h, Bitmap.Config.ARGB_8888)
                    bmp.eraseColor(android.graphics.Color.WHITE)
                    p.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    cache.put(i, bmp)
                    bmp
                }
            }
        }
    }

    suspend fun close() {
        lock.withLock {
            closed = true
            runCatching { renderer.close() }
            runCatching { fd.close() }
            cache.evictAll()
        }
    }
}

private class PdfOpened(val doc: PdfDoc?, val error: String?)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PdfViewer(vm: AppViewModel, m: Media) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val opened by produceState<PdfOpened?>(null, m.uri) {
        value = withContext(Dispatchers.IO) {
            try {
                val fd = if (m.file != null) {
                    ParcelFileDescriptor.open(m.file, ParcelFileDescriptor.MODE_READ_ONLY)
                } else {
                    ctx.contentResolver.openFileDescriptor(m.uri, "r") ?: throw IllegalStateException("Couldn't open the file")
                }
                PdfOpened(PdfDoc(fd), null)
            } catch (e: SecurityException) {
                PdfOpened(null, "This PDF has a password, which LocalFiles can't open yet.")
            } catch (e: Exception) {
                PdfOpened(null, "This PDF couldn't be opened. It may be damaged.")
            }
        }
    }
    DisposableEffect(opened) {
        val doc = opened?.doc
        onDispose { if (doc != null) CoroutineScope(Dispatchers.IO).launch { doc.close() } }
    }

    val list = rememberLazyListState()
    var menu by remember { mutableStateOf(false) }
    var askPage by remember { mutableStateOf(false) }
    var scale by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    val doc = opened?.doc

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = { vm.pop() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                title = {
                    Column {
                        Text(m.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (doc != null) {
                            Text(
                                "Page ${(list.firstVisibleItemIndex + 1).coerceAtMost(doc.count)} of ${doc.count}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
                actions = {
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "More") }
                        DropdownMenu(menu, onDismissRequest = { menu = false }) {
                            if (doc != null && doc.count > 1) {
                                DropdownMenuItem(text = { Text("Go to page") }, onClick = {
                                    menu = false
                                    askPage = true
                                })
                            }
                            DropdownMenuItem(text = { Text("Share") }, onClick = {
                                menu = false
                                vm.shareMedia(m)
                            })
                            if (m.file != null) {
                                DropdownMenuItem(text = { Text("Open with another app") }, onClick = {
                                    menu = false
                                    vm.openWith(m.file)
                                })
                            }
                        }
                    }
                },
            )
        },
    ) { padding ->
        val o = opened
        Box(
            Modifier.fillMaxSize().padding(padding).background(MaterialTheme.colorScheme.surfaceContainer).clipToBounds(),
            contentAlignment = Alignment.Center,
        ) {
            when {
                o == null -> CircularProgressIndicator()
                o.doc == null -> Column(Modifier.padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(o.error ?: "Couldn't open this PDF", style = MaterialTheme.typography.titleMedium)
                    if (m.file != null) {
                        OutlinedButton(onClick = { vm.openWith(m.file) }, modifier = Modifier.padding(top = 16.dp)) { Text("Open with another app") }
                    }
                }
                else -> BoxWithConstraints(
                    Modifier.fillMaxSize()
                        .pointerInput(Unit) {
                            // Two fingers zoom. When zoomed in, any drag also moves the page sideways.
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false)
                                do {
                                    val event = awaitPointerEvent()
                                    val pressed = event.changes.count { it.pressed }
                                    if (pressed >= 2) {
                                        val zoom = event.calculateZoom()
                                        scale = (scale * zoom).coerceIn(1f, 5f)
                                        event.changes.forEach { it.consume() }
                                    }
                                    if (scale > 1f) {
                                        val maxX = (size.width * (scale - 1f)) / 2f
                                        offsetX = (offsetX + event.calculatePan().x).coerceIn(-maxX, maxX)
                                    } else {
                                        offsetX = 0f
                                    }
                                } while (event.changes.any { it.pressed })
                            }
                        }
                        .pointerInput(Unit) {
                            detectTapGestures(onDoubleTap = {
                                scale = if (scale > 1f) 1f else 2.5f
                                offsetX = 0f
                            })
                        },
                ) {
                    val density = LocalDensity.current
                    val widthPx = with(density) { maxWidth.toPx() }.toInt()
                    // Draw sharper than the screen so zooming in still reads well.
                    val renderWidth = (widthPx * 2).coerceIn(600, 2400)
                    LazyColumn(
                        Modifier.fillMaxSize().graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationX = offsetX
                        },
                        state = list,
                        contentPadding = PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(o.doc.count, key = { it }) { i ->
                            val bmp by produceState<Bitmap?>(null, i, renderWidth) { value = o.doc.page(i, renderWidth) }
                            Box(
                                Modifier.fillMaxWidth().aspectRatio(o.doc.ratios[i]).clip(RoundedCornerShape(4.dp)).background(Color.White),
                                contentAlignment = Alignment.Center,
                            ) {
                                val b = bmp
                                if (b == null) {
                                    Text("${i + 1}", color = Color.Gray)
                                } else {
                                    Image(b.asImageBitmap(), "Page ${i + 1}", Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (askPage && doc != null) {
        var text by remember { mutableStateOf("") }
        val n = text.toIntOrNull()
        AlertDialog(
            onDismissRequest = { askPage = false },
            title = { Text("Go to page") },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { v -> text = v.filter { it.isDigit() }.take(6) },
                    singleLine = true,
                    placeholder = { Text("1 to ${doc.count}") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
            },
            confirmButton = {
                TextButton(enabled = n != null && n in 1..doc.count, onClick = {
                    askPage = false
                    scope.launch { list.scrollToItem((n ?: 1) - 1) }
                }) { Text("Go") }
            },
            dismissButton = { TextButton(onClick = { askPage = false }) { Text("Cancel") } },
        )
    }
}
