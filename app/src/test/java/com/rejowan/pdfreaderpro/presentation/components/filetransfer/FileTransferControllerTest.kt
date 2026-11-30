package com.rejowan.pdfreaderpro.presentation.components.filetransfer

import com.rejowan.pdfreaderpro.data.repository.PathReferenceUpdater
import com.rejowan.pdfreaderpro.domain.repository.PdfFileRepository
import com.rejowan.pdfreaderpro.util.ConflictResolution
import com.rejowan.pdfreaderpro.util.TransferMode
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class FileTransferControllerTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private val repository = mockk<PdfFileRepository>(relaxed = true)
    private val updater = mockk<PathReferenceUpdater>(relaxed = true)
    private var finished = 0
    private lateinit var src: File
    private lateinit var dest: File

    @Before
    fun setup() {
        src = tmp.newFolder("src")
        dest = tmp.newFolder("dest")
        // Default: the file lands under its own name in the destination.
        coEvery { repository.transferPdf(any(), any(), any(), any()) } answers {
            Result.success(File(secondArg<String>(), File(firstArg<String>()).name).absolutePath)
        }
    }

    private fun pdf(dir: File, name: String) = File(dir, name).apply { writeText(name) }.absolutePath

    private fun TestScope.controller() = FileTransferController(
        scope = this,
        pdfFileRepository = repository,
        pathReferenceUpdater = updater,
        ioDispatcher = StandardTestDispatcher(testScheduler),
        onFinished = { finished++ }
    )

    private fun TestScope.collectResults(c: FileTransferController): MutableList<FileTransferController.Summary> {
        val results = mutableListOf<FileTransferController.Summary>()
        // Subscribe right away: results has no replay, like the screen that is already collecting.
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { c.results.collect { results += it } }
        return results
    }

    @Test
    fun `start opens the picker in the folder of the first file`() = runTest {
        val c = controller()
        val a = pdf(src, "a.pdf")

        c.start(listOf(a, a), TransferMode.MOVE)

        assertEquals(
            FileTransferController.State.PickingFolder(listOf(a), TransferMode.MOVE, src.absolutePath),
            c.state.value
        )
        c.start(listOf(pdf(src, "b.pdf")), TransferMode.COPY) // ignored while busy
        assertEquals(TransferMode.MOVE, (c.state.value as FileTransferController.State.PickingFolder).mode)
    }

    @Test
    fun `copy without conflicts transfers everything and reports a summary`() = runTest {
        val c = controller()
        val results = collectResults(c)
        val a = pdf(src, "a.pdf")
        val b = pdf(src, "b.pdf")

        c.start(listOf(a, b), TransferMode.COPY)
        c.onFolderChosen(dest.absolutePath)
        advanceUntilIdle()

        coVerify { repository.transferPdf(a, dest.absolutePath, TransferMode.COPY, ConflictResolution.KEEP_BOTH) }
        coVerify { repository.transferPdf(b, dest.absolutePath, TransferMode.COPY, ConflictResolution.KEEP_BOTH) }
        coVerify(exactly = 1) { repository.refreshPdfs() }
        coVerify(exactly = 0) { updater.onMoved(any(), any()) }
        assertEquals(FileTransferController.State.Idle, c.state.value)
        assertEquals(listOf(FileTransferController.Summary(TransferMode.COPY, 2, 0, 0, null)), results)
        assertEquals(1, finished)
    }

    @Test
    fun `move updates stored paths of each moved file`() = runTest {
        val c = controller()
        val a = pdf(src, "a.pdf")

        c.start(listOf(a), TransferMode.MOVE)
        c.onFolderChosen(dest.absolutePath)
        advanceUntilIdle()

        coVerify { updater.onMoved(a, File(dest, "a.pdf").absolutePath) }
    }

    @Test
    fun `conflicts are asked one by one and apply-to-all covers the rest`() = runTest {
        val c = controller()
        val results = collectResults(c)
        val a = pdf(src, "a.pdf")
        val b = pdf(src, "b.pdf")
        val free = pdf(src, "free.pdf")
        pdf(dest, "a.pdf")
        pdf(dest, "b.pdf")

        c.start(listOf(a, b, free), TransferMode.COPY)
        c.onFolderChosen(dest.absolutePath)
        advanceUntilIdle()
        assertEquals(FileTransferController.State.Conflict(TransferMode.COPY, "a.pdf", 1), c.state.value)

        c.onConflictResolved(ConflictResolution.REPLACE, applyToAll = true)
        advanceUntilIdle()

        coVerify { repository.transferPdf(a, any(), TransferMode.COPY, ConflictResolution.REPLACE) }
        coVerify { repository.transferPdf(b, any(), TransferMode.COPY, ConflictResolution.REPLACE) }
        coVerify { repository.transferPdf(free, any(), TransferMode.COPY, ConflictResolution.KEEP_BOTH) }
        // A replaced copy target is a different document now.
        coVerify { updater.onReplaced(File(dest, "a.pdf").absolutePath) }
        coVerify(exactly = 0) { updater.onReplaced(File(dest, "free.pdf").absolutePath) }
        assertEquals(3, results.single().succeeded)
    }

    @Test
    fun `skipped and failed files are counted separately`() = runTest {
        val c = controller()
        val results = collectResults(c)
        val a = pdf(src, "a.pdf")
        val b = pdf(src, "b.pdf")
        val broken = pdf(src, "broken.pdf")
        pdf(dest, "a.pdf")
        pdf(dest, "b.pdf")
        val error = IOException("Not enough space")
        coEvery { repository.transferPdf(a, any(), any(), ConflictResolution.SKIP) } returns Result.success(null)
        coEvery { repository.transferPdf(broken, any(), any(), any()) } returns Result.failure(error)

        c.start(listOf(a, b, broken), TransferMode.MOVE)
        c.onFolderChosen(dest.absolutePath)
        advanceUntilIdle()
        c.onConflictResolved(ConflictResolution.SKIP, applyToAll = false)
        assertEquals(FileTransferController.State.Conflict(TransferMode.MOVE, "b.pdf", 0), c.state.value)
        c.onConflictResolved(ConflictResolution.KEEP_BOTH, applyToAll = false)
        advanceUntilIdle()

        assertEquals(FileTransferController.Summary(TransferMode.MOVE, 1, 1, 1, error), results.single())
        coVerify(exactly = 0) { updater.onMoved(a, any()) }
    }

    @Test
    fun `cancel closes the picker without transferring`() = runTest {
        val c = controller()
        c.start(listOf(pdf(src, "a.pdf")), TransferMode.COPY)

        c.cancel()
        advanceUntilIdle()

        assertTrue(c.state.value == FileTransferController.State.Idle)
        coVerify(exactly = 0) { repository.transferPdf(any(), any(), any(), any()) }
        assertEquals(0, finished)
    }
}
