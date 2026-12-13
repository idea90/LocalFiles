package io.github.idea90.localfiles.ui

import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import io.github.idea90.localfiles.AppViewModel
import io.github.idea90.localfiles.data.ArchiveItem
import io.github.idea90.localfiles.data.Archives
import io.github.idea90.localfiles.data.Names
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private class ArchiveInfo(val items: List<ArchiveItem>?, val error: String?)

/** Shows what's in a zip or tar and offers to unpack it. */
@Composable
fun ArchiveDialog(vm: AppViewModel, f: File, onClose: () -> Unit) {
    val info by produceState<ArchiveInfo?>(null, f) {
        value = withContext(Dispatchers.IO) {
            runCatching { Archives.list(f) }.fold({ ArchiveInfo(it, null) }, { ArchiveInfo(null, it.message ?: "Couldn't read this archive") })
        }
    }
    var showAll by remember { mutableStateOf(false) }
    val supported = Archives.typeOf(f) != null
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(f.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            val i = info
            when {
                !supported -> Text("LocalFiles can open zip, tar, tar.gz and gz files. Try another app for this one.")
                i == null -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(12.dp))
                    Text("Looking inside…")
                }
                i.error != null -> Text(i.error)
                else -> {
                    val list = i.items.orEmpty()
                    val files = list.filterNot { it.isDir }
                    val total = files.sumOf { it.size.coerceAtLeast(0) }
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            "${files.size} ${if (files.size == 1) "file" else "files"}" +
                                (if (total > 0) ", ${Names.size(total)} unpacked" else "") +
                                (if (list.size >= 2000) " (showing the first 2000)" else ""),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (showAll) {
                            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 320.dp)) {
                                items(list) { item ->
                                    Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            item.name,
                                            style = MaterialTheme.typography.bodySmall,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                        if (!item.isDir && item.size >= 0) {
                                            Spacer(Modifier.width(8.dp))
                                            Text(Names.size(item.size), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                        } else {
                            TextButton(onClick = { showAll = true }) { Text("Show what's inside") }
                        }
                        Text("Unpacking makes a new folder named ${Archives.baseName(f)} next to it.", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
        confirmButton = {
            if (supported && info?.error == null) {
                TextButton(enabled = info != null, onClick = {
                    onClose()
                    vm.extract(f)
                }) { Text("Unpack") }
            } else {
                TextButton(onClick = {
                    onClose()
                    vm.openWith(f)
                }) { Text("Other app") }
            }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Close") } },
    )
}

private class ApkInfo(
    val label: String,
    val pkg: String,
    val version: String,
    val icon: Drawable?,
    val minSdk: Int?,
    val installed: String?,
)

/** Shows an APK's name, icon and version, and offers to install or unpack it. */
@Composable
fun ApkDialog(vm: AppViewModel, f: File, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val info by produceState<ApkInfo?>(null, f) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val pm = ctx.packageManager
                val pi: PackageInfo = pm.getPackageArchiveInfo(f.path, 0) ?: return@runCatching null
                val ai = pi.applicationInfo ?: return@runCatching null
                ai.sourceDir = f.path
                ai.publicSourceDir = f.path
                @Suppress("DEPRECATION")
                val code = if (Build.VERSION.SDK_INT >= 28) pi.longVersionCode else pi.versionCode.toLong()
                val installed = runCatching {
                    val old = pm.getPackageInfo(pi.packageName, 0)
                    old.versionName ?: ""
                }.getOrNull()
                ApkInfo(
                    label = pm.getApplicationLabel(ai).toString(),
                    pkg = pi.packageName,
                    version = "${pi.versionName ?: "?"} ($code)",
                    icon = runCatching { pm.getApplicationIcon(ai) }.getOrNull(),
                    minSdk = ai.minSdkVersion,
                    installed = installed,
                )
            }.getOrNull()
        }
    }
    AlertDialog(
        onDismissRequest = onClose,
        icon = {
            val icon = info?.icon
            if (icon != null) {
                val bmp = remember(icon) { runCatching { icon.toBitmap(144, 144).asImageBitmap() }.getOrNull() }
                if (bmp != null) Image(bmp, null, Modifier.size(56.dp)) else Icon(AppIcons.Apps, null)
            } else {
                Icon(AppIcons.Apps, null)
            }
        },
        title = { Text(info?.label ?: f.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            val i = info
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (i == null) {
                    Text("Reading the app… If this stays empty, the file may be damaged or a split APK.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    DetailLine("Package", i.pkg)
                    DetailLine("Version", i.version)
                    i.minSdk?.let { DetailLine("Needs", "Android API $it or newer") }
                    DetailLine("Size", Names.size(f.length()))
                    DetailLine(
                        "On this phone",
                        if (i.installed == null) "Not installed" else "Installed, version ${i.installed.ifEmpty { "?" }}",
                    )
                    Text(
                        "Only install apps you trust. Android will ask you to confirm.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Normal,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onClose()
                vm.install(f)
            }) { Text(if (info?.installed != null) "Update" else "Install") }
        },
        dismissButton = {
            Row {
                TextButton(onClick = {
                    onClose()
                    vm.extract(f)
                }) { Text("Unpack") }
                TextButton(onClick = onClose) { Text("Close") }
            }
        },
    )
}
