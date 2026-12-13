package io.github.idea90.localfiles.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.unit.Dp
import android.os.Environment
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

private val Brand = Color(0xFF145C52)
private val BrandMint = Color(0xFF9FE2CF)
private val BrandPale = Color(0xFFCDEBE2)

@Composable
fun HomeScreen(vm: AppViewModel) {
    val ctx = LocalContext.current
    val volumes by produceState(emptyList<Volume>(), vm.refresh) {
        value = withContext(Dispatchers.IO) { FileOps.volumes(ctx) }
    }
    val recent by produceState(emptyList<Entry>(), vm.refresh) {
        value = withContext(Dispatchers.IO) { runCatching { FileOps.collection(ctx, Collection.Recent, 5) }.getOrDefault(emptyList()) }
    }
    var menu by remember { mutableStateOf(false) }
    val root = remember { Environment.getExternalStorageDirectory() }
    Scaffold(
        bottomBar = {
            Column {
                MiniPlayer(vm)
                BottomNav(vm)
            }
        },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().statusBarsPadding(),
            state = vm.listState("home"),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = padding.calculateBottomPadding() + 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("LocalFiles", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "More") }
                        DropdownMenu(menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(
                                text = { Text("Show hidden files") },
                                trailingIcon = { if (vm.showHidden) Icon(Icons.Default.Check, null) },
                                onClick = {
                                    menu = false
                                    vm.toggleHidden()
                                },
                            )
                        }
                    }
                }
            }
            item {
                Row(
                    Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(24.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .clickable { vm.push(Screen.Folder(root, search = true)) }
                        .padding(horizontal = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Default.Search, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(12.dp))
                    Text("Search your phone", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            items(volumes, key = { "vol:" + it.dir.path }) { v -> StorageCard(v) { vm.push(Screen.Folder(v.dir)) } }
            item {
                val downloads = File(root, Environment.DIRECTORY_DOWNLOADS)
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        HomeTile(AppIcons.Image, "Photos", Modifier.weight(1f)) { vm.push(Screen.Category(Collection.Images)) }
                        HomeTile(AppIcons.Video, "Videos", Modifier.weight(1f)) { vm.push(Screen.Category(Collection.Videos)) }
                        HomeTile(AppIcons.Music, "Music", Modifier.weight(1f)) { vm.push(Screen.Category(Collection.Audio)) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        HomeTile(AppIcons.TextFile, "Documents", Modifier.weight(1f)) { vm.push(Screen.Category(Collection.Documents)) }
                        HomeTile(AppIcons.Download, "Downloads", Modifier.weight(1f)) { vm.push(Screen.Folder(downloads)) }
                        HomeTile(AppIcons.Apps, "Apps", Modifier.weight(1f)) { vm.push(Screen.Category(Collection.Apps)) }
                    }
                }
            }
            item { SystemCard(vm) }
            if (recent.isNotEmpty()) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Recent", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        TextButton(onClick = { vm.push(Screen.Category(Collection.Recent)) }) { Text("See all") }
                    }
                }
                item {
                    Column(Modifier.padding(horizontal = 0.dp)) {
                        recent.forEach { e ->
                            EntryRow(
                                e = e,
                                selected = false,
                                location = e.file.parentFile?.name,
                                onClick = { vm.open(e, recent) },
                                onLongClick = { e.file.parentFile?.let { vm.push(Screen.Folder(it)) } },
                                inset = 0.dp,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StorageCard(v: Volume, onClick: () -> Unit) {
    val used = (v.total - v.free).coerceAtLeast(0)
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Brand).clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(if (v.removable) AppIcons.SdCard else AppIcons.Phone, null, Modifier.size(18.dp), tint = BrandPale)
            Spacer(Modifier.width(8.dp))
            Text(v.name, color = Color.White, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${Names.size(v.free)} free", color = BrandPale, style = MaterialTheme.typography.bodySmall)
        }
        Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(Color.White.copy(alpha = 0.22f))) {
            Box(
                Modifier.fillMaxWidth(if (v.total > 0) (used.toFloat() / v.total).coerceIn(0f, 1f) else 0f)
                    .height(8.dp).clip(RoundedCornerShape(4.dp)).background(BrandMint),
            )
        }
        Text("${Names.size(used)} of ${Names.size(v.total)} used", color = BrandPale, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun HomeTile(icon: ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable(onClick = onClick).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary) }
        Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

// ---------- Folder ----------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FolderScreen(vm: AppViewModel, dir: File, startSearch: Boolean = false) {
    var query by remember { mutableStateOf("") }
    var searching by remember { mutableStateOf(startSearch) }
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
    else if (searching && !startSearch) BackHandlerCompat {
        searching = false
        query = ""
    }

    val closeSearch: () -> Unit = {
        if (startSearch) {
            vm.pop()
        } else {
            searching = false
            query = ""
        }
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
                    },
                )
                searching -> {
                    val focus = remember { FocusRequester() }
                    LaunchedEffect(Unit) { focus.requestFocus() }
                    TopAppBar(
                        navigationIcon = { IconButton(onClick = closeSearch) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Close search") } },
                        title = {
                            TextField(
                                value = query,
                                onValueChange = { query = it },
                                placeholder = { Text(if (startSearch) "Search your phone" else "Search in ${dir.name.ifEmpty { "storage" }}") },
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
                    title = { Text(dir.name.ifEmpty { "Storage" }, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Bold) },
                    actions = {
                        IconButton(onClick = { searching = true }) { Icon(Icons.Default.Search, "Search") }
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
                                DropdownMenuItem(text = { Text("Folder details") }, onClick = {
                                    menu = false
                                    dialog = FileDialog.Details(dir)
                                })
                            }
                        }
                    },
                )
            }
        },
        bottomBar = {
            Column {
                if (selecting) {
                    SelectionBar(
                        count = selected.size,
                        single = selected.singleOrNull(),
                        onCopy = { vm.copy(selected.toList()); selected.clear() },
                        onMove = { vm.cut(selected.toList()); selected.clear() },
                        onShare = { vm.share(selected.toList()) },
                        onDelete = { dialog = FileDialog.Delete(selected.toList()) },
                        onRename = { f -> dialog = FileDialog.Rename(f) },
                        onDetails = { f -> dialog = FileDialog.Details(f) },
                        onOpenWith = { f -> vm.openWith(f) },
                    )
                } else {
                    if (vm.clip.isNotEmpty()) PasteBar(vm, dir)
                    MiniPlayer(vm)
                }
                BottomNav(vm)
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding())) {
            if (!searching) {
                PathBar(vm, dir, entries?.size)
                FolderChips(vm, sortMenu, { sortMenu = it })
            }
            if (searching && searchBusy) LinearProgressIndicator(Modifier.fillMaxWidth())
            val onClick: (Entry, Boolean) -> Unit = { e, isSel ->
                when {
                    selecting -> {
                        if (isSel) selected.remove(e.file) else selected.add(e.file)
                    }
                    e.kind == Kind.Other -> dialog = FileDialog.OpenOther(e.file)
                    else -> vm.open(e, shown)
                }
            }
            val onLong: (Entry, Boolean) -> Unit = { e, isSel ->
                if (isSel) selected.remove(e.file) else selected.add(e.file)
            }
            when {
                entries == null && !searching -> Box(Modifier.fillMaxSize())
                shown.isEmpty() -> EmptyNote(
                    when {
                        searching && query.isBlank() -> if (startSearch) "Type to search all files on your phone" else "Type to search this folder and all folders inside it"
                        searching && !searchBusy -> "Nothing found"
                        searching -> ""
                        dir.canRead() -> "This folder is empty"
                        else -> "This folder can't be opened"
                    },
                )
                vm.grid && !searching -> LazyVerticalGrid(
                    columns = GridCells.Adaptive(104.dp),
                    modifier = Modifier.fillMaxSize(),
                    state = vm.gridState("folder:" + dir.path),
                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = padding.calculateBottomPadding() + 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    gridItems(shown, key = { it.file.path }) { e ->
                        val isSel = e.file in selected
                        GridTile(e, isSel, onClick = { onClick(e, isSel) }, onLongClick = { onLong(e, isSel) })
                    }
                }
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
                            onClick = { onClick(e, isSel) },
                            onLongClick = { onLong(e, isSel) },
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
private fun PathBar(vm: AppViewModel, dir: File, count: Int?) {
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
    Row(Modifier.fillMaxWidth().padding(end = 20.dp), verticalAlignment = Alignment.CenterVertically) {
    Row(
        Modifier.weight(1f).horizontalScroll(scroll).padding(start = 12.dp, end = 8.dp, top = 2.dp, bottom = 2.dp),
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
    if (count != null) {
        Text(
            "$count ${if (count == 1) "item" else "items"}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    }
}

/** Sort, hidden files and list or grid, under the path. */
@Composable
private fun FolderChips(vm: AppViewModel, sortMenu: Boolean, setSortMenu: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box {
            Pill(selected = false, onClick = { setSortMenu(true) }) {
                Icon(AppIcons.Sort, null, Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(vm.sort.label, style = MaterialTheme.typography.labelLarge)
            }
            DropdownMenu(sortMenu, onDismissRequest = { setSortMenu(false) }) {
                SortMode.entries.forEach { m ->
                    DropdownMenuItem(
                        text = { Text(m.label) },
                        trailingIcon = { if (vm.sort == m) Icon(Icons.Default.Check, null) },
                        onClick = {
                            setSortMenu(false)
                            vm.setSortMode(m)
                        },
                    )
                }
            }
        }
        Pill(selected = vm.showHidden, onClick = { vm.toggleHidden() }) {
            Text("Hidden files", style = MaterialTheme.typography.labelLarge)
        }
        Spacer(Modifier.weight(1f))
        Row(
            Modifier.clip(RoundedCornerShape(18.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(3.dp),
        ) {
            ViewToggle(AppIcons.ListView, "List view", !vm.grid) { if (vm.grid) vm.toggleGrid() }
            ViewToggle(AppIcons.GridView, "Grid view", vm.grid) { if (!vm.grid) vm.toggleGrid() }
        }
    }
}

@Composable
private fun Pill(selected: Boolean, onClick: () -> Unit, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Row(
        Modifier.height(36.dp).clip(shape)
            .then(
                if (selected) Modifier.background(MaterialTheme.colorScheme.primaryContainer)
                else Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape),
            )
            .clickable(onClick = onClick).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.runtime.CompositionLocalProvider(
            androidx.compose.material3.LocalContentColor provides
                if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
        ) { content() }
    }
}

@Composable
private fun ViewToggle(icon: ImageVector, label: String, on: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(width = 40.dp, height = 30.dp).clip(RoundedCornerShape(15.dp))
            .background(if (on) MaterialTheme.colorScheme.surface else Color.Transparent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon, label, Modifier.size(18.dp),
            tint = if (on) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** The dark floating bar with actions for the selected files. */
@Composable
private fun SelectionBar(
    count: Int,
    single: File?,
    onCopy: () -> Unit,
    onMove: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
    onRename: (File) -> Unit,
    onDetails: (File) -> Unit,
    onOpenWith: (File) -> Unit,
) {
    var more by remember { mutableStateOf(false) }
    Surface(
        color = MaterialTheme.colorScheme.inverseSurface,
        contentColor = MaterialTheme.colorScheme.inverseOnSurface,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Row(Modifier.height(60.dp).padding(start = 18.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("$count selected", fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            IconButton(onClick = onCopy) { Icon(AppIcons.Copy, "Copy") }
            IconButton(onClick = onMove) { Icon(AppIcons.Cut, "Move") }
            IconButton(onClick = onShare) { Icon(Icons.Default.Share, "Share") }
            IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, "Delete") }
            if (single != null) {
                Box {
                    IconButton(onClick = { more = true }) { Icon(Icons.Default.MoreVert, "More") }
                    DropdownMenu(more, onDismissRequest = { more = false }) {
                        DropdownMenuItem(text = { Text("Rename") }, onClick = {
                            more = false
                            onRename(single)
                        })
                        DropdownMenuItem(text = { Text("Details") }, onClick = {
                            more = false
                            onDetails(single)
                        })
                        if (single.isFile) {
                            DropdownMenuItem(text = { Text("Open with another app") }, onClick = {
                                more = false
                                onOpenWith(single)
                            })
                        }
                    }
                }
            }
        }
    }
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
    val media = c == Collection.Images || c == Collection.Videos
    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = { vm.pop() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                title = { Text(c.label, fontWeight = FontWeight.Bold) },
            )
        },
        bottomBar = {
            Column {
                MiniPlayer(vm)
                BottomNav(vm)
            }
        },
    ) { padding ->
        val list = entries
        Column(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding())) {
            when {
                list == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
                list.isEmpty() -> EmptyNote("No ${c.label.lowercase()} found on this phone")
                media -> MediaGrid(vm, c, list, padding.calculateBottomPadding())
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
                                    when (e.kind) {
                                        Kind.Other -> dialog = FileDialog.OpenOther(e.file)
                                        Kind.Pdf -> vm.openWith(e.file)
                                        else -> vm.open(e, list)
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

private enum class MediaFilter(val label: String) { All("All"), Camera("Camera"), Screenshots("Screenshots") }

private fun MediaFilter.matches(f: File): Boolean {
    val p = f.path.lowercase()
    return when (this) {
        MediaFilter.All -> true
        MediaFilter.Camera -> p.contains("/dcim/")
        MediaFilter.Screenshots -> p.contains("screenshot") || p.contains("screen_record") || p.contains("screenrecord")
    }
}

/** Photos or videos as a grid, grouped by day, with filters on top. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MediaGrid(vm: AppViewModel, c: Collection, all: List<Entry>, bottom: Dp) {
    var filter by remember { mutableStateOf(MediaFilter.All) }
    val list = remember(all, filter) { all.filter { filter.matches(it.file) } }
    val groups = remember(list) { list.groupBy { dayLabel(it.modified) }.toList() }
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        MediaFilter.entries.forEach { f ->
            Pill(selected = filter == f, onClick = { filter = f }) {
                Text(if (c == Collection.Videos && f == MediaFilter.Screenshots) "Screen recordings" else f.label, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
    if (list.isEmpty()) {
        EmptyNote("Nothing here")
        return
    }
    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        modifier = Modifier.fillMaxSize(),
        state = vm.gridState("collection:" + c.name + ":" + filter.name),
        contentPadding = PaddingValues(bottom = bottom + 8.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        groups.forEach { (day, items) ->
            item(key = "day:$day", span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    day,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 6.dp),
                )
            }
            gridItems(items, key = { it.file.path }) { e ->
                val px = with(LocalDensity.current) { 160.dp.roundToPx() }
                val thumb by rememberThumb(e.file, e.kind, px)
                Box(
                    Modifier.aspectRatio(1f).background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .combinedClickable(
                            onClick = { vm.open(e, list) },
                            onLongClick = { e.file.parentFile?.let { vm.push(Screen.Folder(it)) } },
                        ),
                ) {
                    val t = thumb
                    if (t != null) Image(t, e.name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    if (e.kind == Kind.Video) PlayBadge(Modifier.align(Alignment.Center))
                }
            }
        }
    }
}

private fun dayLabel(millis: Long): String {
    val cal = java.util.Calendar.getInstance()
    fun dayOf(ms: Long): Long {
        cal.timeInMillis = ms
        cal.set(java.util.Calendar.HOUR_OF_DAY, 0)
        cal.set(java.util.Calendar.MINUTE, 0)
        cal.set(java.util.Calendar.SECOND, 0)
        cal.set(java.util.Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }
    val today = dayOf(System.currentTimeMillis())
    val day = dayOf(millis)
    val yearNow = java.util.Calendar.getInstance().get(java.util.Calendar.YEAR)
    cal.timeInMillis = millis
    val sameYear = cal.get(java.util.Calendar.YEAR) == yearNow
    return when (day) {
        today -> "Today"
        today - 86_400_000L -> "Yesterday"
        else -> java.text.SimpleDateFormat(if (sameYear) "EEEE, d MMMM" else "d MMMM yyyy", java.util.Locale.getDefault()).format(java.util.Date(millis))
    }
}

// ---------- Rows and tiles ----------

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun EntryRow(e: Entry, selected: Boolean, location: String?, onClick: () -> Unit, onLongClick: () -> Unit, inset: Dp = 8.dp) {
    val bg = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f) else Color.Transparent
    Row(
        Modifier.fillMaxWidth().padding(horizontal = inset).clip(RoundedCornerShape(14.dp)).background(bg)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = if (inset > 0.dp) 12.dp else 0.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FileThumb(e)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(e.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
            Text(
                if (location != null) "$location  ·  ${infoOf(e)}" else infoOf(e),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (selected) {
            Spacer(Modifier.width(8.dp))
            SelectedMark()
        }
    }
}

private fun infoOf(e: Entry): String = if (e.isDir) {
    "${e.children} ${if (e.children == 1) "item" else "items"}"
} else {
    "${Names.size(e.size)}  ·  ${Names.date(e.modified)}"
}

@Composable
private fun SelectedMark() {
    Box(
        Modifier.size(24.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary),
        contentAlignment = Alignment.Center,
    ) { Icon(Icons.Default.Check, "Selected", Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onPrimary) }
}

/** A file or folder as a tile, for the grid view. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GridTile(e: Entry, selected: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    val bg = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f) else Color.Transparent
    Column(
        Modifier.clip(RoundedCornerShape(16.dp)).background(bg)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick).padding(6.dp),
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(14.dp))) {
            val px = with(LocalDensity.current) { 220.dp.roundToPx() }
            val thumb by rememberThumb(e.file, e.kind, px)
            val t = thumb
            if (t != null) {
                Image(t, null, Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceVariant), contentScale = ContentScale.Crop)
                if (e.kind == Kind.Video) PlayBadge(Modifier.align(Alignment.Center))
            } else {
                val folder = e.isDir
                Box(
                    Modifier.fillMaxSize().background(
                        if (folder) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                    ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        iconFor(e.kind), null, Modifier.size(36.dp),
                        tint = if (folder) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (selected) Box(Modifier.align(Alignment.TopEnd).padding(6.dp)) { SelectedMark() }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            e.name,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(horizontal = 2.dp),
        )
    }
}

@Composable
private fun PlayBadge(modifier: Modifier) {
    Box(
        modifier.size(28.dp).clip(CircleShape).background(Color(0x99000000)),
        contentAlignment = Alignment.Center,
    ) { Icon(AppIcons.Play, null, Modifier.size(18.dp), tint = Color.White) }
}

@Composable
private fun FileThumb(e: Entry) {
    val px = with(LocalDensity.current) { 88.dp.roundToPx() }
    val thumb by rememberThumb(e.file, e.kind, px)
    val t = thumb
    if (t != null) {
        Box(Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
            Image(t, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            if (e.kind == Kind.Video) {
                Box(
                    Modifier.align(Alignment.Center).size(20.dp).clip(CircleShape).background(Color(0x99000000)),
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
    val bg = if (folder) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh
    val fg = if (folder) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    Box(Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(bg), contentAlignment = Alignment.Center) {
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
    Kind.Apk -> AppIcons.Apps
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
fun DetailLine(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}
