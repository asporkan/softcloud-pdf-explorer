package com.rejowan.pdfreaderpro.data.repository

import android.content.Context
import com.rejowan.pdfreaderpro.data.pdf.ImageLimit
import com.rejowan.pdfreaderpro.data.pdf.ImagePreparer
import com.rejowan.pdfreaderpro.data.pdf.PreparedImage
import com.rejowan.pdfreaderpro.data.pdf.UnreadableImageException
import com.rejowan.pdfreaderpro.domain.repository.PdfToolsRepository
import io.mockk.mockk
import com.rejowan.pdfreaderpro.R
import io.mockk.every
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import com.itextpdf.kernel.geom.PageSize
import com.itextpdf.kernel.pdf.PdfDocument
import com.itextpdf.kernel.pdf.PdfReader
import com.itextpdf.kernel.pdf.PdfName
import com.itextpdf.kernel.pdf.PdfArray
import com.itextpdf.kernel.pdf.navigation.PdfStringDestination
import com.itextpdf.kernel.pdf.PdfOutline
import com.itextpdf.kernel.pdf.PdfDictionary
import com.itextpdf.kernel.pdf.PdfWriter
import com.itextpdf.kernel.pdf.canvas.parser.PdfTextExtractor
import com.itextpdf.kernel.pdf.canvas.parser.PdfCanvasProcessor
import com.itextpdf.kernel.pdf.canvas.parser.EventType
import com.itextpdf.kernel.pdf.canvas.parser.data.IEventData
import com.itextpdf.kernel.pdf.canvas.parser.data.ImageRenderInfo
import com.itextpdf.kernel.pdf.canvas.parser.listener.IEventListener
import com.itextpdf.kernel.geom.Matrix
import com.itextpdf.kernel.pdf.navigation.PdfExplicitDestination
import com.itextpdf.layout.Document
import com.itextpdf.layout.element.AreaBreak
import com.itextpdf.layout.element.Paragraph
import java.io.File
import java.awt.image.BufferedImage
import javax.imageio.ImageIO

@OptIn(ExperimentalCoroutinesApi::class)
class PdfToolsRepositoryTest {

    private val testDispatcher = StandardTestDispatcher()

    private lateinit var context: Context
    private lateinit var repository: PdfToolsRepositoryImpl

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        context = mockk(relaxed = true)
    }

    @After
    fun teardown() {
        Dispatchers.resetMain()
    }

    /** Images go in unchanged; the Android decoder is not available in JVM tests. */
    private var imagePreparer = ImagePreparer { path, _, _ -> PreparedImage(path, 0, temporary = false) }

    private fun createRepository(): PdfToolsRepositoryImpl {
        return PdfToolsRepositoryImpl(context = context, imagePreparer = { p, w, l -> imagePreparer.prepare(p, w, l) })
    }

    // region PdfPageSelection Tests
    @Test
    fun `PdfPageSelection with path only has null pages`() {
        val selection = PdfToolsRepository.PdfPageSelection(path = "/path/to/file.pdf")
        assertEquals("/path/to/file.pdf", selection.path)
        assertNull(selection.pages)
    }

    @Test
    fun `PdfPageSelection with pages stores them correctly`() {
        val selection = PdfToolsRepository.PdfPageSelection(
            path = "/path/to/file.pdf",
            pages = listOf(1, 2, 3)
        )
        assertEquals("/path/to/file.pdf", selection.path)
        assertEquals(listOf(1, 2, 3), selection.pages)
    }

    @Test
    fun `PdfPageSelection with empty pages list`() {
        val selection = PdfToolsRepository.PdfPageSelection(
            path = "/path/to/file.pdf",
            pages = emptyList()
        )
        assertEquals(emptyList<Int>(), selection.pages)
    }
    // endregion

    // region CompressionAnalysis Tests
    @Test
    fun `CompressionAnalysis stores all properties`() {
        val analysis = PdfToolsRepository.CompressionAnalysis(
            bytesPerPage = 10000L,
            hasImages = true,
            isAlreadyOptimized = false,
            estimatedRatioLow = 0.9f,
            estimatedRatioMedium = 0.7f,
            estimatedRatioHigh = 0.5f
        )
        assertEquals(10000L, analysis.bytesPerPage)
        assertTrue(analysis.hasImages)
        assertFalse(analysis.isAlreadyOptimized)
        assertEquals(0.9f, analysis.estimatedRatioLow, 0.001f)
        assertEquals(0.7f, analysis.estimatedRatioMedium, 0.001f)
        assertEquals(0.5f, analysis.estimatedRatioHigh, 0.001f)
    }

    @Test
    fun `CompressionAnalysis with already optimized PDF`() {
        val analysis = PdfToolsRepository.CompressionAnalysis(
            bytesPerPage = 5000L,
            hasImages = false,
            isAlreadyOptimized = true,
            estimatedRatioLow = 0.95f,
            estimatedRatioMedium = 0.95f,
            estimatedRatioHigh = 0.95f
        )
        assertTrue(analysis.isAlreadyOptimized)
        assertFalse(analysis.hasImages)
    }
    // endregion

    // region PdfPermissions Tests
    @Test
    fun `PdfPermissions default values are all false`() {
        val permissions = PdfToolsRepository.PdfPermissions()
        assertFalse(permissions.allowPrinting)
        assertFalse(permissions.allowCopying)
        assertFalse(permissions.allowModifying)
        assertFalse(permissions.allowAnnotations)
    }

    @Test
    fun `PdfPermissions with all permissions enabled`() {
        val permissions = PdfToolsRepository.PdfPermissions(
            allowPrinting = true,
            allowCopying = true,
            allowModifying = true,
            allowAnnotations = true
        )
        assertTrue(permissions.allowPrinting)
        assertTrue(permissions.allowCopying)
        assertTrue(permissions.allowModifying)
        assertTrue(permissions.allowAnnotations)
    }

    @Test
    fun `PdfPermissions with partial permissions`() {
        val permissions = PdfToolsRepository.PdfPermissions(
            allowPrinting = true,
            allowCopying = false,
            allowModifying = false,
            allowAnnotations = true
        )
        assertTrue(permissions.allowPrinting)
        assertFalse(permissions.allowCopying)
        assertFalse(permissions.allowModifying)
        assertTrue(permissions.allowAnnotations)
    }
    // endregion

    // region TextWatermarkConfig Tests
    @Test
    fun `TextWatermarkConfig default values`() {
        val config = PdfToolsRepository.TextWatermarkConfig(text = "DRAFT")
        assertEquals("DRAFT", config.text)
        assertEquals(48f, config.fontSize, 0.001f)
        assertEquals(50f, config.opacity, 0.001f)
        assertEquals(-45f, config.rotation, 0.001f)
        assertEquals(PdfToolsRepository.WatermarkPosition.CENTER, config.position)
    }

    @Test
    fun `TextWatermarkConfig with custom values`() {
        val config = PdfToolsRepository.TextWatermarkConfig(
            text = "CONFIDENTIAL",
            fontSize = 72f,
            color = 0xFFFF0000.toInt(),
            opacity = 30f,
            rotation = 0f,
            position = PdfToolsRepository.WatermarkPosition.TOP_LEFT
        )
        assertEquals("CONFIDENTIAL", config.text)
        assertEquals(72f, config.fontSize, 0.001f)
        assertEquals(30f, config.opacity, 0.001f)
        assertEquals(0f, config.rotation, 0.001f)
        assertEquals(PdfToolsRepository.WatermarkPosition.TOP_LEFT, config.position)
    }
    // endregion

    // region ImageWatermarkConfig Tests
    @Test
    fun `ImageWatermarkConfig default values`() {
        val config = PdfToolsRepository.ImageWatermarkConfig(imagePath = "/path/to/logo.png")
        assertEquals("/path/to/logo.png", config.imagePath)
        assertEquals(30f, config.scale, 0.001f)
        assertEquals(50f, config.opacity, 0.001f)
        assertEquals(PdfToolsRepository.WatermarkPosition.CENTER, config.position)
    }

    @Test
    fun `ImageWatermarkConfig with custom values`() {
        val config = PdfToolsRepository.ImageWatermarkConfig(
            imagePath = "/path/to/watermark.png",
            scale = 50f,
            opacity = 75f,
            position = PdfToolsRepository.WatermarkPosition.BOTTOM_RIGHT
        )
        assertEquals("/path/to/watermark.png", config.imagePath)
        assertEquals(50f, config.scale, 0.001f)
        assertEquals(75f, config.opacity, 0.001f)
        assertEquals(PdfToolsRepository.WatermarkPosition.BOTTOM_RIGHT, config.position)
    }
    // endregion

    // region PageNumberConfig Tests
    @Test
    fun `PageNumberConfig default values`() {
        val config = PdfToolsRepository.PageNumberConfig()
        assertEquals(PdfToolsRepository.PageNumberPosition.BOTTOM_CENTER, config.position)
        assertEquals(PdfToolsRepository.PageNumberFormat.NUMBER_ONLY, config.format)
        assertEquals(12f, config.fontSize, 0.001f)
        assertEquals(1, config.startNumber)
        assertEquals("", config.prefix)
        assertEquals("", config.suffix)
        assertEquals(36f, config.marginX, 0.001f)
        assertEquals(30f, config.marginY, 0.001f)
    }

    @Test
    fun `PageNumberConfig with custom values`() {
        val config = PdfToolsRepository.PageNumberConfig(
            position = PdfToolsRepository.PageNumberPosition.TOP_RIGHT,
            format = PdfToolsRepository.PageNumberFormat.X_OF_Y,
            fontSize = 14f,
            color = 0xFF0000FF.toInt(),
            startNumber = 5,
            prefix = "Page ",
            suffix = " -",
            marginX = 50f,
            marginY = 40f
        )
        assertEquals(PdfToolsRepository.PageNumberPosition.TOP_RIGHT, config.position)
        assertEquals(PdfToolsRepository.PageNumberFormat.X_OF_Y, config.format)
        assertEquals(14f, config.fontSize, 0.001f)
        assertEquals(5, config.startNumber)
        assertEquals("Page ", config.prefix)
        assertEquals(" -", config.suffix)
        assertEquals(50f, config.marginX, 0.001f)
        assertEquals(40f, config.marginY, 0.001f)
    }
    // endregion

    // region WatermarkPosition enum Tests
    @Test
    fun `WatermarkPosition has CENTER`() {
        assertEquals("CENTER", PdfToolsRepository.WatermarkPosition.CENTER.name)
    }

    @Test
    fun `WatermarkPosition has TOP_LEFT`() {
        assertEquals("TOP_LEFT", PdfToolsRepository.WatermarkPosition.TOP_LEFT.name)
    }

    @Test
    fun `WatermarkPosition has TOP_CENTER`() {
        assertEquals("TOP_CENTER", PdfToolsRepository.WatermarkPosition.TOP_CENTER.name)
    }

    @Test
    fun `WatermarkPosition has TOP_RIGHT`() {
        assertEquals("TOP_RIGHT", PdfToolsRepository.WatermarkPosition.TOP_RIGHT.name)
    }

    @Test
    fun `WatermarkPosition has BOTTOM_LEFT`() {
        assertEquals("BOTTOM_LEFT", PdfToolsRepository.WatermarkPosition.BOTTOM_LEFT.name)
    }

    @Test
    fun `WatermarkPosition has BOTTOM_CENTER`() {
        assertEquals("BOTTOM_CENTER", PdfToolsRepository.WatermarkPosition.BOTTOM_CENTER.name)
    }

    @Test
    fun `WatermarkPosition has BOTTOM_RIGHT`() {
        assertEquals("BOTTOM_RIGHT", PdfToolsRepository.WatermarkPosition.BOTTOM_RIGHT.name)
    }

    @Test
    fun `WatermarkPosition has TILED`() {
        assertEquals("TILED", PdfToolsRepository.WatermarkPosition.TILED.name)
    }

    @Test
    fun `WatermarkPosition has 8 values`() {
        assertEquals(8, PdfToolsRepository.WatermarkPosition.entries.size)
    }
    // endregion

    // region PageNumberPosition enum Tests
    @Test
    fun `PageNumberPosition has TOP_LEFT`() {
        assertEquals("TOP_LEFT", PdfToolsRepository.PageNumberPosition.TOP_LEFT.name)
    }

    @Test
    fun `PageNumberPosition has TOP_CENTER`() {
        assertEquals("TOP_CENTER", PdfToolsRepository.PageNumberPosition.TOP_CENTER.name)
    }

    @Test
    fun `PageNumberPosition has TOP_RIGHT`() {
        assertEquals("TOP_RIGHT", PdfToolsRepository.PageNumberPosition.TOP_RIGHT.name)
    }

    @Test
    fun `PageNumberPosition has BOTTOM_LEFT`() {
        assertEquals("BOTTOM_LEFT", PdfToolsRepository.PageNumberPosition.BOTTOM_LEFT.name)
    }

    @Test
    fun `PageNumberPosition has BOTTOM_CENTER`() {
        assertEquals("BOTTOM_CENTER", PdfToolsRepository.PageNumberPosition.BOTTOM_CENTER.name)
    }

    @Test
    fun `PageNumberPosition has BOTTOM_RIGHT`() {
        assertEquals("BOTTOM_RIGHT", PdfToolsRepository.PageNumberPosition.BOTTOM_RIGHT.name)
    }

    @Test
    fun `PageNumberPosition has 6 values`() {
        assertEquals(6, PdfToolsRepository.PageNumberPosition.entries.size)
    }
    // endregion

    // region PageNumberFormat enum Tests
    @Test
    fun `PageNumberFormat has NUMBER_ONLY`() {
        assertEquals("NUMBER_ONLY", PdfToolsRepository.PageNumberFormat.NUMBER_ONLY.name)
    }

    @Test
    fun `PageNumberFormat has PAGE_X`() {
        assertEquals("PAGE_X", PdfToolsRepository.PageNumberFormat.PAGE_X.name)
    }

    @Test
    fun `PageNumberFormat has X_OF_Y`() {
        assertEquals("X_OF_Y", PdfToolsRepository.PageNumberFormat.X_OF_Y.name)
    }

    @Test
    fun `PageNumberFormat has DASH_X_DASH`() {
        assertEquals("DASH_X_DASH", PdfToolsRepository.PageNumberFormat.DASH_X_DASH.name)
    }

    @Test
    fun `PageNumberFormat has CUSTOM`() {
        assertEquals("CUSTOM", PdfToolsRepository.PageNumberFormat.CUSTOM.name)
    }

    @Test
    fun `PageNumberFormat has 5 values`() {
        assertEquals(5, PdfToolsRepository.PageNumberFormat.entries.size)
    }
    // endregion

    // region Repository Method Error Handling Tests
    @Test
    fun `mergePdfs with empty input list returns failure`() = runTest {
        repository = createRepository()
        advanceUntilIdle()

        val result = repository.mergePdfs(
            inputPaths = emptyList(),
            outputPath = "/output/merged.pdf"
        )

        assertTrue(result.isFailure)
    }

    @Test
    fun `mergePdfs with non-existent files returns failure`() = runTest {
        repository = createRepository()
        advanceUntilIdle()

        val result = repository.mergePdfs(
            inputPaths = listOf("/nonexistent/file1.pdf", "/nonexistent/file2.pdf"),
            outputPath = "/output/merged.pdf"
        )

        assertTrue(result.isFailure)
    }

    @Test
    fun `splitPdf with empty ranges returns failure`() = runTest {
        repository = createRepository()
        advanceUntilIdle()

        val result = repository.splitPdf(
            inputPath = "/nonexistent/file.pdf",
            outputDir = "/output",
            ranges = emptyList()
        )

        assertTrue(result.isFailure)
    }

    @Test
    fun `splitIntoPages with non-existent file returns failure`() = runTest {
        repository = createRepository()
        advanceUntilIdle()

        val result = repository.splitIntoPages(
            inputPath = "/nonexistent/file.pdf",
            outputDir = "/output"
        )

        assertTrue(result.isFailure)
    }

    @Test
    fun `extractPages with empty pages list returns failure`() = runTest {
        repository = createRepository()
        advanceUntilIdle()

        val result = repository.extractPages(
            inputPath = "/nonexistent/file.pdf",
            outputPath = "/output/extracted.pdf",
            pages = emptyList()
        )

        assertTrue(result.isFailure)
    }

    @Test
    fun `rotatePages with non-existent file returns failure`() = runTest {
        repository = createRepository()
        advanceUntilIdle()

        val result = repository.rotatePages(
            inputPath = "/nonexistent/file.pdf",
            outputPath = "/output/rotated.pdf",
            rotation = 90
        )

        assertTrue(result.isFailure)
    }

    @Test
    fun `reorderPages with empty order returns failure`() = runTest {
        repository = createRepository()
        advanceUntilIdle()

        val result = repository.reorderPages(
            inputPath = "/nonexistent/file.pdf",
            outputPath = "/output/reordered.pdf",
            newOrder = emptyList()
        )

        assertTrue(result.isFailure)
    }

    @Test
    fun `compressPdf with non-existent file returns failure`() = runTest {
        repository = createRepository()
        advanceUntilIdle()

        val result = repository.compressPdf(
            inputPath = "/nonexistent/file.pdf",
            outputPath = "/output/compressed.pdf"
        )

        assertTrue(result.isFailure)
    }

    @Test
    fun `imagesToPdf with empty image list returns failure`() = runTest {
        repository = createRepository()
        advanceUntilIdle()

        val result = repository.imagesToPdf(
            imagePaths = emptyList(),
            outputPath = "/output/images.pdf"
        )

        assertTrue(result.isFailure)
    }

    @Test
    fun `pdfToImages with non-existent file returns failure`() = runTest {
        repository = createRepository()
        advanceUntilIdle()

        val result = repository.pdfToImages(
            inputPath = "/nonexistent/file.pdf",
            outputDir = "/output"
        )

        assertTrue(result.isFailure)
    }

    @Test
    fun `getPageCount with non-existent file returns failure`() = runTest {
        repository = createRepository()
        advanceUntilIdle()

        val result = repository.getPageCount("/nonexistent/file.pdf")

        assertTrue(result.isFailure)
    }

    @Test
    fun `analyzeCompressionPotential with non-existent file returns failure`() = runTest {
        repository = createRepository()
        advanceUntilIdle()

        val result = repository.analyzeCompressionPotential("/nonexistent/file.pdf")

        assertTrue(result.isFailure)
    }

    @Test
    fun `lockPdf with non-existent file returns failure`() = runTest {
        repository = createRepository()
        advanceUntilIdle()

        val result = repository.lockPdf(
            inputPath = "/nonexistent/file.pdf",
            outputPath = "/output/locked.pdf",
            userPassword = "user123",
            ownerPassword = "owner123"
        )

        assertTrue(result.isFailure)
    }

    @Test
    fun `unlockPdf with non-existent file returns failure`() = runTest {
        repository = createRepository()
        advanceUntilIdle()

        val result = repository.unlockPdf(
            inputPath = "/nonexistent/file.pdf",
            outputPath = "/output/unlocked.pdf",
            password = "password"
        )

        assertTrue(result.isFailure)
    }

    @Test
    fun `isPasswordProtected with non-existent file returns failure`() = runTest {
        repository = createRepository()
        advanceUntilIdle()

        val result = repository.isPasswordProtected("/nonexistent/file.pdf")

        assertTrue(result.isFailure)
    }

    @Test
    fun `removePages with empty pages list returns failure`() = runTest {
        repository = createRepository()
        advanceUntilIdle()

        val result = repository.removePages(
            inputPath = "/nonexistent/file.pdf",
            outputPath = "/output/removed.pdf",
            pagesToRemove = emptyList()
        )

        assertTrue(result.isFailure)
    }

    @Test
    fun `addTextWatermark with non-existent file returns failure`() = runTest {
        repository = createRepository()
        advanceUntilIdle()

        val config = PdfToolsRepository.TextWatermarkConfig(text = "DRAFT")
        val result = repository.addTextWatermark(
            inputPath = "/nonexistent/file.pdf",
            outputPath = "/output/watermarked.pdf",
            config = config
        )

        assertTrue(result.isFailure)
    }

    @Test
    fun `addImageWatermark with non-existent file returns failure`() = runTest {
        repository = createRepository()
        advanceUntilIdle()

        val config = PdfToolsRepository.ImageWatermarkConfig(imagePath = "/path/to/logo.png")
        val result = repository.addImageWatermark(
            inputPath = "/nonexistent/file.pdf",
            outputPath = "/output/watermarked.pdf",
            config = config
        )

        assertTrue(result.isFailure)
    }

    @Test
    fun `addPageNumbers with non-existent file returns failure`() = runTest {
        repository = createRepository()
        advanceUntilIdle()

        val config = PdfToolsRepository.PageNumberConfig()
        val result = repository.addPageNumbers(
            inputPath = "/nonexistent/file.pdf",
            outputPath = "/output/numbered.pdf",
            config = config
        )

        assertTrue(result.isFailure)
    }

    @Test
    fun `mergePdfsWithSelection with empty selections returns failure`() = runTest {
        repository = createRepository()
        advanceUntilIdle()

        val result = repository.mergePdfsWithSelection(
            selections = emptyList(),
            outputPath = "/output/merged.pdf"
        )

        assertTrue(result.isFailure)
    }
    // endregion

    // region Data Class Equality Tests
    @Test
    fun `PdfPageSelection equals works correctly`() {
        val selection1 = PdfToolsRepository.PdfPageSelection(
            path = "/path/file.pdf",
            pages = listOf(1, 2, 3)
        )
        val selection2 = PdfToolsRepository.PdfPageSelection(
            path = "/path/file.pdf",
            pages = listOf(1, 2, 3)
        )
        assertEquals(selection1, selection2)
    }

    @Test
    fun `CompressionAnalysis equals works correctly`() {
        val analysis1 = PdfToolsRepository.CompressionAnalysis(
            bytesPerPage = 1000L,
            hasImages = true,
            isAlreadyOptimized = false,
            estimatedRatioLow = 0.9f,
            estimatedRatioMedium = 0.7f,
            estimatedRatioHigh = 0.5f
        )
        val analysis2 = PdfToolsRepository.CompressionAnalysis(
            bytesPerPage = 1000L,
            hasImages = true,
            isAlreadyOptimized = false,
            estimatedRatioLow = 0.9f,
            estimatedRatioMedium = 0.7f,
            estimatedRatioHigh = 0.5f
        )
        assertEquals(analysis1, analysis2)
    }

    @Test
    fun `PdfPermissions equals works correctly`() {
        val permissions1 = PdfToolsRepository.PdfPermissions(
            allowPrinting = true,
            allowCopying = false,
            allowModifying = true,
            allowAnnotations = false
        )
        val permissions2 = PdfToolsRepository.PdfPermissions(
            allowPrinting = true,
            allowCopying = false,
            allowModifying = true,
            allowAnnotations = false
        )
        assertEquals(permissions1, permissions2)
    }
    // endregion

    // region Merge Output Tests (real files)
    /** Page width encodes (file, page) so output order can be checked: 100 * file + page. */
    private fun createPdf(
        name: String,
        fileNo: Int,
        pages: Int,
        tagged: Boolean = false,
        bookmarks: Boolean = false
    ): String {
        val file = File(tempFolder.root, name)
        PdfDocument(PdfWriter(file.absolutePath)).use { pdf ->
            if (tagged) pdf.setTagged()
            val document = Document(pdf, PageSize((100 * fileNo + 1).toFloat(), 400f))
            for (page in 1..pages) {
                val size = PageSize((100 * fileNo + page).toFloat(), 400f)
                if (page > 1) document.add(AreaBreak(size))
                document.add(Paragraph("file $fileNo page $page"))
            }
            if (bookmarks) {
                val root = pdf.getOutlines(false)
                for (page in 1..pages) {
                    root.addOutline("f$fileNo p$page")
                        .addDestination(PdfExplicitDestination.createFit(pdf.getPage(page)))
                }
            }
            document.close()
        }
        return file.absolutePath
    }

    private fun pageWidths(path: String): List<Int> =
        PdfDocument(PdfReader(path)).use { pdf ->
            (1..pdf.numberOfPages).map { pdf.getPage(it).pageSize.width.toInt() }
        }

    @Test
    fun `mergePdfs keeps every page of every file in order`() = runTest {
        repository = createRepository()
        val inputs = (1..5).map { createPdf("in_$it.pdf", it, pages = 4) }
        val output = File(tempFolder.root, "out.pdf").absolutePath

        val result = repository.mergePdfs(inputs, output)

        assertTrue(result.exceptionOrNull()?.toString(), result.isSuccess)
        val expected = (1..5).flatMap { f -> (1..4).map { p -> 100 * f + p } }
        assertEquals(expected, pageWidths(output))
    }

    @Test
    fun `mergePdfsWithSelection copies only selected pages in given order`() = runTest {
        repository = createRepository()
        val a = createPdf("a.pdf", 1, pages = 5)
        val b = createPdf("b.pdf", 2, pages = 3)
        val output = File(tempFolder.root, "out.pdf").absolutePath

        val result = repository.mergePdfsWithSelection(
            selections = listOf(
                PdfToolsRepository.PdfPageSelection(a, listOf(4, 2, 99)),
                PdfToolsRepository.PdfPageSelection(b)
            ),
            outputPath = output
        )

        assertTrue(result.exceptionOrNull()?.toString(), result.isSuccess)
        assertEquals(listOf(104, 102, 201, 202, 203), pageWidths(output))
    }

    @Test
    fun `mergePdfs handles tagged and untagged sources together`() = runTest {
        repository = createRepository()
        val inputs = listOf(
            createPdf("tagged1.pdf", 1, pages = 3, tagged = true),
            createPdf("plain.pdf", 2, pages = 2),
            createPdf("tagged2.pdf", 3, pages = 2, tagged = true)
        )
        val output = File(tempFolder.root, "out.pdf").absolutePath

        val result = repository.mergePdfs(inputs, output)

        assertTrue(result.exceptionOrNull()?.toString(), result.isSuccess)
        assertEquals(listOf(101, 102, 103, 201, 202, 301, 302), pageWidths(output))
    }

    @Test
    fun `mergePdfs keeps bookmarks of tagged and bookmarked sources`() = runTest {
        repository = createRepository()
        val inputs = listOf(
            createPdf("b1.pdf", 1, pages = 3, tagged = true, bookmarks = true),
            createPdf("b2.pdf", 2, pages = 2),
            createPdf("b3.pdf", 3, pages = 2, bookmarks = true)
        )
        val output = File(tempFolder.root, "out.pdf").absolutePath

        val result = repository.mergePdfs(inputs, output)

        assertTrue(result.exceptionOrNull()?.toString(), result.isSuccess)
        assertEquals(listOf(101, 102, 103, 201, 202, 301, 302), pageWidths(output))
        val titles = PdfDocument(PdfReader(output)).use { pdf ->
            pdf.getOutlines(false).allChildren.map { it.title }
        }
        assertEquals(listOf("f1 p1", "f1 p2", "f1 p3", "f3 p1", "f3 p2"), titles)
    }

    @Test
    fun `mergePdfs with unreadable source fails and leaves no open handle`() = runTest {
        repository = createRepository()
        val good = createPdf("good.pdf", 1, pages = 2)
        val bad = File(tempFolder.root, "bad.pdf").apply { writeText("not a pdf") }.absolutePath
        val output = File(tempFolder.root, "out.pdf")

        val result = repository.mergePdfs(listOf(good, bad), output.absolutePath)

        assertTrue(result.isFailure)
        // Output stream was closed, so the partial file can be deleted by the caller.
        assertTrue(output.delete() || !output.exists())
    }
    // endregion

    // region Large-file tools: batched copy keeps content, order and bookmarks (F4-2)
    // COPY_BATCH_PAGES is 8; 20-page files make every tool cross batch boundaries.

    private fun rotations(path: String): List<Int> =
        PdfDocument(PdfReader(path)).use { pdf -> (1..pdf.numberOfPages).map { pdf.getPage(it).rotation } }

    private fun outlineTitles(path: String): List<String> =
        PdfDocument(PdfReader(path)).use { pdf -> pdf.getOutlines(false).allChildren.map { it.title } }

    private fun pageText(path: String, page: Int): String =
        PdfDocument(PdfReader(path)).use { pdf -> PdfTextExtractor.getTextFromPage(pdf.getPage(page)) }

    /** Distinct image XObjects reachable from all pages' resources. */
    private fun imageXObjectCount(path: String): Int =
        PdfDocument(PdfReader(path)).use { pdf ->
            (1..pdf.numberOfPages).flatMap { n ->
                val xobjects = pdf.getPage(n).resources.getResource(PdfName.XObject) ?: return@flatMap emptyList()
                xobjects.keySet().mapNotNull { key ->
                    val stream = xobjects.getAsStream(key)
                    if (stream?.getAsName(PdfName.Subtype) == PdfName.Image) stream.indirectReference.objNumber else null
                }
            }.toSet().size
        }

    private fun out(name: String) = File(tempFolder.root, name).absolutePath

    @Test
    fun `rotatePages rotates only selected pages across batches`() = runTest {
        repository = createRepository()
        val input = createPdf("r.pdf", 1, pages = 20)

        val result = repository.rotatePages(input, out("r_out.pdf"), 90, listOf(1, 9, 20))

        assertTrue(result.exceptionOrNull()?.toString(), result.isSuccess)
        assertEquals((1..20).map { 100 + it }, pageWidths(out("r_out.pdf")))
        assertEquals((1..20).map { if (it in setOf(1, 9, 20)) 90 else 0 }, rotations(out("r_out.pdf")))
    }

    @Test
    fun `reorderPages applies the new order across batches`() = runTest {
        repository = createRepository()
        val input = createPdf("o.pdf", 1, pages = 20)
        val order = (1..20).reversed().toList()

        val result = repository.reorderPages(input, out("o_out.pdf"), order)

        assertTrue(result.exceptionOrNull()?.toString(), result.isSuccess)
        assertEquals(order.map { 100 + it }, pageWidths(out("o_out.pdf")))
    }

    @Test
    fun `removePages and extractPages keep the right pages across batches`() = runTest {
        repository = createRepository()
        val input = createPdf("x.pdf", 1, pages = 20)

        assertTrue(repository.removePages(input, out("x_rm.pdf"), listOf(2, 8, 9, 17)).isSuccess)
        assertEquals((1..20).filter { it !in setOf(2, 8, 9, 17) }.map { 100 + it }, pageWidths(out("x_rm.pdf")))

        assertTrue(repository.extractPages(input, out("x_ex.pdf"), listOf(3, 10, 11, 19)).isSuccess)
        assertEquals(listOf(103, 110, 111, 119), pageWidths(out("x_ex.pdf")))
    }

    @Test
    fun `compressPdf and splitPdf keep every page across batches`() = runTest {
        repository = createRepository()
        val input = createPdf("c.pdf", 1, pages = 20)

        assertTrue(repository.compressPdf(input, out("c_out.pdf"), 0.5f).isSuccess)
        assertEquals((1..20).map { 100 + it }, pageWidths(out("c_out.pdf")))

        val parts = repository.splitPdf(input, tempFolder.root.absolutePath, listOf("1-13", "14-20")).getOrThrow()
        assertEquals((1..13).map { 100 + it }, pageWidths(parts[0]))
        assertEquals((14..20).map { 100 + it }, pageWidths(parts[1]))
    }

    @Test
    fun `addPageNumbers numbers selected pages across batches`() = runTest {
        repository = createRepository()
        val input = createPdf("n.pdf", 1, pages = 20)

        val result = repository.addPageNumbers(
            input, out("n_out.pdf"),
            PdfToolsRepository.PageNumberConfig(startNumber = 1), listOf(5, 12)
        )

        assertTrue(result.exceptionOrNull()?.toString(), result.isSuccess)
        assertEquals(20, pageWidths(out("n_out.pdf")).size)
        // Page body already shows "N" once ("file 1 page N"); a stamped number adds a second one.
        val count = { page: Int ->
            Regex("\\b$page\\b").findAll(pageText(out("n_out.pdf"), page)).count()
        }
        assertEquals(2, count(12))
        assertEquals(2, count(5))
        assertEquals(1, count(6))
    }

    @Test
    fun `addPageNumbers stamps the localized page and x-of-y formats`() = runTest {
        // Turkish resources, as the device would return them.
        every { context.getString(R.string.page_number_title, *anyVararg()) } answers {
            "Sayfa %d".format(*(args[1] as Array<*>))
        }
        every { context.getString(R.string.format_x_of_y_preview, *anyVararg()) } answers {
            "%1\$d / %2\$d".format(*(args[1] as Array<*>))
        }
        repository = createRepository()
        val input = createPdf("loc.pdf", 1, pages = 3)

        assertTrue(
            repository.addPageNumbers(
                input, out("px.pdf"),
                PdfToolsRepository.PageNumberConfig(format = PdfToolsRepository.PageNumberFormat.PAGE_X), null
            ).isSuccess
        )
        assertTrue(pageText(out("px.pdf"), 2).contains("Sayfa 2"))
        assertFalse(pageText(out("px.pdf"), 2).contains("Page"))

        assertTrue(
            repository.addPageNumbers(
                input, out("xy.pdf"),
                PdfToolsRepository.PageNumberConfig(format = PdfToolsRepository.PageNumberFormat.X_OF_Y), null
            ).isSuccess
        )
        assertTrue(pageText(out("xy.pdf"), 3).contains("3 / 3"))
    }

    @Test
    fun `text and image watermarks stamp every page and share one image`() = runTest {
        repository = createRepository()
        val input = createPdf("w.pdf", 1, pages = 20)
        val png = File(tempFolder.root, "wm.png").also { file ->
            ImageIO.write(BufferedImage(40, 20, BufferedImage.TYPE_INT_RGB), "png", file)
        }

        val text = repository.addTextWatermark(
            input, out("tw.pdf"), PdfToolsRepository.TextWatermarkConfig(text = "GIZLI"), null
        )
        assertTrue(text.exceptionOrNull()?.toString(), text.isSuccess)
        assertTrue((1..20).all { pageText(out("tw.pdf"), it).contains("GIZLI") })

        val tiled = repository.addImageWatermark(
            input, out("iw.pdf"),
            PdfToolsRepository.ImageWatermarkConfig(
                imagePath = png.absolutePath,
                position = PdfToolsRepository.WatermarkPosition.TILED
            ),
            null
        )
        assertTrue(tiled.exceptionOrNull()?.toString(), tiled.isSuccess)
        assertEquals((1..20).map { 100 + it }, pageWidths(out("iw.pdf")))
        assertEquals(1, imageXObjectCount(out("iw.pdf")))
    }

    @Test
    fun `mergePdfs splits a long source into batches without duplicating bookmarks`() = runTest {
        repository = createRepository()
        val inputs = listOf(
            createPdf("m1.pdf", 1, pages = 20, bookmarks = true),
            createPdf("m2.pdf", 2, pages = 3, tagged = true, bookmarks = true)
        )

        val result = repository.mergePdfs(inputs, out("m_out.pdf"))

        assertTrue(result.exceptionOrNull()?.toString(), result.isSuccess)
        assertEquals((1..20).map { 100 + it } + listOf(201, 202, 203), pageWidths(out("m_out.pdf")))
        assertEquals((1..20).map { "f1 p$it" } + (1..3).map { "f2 p$it" }, outlineTitles(out("m_out.pdf")))
    }

    @Test
    fun `imagesToPdf writes one page per image`() = runTest {
        repository = createRepository()
        val images = (1..10).map { i ->
            File(tempFolder.root, "img$i.png").also { file ->
                ImageIO.write(BufferedImage(60 + i, 80, BufferedImage.TYPE_INT_RGB), "png", file)
            }.absolutePath
        }

        val result = repository.imagesToPdf(images, out("img.pdf"))

        assertTrue(result.exceptionOrNull()?.toString(), result.isSuccess)
        assertEquals(10, pageWidths(out("img.pdf")).size)
        assertEquals(10, imageXObjectCount(out("img.pdf")))
    }

    private fun imageCtms(path: String): List<Matrix> =
        PdfDocument(PdfReader(path)).use { pdf ->
            (1..pdf.numberOfPages).flatMap { n ->
                val found = mutableListOf<Matrix>()
                PdfCanvasProcessor(object : IEventListener {
                    override fun eventOccurred(data: IEventData, type: EventType) {
                        if (data is ImageRenderInfo) found += data.imageCtm
                    }
                    override fun getSupportedEvents() = setOf(EventType.RENDER_IMAGE)
                }).processPageContent(pdf.getPage(n))
                found
            }
        }

    private fun png(name: String, width: Int, height: Int): String =
        File(tempFolder.root, name).also { file ->
            ImageIO.write(BufferedImage(width, height, BufferedImage.TYPE_INT_RGB), "png", file)
        }.absolutePath

    @Test
    fun `imagesToPdf turns pages by the prepared rotation and keeps them inside the margins`() = runTest {
        val rotations = mapOf("r0.png" to 0, "r90.png" to 90, "r180.png" to 180, "r270.png" to 270)
        imagePreparer = ImagePreparer { path, _, _ -> PreparedImage(path, rotations.getValue(File(path).name), false) }
        repository = createRepository()
        val images = rotations.keys.map { png(it, 200, 100) } // landscape pixels

        val result = repository.imagesToPdf(images, out("rot.pdf"))

        assertTrue(result.exceptionOrNull()?.toString(), result.isSuccess)
        val (r0, r90, r180, r270) = imageCtms(out("rot.pdf"))
        // Not turned: wider than tall, top-left aligned at the 36 pt margin.
        assertTrue(r0.get(Matrix.I11) > r0.get(Matrix.I22))
        assertEquals(36f, r0.get(Matrix.I31), 0.01f)
        // A quarter turn shows the image upright (taller than wide) and maps x to -y.
        assertEquals(0f, r90.get(Matrix.I11), 0.01f)
        assertTrue(r90.get(Matrix.I12) < 0 && r90.get(Matrix.I21) > 0)
        assertTrue(-r90.get(Matrix.I12) > r90.get(Matrix.I21))
        assertTrue(r180.get(Matrix.I11) < 0 && r180.get(Matrix.I22) < 0)
        assertTrue(r270.get(Matrix.I12) > 0 && r270.get(Matrix.I21) < 0)
        for (m in listOf(r0, r90, r180, r270)) {
            // Every corner of the drawn image stays inside the A4 margins.
            val xs = listOf(0f to 0f, 1f to 0f, 0f to 1f, 1f to 1f).map { (u, v) ->
                u * m.get(Matrix.I11) + v * m.get(Matrix.I21) + m.get(Matrix.I31)
            }
            val ys = listOf(0f to 0f, 1f to 0f, 0f to 1f, 1f to 1f).map { (u, v) ->
                u * m.get(Matrix.I12) + v * m.get(Matrix.I22) + m.get(Matrix.I32)
            }
            assertTrue(xs.all { it in 35.9f..(PageSize.A4.width - 35.9f) })
            assertTrue(ys.all { it in 35.9f..(PageSize.A4.height - 35.9f) })
        }
    }

    @Test
    fun `imagesToPdf deletes temporary copies and reports unreadable images`() = runTest {
        val source = png("big.png", 50, 40)
        val copy = File(tempFolder.root, "copy.png")
        imagePreparer = ImagePreparer { path, _, _ ->
            if (path.endsWith("broken.heic")) throw UnreadableImageException("broken.heic")
            File(path).copyTo(copy, overwrite = true)
            PreparedImage(copy.absolutePath, 0, temporary = true)
        }
        repository = createRepository()

        val ok = repository.imagesToPdf(listOf(source), out("tmp.pdf"))
        val broken = repository.imagesToPdf(listOf(source, "/x/broken.heic"), out("broken.pdf"))

        assertTrue(ok.exceptionOrNull()?.toString(), ok.isSuccess)
        assertFalse(copy.exists())
        assertEquals("broken.heic", (broken.exceptionOrNull() as UnreadableImageException).fileName)
    }

    @Test
    fun `imagesToPdf limits images to the compression level over the A4 box`() = runTest {
        val limits = mutableListOf<ImageLimit?>()
        imagePreparer = ImagePreparer { path, _, limit ->
            limits += limit
            PreparedImage(path, 0, temporary = false)
        }
        repository = createRepository()
        val image = png("photo.png", 30, 40)

        assertTrue(repository.imagesToPdf(listOf(image), out("full.pdf")).isSuccess)
        assertTrue(repository.imagesToPdf(listOf(image), out("low.pdf"), quality = 0.8f).isSuccess)
        assertTrue(repository.imagesToPdf(listOf(image), out("medium.pdf"), quality = 0.5f).isSuccess)
        assertTrue(repository.imagesToPdf(listOf(image), out("high.pdf"), quality = 0.2f).isSuccess)

        // No level: full size. Levels: 200/150/100 dpi over the 523 x 770 pt box inside the A4 margins.
        assertEquals(null, limits[0])
        assertEquals(ImageLimit(maxWidth = 1453, maxHeight = 2139, jpegQuality = 85), limits[1])
        assertEquals(ImageLimit(maxWidth = 1090, maxHeight = 1604, jpegQuality = 75), limits[2])
        assertEquals(ImageLimit(maxWidth = 726, maxHeight = 1069, jpegQuality = 60), limits[3])
    }
    // endregion

    // region Bookmarks in single-file tools (F4-4)
    /** 20 pages; B1(p1)[B1.1(p3), B1.2(p9)], B2(p12)[B2.1(p17)], B3(p20). Page width = 100 + page. */
    private fun createOutlinedPdf(name: String): String {
        val file = File(tempFolder.root, name)
        PdfDocument(PdfWriter(file.absolutePath)).use { pdf ->
            val document = Document(pdf, PageSize(101f, 400f))
            for (page in 1..20) {
                if (page > 1) document.add(AreaBreak(PageSize((100 + page).toFloat(), 400f)))
                document.add(Paragraph("p$page"))
            }
            val root = pdf.getOutlines(false)
            fun add(parent: PdfOutline, title: String, page: Int): PdfOutline =
                parent.addOutline(title).apply { addDestination(PdfExplicitDestination.createFit(pdf.getPage(page))) }
            val b1 = add(root, "B1", 1)
            add(b1, "B1.1", 3)
            add(b1, "B1.2", 9)
            val b2 = add(root, "B2", 12)
            add(b2, "B2.1", 17)
            add(root, "B3", 20)
            document.close()
        }
        return file.absolutePath
    }

    /** "title->width of the target page" per bookmark, indented by depth; null target = no page. */
    private fun outlineTree(path: String): List<String> =
        PdfDocument(PdfReader(path)).use { pdf ->
            val names = pdf.catalog.getNameTree(PdfName.Dests)
            val lines = mutableListOf<String>()
            fun walk(node: PdfOutline, depth: Int) {
                for (child in node.allChildren) {
                    val page = child.destination?.getDestinationPage(names) as? PdfDictionary
                    val width = page?.let { pdf.getPage(it)?.pageSize?.width?.toInt() }
                    lines += "  ".repeat(depth) + "${child.title}->$width"
                    walk(child, depth + 1)
                }
            }
            pdf.getOutlines(false)?.let { walk(it, 0) }
            lines
        }

    private val fullTree = listOf(
        "B1->101", "  B1.1->103", "  B1.2->109", "B2->112", "  B2.1->117", "B3->120"
    )

    @Test
    fun `page-editing tools keep the whole bookmark tree`() = runTest {
        repository = createRepository()
        val input = createOutlinedPdf("o.pdf")

        assertTrue(repository.rotatePages(input, out("rot.pdf"), 90, listOf(2)).isSuccess)
        assertEquals(fullTree, outlineTree(out("rot.pdf")))

        assertTrue(repository.compressPdf(input, out("cmp.pdf"), 0.5f).isSuccess)
        assertEquals(fullTree, outlineTree(out("cmp.pdf")))

        assertTrue(
            repository.addTextWatermark(
                input, out("wm.pdf"), PdfToolsRepository.TextWatermarkConfig(text = "X"), null
            ).isSuccess
        )
        assertEquals(fullTree, outlineTree(out("wm.pdf")))

        assertTrue(
            repository.addPageNumbers(input, out("pn.pdf"), PdfToolsRepository.PageNumberConfig(), null).isSuccess
        )
        assertEquals(fullTree, outlineTree(out("pn.pdf")))
    }

    @Test
    fun `reorder keeps bookmarks pointing at the same content`() = runTest {
        repository = createRepository()
        val input = createOutlinedPdf("o.pdf")

        assertTrue(repository.reorderPages(input, out("re.pdf"), (1..20).reversed().toList()).isSuccess)

        assertEquals(fullTree, outlineTree(out("re.pdf")))
    }

    @Test
    fun `removed pages drop their own bookmarks`() = runTest {
        repository = createRepository()
        val input = createOutlinedPdf("o.pdf")

        assertTrue(repository.removePages(input, out("rm.pdf"), listOf(9, 17, 20)).isSuccess)

        assertEquals(listOf("B1->101", "  B1.1->103", "B2->112"), outlineTree(out("rm.pdf")))
    }

    @Test
    fun `split parts and extracted pages keep only their bookmarks`() = runTest {
        repository = createRepository()
        val input = createOutlinedPdf("o.pdf")

        val parts = repository.splitPdf(input, tempFolder.root.absolutePath, listOf("1-10", "11-20")).getOrThrow()
        assertEquals(listOf("B1->101", "  B1.1->103", "  B1.2->109"), outlineTree(parts[0]))
        assertEquals(listOf("B2->112", "  B2.1->117", "B3->120"), outlineTree(parts[1]))

        assertTrue(repository.extractPages(input, out("ex.pdf"), listOf(12, 17, 20)).isSuccess)
        assertEquals(listOf("B2->112", "  B2.1->117", "B3->120"), outlineTree(out("ex.pdf")))
    }

    @Test
    fun `a heading whose page was removed points at its first remaining child`() = runTest {
        repository = createRepository()
        val input = createOutlinedPdf("o.pdf")

        assertTrue(repository.removePages(input, out("rm12.pdf"), listOf(12)).isSuccess)

        assertEquals(
            listOf("B1->101", "  B1.1->103", "  B1.2->109", "B2->117", "  B2.1->117", "B3->120"),
            outlineTree(out("rm12.pdf"))
        )
    }

    @Test
    fun `bookmark view and named destinations survive`() = runTest {
        repository = createRepository()
        val file = File(tempFolder.root, "named.pdf")
        PdfDocument(PdfWriter(file.absolutePath)).use { pdf ->
            val document = Document(pdf, PageSize(101f, 400f))
            for (page in 1..12) {
                if (page > 1) document.add(AreaBreak(PageSize((100 + page).toFloat(), 400f)))
                document.add(Paragraph("p$page"))
            }
            pdf.addNamedDestination("sec10", PdfExplicitDestination.createXYZ(pdf.getPage(10), 0f, 300f, 2f).pdfObject)
            val root = pdf.getOutlines(false)
            root.addOutline("Named").addDestination(PdfStringDestination("sec10"))
            root.addOutline("XYZ").addDestination(PdfExplicitDestination.createXYZ(pdf.getPage(11), 5f, 250f, 1.5f))
            document.close()
        }

        assertTrue(repository.rotatePages(file.absolutePath, out("nv.pdf"), 180, null).isSuccess)

        assertEquals(listOf("Named->110", "XYZ->111"), outlineTree(out("nv.pdf")))
        PdfDocument(PdfReader(out("nv.pdf"))).use { pdf ->
            val view = pdf.getOutlines(false).allChildren[1].destination.pdfObject as PdfArray
            assertEquals(listOf("/XYZ", "5", "250", "1.5"), (1 until view.size()).map { view.get(it).toString() })
        }
    }

    @Test
    fun `a pdf without bookmarks gets no bookmark tree`() = runTest {
        repository = createRepository()
        val input = createPdf("plain.pdf", 1, pages = 10)

        assertTrue(repository.rotatePages(input, out("plain_r.pdf"), 90, null).isSuccess)

        PdfDocument(PdfReader(out("plain_r.pdf"))).use { pdf -> assertFalse(pdf.hasOutlines()) }
    }
    // endregion
}
