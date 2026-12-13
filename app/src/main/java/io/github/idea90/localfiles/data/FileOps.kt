package io.github.idea90.localfiles.data

import android.content.Context
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Environment
import android.os.storage.StorageManager
import android.provider.MediaStore
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.io.IOException

data class Entry(
    val file: File,
    val isDir: Boolean,
    val size: Long,
    val modified: Long,
    val kind: Kind,
    val children: Int,
) {
    val name: String get() = file.name
}

enum class SortMode(val label: String) { Name("Name"), Date("Newest first"), Size("Largest first"), Type("Type") }

data class Volume(val name: String, val dir: File, val total: Long, val free: Long, val removable: Boolean)

enum class Collection(val label: String) { Images("Photos"), Videos("Videos"), Audio("Music"), Documents("Documents"), Apps("Apps"), Recent("Recent") }

object FileOps {
    fun entry(f: File): Entry {
        val dir = f.isDirectory
        return Entry(
            file = f,
            isDir = dir,
            size = if (dir) 0 else f.length(),
            modified = f.lastModified(),
            kind = if (dir) Kind.Folder else FileTypes.kindOfName(f.name),
            children = if (dir) (f.list()?.size ?: 0) else 0,
        )
    }

    fun list(dir: File, showHidden: Boolean, sort: SortMode): List<Entry> {
        val files = dir.listFiles() ?: return emptyList()
        val entries = files.asSequence()
            .filter { showHidden || !it.name.startsWith(".") }
            .map(::entry)
            .toList()
        return sorted(entries, sort)
    }

    fun sorted(entries: List<Entry>, sort: SortMode): List<Entry> {
        val byName = compareBy(Names.natural) { e: Entry -> e.name }
        val inner: Comparator<Entry> = when (sort) {
            SortMode.Name -> byName
            SortMode.Date -> compareByDescending<Entry> { it.modified }.then(byName)
            SortMode.Size -> compareByDescending<Entry> { if (it.isDir) it.children.toLong() else it.size }.then(byName)
            SortMode.Type -> compareBy<Entry> { it.kind.ordinal }.thenBy { FileTypes.ext(it.name) }.then(byName)
        }
        return entries.sortedWith(compareBy<Entry> { !it.isDir }.then(inner))
    }

    /** Looks for names containing [query] in [root] and every folder below it. */
    suspend fun search(root: File, query: String, showHidden: Boolean, limit: Int = 500): List<Entry> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        val out = ArrayList<Entry>()
        val queue = ArrayDeque<File>()
        queue.add(root)
        var seen = 0
        while (queue.isNotEmpty() && out.size < limit) {
            val dir = queue.removeFirst()
            val kids = dir.listFiles() ?: continue
            for (f in kids) {
                if (++seen % 200 == 0) currentCoroutineContext().ensureActive()
                if (!showHidden && f.name.startsWith(".")) continue
                if (f.name.contains(q, ignoreCase = true)) {
                    out += entry(f)
                    if (out.size >= limit) break
                }
                if (f.isDirectory) queue.add(f)
            }
        }
        return out
    }

    fun dirSize(f: File): Long =
        if (!f.isDirectory) f.length() else f.walkTopDown().filter { it.isFile }.sumOf { it.length() }

    /** Copies [src] (a file or a whole folder) into [destDir]. Returns the new file. */
    fun copyInto(src: File, destDir: File, onFile: (String) -> Unit): File {
        if (src.isDirectory && Names.isInside(destDir, src)) throw IOException("Can't copy a folder into itself")
        val target = File(destDir, Names.freeName(destDir, src.name))
        copyTree(src, target, onFile)
        return target
    }

    private fun copyTree(src: File, target: File, onFile: (String) -> Unit) {
        if (src.isDirectory) {
            if (!target.mkdirs() && !target.isDirectory) throw IOException("Couldn't make ${target.name}")
            src.listFiles()?.forEach { copyTree(it, File(target, it.name), onFile) }
        } else {
            onFile(src.name)
            src.inputStream().use { input ->
                target.outputStream().use { output -> input.copyTo(output, 256 * 1024) }
            }
            target.setLastModified(src.lastModified())
        }
    }

    /** Moves [src] into [destDir]: a quick rename on the same storage, copy then delete otherwise. */
    fun moveInto(src: File, destDir: File, onFile: (String) -> Unit): File {
        if (src.parentFile?.canonicalPath == destDir.canonicalPath) return src
        if (src.isDirectory && Names.isInside(destDir, src)) throw IOException("Can't move a folder into itself")
        val target = File(destDir, Names.freeName(destDir, src.name))
        if (src.renameTo(target)) return target
        copyTree(src, target, onFile)
        if (!src.deleteRecursively()) throw IOException("Copied ${src.name}, but couldn't remove the original")
        return target
    }

    fun delete(f: File) {
        if (!f.deleteRecursively()) throw IOException("Couldn't delete ${f.name}")
    }

    fun rename(f: File, newName: String): File {
        val target = File(f.parentFile, newName)
        if (target.exists()) throw IOException("$newName already exists")
        if (!f.renameTo(target)) throw IOException("Couldn't rename ${f.name}")
        return target
    }

    fun newFolder(dir: File, name: String): File {
        val f = File(dir, name)
        if (f.exists()) throw IOException("$name already exists")
        if (!f.mkdir()) throw IOException("Couldn't make the folder")
        return f
    }

    fun newFile(dir: File, name: String): File {
        val f = File(dir, name)
        if (f.exists()) throw IOException("$name already exists")
        if (!f.createNewFile()) throw IOException("Couldn't make the file")
        return f
    }

    /** Tells the phone's media index about changed files, so gallery and music apps stay in step. */
    fun rescan(ctx: Context, files: List<File>) {
        val paths = ArrayList<String>()
        for (f in files) {
            if (f.isDirectory) {
                f.walkTopDown().filter { it.isFile }.take(2000).forEach { paths += it.path }
            } else {
                paths += f.path
            }
        }
        if (paths.isNotEmpty()) MediaScannerConnection.scanFile(ctx, paths.toTypedArray(), null, null)
    }

    fun volumes(ctx: Context): List<Volume> {
        val out = ArrayList<Volume>()
        if (Build.VERSION.SDK_INT >= 30) {
            val sm = ctx.getSystemService(StorageManager::class.java)
            for (v in sm.storageVolumes) {
                val d = v.directory ?: continue
                if (v.state != Environment.MEDIA_MOUNTED && v.state != Environment.MEDIA_MOUNTED_READ_ONLY) continue
                val name = if (v.isPrimary) "Internal storage" else v.getDescription(ctx)
                out += Volume(name, d, d.totalSpace, d.usableSpace, v.isRemovable)
            }
        }
        if (out.isEmpty()) {
            val primary = Environment.getExternalStorageDirectory()
            out += Volume("Internal storage", primary, primary.totalSpace, primary.usableSpace, false)
            // On Android 10, SD cards show up as app folders; walk back to the card's root.
            ctx.getExternalFilesDirs(null).drop(1).filterNotNull().forEach { appDir ->
                val root = appDir.path.substringBefore("/Android/data/")
                val d = File(root)
                if (d.isDirectory) out += Volume("SD card", d, d.totalSpace, d.usableSpace, true)
            }
        }
        return out
    }

    /** Files of one kind from anywhere on the phone, newest first, from Android's media index. */
    fun collection(ctx: Context, c: Collection, limit: Int = 3000): List<Entry> {
        val col = MediaStore.Files.FileColumns.DATA
        val type = MediaStore.Files.FileColumns.MEDIA_TYPE
        val mime = MediaStore.Files.FileColumns.MIME_TYPE
        val (where, args) = when (c) {
            Collection.Images -> "$type=?" to arrayOf(MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE.toString())
            Collection.Videos -> "$type=?" to arrayOf(MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO.toString())
            Collection.Audio -> "$type=?" to arrayOf(MediaStore.Files.FileColumns.MEDIA_TYPE_AUDIO.toString())
            Collection.Documents -> {
                val docs = listOf(
                    "application/pdf", "application/msword", "application/rtf", "application/json",
                    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                    "application/vnd.ms-excel",
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                    "application/vnd.ms-powerpoint",
                    "application/vnd.openxmlformats-officedocument.presentationml.presentation",
                    "application/vnd.oasis.opendocument.text",
                )
                "$mime LIKE ? OR $mime IN (${docs.joinToString(",") { "?" }})" to (arrayOf("text/%") + docs)
            }
            Collection.Apps -> "$mime=? OR $col LIKE ?" to arrayOf("application/vnd.android.package-archive", "%.apk")
            Collection.Recent -> "$mime IS NOT NULL" to emptyArray<String>()
        }
        val out = ArrayList<Entry>()
        val uri = MediaStore.Files.getContentUri("external")
        ctx.contentResolver.query(uri, arrayOf(col), where, args, "${MediaStore.Files.FileColumns.DATE_MODIFIED} DESC")?.use { cur ->
            while (cur.moveToNext() && out.size < limit) {
                val path = cur.getString(0) ?: continue
                if (c == Collection.Recent && (path.contains("/.") || path.contains("/Android/data/") || path.contains("/Android/obb/"))) continue
                val f = File(path)
                if (!f.isFile) continue
                out += entry(f)
            }
        }
        return out
    }

    /** Common folders that exist on this phone, for the home screen. */
    fun quickFolders(): List<Pair<String, File>> {
        val root = Environment.getExternalStorageDirectory()
        return listOf(
            "Download" to Environment.DIRECTORY_DOWNLOADS,
            "Camera" to "${Environment.DIRECTORY_DCIM}/Camera",
            "Pictures" to Environment.DIRECTORY_PICTURES,
            "Music" to Environment.DIRECTORY_MUSIC,
            "Movies" to Environment.DIRECTORY_MOVIES,
            "Documents" to Environment.DIRECTORY_DOCUMENTS,
        ).map { (label, rel) -> label to File(root, rel) }.filter { it.second.isDirectory }
    }
}
