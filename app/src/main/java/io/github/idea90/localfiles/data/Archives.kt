package io.github.idea90.localfiles.data

import java.io.BufferedInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.nio.charset.Charset
import java.util.zip.GZIPInputStream
import java.util.zip.ZipException
import java.util.zip.ZipFile

/** One file or folder inside an archive. */
data class ArchiveItem(val name: String, val size: Long, val isDir: Boolean)

/** Reads and unpacks zip (and apk, jar), tar, tar.gz and gz files. No other library, nothing online. */
object Archives {
    enum class Type { Zip, Tar, TarGz, Gz }

    fun typeOf(f: File): Type? {
        val n = f.name.lowercase()
        return when {
            n.endsWith(".tar.gz") || n.endsWith(".tgz") -> Type.TarGz
            n.endsWith(".tar") -> Type.Tar
            n.endsWith(".gz") -> Type.Gz
            n.endsWith(".zip") || n.endsWith(".apk") || n.endsWith(".jar") || n.endsWith(".aar") ||
                n.endsWith(".xapk") || n.endsWith(".apks") || n.endsWith(".cbz") || n.endsWith(".epub") -> Type.Zip
            else -> null
        }
    }

    /** The name the unpacked folder gets: the archive's name without its ending. */
    fun baseName(f: File): String {
        val n = f.name
        val lower = n.lowercase()
        return when {
            lower.endsWith(".tar.gz") -> n.dropLast(7)
            lower.endsWith(".gz") -> n.dropLast(3)
            n.contains('.') -> n.substringBeforeLast('.')
            else -> n
        }.ifEmpty { "Extracted" }
    }

    // ---------- Zip ----------

    /** Opens a zip. Names in old zips from Windows aren't UTF-8; fall back to the old DOS character set. */
    private fun openZip(f: File): ZipFile = try {
        ZipFile(f, Charsets.UTF_8).also { z -> z.entries().asSequence().forEach { it.name } }
    } catch (e: IllegalArgumentException) {
        ZipFile(f, Charset.forName("IBM437"))
    }

    // ---------- Listing ----------

    fun list(f: File, limit: Int = 2000): List<ArchiveItem> = when (typeOf(f)) {
        Type.Zip -> openZip(f).use { z ->
            z.entries().asSequence().take(limit).map { ArchiveItem(it.name, it.size.coerceAtLeast(0), it.isDirectory) }.toList()
        }
        Type.Tar -> f.inputStream().buffered().use { tarItems(it, limit) }
        Type.TarGz -> GZIPInputStream(f.inputStream().buffered()).use { tarItems(it, limit) }
        Type.Gz -> listOf(ArchiveItem(baseName(f), -1, false))
        null -> throw IOException("LocalFiles can't open .${FileTypes.ext(f.name)} files yet")
    }

    private fun tarItems(input: InputStream, limit: Int): List<ArchiveItem> {
        val out = ArrayList<ArchiveItem>()
        readTar(input) { name, size, isDir, _ ->
            out += ArchiveItem(name, size, isDir)
            out.size < limit
        }
        return out
    }

    // ---------- Unpacking ----------

    /** Unpacks [f] into a new folder next to it (or in [destParent]). Returns that folder. */
    fun extract(f: File, destParent: File, onFile: (String) -> Unit): File {
        val dest = File(destParent, Names.freeName(destParent, baseName(f)))
        if (!dest.mkdirs()) throw IOException("Couldn't make the folder ${dest.name}")
        try {
            when (typeOf(f)) {
                Type.Zip -> unzip(f, dest, onFile)
                Type.Tar -> f.inputStream().buffered().use { untar(it, dest, onFile) }
                Type.TarGz -> GZIPInputStream(f.inputStream().buffered()).use { untar(it, dest, onFile) }
                Type.Gz -> GZIPInputStream(f.inputStream().buffered()).use { input ->
                    onFile(baseName(f))
                    File(dest, baseName(f)).outputStream().use { input.copyTo(it, 256 * 1024) }
                }
                null -> throw IOException("LocalFiles can't open .${FileTypes.ext(f.name)} files yet")
            }
        } catch (e: ZipException) {
            dest.deleteRecursively()
            throw IOException(if (e.message?.contains("encrypt", true) == true) "This zip has a password, which LocalFiles can't open yet" else "This zip looks damaged")
        } catch (e: Exception) {
            dest.deleteRecursively()
            throw e
        }
        return dest
    }

    /** Where an entry lands, refusing names like "../../x" that would climb out of [dest]. */
    private fun target(dest: File, name: String): File {
        val t = File(dest, name.trimStart('/'))
        val base = dest.canonicalPath + File.separator
        if (!t.canonicalPath.startsWith(base) && t.canonicalPath != dest.canonicalPath) throw IOException("The archive has an unsafe file name: $name")
        return t
    }

    private fun unzip(f: File, dest: File, onFile: (String) -> Unit) {
        openZip(f).use { z ->
            for (e in z.entries()) {
                val t = target(dest, e.name)
                if (e.isDirectory) {
                    t.mkdirs()
                    continue
                }
                onFile(e.name.substringAfterLast('/'))
                t.parentFile?.mkdirs()
                z.getInputStream(e).use { input -> t.outputStream().use { input.copyTo(it, 256 * 1024) } }
                if (e.time > 0) t.setLastModified(e.time)
            }
        }
    }

    private fun untar(input: InputStream, dest: File, onFile: (String) -> Unit) {
        readTar(input) { name, _, isDir, data ->
            val t = target(dest, name)
            if (isDir) {
                t.mkdirs()
            } else if (data != null) {
                onFile(name.substringAfterLast('/'))
                t.parentFile?.mkdirs()
                t.outputStream().use { data.copyTo(it, 256 * 1024) }
            }
            true
        }
    }

    // ---------- A small tar reader ----------

    /**
     * Walks a tar stream. [each] gets the name, size, whether it's a folder and, for files, a stream of
     * just that file's bytes. Return false from [each] to stop.
     */
    private fun readTar(raw: InputStream, each: (String, Long, Boolean, InputStream?) -> Boolean) {
        val input = BufferedInputStream(raw, 64 * 1024)
        val header = ByteArray(512)
        var longName: String? = null
        var paxPath: String? = null
        while (true) {
            if (!readFully(input, header)) return
            if (header.all { it.toInt() == 0 }) return
            val type = header[156].toInt().toChar()
            val size = octal(header, 124, 12)
            var name = cString(header, 0, 100)
            val magic = cString(header, 257, 6)
            if (magic.startsWith("ustar")) {
                val prefix = cString(header, 345, 155)
                if (prefix.isNotEmpty()) name = "$prefix/$name"
            }
            val padded = (size + 511) / 512 * 512
            when (type) {
                'L' -> {
                    longName = String(readBytes(input, size)).trimEnd('\u0000')
                    skip(input, padded - size)
                    continue
                }
                'x' -> {
                    paxPath = String(readBytes(input, size)).lines()
                        .firstNotNullOfOrNull { line -> line.substringAfter(' ', "").takeIf { it.startsWith("path=") }?.removePrefix("path=") }
                    skip(input, padded - size)
                    continue
                }
                'g' -> {
                    skip(input, padded)
                    continue
                }
            }
            name = paxPath ?: longName ?: name
            longName = null
            paxPath = null
            val isDir = type == '5' || name.endsWith("/")
            val isFile = type == '0' || type == '\u0000' || type == '7'
            val go = if (isFile) {
                val data = Limited(input, size)
                val r = each(name, size, false, data)
                skip(input, data.left)
                skip(input, padded - size)
                r
            } else {
                // Folders, links and devices: nothing to copy.
                skip(input, padded)
                if (isDir) each(name, 0, true, null) else true
            }
            if (!go) return
        }
    }

    private fun readFully(input: InputStream, buf: ByteArray): Boolean {
        var n = 0
        while (n < buf.size) {
            val r = input.read(buf, n, buf.size - n)
            if (r < 0) return false
            n += r
        }
        return true
    }

    private fun readBytes(input: InputStream, size: Long): ByteArray {
        val b = ByteArray(size.toInt())
        if (!readFully(input, b)) throw IOException("The archive ends too soon")
        return b
    }

    private fun skip(input: InputStream, n: Long) {
        var left = n
        while (left > 0) {
            val s = input.skip(left)
            if (s <= 0) {
                if (input.read() < 0) return
                left--
            } else {
                left -= s
            }
        }
    }

    private fun cString(b: ByteArray, off: Int, len: Int): String {
        var end = off
        while (end < off + len && b[end].toInt() != 0) end++
        return String(b, off, end - off, Charsets.UTF_8)
    }

    private fun octal(b: ByteArray, off: Int, len: Int): Long {
        // Big files use a binary size with the top bit set.
        if (b[off].toInt() and 0x80 != 0) {
            var v = 0L
            for (i in off + 1 until off + len) v = (v shl 8) or (b[i].toLong() and 0xff)
            return v
        }
        return cString(b, off, len).trim().ifEmpty { "0" }.toLong(8)
    }

    /** Reads at most [limit] bytes from [input], leaving the rest. */
    private class Limited(val input: InputStream, limit: Long) : InputStream() {
        var left = limit
            private set

        override fun read(): Int {
            if (left <= 0) return -1
            val r = input.read()
            if (r >= 0) left--
            return r
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (left <= 0) return -1
            val r = input.read(b, off, minOf(len.toLong(), left).toInt())
            if (r > 0) left -= r
            return r
        }

        override fun close() {}
    }
}
