package com.rejowan.pdfreaderpro.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.FileNotFoundException

class FileTransferTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private lateinit var src: File
    private lateinit var dest: File

    @Before
    fun setup() {
        src = tmp.newFolder("src")
        dest = tmp.newFolder("dest")
    }

    private fun file(dir: File, name: String, content: String) = File(dir, name).apply { writeText(content) }

    private fun noTempFiles(dir: File) = dir.listFiles()!!.none { it.name.endsWith(".part") }

    @Test
    fun `copy keeps the original and writes the same content`() {
        val a = file(src, "a.pdf", "AAA")

        val result = FileTransfer.transfer(a, dest, TransferMode.COPY, ConflictResolution.KEEP_BOTH)

        assertEquals(File(dest, "a.pdf"), result)
        assertEquals("AAA", result!!.readText())
        assertTrue(a.exists())
        assertTrue(noTempFiles(dest))
    }

    @Test
    fun `move removes the original`() {
        val a = file(src, "a.pdf", "AAA")

        val result = FileTransfer.transfer(a, dest, TransferMode.MOVE, ConflictResolution.KEEP_BOTH)

        assertEquals("AAA", result!!.readText())
        assertFalse(a.exists())
    }

    @Test
    fun `skip leaves both files untouched`() {
        val a = file(src, "a.pdf", "NEW")
        val existing = file(dest, "a.pdf", "OLD")

        val result = FileTransfer.transfer(a, dest, TransferMode.MOVE, ConflictResolution.SKIP)

        assertNull(result)
        assertEquals("NEW", a.readText())
        assertEquals("OLD", existing.readText())
    }

    @Test
    fun `keep both picks the next free numbered name`() {
        file(dest, "a.pdf", "OLD")
        file(dest, "a (1).pdf", "OLD1")
        val a = file(src, "a.pdf", "NEW")

        val result = FileTransfer.transfer(a, dest, TransferMode.COPY, ConflictResolution.KEEP_BOTH)

        assertEquals(File(dest, "a (2).pdf"), result)
        assertEquals("NEW", result!!.readText())
        assertEquals("OLD", File(dest, "a.pdf").readText())
    }

    @Test
    fun `replace overwrites the existing file for copy and move`() {
        file(dest, "a.pdf", "OLD")
        val copySource = file(src, "a.pdf", "COPY")
        FileTransfer.transfer(copySource, dest, TransferMode.COPY, ConflictResolution.REPLACE)
        assertEquals("COPY", File(dest, "a.pdf").readText())
        assertTrue(copySource.exists())

        val moveSource = file(src, "a.pdf", "MOVE")
        FileTransfer.transfer(moveSource, dest, TransferMode.MOVE, ConflictResolution.REPLACE)
        assertEquals("MOVE", File(dest, "a.pdf").readText())
        assertFalse(moveSource.exists())
        assertEquals(1, dest.listFiles()!!.size)
    }

    @Test
    fun `moving into its own folder changes nothing, copying there makes a numbered copy`() {
        val a = file(src, "a.pdf", "AAA")

        assertEquals(a, FileTransfer.transfer(a, src, TransferMode.MOVE, ConflictResolution.KEEP_BOTH))
        assertEquals("AAA", a.readText())

        val copy = FileTransfer.transfer(a, src, TransferMode.COPY, ConflictResolution.KEEP_BOTH)
        assertEquals(File(src, "a (1).pdf"), copy)
    }

    @Test
    fun `missing source or destination throws and creates nothing`() {
        val a = file(src, "a.pdf", "AAA")
        assertThrows<FileNotFoundException> {
            FileTransfer.transfer(File(src, "missing.pdf"), dest, TransferMode.COPY, ConflictResolution.KEEP_BOTH)
        }
        assertThrows<FileNotFoundException> {
            FileTransfer.transfer(a, File(tmp.root, "no-dir"), TransferMode.MOVE, ConflictResolution.KEEP_BOTH)
        }
        assertTrue(a.exists())
        assertEquals(0, dest.listFiles()!!.size)
    }

    @Test
    fun `hasConflict is true only for a different file with the same name`() {
        val a = file(src, "a.pdf", "AAA")
        assertFalse(FileTransfer.hasConflict(a, dest))
        assertFalse(FileTransfer.hasConflict(a, src))
        file(dest, "a.pdf", "OLD")
        assertTrue(FileTransfer.hasConflict(a, dest))
    }

    @Test
    fun `uniqueTarget handles names without extension`() {
        File(dest, "notes").writeText("x")
        assertEquals(File(dest, "notes (1)"), FileTransfer.uniqueTarget(dest, "notes"))
    }

    private inline fun <reified T : Throwable> assertThrows(block: () -> Unit) {
        try {
            block()
        } catch (e: Throwable) {
            assertTrue("Expected ${T::class.simpleName}, got $e", e is T)
            return
        }
        throw AssertionError("Expected ${T::class.simpleName}")
    }
}
