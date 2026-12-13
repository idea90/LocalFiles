package io.github.idea90.localfiles

import io.github.idea90.localfiles.data.Archives
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ArchivesTest {
    private fun sample(): File {
        val d = Files.createTempDirectory("src").toFile()
        File(d, "pack/sub").mkdirs()
        File(d, "pack/a.txt").writeText("hello")
        File(d, "pack/sub/" + "b".repeat(120) + ".txt").writeText("long name")
        return d
    }

    @Test fun zipRoundTrip() {
        val d = Files.createTempDirectory("z").toFile()
        val zip = File(d, "test.zip")
        ZipOutputStream(zip.outputStream()).use { z ->
            z.putNextEntry(ZipEntry("dir/")); z.closeEntry()
            z.putNextEntry(ZipEntry("dir/x.txt")); z.write("xyz".toByteArray()); z.closeEntry()
        }
        assertEquals(2, Archives.list(zip).size)
        val out = Archives.extract(zip, d) {}
        assertEquals("test", out.name)
        assertEquals("xyz", File(out, "dir/x.txt").readText())
    }

    @Test fun zipSlipRefused() {
        val d = Files.createTempDirectory("z").toFile()
        val zip = File(d, "bad.zip")
        ZipOutputStream(zip.outputStream()).use { z -> z.putNextEntry(ZipEntry("../evil.txt")); z.write(1); z.closeEntry() }
        var failed = false
        try { Archives.extract(zip, d) {} } catch (e: Exception) { failed = true }
        assertTrue(failed)
        assertTrue(!File(d.parentFile, "evil.txt").exists())
    }

    @Test fun tarAndTarGz() {
        val src = sample()
        for (args in listOf(listOf("-cf", "t.tar"), listOf("-czf", "t.tar.gz"))) {
            val p = ProcessBuilder(listOf("tar") + args + listOf("pack")).directory(src).inheritIO().start()
            assertEquals(0, p.waitFor())
            val arc = File(src, args[1])
            val items = Archives.list(arc)
            assertTrue(items.any { it.name.endsWith("b".repeat(120) + ".txt") })
            val out = Archives.extract(arc, src) {}
            assertEquals("hello", File(out, "pack/a.txt").readText())
            assertEquals("long name", File(out, "pack/sub/" + "b".repeat(120) + ".txt").readText())
        }
    }
}
