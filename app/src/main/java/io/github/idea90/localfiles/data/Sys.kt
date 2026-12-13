package io.github.idea90.localfiles.data

import android.content.pm.PackageManager
import rikka.shizuku.Shizuku
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.TimeUnit

/** How LocalFiles reaches folders a normal app can't open. */
enum class ShellMode(val label: String) { Root("Root"), Shizuku("Shizuku") }

/** A file or folder seen through root or Shizuku. */
data class SysEntry(
    val path: String,
    val name: String,
    val isDir: Boolean,
    val size: Long,
    val modified: Long,
) {
    val kind: Kind get() = if (isDir) Kind.Folder else FileTypes.kindOfName(name)
}

class ShellResult(val code: Int, val out: ByteArray, val err: String) {
    val text: String get() = String(out)
    val ok: Boolean get() = code == 0
}

/**
 * Runs shell commands as root (through su) or as the shell user (through Shizuku).
 * Root sees everything. Shizuku sees what adb sees: Android/data, Android/obb, /data/local/tmp,
 * /system and other read-only parts, but not other apps' private data.
 */
object Sys {
    @Volatile var mode: ShellMode? = null

    fun q(s: String): String = "'" + s.replace("'", "'\\''") + "'"

    // ---------- Checking what's available ----------

    /** Asks su for a root shell. Magisk, KernelSU and the like show their own prompt the first time. */
    fun tryRoot(): Boolean = runCatching {
        val p = ProcessBuilder("su", "-c", "id -u").redirectErrorStream(true).start()
        p.outputStream.close()
        val done = p.waitFor(30, TimeUnit.SECONDS)
        if (!done) {
            p.destroy()
            false
        } else {
            p.inputStream.bufferedReader().readText().trim().lines().lastOrNull()?.trim() == "0"
        }
    }.getOrDefault(false)

    fun shizukuRunning(): Boolean = runCatching { Shizuku.pingBinder() }.getOrDefault(false)

    fun shizukuOld(): Boolean = runCatching { Shizuku.isPreV11() }.getOrDefault(true)

    fun shizukuGranted(): Boolean = runCatching {
        Shizuku.pingBinder() && !Shizuku.isPreV11() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    }.getOrDefault(false)

    // ---------- Running commands ----------

    private val shizukuNewProcess by lazy {
        // The Shizuku library keeps newProcess private now, but it still works and is the simple way to run a command.
        Shizuku::class.java.getDeclaredMethod(
            "newProcess",
            Array<String>::class.java,
            Array<String>::class.java,
            String::class.java,
        ).apply { isAccessible = true }
    }

    private fun start(cmd: String): Process = when (mode) {
        ShellMode.Root -> ProcessBuilder("su", "-c", cmd).start()
        ShellMode.Shizuku -> shizukuNewProcess.invoke(null, arrayOf("sh", "-c", cmd), null, null) as Process
        null -> throw IOException("Pick root or Shizuku first")
    }

    /** Runs [cmd]. [input] is written to its stdin; [output] gets its stdout if given, else it's kept in the result. */
    fun run(cmd: String, input: InputStream? = null, output: OutputStream? = null): ShellResult {
        val p = start(cmd)
        val err = ByteArrayOutputStream()
        val errThread = Thread {
            runCatching { p.errorStream.use { it.copyTo(err) } }
        }.apply { start() }
        val inThread = Thread {
            runCatching {
                p.outputStream.use { out -> input?.copyTo(out, 256 * 1024) }
            }
        }.apply { start() }
        val buf = if (output == null) ByteArrayOutputStream() else null
        p.inputStream.use { it.copyTo(output ?: buf!!, 256 * 1024) }
        val code = p.waitFor()
        inThread.join(5000)
        errThread.join(5000)
        return ShellResult(code, buf?.toByteArray() ?: ByteArray(0), err.toString().trim())
    }

    private fun check(r: ShellResult, what: String): ShellResult {
        if (!r.ok) throw IOException(r.err.lines().lastOrNull { it.isNotBlank() }?.substringAfterLast(": ")?.let { "$what: $it" } ?: what)
        return r
    }

    // ---------- File jobs ----------

    fun join(dir: String, name: String): String = if (dir.endsWith("/")) dir + name else "$dir/$name"

    fun parent(path: String): String = path.trimEnd('/').substringBeforeLast('/', "").ifEmpty { "/" }

    fun list(dir: String): List<SysEntry> {
        // stat -L follows links, so a link to a folder shows as a folder. Fields are split by '/', which can't be in a name.
        val cmd = "cd ${q(dir)} || exit 3; stat -L -c '%F/%s/%Y/%n' -- * .* 2>/dev/null; exit 0"
        val r = run(cmd)
        if (r.code == 3) throw IOException(if (r.err.contains("denied", true)) "No permission to open this folder" else "Can't open this folder")
        val out = ArrayList<SysEntry>()
        for (line in r.text.lineSequence()) {
            val parts = line.split('/', limit = 4)
            if (parts.size < 4) continue
            val name = parts[3]
            if (name == "." || name == ".." || name == "*" && parts[0].isEmpty()) continue
            out += SysEntry(
                path = join(dir, name),
                name = name,
                isDir = parts[0] == "directory",
                size = parts[1].toLongOrNull() ?: 0,
                modified = (parts[2].toLongOrNull() ?: 0) * 1000,
            )
        }
        return out
    }

    fun exists(path: String): Boolean = run("[ -e ${q(path)} ] || [ -L ${q(path)} ]").ok

    /** Copies a file the app can't read into [dest], which the app can. */
    fun readTo(path: String, dest: File) {
        dest.parentFile?.mkdirs()
        val r = dest.outputStream().use { out -> run("cat ${q(path)}", output = out) }
        check(r, "Couldn't read ${path.substringAfterLast('/')}")
    }

    /** Writes [src] over [path], keeping the old file's owner and permissions. */
    fun writeFrom(src: File, path: String) {
        val r = src.inputStream().use { input -> run("cat > ${q(path)}", input = input) }
        check(r, "Couldn't save ${path.substringAfterLast('/')}")
    }

    fun copy(src: String, dest: String) = check(run("cp -r ${q(src)} ${q(dest)}"), "Couldn't copy")

    fun move(src: String, dest: String) = check(run("mv ${q(src)} ${q(dest)}"), "Couldn't move")

    fun delete(path: String) = check(run("rm -rf ${q(path)}"), "Couldn't delete")

    fun mkdir(path: String) = check(run("mkdir -p ${q(path)}"), "Couldn't make the folder")

    fun freeName(dir: String, name: String): String {
        if (!exists(join(dir, name))) return name
        val dot = name.lastIndexOf('.')
        val hasExt = dot > 0 && dot < name.length - 1
        val base = if (hasExt) name.substring(0, dot) else name
        val ext = if (hasExt) name.substring(dot) else ""
        var n = 2
        while (true) {
            val c = "$base ($n)$ext"
            if (!exists(join(dir, c))) return c
            n++
        }
    }

    /** Owner, group, permissions and SELinux label, for the details dialog. */
    fun details(path: String): Map<String, String> {
        val r = run("stat -c '%A|%U|%G|%s' -- ${q(path)}; ls -Zd -- ${q(path)} 2>/dev/null; du -sh -- ${q(path)} 2>/dev/null")
        val lines = r.text.lines()
        val out = LinkedHashMap<String, String>()
        lines.getOrNull(0)?.split('|')?.let { p ->
            if (p.size >= 4) {
                out["Permissions"] = p[0]
                out["Owner"] = "${p[1]} : ${p[2]}"
            }
        }
        lines.getOrNull(1)?.trim()?.split(Regex("\\s+"))?.firstOrNull { it.contains(":") && it.count { c -> c == ':' } >= 3 }
            ?.let { out["SELinux"] = it }
        lines.getOrNull(2)?.trim()?.split(Regex("\\s+"))?.firstOrNull()?.takeIf { it.isNotEmpty() }?.let { out["Size"] = it }
        return out
    }
}
