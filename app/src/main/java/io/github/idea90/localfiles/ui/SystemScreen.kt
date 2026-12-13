package io.github.idea90.localfiles.ui

import android.content.pm.PackageManager
import androidx.compose.foundation.ExperimentalFoundationApi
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.idea90.localfiles.AppViewModel
import io.github.idea90.localfiles.data.Kind
import io.github.idea90.localfiles.data.Names
import io.github.idea90.localfiles.data.ShellMode
import io.github.idea90.localfiles.data.Sys
import io.github.idea90.localfiles.data.SysEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku

/** The card on the home screen that opens system folders. */
@Composable
fun SystemCard(vm: AppViewModel) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable { vm.openSystem("/") }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        KindTile(AppIcons.Shield, folder = true)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text("System files", style = MaterialTheme.typography.titleSmall)
            Text(
                vm.sysMode?.let { "Whole phone, through ${it.label}" } ?: "Open the whole phone with root or Shizuku",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun SystemScreen(vm: AppViewModel, path: String) {
    if (vm.sysMode == null) ShellSetup(vm) else SystemFolder(vm, path)
}

// ---------- Picking root or Shizuku ----------

private const val ShizukuRequest = 4207

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ShellSetup(vm: AppViewModel) {
    val scope = rememberCoroutineScope()
    var note by remember { mutableStateOf<String?>(null) }
    var checking by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        val listener = Shizuku.OnRequestPermissionResultListener { code, result ->
            if (code != ShizukuRequest) return@OnRequestPermissionResultListener
            if (result == PackageManager.PERMISSION_GRANTED) {
                vm.setShell(ShellMode.Shizuku)
            } else {
                note = "Shizuku said no. You can allow LocalFiles in the Shizuku app and try again."
            }
        }
        runCatching { Shizuku.addRequestPermissionResultListener(listener) }
        onDispose { runCatching { Shizuku.removeRequestPermissionResultListener(listener) } }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = { vm.pop() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                title = { Text("System files", fontWeight = FontWeight.Bold) },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                "Normal apps can only see your own storage. Pick how LocalFiles should reach the rest of the phone.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            ShellOption(
                title = "Root",
                body = "Opens everything, including /data and other apps' private files. Needs a rooted phone " +
                    "(Magisk, KernelSU or APatch). Your root app will ask you to allow LocalFiles.",
                button = "Use root",
                enabled = !checking,
            ) {
                checking = true
                note = null
                scope.launch {
                    val ok = withContext(Dispatchers.IO) { Sys.tryRoot() }
                    checking = false
                    if (ok) vm.setShell(ShellMode.Root) else note = "Root wasn't granted. Check that the phone is rooted and allow LocalFiles in your root app."
                }
            }
            ShellOption(
                title = "Shizuku",
                body = "No root needed. Opens what adb can: Android/data, Android/obb, /system and /data/local/tmp, " +
                    "but not other apps' private files. The Shizuku app must be running.",
                button = "Use Shizuku",
                enabled = !checking,
            ) {
                note = null
                when {
                    !Sys.shizukuRunning() -> note = "Shizuku isn't running. Open the Shizuku app, start it, then try again."
                    Sys.shizukuOld() -> note = "This Shizuku is too old. Update the Shizuku app, then try again."
                    Sys.shizukuGranted() -> vm.setShell(ShellMode.Shizuku)
                    else -> runCatching { Shizuku.requestPermission(ShizukuRequest) }
                        .onFailure { note = "Couldn't ask Shizuku: ${it.message}" }
                }
            }
            if (checking) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(12.dp))
                    Text("Waiting for root…")
                }
            }
            note?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Text(
                "Be careful in system folders. Deleting or changing the wrong file can stop apps or the phone from working.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun ShellOption(title: String, body: String, button: String, enabled: Boolean, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Button(onClick = onClick, enabled = enabled) { Text(button) }
    }
}

// ---------- Browsing ----------

private sealed interface SysDialog {
    data class Actions(val e: SysEntry) : SysDialog
    data class Rename(val e: SysEntry) : SysDialog
    data class Delete(val e: SysEntry) : SysDialog
    data class Details(val e: SysEntry) : SysDialog
    data object NewFolder : SysDialog
}

private class Listing(val items: List<SysEntry>?, val error: String?)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
private fun SystemFolder(vm: AppViewModel, path: String) {
    var menu by remember { mutableStateOf(false) }
    var dialog by remember { mutableStateOf<SysDialog?>(null) }
    var reloads by remember { mutableStateOf(0) }
    val listing by produceState<Listing?>(null, path, vm.refresh, reloads, vm.sysMode) {
        value = withContext(Dispatchers.IO) {
            runCatching { Sys.list(path) }.fold(
                { list -> Listing(list.sortedWith(compareBy<SysEntry> { !it.isDir }.then(compareBy(Names.natural) { it.name })), null) },
                { Listing(null, it.message ?: "Can't open this folder") },
            )
        }
    }
    val title = if (path == "/") "/" else path.trimEnd('/').substringAfterLast('/')

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = { vm.pop() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                title = {
                    Column {
                        Text(title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            "Through ${vm.sysMode?.label ?: ""}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { reloads++ }) { Icon(Icons.Default.Refresh, "Reload") }
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "More") }
                        DropdownMenu(menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(text = { Text("New folder") }, onClick = {
                                menu = false
                                dialog = SysDialog.NewFolder
                            })
                            DropdownMenuItem(text = { Text("Copy path") }, onClick = {
                                menu = false
                                vm.copyText("Path", path)
                            })
                            listOf("/", "/data", "/data/data", "/data/local/tmp", "/storage/emulated/0/Android/data", "/system").forEach { p ->
                                DropdownMenuItem(text = { Text("Go to $p") }, onClick = {
                                    menu = false
                                    vm.sysJump(p)
                                })
                            }
                            DropdownMenuItem(text = { Text("Change root or Shizuku") }, onClick = {
                                menu = false
                                vm.setShell(null)
                            })
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        bottomBar = {
            if (vm.clip.isNotEmpty()) {
                Row(
                    Modifier.fillMaxWidth().navigationBarsPadding().padding(12.dp).clip(RoundedCornerShape(18.dp))
                        .background(MaterialTheme.colorScheme.inverseSurface).padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val n = vm.clip.size
                    Text(
                        "$n ${if (n == 1) "item" else "items"} to ${if (vm.clipCut) "move" else "copy"}",
                        color = MaterialTheme.colorScheme.inverseOnSurface,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { vm.clearClip() }) { Text("Cancel", color = MaterialTheme.colorScheme.inverseOnSurface) }
                    TextButton(onClick = { vm.sysPaste(path) }) { Text("Paste here", color = MaterialTheme.colorScheme.inversePrimary) }
                }
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            SysPathBar(vm, path, listing?.items?.size)
            val l = listing
            when {
                l == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                l.error != null -> Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(l.error, style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            if (vm.sysMode == ShellMode.Shizuku) "Shizuku can't open every folder. Root can, if your phone is rooted."
                            else "Check that LocalFiles is still allowed in your root app.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(16.dp))
                        OutlinedButton(onClick = { reloads++ }) { Text("Try again") }
                    }
                }
                l.items.isNullOrEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("This folder is empty", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                else -> LazyColumn(
                    Modifier.fillMaxSize(),
                    state = vm.listState("system:$path"),
                    contentPadding = PaddingValues(start = 8.dp, end = 8.dp, bottom = 16.dp),
                ) {
                    items(l.items.orEmpty(), key = { it.path }) { e ->
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                                .combinedClickable(onClick = { vm.openSys(e) }, onLongClick = { dialog = SysDialog.Actions(e) })
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            KindTile(iconFor(e.kind), folder = e.isDir)
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) {
                                Text(e.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    if (e.isDir) Names.date(e.modified) else "${Names.size(e.size)}  ·  ${Names.date(e.modified)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    when (val d = dialog) {
        null -> Unit
        is SysDialog.Actions -> SysActions(vm, d.e) { dialog = it }
        is SysDialog.Rename -> NameDialog("Rename", d.e.name, "Rename", { dialog = null }) {
            vm.sysRename(d.e, it)
            dialog = null
        }
        SysDialog.NewFolder -> NameDialog("New folder", "", "Create", { dialog = null }) {
            vm.sysNewFolder(path, it)
            dialog = null
        }
        is SysDialog.Delete -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text("Delete ${d.e.name}?") },
            text = {
                Text(
                    (if (d.e.isDir) "The folder is deleted with everything inside. " else "") +
                        "This can't be undone, and deleting system files can break apps or the phone.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.sysDelete(listOf(d.e))
                    dialog = null
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { dialog = null }) { Text("Cancel") } },
        )
        is SysDialog.Details -> {
            val info by produceState<Map<String, String>?>(null, d.e.path) {
                value = withContext(Dispatchers.IO) { runCatching { Sys.details(d.e.path) }.getOrDefault(emptyMap()) }
            }
            AlertDialog(
                onDismissRequest = { dialog = null },
                title = { Text(d.e.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        DetailLine("Path", d.e.path)
                        DetailLine("Changed", Names.date(d.e.modified))
                        val i = info
                        if (i == null) Text("Reading…") else i.forEach { (k, v) -> DetailLine(k, v) }
                    }
                },
                confirmButton = { TextButton(onClick = { dialog = null }) { Text("Close") } },
            )
        }
    }
}

@Composable
private fun SysActions(vm: AppViewModel, e: SysEntry, next: (SysDialog?) -> Unit) {
    AlertDialog(
        onDismissRequest = { next(null) },
        title = { Text(e.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column {
                if (!e.isDir && e.kind != Kind.Text) ActionItem("Open as text") {
                    next(null)
                    vm.openSys(e, asText = true)
                }
                ActionItem("Copy to Download/LocalFiles") {
                    next(null)
                    vm.sysCopyOut(listOf(e))
                }
                ActionItem("Copy path") {
                    next(null)
                    vm.copyText("Path", e.path)
                }
                ActionItem("Rename") { next(SysDialog.Rename(e)) }
                ActionItem("Delete") { next(SysDialog.Delete(e)) }
                ActionItem("Details") { next(SysDialog.Details(e)) }
            }
        },
        confirmButton = { TextButton(onClick = { next(null) }) { Text("Cancel") } },
    )
}

@Composable
private fun ActionItem(label: String, action: () -> Unit) {
    Text(
        label,
        style = MaterialTheme.typography.bodyLarge,
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
            .clickable(onClick = action).padding(horizontal = 8.dp, vertical = 12.dp),
    )
}

@Composable
private fun SysPathBar(vm: AppViewModel, path: String, count: Int?) {
    val parts = ArrayList<Pair<String, String>>()
    parts += "/" to "/"
    var cur = ""
    path.trim('/').split('/').filter { it.isNotEmpty() }.forEach { seg ->
        cur = "$cur/$seg"
        parts += seg to cur
    }
    val scroll = rememberScrollState()
    LaunchedEffect(path, scroll.maxValue) { scroll.scrollTo(scroll.maxValue) }
    Row(Modifier.fillMaxWidth().padding(end = 20.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.weight(1f).horizontalScroll(scroll).padding(start = 12.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            parts.forEachIndexed { i, (label, p) ->
                if (i > 1) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.outline)
                val last = i == parts.lastIndex
                Text(
                    label,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (last) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp))
                        .clickable(enabled = !last) { vm.sysJump(p) }
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                )
            }
        }
        if (count != null) {
            Text("$count ${if (count == 1) "item" else "items"}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
