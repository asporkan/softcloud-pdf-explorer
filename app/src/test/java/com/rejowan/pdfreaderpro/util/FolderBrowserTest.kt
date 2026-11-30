package com.rejowan.pdfreaderpro.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class FolderBrowserTest {

    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun `subfolders lists visible folders sorted by name, without files or app-private trees`() {
        val root = tmp.root
        listOf("beta", "Alpha", ".hidden", "Android/data", "Android/obb", "Android/media").forEach {
            File(root, it).mkdirs()
        }
        File(root, "file.pdf").writeText("x")

        assertEquals(listOf("Alpha", "Android", "beta"), FolderBrowser.subfolders(root).map { it.name })
        assertEquals(listOf("media"), FolderBrowser.subfolders(File(root, "Android")).map { it.name })
    }

    @Test
    fun `validateFolderName rejects empty, invalid and existing names`() {
        File(tmp.root, "Taken").mkdir()

        assertEquals(FolderNameError.EMPTY, FolderBrowser.validateFolderName(tmp.root, "   "))
        assertEquals(FolderNameError.INVALID, FolderBrowser.validateFolderName(tmp.root, "a/b"))
        assertEquals(FolderNameError.INVALID, FolderBrowser.validateFolderName(tmp.root, "what?"))
        assertEquals(FolderNameError.INVALID, FolderBrowser.validateFolderName(tmp.root, ".."))
        assertEquals(FolderNameError.EXISTS, FolderBrowser.validateFolderName(tmp.root, "Taken"))
        assertNull(FolderBrowser.validateFolderName(tmp.root, "Faturalar 2026 ÇŞĞ"))
    }

    @Test
    fun `createFolder creates a trimmed folder and refuses a taken name`() {
        val created = FolderBrowser.createFolder(tmp.root, "  Yeni  ").getOrThrow()

        assertEquals(File(tmp.root, "Yeni"), created)
        assertTrue(created.isDirectory)
        assertTrue(FolderBrowser.createFolder(tmp.root, "Yeni").isFailure)
    }
}
