package io.github.idea90.localfiles

import android.Manifest
import android.app.Application
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.idea90.localfiles.data.Collection
import io.github.idea90.localfiles.data.Entry
import io.github.idea90.localfiles.data.FileOps
import io.github.idea90.localfiles.data.FileTypes
import io.github.idea90.localfiles.data.Kind
import io.github.idea90.localfiles.data.Prefs
import io.github.idea90.localfiles.data.ShellMode
import io.github.idea90.localfiles.data.SortMode
import io.github.idea90.localfiles.data.Sys
import io.github.idea90.localfiles.data.SysEntry
import io.github.idea90.localfiles.music.MusicPlayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Something to show or play: a file on the phone, or a file another app handed us. */
data class Media(val uri: Uri, val name: String, val file: File?) {
    companion object {
        fun of(f: File) = Media(Uri.fromFile(f), f.name, f)
    }
}

sealed interface Screen {
    data object Home : Screen
    data class Folder(val dir: File, val search: Boolean = false) : Screen
    data class Category(val collection: Collection) : Screen
    data class Images(val items: List<Media>, val start: Int) : Screen
    data class Video(val items: List<Media>, val start: Int) : Screen
    data class Text(val item: Media) : Screen
    data class Pdf(val item: Media) : Screen
    data object Music : Screen
    /** A folder seen through root or Shizuku. */
    data class System(val path: String) : Screen
}

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val ctx: Context get() = getApplication()
    val prefs = Prefs(app)

    val stack = mutableStateListOf<Screen>(Screen.Home)
    /** True when another app opened a single file in us; leaving it closes the app. */
    var external by mutableStateOf(false)
        private set

    var hasAccess by mutableStateOf(false)
        private set
    var sort by mutableStateOf(prefs.sort)
        private set
    var showHidden by mutableStateOf(prefs.showHidden)
        private set
    /** Bumped after any change on disk so open lists reload. */
    var refresh by mutableIntStateOf(0)
        private set

    var clip by mutableStateOf<List<File>>(emptyList())
        private set
    var clipCut by mutableStateOf(false)
        private set
    var busy by mutableStateOf<String?>(null)
        private set
    var askNotifications by mutableStateOf(false)

    /** Root or Shizuku, once picked for system folders. */
    var sysMode by mutableStateOf<ShellMode?>(null)
        private set
    /** Copies of system files we opened, mapped back to where they came from, so saving writes them back. */
    private val sysCopies = HashMap<String, String>()
    private val sysCache: File get() = File(ctx.cacheDir, "system")

    init {
        hasAccess = accessGranted()
        sysMode = prefs.shell?.let { s -> ShellMode.entries.firstOrNull { it.name == s } }
        Sys.mode = sysMode
        viewModelScope.launch(Dispatchers.IO) { runCatching { sysCache.deleteRecursively() } }
    }

    private val listStates = HashMap<String, LazyListState>()
    fun listState(key: String): LazyListState = listStates.getOrPut(key) { LazyListState() }
    private val gridStates = HashMap<String, LazyGridState>()
    fun gridState(key: String): LazyGridState = gridStates.getOrPut(key) { LazyGridState() }

    /** Folders as a grid of tiles instead of a list. */
    var grid by mutableStateOf(prefs.grid)
        private set

    fun toggleGrid() {
        grid = !grid
        prefs.grid = grid
    }

    // Navigation

    fun push(s: Screen) {
        stack.add(s)
    }

    /** Goes back one screen. Returns false when there is nothing left, so the app should close. */
    fun pop(): Boolean {
        if (stack.size <= 1) return false
        val gone = stack.removeAt(stack.lastIndex)
        if (gone is Screen.Folder) {
            listStates.remove("folder:" + gone.dir.path)
            gridStates.remove("folder:" + gone.dir.path)
        }
        return true
    }

    /** Jumps to a folder from the path bar: back to it if it's open below, otherwise opens it. */
    fun jumpTo(dir: File) {
        while (stack.size > 1) {
            val top = stack.last()
            if (top is Screen.Folder && top.dir.path != dir.path && top.dir.path.startsWith(dir.path.trimEnd('/') + "/")) {
                pop()
            } else {
                break
            }
        }
        val top = stack.last()
        if (!(top is Screen.Folder && top.dir.path == dir.path)) push(Screen.Folder(dir))
    }

    fun goHome() {
        while (stack.size > 1) pop()
        if (stack.firstOrNull() != Screen.Home) {
            stack.clear()
            stack.add(Screen.Home)
            external = false
        }
    }

    // Bottom bar tabs

    enum class Tab { Home, Files, Music }

    val tab: Tab
        get() = when (val top = stack.lastOrNull()) {
            is Screen.Folder -> Tab.Files
            is Screen.Category -> if (top.collection == Collection.Audio) Tab.Music else Tab.Home
            Screen.Music -> Tab.Music
            else -> Tab.Home
        }

    /** Files tab: back to the folder you were in, or the phone's main storage. */
    fun openFilesTab() {
        val last = stack.indexOfLast { it is Screen.Folder }
        if (last >= 0) {
            while (stack.size - 1 > last) pop()
        } else {
            goHome()
            push(Screen.Folder(Environment.getExternalStorageDirectory()))
        }
    }

    /** Music tab: the player if something is loaded, otherwise all music on the phone. */
    fun openMusicTab() {
        if (MusicPlayer.hasMedia) {
            if (stack.lastOrNull() != Screen.Music) push(Screen.Music)
        } else {
            goHome()
            push(Screen.Category(Collection.Audio))
        }
    }

    // Access

    private fun accessGranted(): Boolean = if (Build.VERSION.SDK_INT >= 30) {
        Environment.isExternalStorageManager()
    } else {
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
    }

    /** Re-checks file access, e.g. after the user comes back from the settings screen. */
    fun updateAccess() {
        val ok = accessGranted()
        if (ok != hasAccess) {
            hasAccess = ok
            if (ok) refresh++
        }
    }

    // Settings

    fun setSortMode(s: SortMode) {
        sort = s
        prefs.sort = s
    }

    fun toggleHidden() {
        showHidden = !showHidden
        prefs.showHidden = showHidden
    }

    fun reload() {
        refresh++
    }

    // Opening things

    /** Opens [e]; [siblings] are the other items in the same list, for swiping and playlists. */
    fun open(e: Entry, siblings: List<Entry>) {
        when (e.kind) {
            Kind.Folder -> push(Screen.Folder(e.file))
            Kind.Image -> {
                val list = siblings.filter { it.kind == Kind.Image }
                push(Screen.Images(list.map { Media.of(it.file) }, list.indexOfFirst { it.file == e.file }.coerceAtLeast(0)))
            }
            Kind.Video -> {
                val list = siblings.filter { it.kind == Kind.Video }
                push(Screen.Video(list.map { Media.of(it.file) }, list.indexOfFirst { it.file == e.file }.coerceAtLeast(0)))
            }
            Kind.Audio -> {
                val list = siblings.filter { it.kind == Kind.Audio }
                playMusic(list.map { Media.of(it.file) }, list.indexOfFirst { it.file == e.file }.coerceAtLeast(0))
            }
            Kind.Text -> push(Screen.Text(Media.of(e.file)))
            Kind.Pdf -> push(Screen.Pdf(Media.of(e.file)))
            Kind.Apk -> apkPrompt = e.file
            Kind.Archive -> archivePrompt = e.file
            else -> openWith(e.file)
        }
    }

    fun openAsText(f: File) = push(Screen.Text(Media.of(f)))

    fun playMusic(items: List<Media>, start: Int) {
        if (items.isEmpty()) return
        MusicPlayer.play(ctx, items, start)
        if (Build.VERSION.SDK_INT >= 33 && !prefs.askedNotifications &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            prefs.askedNotifications = true
            askNotifications = true
        }
        push(Screen.Music)
    }

    /** Called when another app asks us to show a file. */
    fun openExternal(uri: Uri, type: String?) {
        val name = displayName(uri)
        val mime = type ?: runCatching { ctx.contentResolver.getType(uri) }.getOrNull()
        val kind = FileTypes.kindOfMime(mime).let { if (it == Kind.Other) FileTypes.kindOfName(name) else it }
        val file = if (uri.scheme == "file") uri.path?.let(::File) else null
        val m = Media(uri, name, file)
        external = true
        stack.clear()
        when (kind) {
            Kind.Image -> stack.add(Screen.Images(listOf(m), 0))
            Kind.Video -> stack.add(Screen.Video(listOf(m), 0))
            Kind.Pdf -> stack.add(Screen.Pdf(m))
            Kind.Audio -> {
                MusicPlayer.play(ctx, listOf(m), 0)
                stack.add(Screen.Music)
            }
            else -> stack.add(Screen.Text(m))
        }
    }

    private fun displayName(uri: Uri): String {
        if (uri.scheme == "content") {
            runCatching {
                ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) c.getString(0)?.let { return it }
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "File"
    }

    fun uriFor(f: File): Uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)

    fun openWith(f: File) {
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uriFor(f), FileTypes.mimeOf(f.name))
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        startChooser(intent, "Open with")
    }

    fun share(files: List<File>) {
        val list = files.filter { it.isFile }
        if (list.isEmpty()) {
            toast("Folders can't be shared. Pick files instead.")
            return
        }
        val uris = list.map(::uriFor)
        val mimes = list.map { FileTypes.mimeOf(it.name) }.distinct()
        val mime = if (mimes.size == 1) mimes[0] else "*/*"
        val intent = if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM, uris[0])
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).setType(mime).putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
        }
        intent.clipData = ClipData.newRawUri(null, uris[0]).also { cd -> uris.drop(1).forEach { cd.addItem(ClipData.Item(it)) } }
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        startChooser(intent, "Share")
    }

    fun shareMedia(m: Media) {
        val uri = m.file?.let(::uriFor) ?: m.uri
        val intent = Intent(Intent.ACTION_SEND)
            .setType(m.file?.let { FileTypes.mimeOf(it.name) } ?: FileTypes.mimeOf(m.name))
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        intent.clipData = ClipData.newRawUri(null, uri)
        startChooser(intent, "Share")
    }

    private fun startChooser(intent: Intent, title: String) {
        try {
            ctx.startActivity(Intent.createChooser(intent, title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: ActivityNotFoundException) {
            toast("No app on this phone can open that")
        }
    }

    fun toast(msg: String) = Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()

    // Changing files

    fun copy(files: List<File>) {
        clip = files.toList()
        clipCut = false
    }

    fun cut(files: List<File>) {
        clip = files.toList()
        clipCut = true
    }

    fun clearClip() {
        clip = emptyList()
    }

    fun paste(dir: File) {
        val items = clip
        val move = clipCut
        if (items.isEmpty()) return
        work(if (move) "Moving" else "Copying") { report ->
            val made = ArrayList<File>()
            for (f in items) {
                if (!f.exists()) continue
                made += if (move) FileOps.moveInto(f, dir, report) else FileOps.copyInto(f, dir, report)
            }
            FileOps.rescan(ctx, made + if (move) items else emptyList())
            withContext(Dispatchers.Main) { if (move) clip = emptyList() }
            "${made.size} ${if (made.size == 1) "item" else "items"} ${if (move) "moved" else "copied"}"
        }
    }

    fun delete(files: List<File>) {
        val list = files.toList()
        work("Deleting") { report ->
            for (f in list) {
                report(f.name)
                FileOps.delete(f)
            }
            FileOps.rescan(ctx, list)
            withContext(Dispatchers.Main) { clip = clip.filterNot { c -> list.any { c.path.startsWith(it.path) } } }
            "Deleted ${list.size} ${if (list.size == 1) "item" else "items"}"
        }
    }

    fun rename(f: File, name: String) = work("Renaming") {
        val n = FileOps.rename(f, name)
        FileOps.rescan(ctx, listOf(f, n))
        null
    }

    fun newFolder(dir: File, name: String) = work("Making the folder") {
        FileOps.newFolder(dir, name)
        null
    }

    fun newTextFile(dir: File, name: String) = work("Making the file") {
        val f = FileOps.newFile(dir, name)
        withContext(Dispatchers.Main) { push(Screen.Text(Media.of(f))) }
        null
    }

    // System folders (root or Shizuku)

    fun setShell(m: ShellMode?) {
        sysMode = m
        Sys.mode = m
        prefs.shell = m?.name
    }

    fun openSystem(path: String = "/") = push(Screen.System(path))

    /** Back to [path] if it's open below, otherwise opens it. */
    fun sysJump(path: String) {
        while (stack.size > 1) {
            val top = stack.last()
            if (top is Screen.System && top.path != path && top.path.startsWith(path.trimEnd('/') + "/")) pop() else break
        }
        val top = stack.last()
        if (!(top is Screen.System && top.path == path)) push(Screen.System(path))
    }

    private fun sysLocal(path: String): File = File(sysCache, path.trimStart('/'))

    /** Opens a system file: folders open in place, files are copied out first so the viewers can read them. */
    fun openSys(e: SysEntry, asText: Boolean = false) {
        if (e.isDir && !asText) {
            push(Screen.System(e.path))
            return
        }
        if (busy != null) return
        busy = "Opening ${e.name}"
        viewModelScope.launch {
            val local = sysLocal(e.path)
            val result = withContext(Dispatchers.IO) { runCatching { Sys.readTo(e.path, local) } }
            busy = null
            result.onFailure {
                toast(it.message ?: "Couldn't open ${e.name}")
                return@launch
            }
            val m = Media.of(local)
            when {
                asText || e.kind == Kind.Text -> {
                    sysCopies[local.path] = e.path
                    push(Screen.Text(m))
                }
                e.kind == Kind.Image -> push(Screen.Images(listOf(m), 0))
                e.kind == Kind.Video -> push(Screen.Video(listOf(m), 0))
                e.kind == Kind.Audio -> playMusic(listOf(m), 0)
                e.kind == Kind.Pdf -> push(Screen.Pdf(m))
                e.kind == Kind.Apk -> apkPrompt = local
                e.kind == Kind.Archive -> archivePrompt = local
                else -> openWith(local)
            }
        }
    }

    /** Called after the text editor saves. Writes a system file back to where it came from. */
    fun afterSave(m: Media, onDone: (Boolean) -> Unit) {
        val local = m.file ?: return onDone(true)
        val target = sysCopies[local.path] ?: return onDone(true)
        viewModelScope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { Sys.writeFrom(local, target) } }
            r.onFailure { toast(it.message ?: "Couldn't save to $target") }
            refresh++
            onDone(r.isSuccess)
        }
    }

    fun isSysCopy(m: Media): Boolean = m.file?.path?.let { sysCopies.containsKey(it) } == true

    /** Copies system files into Download/LocalFiles on the phone's storage. */
    fun sysCopyOut(items: List<SysEntry>) = work("Copying") { report ->
        val dest = File(Environment.getExternalStorageDirectory(), Environment.DIRECTORY_DOWNLOADS + "/LocalFiles")
        Sys.mkdir(dest.path)
        val made = ArrayList<File>()
        for (e in items) {
            report(e.name)
            val name = Sys.freeName(dest.path, e.name)
            Sys.copy(e.path, Sys.join(dest.path, name))
            made += File(dest, name)
        }
        FileOps.rescan(ctx, made)
        "Copied to Download/LocalFiles"
    }

    /** Pastes what was copied or cut in the normal browser into a system folder. */
    fun sysPaste(dir: String) {
        val items = clip
        val move = clipCut
        if (items.isEmpty()) return
        work(if (move) "Moving" else "Copying") { report ->
            for (f in items) {
                report(f.name)
                val target = Sys.join(dir, Sys.freeName(dir, f.name))
                if (move) Sys.move(f.path, target) else Sys.copy(f.path, target)
            }
            if (move) {
                FileOps.rescan(ctx, items)
                withContext(Dispatchers.Main) { clip = emptyList() }
            }
            "${items.size} ${if (items.size == 1) "item" else "items"} ${if (move) "moved" else "copied"}"
        }
    }

    fun sysDelete(items: List<SysEntry>) = work("Deleting") { report ->
        for (e in items) {
            report(e.name)
            Sys.delete(e.path)
        }
        "Deleted ${items.size} ${if (items.size == 1) "item" else "items"}"
    }

    fun sysRename(e: SysEntry, name: String) = work("Renaming") {
        val target = Sys.join(Sys.parent(e.path), name)
        if (Sys.exists(target)) throw java.io.IOException("$name already exists")
        Sys.move(e.path, target)
        null
    }

    fun sysNewFolder(dir: String, name: String) = work("Making the folder") {
        val target = Sys.join(dir, name)
        if (Sys.exists(target)) throw java.io.IOException("$name already exists")
        Sys.mkdir(target)
        null
    }

    fun copyText(label: String, text: String) {
        val cm = ctx.getSystemService(android.content.ClipboardManager::class.java)
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
        toast("Copied")
    }

    // Archives and apps

    /** An archive the user tapped, waiting for them to look inside or unpack it. */
    var archivePrompt by mutableStateOf<File?>(null)
    /** An APK the user tapped, shown with its name, version and an Install button. */
    var apkPrompt by mutableStateOf<File?>(null)

    /** Unpacks [f] into a new folder beside it, or into Download/LocalFiles for system files copied out. */
    fun extract(f: File) = work("Unpacking") { report ->
        val parent = f.parentFile?.takeUnless { it.path.startsWith(ctx.cacheDir.path) || !it.canWrite() }
            ?: File(Environment.getExternalStorageDirectory(), Environment.DIRECTORY_DOWNLOADS + "/LocalFiles").also { it.mkdirs() }
        val out = io.github.idea90.localfiles.data.Archives.extract(f, parent, report)
        FileOps.rescan(ctx, listOf(out))
        withContext(Dispatchers.Main) { push(Screen.Folder(out)) }
        null
    }

    /** Hands an APK to Android's installer. Android asks once to allow installs from LocalFiles. */
    fun install(f: File) {
        if (Build.VERSION.SDK_INT >= 26 && !ctx.packageManager.canRequestPackageInstalls()) {
            toast("Allow LocalFiles to install apps, then tap Install again")
            try {
                ctx.startActivity(
                    Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + ctx.packageName))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            } catch (e: ActivityNotFoundException) {
                toast("Open Settings and allow LocalFiles to install unknown apps")
            }
            return
        }
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uriFor(f), "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            ctx.startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            toast("This phone has no app installer")
        }
    }

    /** Runs a file job off the main thread with a progress dialog, then reloads lists. */
    private fun work(label: String, job: suspend (report: (String) -> Unit) -> String?) {
        if (busy != null) return
        busy = label
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    job { name -> viewModelScope.launch(Dispatchers.Main) { if (busy != null) busy = "$label $name" } }
                }
            }
            busy = null
            refresh++
            result.onSuccess { msg -> msg?.let(::toast) }
            result.onFailure { e -> toast(e.message ?: "Something went wrong") }
        }
    }
}
