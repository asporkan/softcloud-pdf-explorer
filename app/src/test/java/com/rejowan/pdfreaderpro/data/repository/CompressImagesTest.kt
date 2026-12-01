package com.rejowan.pdfreaderpro.data.repository

import android.content.Context
import com.itextpdf.io.image.ImageDataFactory
import com.itextpdf.kernel.geom.PageSize
import com.itextpdf.kernel.geom.Rectangle
import com.itextpdf.kernel.pdf.PdfDocument
import com.itextpdf.kernel.pdf.PdfName
import com.itextpdf.kernel.pdf.PdfReader
import com.itextpdf.kernel.pdf.PdfStream
import com.itextpdf.kernel.pdf.PdfWriter
import com.itextpdf.kernel.pdf.canvas.PdfCanvas
import com.itextpdf.kernel.pdf.canvas.parser.PdfTextExtractor
import com.itextpdf.kernel.pdf.navigation.PdfExplicitDestination
import com.itextpdf.kernel.pdf.xobject.PdfImageXObject
import com.itextpdf.kernel.font.PdfFontFactory
import com.itextpdf.io.font.constants.StandardFonts
import com.rejowan.pdfreaderpro.data.pdf.ImageCompressionSettings
import com.rejowan.pdfreaderpro.data.pdf.JpegEncoder
import com.rejowan.pdfreaderpro.data.pdf.SourceImage
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Random
import javax.imageio.IIOImage
import javax.imageio.ImageIO
import javax.imageio.ImageWriteParam

/** JVM stand-in for AndroidJpegEncoder (same contract, ImageIO instead of Bitmap). */
private val jvmEncoder = JpegEncoder { source, w, h, quality ->
    val full: BufferedImage = when (source) {
        is SourceImage.Jpeg -> ImageIO.read(ByteArrayInputStream(source.bytes))
        is SourceImage.Raw -> BufferedImage(source.width, source.height, BufferedImage.TYPE_INT_RGB).apply {
            for (y in 0 until source.height) for (x in 0 until source.width) {
                val i = (y * source.width + x) * source.components
                val rgb = if (source.components == 1) {
                    val g = source.pixels[i].toInt() and 0xFF; (g shl 16) or (g shl 8) or g
                } else {
                    ((source.pixels[i].toInt() and 0xFF) shl 16) or
                        ((source.pixels[i + 1].toInt() and 0xFF) shl 8) or (source.pixels[i + 2].toInt() and 0xFF)
                }
                setRGB(x, y, rgb)
            }
        }
    }
    val scaled = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB)
    scaled.createGraphics().apply {
        setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
        drawImage(full, 0, 0, w, h, null); dispose()
    }
    val writer = ImageIO.getImageWritersByFormatName("jpeg").next()
    val out = ByteArrayOutputStream()
    ImageIO.createImageOutputStream(out).use { ios ->
        writer.output = ios
        val param = writer.defaultWriteParam.apply {
            compressionMode = ImageWriteParam.MODE_EXPLICIT; compressionQuality = quality / 100f
        }
        writer.write(null, IIOImage(scaled, null, null), param)
    }
    writer.dispose()
    out.toByteArray()
}

class CompressImagesTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private val repository = PdfToolsRepositoryImpl(context = mockk<Context>(relaxed = true), jpegEncoder = jvmEncoder)

    /** A noisy photo, like a scanned page: JPEG barely compresses it losslessly. */
    private fun photo(w: Int, h: Int, quality: Float = 0.95f): ByteArray {
        val img = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB)
        val rnd = Random(7)
        for (y in 0 until h) for (x in 0 until w) {
            val base = ((x * 255 / w) shl 16) or ((y * 255 / h) shl 8)
            img.setRGB(x, y, base or rnd.nextInt(256))
        }
        val writer = ImageIO.getImageWritersByFormatName("jpeg").next()
        val out = ByteArrayOutputStream()
        ImageIO.createImageOutputStream(out).use { ios ->
            writer.output = ios
            val p = writer.defaultWriteParam.apply { compressionMode = ImageWriteParam.MODE_EXPLICIT; compressionQuality = quality }
            writer.write(null, IIOImage(img, null, null), p)
        }
        return out.toByteArray()
    }

    private fun pngWithAlpha(w: Int, h: Int): ByteArray {
        val img = BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB)
        for (y in 0 until h) for (x in 0 until w) img.setRGB(x, y, ((x % 256) shl 24) or 0x3366CC)
        return ByteArrayOutputStream().also { ImageIO.write(img, "png", it) }.toByteArray()
    }

    /**
     * Page 1: big JPEG scan + text. Page 2: same JPEG again (shared object) + big raw RGB image.
     * Page 3: small logo and a PNG with transparency. Bookmark on page 2.
     */
    private fun input(): String {
        val file = File(tmp.root, "in.pdf")
        PdfDocument(PdfWriter(file.absolutePath)).use { pdf ->
            val scan = PdfImageXObject(ImageDataFactory.create(photo(2480, 3508)))
            // Noisy like a scan, so lossless Flate cannot shrink it much.
            val rawPixels = ByteArray(2000 * 1500 * 3).also { Random(3).nextBytes(it) }
            val raw = PdfImageXObject(ImageDataFactory.create(2000, 1500, 3, 8, rawPixels, null))
            val logo = PdfImageXObject(ImageDataFactory.create(photo(100, 100)))
            val alpha = PdfImageXObject(ImageDataFactory.create(pngWithAlpha(1600, 1600)))
            val font = PdfFontFactory.createFont(StandardFonts.HELVETICA)

            PdfCanvas(pdf.addNewPage(PageSize.A4)).apply {
                addXObjectFittedIntoRectangle(scan, Rectangle(0f, 0f, 595f, 842f))
                beginText().setFontAndSize(font, 14f).moveText(40.0, 800.0).showText("Sayfa bir metni").endText()
            }
            PdfCanvas(pdf.addNewPage(PageSize.A4)).apply {
                addXObjectFittedIntoRectangle(scan, Rectangle(0f, 421f, 297f, 421f))
                addXObjectFittedIntoRectangle(raw, Rectangle(0f, 0f, 595f, 420f))
            }
            PdfCanvas(pdf.addNewPage(PageSize.A4)).apply {
                addXObjectFittedIntoRectangle(logo, Rectangle(20f, 20f, 50f, 50f))
                addXObjectFittedIntoRectangle(alpha, Rectangle(100f, 100f, 400f, 400f))
            }
            pdf.getOutlines(false).addOutline("Bolum 2").addDestination(PdfExplicitDestination.createFit(pdf.getPage(2)))
        }
        return file.absolutePath
    }

    private data class Img(val page: Int, val width: Int, val height: Int, val filter: PdfName?, val hasSMask: Boolean, val bytes: Int)

    private fun images(path: String): List<Img> = PdfDocument(PdfReader(path)).use { pdf ->
        (1..pdf.numberOfPages).flatMap { n ->
            val xo = pdf.getPage(n).resources.pdfObject.getAsDictionary(PdfName.XObject) ?: return@flatMap emptyList()
            xo.keySet().mapNotNull { k ->
                val s: PdfStream = xo.getAsStream(k) ?: return@mapNotNull null
                Img(
                    n, s.getAsNumber(PdfName.Width).intValue(), s.getAsNumber(PdfName.Height).intValue(),
                    s.getAsName(PdfName.Filter), s.containsKey(PdfName.SMask), s.getBytes(false).size
                )
            }.sortedBy { it.width * it.height }
        }
    }

    @Test
    fun `high level scales scans to 100 dpi and leaves logos and transparent images alone`() = runTest {
        val src = input()
        val out = File(tmp.root, "high.pdf").absolutePath

        val result = repository.compressPdf(src, out, quality = 0.2f)

        assertTrue(result.exceptionOrNull()?.toString(), result.isSuccess)
        val maxSide = Math.ceil(100 * 842 / 72.0).toInt() // A4 long side at 100 dpi = 1170 px
        val after = images(out)
        val scans = after.filter { it.filter == PdfName.DCTDecode && it.width > 200 }
        assertEquals(after.joinToString("\n"), 3, scans.size) // scan on p1 and p2 (same object), raw image on p2 now JPEG
        scans.forEach { assertTrue("$it", maxOf(it.width, it.height) <= maxSide) }
        val logo = after.single { it.page == 3 && it.width == 100 }
        assertEquals(PdfName.DCTDecode, logo.filter)
        val transparent = after.single { it.hasSMask }
        assertEquals(1600, transparent.width) // untouched
        assertTrue(File(out).length() < File(src).length() / 3)
        // Text, pages and bookmarks survive.
        PdfDocument(PdfReader(out)).use { pdf ->
            assertEquals(3, pdf.numberOfPages)
            assertTrue(PdfTextExtractor.getTextFromPage(pdf.getPage(1)).contains("Sayfa bir metni"))
            assertEquals("Bolum 2", pdf.getOutlines(false).allChildren.single().title)
        }
    }

    @Test
    fun `levels give decreasing sizes and the images stay readable`() = runTest {
        val src = input()
        val sizes = listOf(0.8f, 0.5f, 0.2f).map { q ->
            val out = File(tmp.root, "q$q.pdf").absolutePath
            assertTrue(repository.compressPdf(src, out, quality = q).isSuccess)
            // Every re-encoded image decodes and matches its declared size.
            PdfDocument(PdfReader(out)).use { pdf ->
                val xo = pdf.getPage(1).resources.pdfObject.getAsDictionary(PdfName.XObject)
                val s = xo.getAsStream(xo.keySet().first())
                val decoded = ImageIO.read(ByteArrayInputStream(s.getBytes(false)))
                assertEquals(s.getAsNumber(PdfName.Width).intValue(), decoded.width)
                assertEquals(s.getAsNumber(PdfName.Height).intValue(), decoded.height)
            }
            File(out).length()
        }
        assertTrue("$sizes", sizes[0] > sizes[1] && sizes[1] > sizes[2])
    }

    @Test
    fun `a small lossless image is kept lossless`() = runTest {
        val file = File(tmp.root, "chart.pdf")
        PdfDocument(PdfWriter(file.absolutePath)).use { pdf ->
            val pixels = ByteArray(600 * 400 * 3) { if (it % 7 == 0) 0 else -1 }
            val chart = PdfImageXObject(ImageDataFactory.create(600, 400, 3, 8, pixels, null))
            PdfCanvas(pdf.addNewPage(PageSize.A4)).addXObjectFittedIntoRectangle(chart, Rectangle(50f, 400f, 300f, 200f))
        }
        val out = File(tmp.root, "chart_out.pdf").absolutePath

        assertTrue(repository.compressPdf(file.absolutePath, out, quality = 0.2f).isSuccess)

        assertEquals(PdfName.FlateDecode, images(out).single().filter)
    }

    @Test
    fun `settings follow the quality the tool passes`() {
        assertEquals(ImageCompressionSettings.LOW, ImageCompressionSettings.forQuality(0.8f))
        assertEquals(ImageCompressionSettings.MEDIUM, ImageCompressionSettings.forQuality(0.5f))
        assertEquals(ImageCompressionSettings.HIGH, ImageCompressionSettings.forQuality(0.2f))
    }
}
