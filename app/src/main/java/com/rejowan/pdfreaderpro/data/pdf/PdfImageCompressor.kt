package com.rejowan.pdfreaderpro.data.pdf

import com.itextpdf.kernel.pdf.CompressionConstants
import com.itextpdf.kernel.pdf.PdfArray
import com.itextpdf.kernel.pdf.PdfDictionary
import com.itextpdf.kernel.pdf.PdfName
import com.itextpdf.kernel.pdf.PdfNumber
import com.itextpdf.kernel.pdf.PdfObject
import com.itextpdf.kernel.pdf.PdfPage
import com.itextpdf.kernel.pdf.PdfStream
import timber.log.Timber
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

/** How hard Compress treats the images of a PDF (the text and vector drawings are never touched). */
data class ImageCompressionSettings(val maxDpi: Int, val jpegQuality: Int) {
    companion object {
        val LOW = ImageCompressionSettings(maxDpi = 200, jpegQuality = 85)
        val MEDIUM = ImageCompressionSettings(maxDpi = 150, jpegQuality = 75)
        val HIGH = ImageCompressionSettings(maxDpi = 100, jpegQuality = 60)

        /** The tool passes 0.8 (Low), 0.5 (Medium) or 0.2 (High). */
        fun forQuality(quality: Float): ImageCompressionSettings = when {
            quality >= 0.7f -> LOW
            quality >= 0.4f -> MEDIUM
            else -> HIGH
        }
    }
}

/** An image taken out of a PDF, ready to be encoded again. */
sealed interface SourceImage {
    val width: Int
    val height: Int

    /** JPEG file bytes (DCTDecode stream). */
    class Jpeg(override val width: Int, override val height: Int, val bytes: ByteArray) : SourceImage

    /** Decoded 8-bit samples, [components] per pixel (1 = gray, 3 = RGB), row by row. */
    class Raw(
        override val width: Int,
        override val height: Int,
        val components: Int,
        val pixels: ByteArray
    ) : SourceImage
}

/** Scales an image to the target size and encodes it as JPEG; null when it cannot. */
fun interface JpegEncoder {
    fun encode(source: SourceImage, targetWidth: Int, targetHeight: Int, quality: Int): ByteArray?
}

/**
 * Shrinks the images of the pages it is given: an image larger than the level's resolution allows
 * for its page is scaled down, and JPEG images are encoded again at the level's quality. An image
 * is replaced only when that saves at least [MIN_SAVING] of its size.
 *
 * Left as they are: masks and images with transparency (SMask/Mask), CMYK, palette and
 * other colour spaces, unusual bit depths or decode arrays, and filters such as JPX, JBIG2 and
 * CCITT. Flate (lossless) images are only re-encoded when they have to be scaled down, so
 * diagrams and screenshots that are already small keep their sharp edges.
 *
 * One instance is used for one document: it remembers which images it has seen, because an
 * image shared by many pages appears in each of their resources.
 */
class PdfImageCompressor(private val encoder: JpegEncoder) {

    private val seen = HashSet<Int>()

    /** Number of images replaced so far. */
    var replacedImages = 0
        private set

    fun processPage(page: PdfPage, settings: ImageCompressionSettings) {
        val size = page.pageSize
        val longestSidePt = max(size.width, size.height)
        val maxPixels = ceil(settings.maxDpi * longestSidePt / 72f).toInt().coerceAtLeast(1)
        processResources(page.resources.pdfObject, maxPixels, settings, depth = 0)
    }

    private fun processResources(resources: PdfDictionary?, maxPixels: Int, settings: ImageCompressionSettings, depth: Int) {
        val xObjects = resources?.getAsDictionary(PdfName.XObject) ?: return
        for (key in xObjects.keySet()) {
            val stream = xObjects.getAsStream(key) ?: continue
            if (stream.isFlushed) continue
            val id = stream.indirectReference?.objNumber
            if (id != null && !seen.add(id)) continue
            when (stream.getAsName(PdfName.Subtype)) {
                PdfName.Image -> try {
                    processImage(stream, maxPixels, settings)
                } catch (e: Exception) {
                    Timber.w(e, "Image left as is")
                } catch (e: OutOfMemoryError) {
                    Timber.w(e, "Image too large to re-encode, left as is")
                }
                PdfName.Form -> if (depth < MAX_FORM_DEPTH) {
                    processResources(stream.getAsDictionary(PdfName.Resources), maxPixels, settings, depth + 1)
                }
            }
        }
    }

    private fun processImage(stream: PdfStream, maxPixels: Int, settings: ImageCompressionSettings) {
        if (stream.getAsBoolean(PdfName.ImageMask)?.value == true) return
        if (stream.containsKey(PdfName.SMask) || stream.containsKey(PdfName.Mask)) return
        if (stream.containsKey(PdfName.Decode)) return
        if (stream.getAsNumber(PdfName.BitsPerComponent)?.intValue() != 8) return
        val width = stream.getAsNumber(PdfName.Width)?.intValue() ?: return
        val height = stream.getAsNumber(PdfName.Height)?.intValue() ?: return
        if (width <= 0 || height <= 0 || width.toLong() * height < MIN_IMAGE_PIXELS) return
        val components = colorComponents(stream.get(PdfName.ColorSpace)) ?: return

        val longest = max(width, height)
        val scale = if (longest > maxPixels) maxPixels.toDouble() / longest else 1.0
        val encoded = stream.getBytes(false)
        val source = when (singleFilter(stream) ?: return) {
            PdfName.DCTDecode -> SourceImage.Jpeg(width, height, encoded)
            PdfName.FlateDecode, NO_FILTER -> {
                if (scale >= 1.0) return // already small enough: keep it lossless
                val pixels = stream.getBytes(true)
                if (pixels.size < width.toLong() * height * components) return
                SourceImage.Raw(width, height, components, pixels)
            }
            else -> return
        }
        val targetWidth = (width * scale).roundToInt().coerceAtLeast(1)
        val targetHeight = (height * scale).roundToInt().coerceAtLeast(1)
        val jpeg = encoder.encode(source, targetWidth, targetHeight, settings.jpegQuality) ?: return
        if (jpeg.size > encoded.size * (1 - MIN_SAVING)) return

        stream.setData(jpeg)
        stream.put(PdfName.Filter, PdfName.DCTDecode)
        stream.remove(PdfName.DecodeParms)
        stream.put(PdfName.Width, PdfNumber(targetWidth))
        stream.put(PdfName.Height, PdfNumber(targetHeight))
        stream.put(PdfName.BitsPerComponent, PdfNumber(8))
        // The encoders write colour JPEGs (a gray picture becomes three equal channels).
        stream.put(PdfName.ColorSpace, PdfName.DeviceRGB)
        // JPEG data is already compressed; Flate on top would only cost time.
        stream.compressionLevel = CompressionConstants.NO_COMPRESSION
        replacedImages++
    }

    /** 1 or 3 for gray and RGB colour spaces; null for anything this class does not re-encode. */
    private fun colorComponents(colorSpace: PdfObject?): Int? = when (colorSpace) {
        PdfName.DeviceGray, PdfName.CalGray -> 1
        PdfName.DeviceRGB, PdfName.CalRGB -> 3
        is PdfArray -> when (colorSpace.getAsName(0)) {
            PdfName.ICCBased -> when (colorSpace.getAsStream(1)?.getAsNumber(PdfName.N)?.intValue()) {
                1 -> 1
                3 -> 3
                else -> null
            }
            PdfName.CalGray -> 1
            PdfName.CalRGB -> 3
            else -> null
        }
        else -> null
    }

    /** The stream's only filter, [NO_FILTER] when it has none, null when it has a chain. */
    private fun singleFilter(stream: PdfStream): PdfName? = when (val filter = stream.get(PdfName.Filter)) {
        null -> NO_FILTER
        is PdfName -> filter
        is PdfArray -> if (filter.size() == 1) filter.getAsName(0) else null
        else -> null
    }

    companion object {
        /** Replace an image only when the new one is at least this much smaller. */
        const val MIN_SAVING = 0.10
        /** Icons and logos below this many pixels are not worth touching. */
        const val MIN_IMAGE_PIXELS = 128L * 128L
        private const val MAX_FORM_DEPTH = 8
        private val NO_FILTER = PdfName("None")
    }
}
