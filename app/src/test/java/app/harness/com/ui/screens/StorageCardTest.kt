package app.harness.com.ui.screens

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class StorageCardTest {

    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun `formatStorageBytes formats units cleanly`() {
        assertEquals("0 B", formatStorageBytes(0L))
        assertEquals("512 B", formatStorageBytes(512L))
        assertEquals("2 KB", formatStorageBytes(2048L))
        assertEquals("1.5 MB", formatStorageBytes((1.5 * (1L shl 20)).toLong()))
        assertEquals("2.00 GB", formatStorageBytes(2L * (1L shl 30)))
    }

    @Test
    fun `dirSizeBytes skips symlinks and excluded directories`() {
        val root = temp.newFolder("rootfs")
        val kept = File(root, "usr/bin/app").apply { parentFile!!.mkdirs(); writeBytes(ByteArray(100)) }
        val projects = File(root, "root/projects").apply { mkdirs() }
        File(projects, "main.kt").writeBytes(ByteArray(500))
        val target = temp.newFile("outside.bin").apply { writeBytes(ByteArray(999)) }
        Files.createSymbolicLink(File(root, "link").toPath(), target.toPath())

        assertEquals(100L, kept.length())
        assertEquals(100L, dirSizeBytes(root, skipDirs = setOf(projects)))
        assertEquals(600L, dirSizeBytes(root))
    }

    @Test
    fun `clearAptCache deletes debs and partial files but keeps lock and partial dir`() {
        val archives = temp.newFolder("archives")
        File(archives, "pkg1.deb").writeBytes(ByteArray(250))
        File(archives, "lock").writeBytes(ByteArray(10))
        val partial = File(archives, "partial").apply { mkdirs() }
        File(partial, "pkg2.deb").writeBytes(ByteArray(150))

        assertEquals(400L, aptCacheSizeBytes(archives))
        assertEquals(400L, clearAptCache(archives))
        assertEquals(0L, aptCacheSizeBytes(archives))
        assertTrue(File(archives, "lock").isFile)
        assertTrue(partial.isDirectory)
        assertFalse(File(archives, "pkg1.deb").exists())
        assertFalse(File(partial, "pkg2.deb").exists())
    }
}
