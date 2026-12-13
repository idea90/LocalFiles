package io.github.idea90.localfiles.ui

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.idea90.localfiles.AppViewModel
import io.github.idea90.localfiles.Media
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction

private const val EDIT_LIMIT = 1_000_000L

private class Opened(val text: String, val readOnly: Boolean, val note: String?, val crlf: Boolean)

private fun load(ctx: Context, m: Media): Opened {
    val size = m.file?.length() ?: -1L
    val tooBig = size > EDIT_LIMIT
    val bytes = ctx.contentResolver.openInputStream(m.uri)?.use { input ->
        if (tooBig) {
            val buf = ByteArray(EDIT_LIMIT.toInt())
            var n = 0
            while (n < buf.size) {
                val r = input.read(buf, n, buf.size - n)
                if (r < 0) break
                n += r
            }
            buf.copyOf(n)
        } else {
            input.readBytes()
        }
    } ?: throw IllegalStateException("Couldn't open the file")
    val binary = bytes.take(8000).any { it == 0.toByte() } && !(bytes.size > 1 && (bytes[0] == 0xFF.toByte() || bytes[0] == 0xFE.toByte()))
    var text = decode(bytes)
    val crlf = text.contains("\r\n")
    if (crlf) text = text.replace("\r\n", "\n")
    val note = when {
        tooBig -> "Big file: showing the first 1 MB, read only."
        binary -> "This doesn't look like a text file, so it opens read only."
        else -> null
    }
    return Opened(text, readOnly = tooBig || binary || (m.file != null && !m.file.canWrite()), note = note, crlf = crlf)
}

private fun decode(bytes: ByteArray): String {
    if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) {
        return String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
    }
    if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) return String(bytes, Charsets.UTF_16LE).drop(1)
    if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) return String(bytes, Charsets.UTF_16BE).drop(1)
    return try {
        Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(bytes)).toString()
    } catch (e: CharacterCodingException) {
        // Not UTF-8: fall back to Windows Latin so nothing is lost when reading.
        String(bytes, charset("windows-1252"))
    }
}

private fun save(ctx: Context, m: Media, text: String, crlf: Boolean) {
    val out = if (crlf) text.replace("\n", "\r\n") else text
    val bytes = out.toByteArray(Charsets.UTF_8)
    if (m.file != null) {
        m.file.writeBytes(bytes)
    } else {
        (ctx.contentResolver.openOutputStream(m.uri, "wt") ?: throw IllegalStateException("Couldn't save")).use { it.write(bytes) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TextEditor(vm: AppViewModel, m: Media) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var opened by remember { mutableStateOf<Opened?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var value by remember { mutableStateOf(TextFieldValue("")) }
    var dirty by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var askLeave by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var finding by remember { mutableStateOf(false) }
    var find by remember { mutableStateOf("") }
    var wrap by remember { mutableStateOf(vm.prefs.wrap) }
    var mono by remember { mutableStateOf(vm.prefs.mono) }
    var textSize by remember { mutableIntStateOf(vm.prefs.textSize) }

    val undo = remember { ArrayDeque<TextFieldValue>() }
    val redo = remember { ArrayDeque<TextFieldValue>() }
    var history by remember { mutableIntStateOf(0) }
    var lastPush by remember { mutableStateOf(0L) }
    val editorFocus = remember { FocusRequester() }

    LaunchedEffect(m.uri) {
        try {
            val o = withContext(Dispatchers.IO) { load(ctx, m) }
            opened = o
            value = TextFieldValue(o.text)
        } catch (e: Exception) {
            error = e.message ?: "Couldn't open the file"
        }
    }

    val readOnly = opened?.readOnly ?: true

    fun doSave(after: () -> Unit = {}) {
        val o = opened ?: return
        if (saving) return
        saving = true
        val text = value.text
        scope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { save(ctx, m, text, o.crlf) } }
            saving = false
            result.onSuccess {
                vm.afterSave(m) { ok ->
                    if (ok) {
                        if (value.text == text) dirty = false
                        vm.toast("Saved")
                        vm.reload()
                        after()
                    }
                }
            }.onFailure { vm.toast("Couldn't save: ${it.message}") }
        }
    }

    fun findNext(forward: Boolean) {
        val q = find
        if (q.isEmpty()) return
        val t = value.text
        val idx = if (forward) {
            t.indexOf(q, value.selection.max, ignoreCase = true).takeIf { it >= 0 } ?: t.indexOf(q, 0, ignoreCase = true)
        } else {
            t.lastIndexOf(q, (value.selection.min - 1).coerceAtLeast(0), ignoreCase = true).takeIf { it >= 0 && it < value.selection.min }
                ?: t.lastIndexOf(q, t.length, ignoreCase = true)
        }
        if (idx < 0) {
            vm.toast("Not found")
            return
        }
        value = value.copy(selection = TextRange(idx, idx + q.length))
        runCatching { editorFocus.requestFocus() }
    }

    BackHandler(enabled = finding || dirty) {
        if (finding) finding = false else askLeave = true
    }

    Scaffold(
        topBar = {
            if (finding) {
                val focus = remember { FocusRequester() }
                LaunchedEffect(Unit) { focus.requestFocus() }
                TopAppBar(
                    navigationIcon = { IconButton(onClick = { finding = false }) { Icon(Icons.Default.Close, "Close find") } },
                    title = {
                        TextField(
                            value = find,
                            onValueChange = { find = it },
                            placeholder = { Text("Find") },
                            singleLine = true,
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = Color.Transparent,
                                unfocusedContainerColor = Color.Transparent,
                                focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent,
                            ),
                            modifier = Modifier.fillMaxWidth().focusRequester(focus),
                        )
                    },
                    actions = {
                        val count = remember(find, value.text) {
                            if (find.isEmpty()) 0 else Regex(Regex.escape(find), RegexOption.IGNORE_CASE).findAll(value.text).take(9999).count()
                        }
                        if (find.isNotEmpty()) Text("$count", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(end = 4.dp))
                        IconButton(onClick = { findNext(false) }) { Icon(Icons.Default.KeyboardArrowUp, "Previous match") }
                        IconButton(onClick = { findNext(true) }) { Icon(Icons.Default.KeyboardArrowDown, "Next match") }
                    },
                )
            } else {
                TopAppBar(
                    navigationIcon = {
                        IconButton(onClick = { if (dirty) askLeave = true else vm.pop() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back")
                        }
                    },
                    title = {
                        Column {
                            Text(m.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                when {
                                    opened == null -> ""
                                    readOnly -> "Read only"
                                    dirty -> "Not saved"
                                    else -> "Saved"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
                    actions = {
                        if (!readOnly) {
                            IconButton(enabled = history >= 0 && undo.isNotEmpty(), onClick = {
                                redo.addLast(value)
                                value = undo.removeLast()
                                dirty = true
                                history++
                            }) { Icon(AppIcons.Undo, "Undo") }
                            IconButton(enabled = history >= 0 && redo.isNotEmpty(), onClick = {
                                undo.addLast(value)
                                value = redo.removeLast()
                                dirty = true
                                history++
                            }) { Icon(AppIcons.Redo, "Redo") }
                            IconButton(enabled = dirty && !saving, onClick = { doSave() }) { Icon(AppIcons.Save, "Save") }
                        }
                        IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "More") }
                        DropdownMenu(menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(text = { Text("Find") }, leadingIcon = { Icon(Icons.Default.Search, null) }, onClick = {
                                menu = false
                                finding = true
                            })
                            DropdownMenuItem(
                                text = { Text("Wrap long lines") },
                                trailingIcon = { if (wrap) Icon(Icons.Default.Check, null) },
                                onClick = {
                                    wrap = !wrap
                                    vm.prefs.wrap = wrap
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Code font") },
                                trailingIcon = { if (mono) Icon(Icons.Default.Check, null) },
                                onClick = {
                                    mono = !mono
                                    vm.prefs.mono = mono
                                },
                            )
                            DropdownMenuItem(text = { Text("Bigger text") }, onClick = {
                                textSize = (textSize + 2).coerceAtMost(32)
                                vm.prefs.textSize = textSize
                            })
                            DropdownMenuItem(text = { Text("Smaller text") }, onClick = {
                                textSize = (textSize - 2).coerceAtLeast(10)
                                vm.prefs.textSize = textSize
                            })
                            if (m.file != null) {
                                DropdownMenuItem(text = { Text("Share") }, onClick = {
                                    menu = false
                                    vm.share(listOf(m.file))
                                })
                            }
                        }
                    },
                )
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding()).imePadding()) {
            val o = opened
            when {
                error != null -> Text(error ?: "", Modifier.padding(24.dp), color = MaterialTheme.colorScheme.error)
                o == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
                else -> {
                    if (o.note != null) {
                        Surface(color = MaterialTheme.colorScheme.secondaryContainer) {
                            Text(
                                o.note,
                                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                    val style = TextStyle(
                        color = MaterialTheme.colorScheme.onBackground,
                        fontSize = textSize.sp,
                        lineHeight = (textSize * 1.45f).sp,
                        fontFamily = if (mono) FontFamily.Monospace else FontFamily.Default,
                    )
                    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                        val viewport = maxWidth
                        val hScroll = rememberScrollState()
                        val base = if (wrap) Modifier.fillMaxSize() else Modifier.horizontalScroll(hScroll).widthIn(min = viewport)
                        BasicTextField(
                            value = value,
                            onValueChange = { nv ->
                                if (nv.text != value.text) {
                                    val now = System.currentTimeMillis()
                                    if (undo.isEmpty() || now - lastPush > 800) {
                                        undo.addLast(value)
                                        if (undo.size > 200) undo.removeFirst()
                                        lastPush = now
                                    }
                                    redo.clear()
                                    dirty = true
                                    history++
                                }
                                value = nv
                            },
                            readOnly = o.readOnly,
                            textStyle = style,
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            modifier = base.focusRequester(editorFocus).padding(horizontal = 16.dp, vertical = 12.dp),
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                    val pos = value.selection.start.coerceIn(0, value.text.length)
                    val (line, col) = remember(value.text, pos) {
                        val t = value.text
                        var n = 1
                        for (i in 0 until pos) if (t[i] == '\n') n++
                        n to (pos - (t.lastIndexOf('\n', pos - 1) + 1) + 1)
                    }
                    Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer).navigationBarsPadding().padding(horizontal = 16.dp, vertical = 4.dp)) {
                        Text(
                            "Line $line, column $col  ·  ${value.text.length} characters",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }

    if (askLeave) {
        AlertDialog(
            onDismissRequest = { askLeave = false },
            title = { Text("Save changes?") },
            text = { Text("${m.name} has changes that aren't saved.") },
            confirmButton = {
                TextButton(onClick = {
                    askLeave = false
                    doSave { vm.pop() }
                }) { Text("Save") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        askLeave = false
                        dirty = false
                        vm.pop()
                    }) { Text("Don't save") }
                    TextButton(onClick = { askLeave = false }) { Text("Cancel") }
                }
            },
        )
    }
}
