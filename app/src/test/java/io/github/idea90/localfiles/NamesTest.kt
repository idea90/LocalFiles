package io.github.idea90.localfiles

import io.github.idea90.localfiles.data.Names
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class NamesTest {
    @Test
    fun naturalOrderPutsNumbersInOrder() {
        val sorted = listOf("file 10.txt", "File 2.txt", "file 1.txt", "a.txt", "file 02b.txt").sortedWith(Names.natural)
        assertEquals(listOf("a.txt", "file 1.txt", "File 2.txt", "file 02b.txt", "file 10.txt"), sorted)
    }

    @Test
    fun freeNameAddsANumber() {
        val dir = Files.createTempDirectory("lf").toFile()
        try {
            assertEquals("photo.jpg", Names.freeName(dir, "photo.jpg"))
            File(dir, "photo.jpg").writeText("x")
            assertEquals("photo (1).jpg", Names.freeName(dir, "photo.jpg"))
            File(dir, "photo (1).jpg").writeText("x")
            assertEquals("photo (2).jpg", Names.freeName(dir, "photo.jpg"))
            File(dir, "Music").mkdir()
            assertEquals("Music (1)", Names.freeName(dir, "Music"))
            File(dir, ".hidden").writeText("x")
            assertEquals(".hidden (1)", Names.freeName(dir, ".hidden"))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun badNamesAreRejected() {
        assertNotNull(Names.problemWith(""))
        assertNotNull(Names.problemWith("a/b"))
        assertNotNull(Names.problemWith(".."))
        assertNull(Names.problemWith("ເອກະສານ.txt"))
    }

    @Test
    fun insideCheck() {
        val dir = Files.createTempDirectory("lf").toFile()
        try {
            val a = File(dir, "a").apply { mkdirs() }
            val ab = File(a, "b").apply { mkdirs() }
            val ab2 = File(dir, "ab").apply { mkdirs() }
            assertTrue(Names.isInside(ab, a))
            assertTrue(Names.isInside(a, a))
            assertFalse(Names.isInside(ab2, a))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun sizesAndTimes() {
        assertEquals("512 B", Names.size(512))
        assertEquals("1.5 KB", Names.size(1536))
        assertEquals("3:05", Names.time(185_000))
        assertEquals("1:00:00", Names.time(3_600_000))
    }
}
