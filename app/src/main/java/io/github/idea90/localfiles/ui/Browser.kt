package io.github.idea90.localfiles.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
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
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.idea90.localfiles.AppViewModel
import io.github.idea90.localfiles.Screen
import io.github.idea90.localfiles.data.Collection
import io.github.idea90.localfiles.data.Entry
import io.github.idea90.localfiles.data.FileOps
import io.github.idea90.localfiles.data.FileTypes
import io.github.idea90.localfiles.data.Kind
import io.github.idea90.localfiles.data.Names
import io.github.idea90.localfiles.data.SortMode
import io.github.idea90.localfiles.data.Volume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File

// ---------- Home ----------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(vm: AppViewModel) {
    val ctx = LocalContext.current
    val volumes by produceState(emptyList<Volume>(), vm.refresh) {
        value = withContext(Dispatchers.IO) { FileOps.volumes(ctx) }
    }
    val quick by produceState(emptyList<Pair<String, File>>(), vm.refresh) {
        value = withContext(Dispatchers.IO) { FileOps.quickFolders() }
    }
    Scaffold(
        topBar = { TopAppBar(title = { Text("LocalFiles", fontWeight = FontWeight.SemiBold) }) },
        bottomBar = { MiniPlayer(vm) },
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + 16.dp)) {
            item { SectionTitle("Storage") }
            items(volumes, key = { it.dir.path }) { v -> VolumeRow(v) { vm.push(Screen.Folder(v.dir)) } }
            item { SectionTitle("Collections") }
            item {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CollectionTile(Collection.Images, AppIcons.Image, Modifier.weight(1f)) { vm.push(Screen.Category(it)) }
                    CollectionTile(Collection.Videos, AppIcons.Video, Modifier.weight(1f)) { vm.push(Screen.Category(it)) }
                    CollectionTile(Collection.Audio, AppIcons.Music, Modifier.weight(1f)) { vm.push(Screen.Category(it)) }
                    CollectionTile(Collection.Documents, AppIcons.TextFile, Modifier.weight(1f)) { vm.push(Screen.Category(it)) }
                }
            }
            if (quick.isNotEmpty()) {
                item { SectionTitle("Folders") }
                items(quick, key = { it.second.path }) { (label, dir) ->
                    SimpleRow(AppIcons.Folder, label, null) { vm.push(Screen.Folder(dir)) }
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 8.dp),
    )
}

@Composable
private fun VolumeRow(v: Volume, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        KindTile(if (v.removable) AppIcons.SdCard else AppIcons.Phone, folder = true)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(v.name, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(6.dp))
            val used = (v.total - v.free).coerceAtLeast(0)
            LinearProgressIndicator(
                progress = { if (v.total > 0) used.toFloat() / v.total else 0f },
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "${Names.size(v.free)} free of ${Names.size(v.total)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun CollectionTile(c: Collection, icon: ImageVector, modifier: Modifier, onClick: (Collection) -> Unit) {
    Column(
        modifier.clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable { onClick(c) }.padding(vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, Modifier.size(26.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(8.dp))
        Text(c.label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
    }
}

@Composable
private fun SimpleRow(icon: ImageVector, title: String, subtitle: String?, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        KindTile(icon, folder = true)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.Medium)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

// ---------- Folder ----------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FolderScreen(vm: AppViewModel, dir: File) {
    var query by remember { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    val selected = remember { mutableStateListOf<File>() }
    var menu by remember { mutableStateOf(false) }
    var sortMenu by remember { mutableStateOf(false) }
    var selMenu by remember { mutableStateOf(false) }
    var dialog by remember { mutableStateOf<FileDialog?>(null) }

    val entries by produceState<List<Entry>?>(null, dir, vm.refresh, vm.sort, vm.showHidden) {
        value = withContext(Dispatchers.IO) { FileOps.list(dir, vm.showHidden, vm.sort) }
    }
    var results by remember { mutableStateOf<List<Entry>?>(null) }
    var searchBusy by remember { mutableStateOf(false) }
    LaunchedEffect(query, vm.refresh, vm.showHidden) {
        if (query.isBlank()) {
            results = null
            searchBusy = false
            return@LaunchedEffect
        }
        searchBusy = true
        delay(300)
        val found = withContext(Dispatchers.IO) { FileOps.search(dir, query, vm.showHidden) }
        results = FileOps.sorted(found, vm.sort)
        searchBusy = false
    }
    // Drop selections for files that are gone after a change.
    LaunchedEffect(entries) {
        val list = entries ?: return@LaunchedEffect
        selected.retainAll { s -> list.any { it.file == s } || results?.any { it.file == s } == true }
    }

    val shown = if (searching && query.isNotBlank()) results.orEmpty() else entries.orEmpty()
    val selecting = selected.isNotEmpty()

    if (selecting) BackHandlerCompat { selected.clear() }
    else if (searching) BackHandlerCompat {
        searching = false
        query = ""
    }

    Scaffold(
        topBar = {
            when {
                selecting -> TopAppBar(
                    navigationIcon = { IconButton(onClick = { selected.clear() }) { Icon(Icons.Default.Close, "Clear selection") } },
                    title = { Text("${selected.size} selected") },
                    actions = {
                        IconButton(onClick = {
                            val all = shown.map { it.file }
                            if (selected.size == all.size) selected.clear() else {
                                selected.clear()
                                selected.addAll(all)
                            }
                        }) { Icon(AppIcons.SelectAll, "Select all") }
                        IconButton(onClick = { vm.copy(selected.toList()); selected.clear() }) { Icon(AppIcons.Copy, "Copy") }
                        IconButton(onClick = { vm.cut(selected.toList()); selected.clear() }) { Icon(AppIcons.Cut, "Move") }
                        IconButton(onClick = { vm.share(selected.toList()) }) { Icon(Icons.Default.Share, "Share") }
                        Box {
                            IconButton(onClick = { selMenu = true }) { Icon(Icons.Default.MoreVert, "More") }
                            DropdownMenu(selMenu, onDismissRequest = { selMenu = false }) {
                                if (selected.size == 1) {
                                    DropdownMenuItem(text = { Text("Rename") }, onClick = {
                                        selMenu = false
                                        dialog = FileDialog.Rename(selected[0])
                                    })
                                    DropdownMenuItem(text = { Text("Details") }, onClick = {
                                        selMenu = false
                                        dialog = FileDialog.Details(selected[0])
                                    })
                                    if (selected[0].isFile) {
                                        DropdownMenuItem(text = { Text("Open with another app") }, onClick = {
                                            selMenu = false
                                            vm.openWith(selected[0])
                                        })
                                    }
                                }
                                DropdownMenuItem(
                                    text = { Text("Delete") },
                                    leadingIcon = { Icon(Icons.Default.Delete, null) },
                                    onClick = {
                                        selMenu = false
                                        dialog = FileDialog.Delete(selected.toList())
                                    },
                                )
                            }
                        }
                    },
                )
                searching -> {
                    val focus = remember { FocusRequester() }
                    LaunchedEffect(Unit) { focus.requestFocus() }
                    TopAppBar(
                        navigationIcon = {
                            IconButton(onClick = {
                                searching = false
                                query = ""
                            }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Close search") }
                        },
                        title = {
                            TextField(
                                value = query,
                                onValueChange = { query = it },
                                placeholder = { Text("Search in ${dir.name.ifEmpty { "storage" }}") },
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
                            if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Default.Close, "Clear") }
                        },
                    )
                }
                else -> TopAppBar(
                    navigationIcon = { IconButton(onClick = { vm.pop() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                    title = { Text(dir.name.ifEmpty { "Storage" }, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    actions = {
                        IconButton(onClick = { searching = true }) { Icon(Icons.Default.Search, "Search") }
                        Box {
                            IconButton(onClick = { sortMenu = true }) { Icon(AppIcons.Sort, "Sort") }
                            DropdownMenu(sortMenu, onDismissRequest = { sortMenu = false }) {
                                SortMode.entries.forEach { m ->
                                    DropdownMenuItem(
                                        text = { Text(m.label) },
                                        trailingIcon = { if (vm.sort == m) Icon(Icons.Default.Check, null) },
                                        onClick = {
                                            sortMenu = false
                                            vm.setSortMode(m)
                                        },
                                    )
                                }
                            }
                        }
                        Box {
                            IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "More") }
                            DropdownMenu(menu, onDismissRequest = { menu = false }) {
                                DropdownMenuItem(text = { Text("New folder") }, leadingIcon = { Icon(AppIcons.NewFolder, null) }, onClick = {
                                    menu = false
                                    dialog = FileDialog.NewFolder
                                })
                                DropdownMenuItem(text = { Text("New text file") }, leadingIcon = { Icon(AppIcons.TextFile, null) }, onClick = {
                                    menu = false
                                    dialog = FileDialog.NewText
                                })
                                DropdownMenuItem(
                                    text = { Text("Show hidden files") },
                                    trailingIcon = { if (vm.showHidden) Icon(Icons.Default.Check, null) },
                                    onClick = {
                                        menu = false
                                        vm.toggleHidden()
                                    },
                                )
                                DropdownMenuItem(text = { Text("Folder details") }, onClick = {
                                    menu = false
                                    dialog = FileDialog.Details(dir)
                                })
                                DropdownMenuItem(text = { Text("Home") }, leadingIcon = { Icon(Icons.Default.Home, null) }, onClick = {
                                    menu = false
                                    vm.goHome()
                                })
                            }
                        }
                    },
                )
            }
        },
        bottomBar = {
            Column {
                if (vm.clip.isNotEmpty() && !selecting) PasteBar(vm, dir)
                MiniPlayer(vm)
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding())) {
            if (!searching) PathBar(vm, dir)
            if (searching && searchBusy) LinearProgressIndicator(Modifier.fillMaxWidth())
            when {
                entries == null && !searching -> Box(Modifier.fillMaxSize())
                shown.isEmpty() -> EmptyNote(
                    when {
                        searching && query.isBlank() -> "Type to search this folder and all folders inside it"
                        searching && !searchBusy -> "Nothing found"
                        searching -> ""
                        dir.canRead() -> "This folder is empty"
                        else -> "This folder can't be opened"
                    },
                )
                else -> LazyColumn(
                    Modifier.fillMaxSize(),
                    state = if (searching) remember { androidx.compose.foundation.lazy.LazyListState() } else vm.listState("folder:" + dir.path),
                    contentPadding = PaddingValues(bottom = padding.calculateBottomPadding() + 8.dp),
                ) {
                    items(shown, key = { it.file.path }) { e ->
                        val isSel = e.file in selected
                        EntryRow(
                            e = e,
                            selected = isSel,
                            location = if (searching) e.file.parentFile?.let { p -> relativeLabel(vm, p) } else null,
                            onClick = {
                                when {
                                    selecting -> if (isSel) selected.remove(e.file) else selected.add(e.file)
                                    e.kind == Kind.Other -> dialog = FileDialog.OpenOther(e.file)
                                    else -> vm.open(e, shown)
                                }
                            },
                            onLongClick = { if (isSel) selected.remove(e.file) else selected.add(e.file) },
                        )
                    }
                }
            }
        }
    }

    FileDialogs(vm, dir, dialog, onDone = { done ->
        dialog = null
        if (done) selected.clear()
    })
}

@Composable
private fun BackHandlerCompat(onBack: () -> Unit) = androidx.activity.compose.BackHandler(onBack = onBack)

private fun relativeLabel(vm: AppViewModel, dir: File): String = dir.path

@Composable
private fun PathBar(vm: AppViewModel, dir: File) {
    val ctx = LocalContext.current
    val volumes = remember { FileOps.volumes(ctx) }
    val root = volumes.firstOrNull { dir.path == it.dir.path || dir.path.startsWith(it.dir.path.trimEnd('/') + "/") }
    val parts = ArrayList<Pair<String, File>>()
    if (root != null) {
        parts += root.name to root.dir
        val rest = dir.path.removePrefix(root.dir.path).trim('/')
        var cur = root.dir
        if (rest.isNotEmpty()) rest.split('/').forEach { seg ->
            cur = File(cur, seg)
            parts += seg to cur
        }
    } else {
        var cur: File? = dir
        val chain = ArrayList<File>()
        while (cur != null) {
            chain += cur
            cur = cur.parentFile
        }
        chain.reversed().forEach { parts += (it.name.ifEmpty { "/" }) to it }
    }
    val scroll = rememberScrollState()
    LaunchedEffect(dir) { scroll.scrollTo(scroll.maxValue) }
    LaunchedEffect(scroll.maxValue) { scroll.scrollTo(scroll.maxValue) }
    Row(
        Modifier.fillMaxWidth().horizontalScroll(scroll).padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        parts.forEachIndexed { i, (label, f) ->
            if (i > 0) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.outline)
            val last = i == parts.lastIndex
            Text(
                label,
                style = MaterialTheme.typography.labelLarge,
                color = if (last) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                modifier = Modifier.clip(RoundedCornerShape(8.dp))
                    .clickable(enabled = !last) { vm.jumpTo(f) }
                    .padding(horizontal = 6.dp, vertical = 6.dp),
            )
        }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
}

@Composable
private fun PasteBar(vm: AppViewModel, dir: File) {
    val n = vm.clip.size
    Surface(color = MaterialTheme.colorScheme.primaryContainer) {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "$n ${if (n == 1) "item" else "items"} to ${if (vm.clipCut) "move" else "copy"}",
                modifier = Modifier.weight(1f),
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            TextButton(onClick = { vm.clearClip() }) { Text("Cancel") }
            TextButton(onClick = { vm.paste(dir) }, enabled = dir.canWrite()) {
                Text(if (vm.clipCut) "Move here" else "Paste here", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun EmptyNote(text: String) {
    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
    }
}

// ---------- Collections ----------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoryScreen(vm: AppViewModel, c: Collection) {
    val ctx = LocalContext.current
    val entries by produceState<List<Entry>?>(null, c, vm.refresh) {
        value = withContext(Dispatchers.IO) { FileOps.collection(ctx, c) }
    }
    var dialog by remember { mutableStateOf<FileDialog?>(null) }
    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = { vm.pop() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                title = { Text(c.label) },
            )
        },
        bottomBar = { MiniPlayer(vm) },
    ) { padding ->
        val list = entries
        Column(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding())) {
            when {
                list == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
                list.isEmpty() -> EmptyNote("No ${c.label.lowercase()} found on this phone")
                else -> {
                    Text(
                        "${list.size} files. Hold one to open its folder.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                    )
                    LazyColumn(
                        Modifier.fillMaxSize(),
                        state = vm.listState("collection:" + c.name),
                        contentPadding = PaddingValues(bottom = padding.calculateBottomPadding() + 8.dp),
                    ) {
                        items(list, key = { it.file.path }) { e ->
                            EntryRow(
                                e = e,
                                selected = false,
                                location = e.file.parentFile?.name,
                                onClick = {
                                    if (e.kind == Kind.Other || e.kind == Kind.Pdf) {
                                        if (e.kind == Kind.Pdf) vm.openWith(e.file) else dialog = FileDialog.OpenOther(e.file)
                                    } else {
                                        vm.open(e, list)
                                    }
                                },
                                onLongClick = { e.file.parentFile?.let { vm.push(Screen.Folder(it)) } },
                            )
                        }
                    }
                }
            }
        }
    }
    FileDialogs(vm, null, dialog, onDone = { dialog = null })
}

// ---------- Rows and tiles ----------

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun EntryRow(e: Entry, selected: Boolean, location: String?, onClick: () -> Unit, onLongClick: () -> Unit) {
    val bg = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
    Row(
        Modifier.fillMaxWidth().background(bg).combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(contentAlignment = Alignment.Center) {
            FileThumb(e)
            if (selected) {
                Box(
                    Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Default.Check, null, tint = MaterialTheme.colorScheme.onPrimary) }
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(e.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
            val info = if (e.isDir) {
                "${e.children} ${if (e.children == 1) "item" else "items"}"
            } else {
                "${Names.size(e.size)}  ·  ${Names.date(e.modified)}"
            }
            Text(
                if (location != null) "$location  ·  $info" else info,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun FileThumb(e: Entry) {
    val px = with(LocalDensity.current) { 88.dp.roundToPx() }
    val thumb by rememberThumb(e.file, e.kind, px)
    val t = thumb
    if (t != null) {
        Box(Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
            Image(t, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            if (e.kind == Kind.Video) {
                Box(
                    Modifier.align(Alignment.Center).size(20.dp).clip(RoundedCornerShape(10.dp)).background(Color(0x99000000)),
                    contentAlignment = Alignment.Center,
                ) { Icon(AppIcons.Play, null, Modifier.size(14.dp), tint = Color.White) }
            }
        }
    } else {
        KindTile(iconFor(e.kind), folder = e.isDir)
    }
}

@Composable
fun KindTile(icon: ImageVector, folder: Boolean) {
    val bg = if (folder) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.secondaryContainer
    val fg = if (folder) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSecondaryContainer
    Box(Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)).background(bg), contentAlignment = Alignment.Center) {
        Icon(icon, null, Modifier.size(24.dp), tint = fg)
    }
}

fun iconFor(k: Kind): ImageVector = when (k) {
    Kind.Folder -> AppIcons.Folder
    Kind.Image -> AppIcons.Image
    Kind.Video -> AppIcons.Video
    Kind.Audio -> AppIcons.Music
    Kind.Text -> AppIcons.TextFile
    Kind.Pdf -> AppIcons.Pdf
    Kind.Archive -> AppIcons.Archive
    else -> AppIcons.File
}

// ---------- Dialogs ----------

sealed interface FileDialog {
    data object NewFolder : FileDialog
    data object NewText : FileDialog
    data class Rename(val file: File) : FileDialog
    data class Delete(val files: List<File>) : FileDialog
    data class Details(val file: File) : FileDialog
    data class OpenOther(val file: File) : FileDialog
}

/** Shows [d]. [onDone] gets true when the action went ahead (so a selection can be cleared). */
@Composable
fun FileDialogs(vm: AppViewModel, dir: File?, d: FileDialog?, onDone: (Boolean) -> Unit) {
    when (d) {
        null -> Unit
        FileDialog.NewFolder -> NameDialog("New folder", "", "Create", { onDone(false) }) {
            if (dir != null) vm.newFolder(dir, it)
            onDone(true)
        }
        FileDialog.NewText -> NameDialog("New text file", "Note.txt", "Create", { onDone(false) }) { name ->
            if (dir != null) vm.newTextFile(dir, Names.freeName(dir, name))
            onDone(true)
        }
        is FileDialog.Rename -> NameDialog("Rename", d.file.name, "Rename", { onDone(false) }) {
            vm.rename(d.file, it)
            onDone(true)
        }
        is FileDialog.Delete -> {
            val n = d.files.size
            AlertDialog(
                onDismissRequest = { onDone(false) },
                title = { Text(if (n == 1) "Delete ${d.files[0].name}?" else "Delete $n items?") },
                text = {
                    Text(
                        if (d.files.any { it.isDirectory }) "Folders are deleted with everything inside. This can't be undone."
                        else "This can't be undone.",
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        vm.delete(d.files)
                        onDone(true)
                    }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                },
                dismissButton = { TextButton(onClick = { onDone(false) }) { Text("Cancel") } },
            )
        }
        is FileDialog.Details -> {
            val f = d.file
            val size by produceState<Long?>(null, f) { value = withContext(Dispatchers.IO) { FileOps.dirSize(f) } }
            AlertDialog(
                onDismissRequest = { onDone(false) },
                title = { Text(f.name.ifEmpty { "Storage" }, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        DetailLine("Where", f.parent ?: "/")
                        DetailLine("Type", if (f.isDirectory) "Folder" else FileTypes.mimeOf(f.name))
                        DetailLine("Size", size?.let { Names.size(it) } ?: "Counting…")
                        if (f.isDirectory) DetailLine("Items", "${f.list()?.size ?: 0}")
                        DetailLine("Changed", Names.date(f.lastModified()))
                    }
                },
                confirmButton = { TextButton(onClick = { onDone(false) }) { Text("Close") } },
            )
        }
        is FileDialog.OpenOther -> AlertDialog(
            onDismissRequest = { onDone(false) },
            title = { Text(d.file.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
            text = { Text("LocalFiles doesn't know this kind of file. You can try it as text or pick another app.") },
            confirmButton = {
                TextButton(onClick = {
                    vm.openWith(d.file)
                    onDone(false)
                }) { Text("Other app") }
            },
            dismissButton = {
                TextButton(onClick = {
                    vm.openAsText(d.file)
                    onDone(false)
                }) { Text("Open as text") }
            },
        )
    }
}

@Composable
private fun DetailLine(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}
