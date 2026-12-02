package com.rejowan.pdfreaderpro.data.pdf

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.os.Build
import java.io.File
import java.io.IOException
import kotlin.math.roundToInt

/** One picked image, ready to be placed on an Images-to-PDF page. */
data class PreparedImage(
    /** File that iText embeds. */
    val path: String,
    /** Clockwise rotation (0, 90, 180 or 270) applied when the image is drawn on the page. */
    val rotationDegrees: Int,
    /** True when [path] is a temporary copy that is deleted once its page is written. */
    val temporary: Boolean,
)

/**
 * Most an image may take on its page when the user asks for a smaller file: the pixel box it is
 * fitted into (upright) and the JPEG quality of the scaled copy.
 */
data class ImageLimit(val maxWidth: Int, val maxHeight: Int, val jpegQuality: Int)

/** The image could not be decoded (damaged file or a format this device cannot read). */
class UnreadableImageException(val fileName: String, cause: Throwable? = null) :
    IOException("Unreadable image: $fileName", cause)

/**
 * Decides how an image goes into the PDF while keeping memory bounded.
 *
 * iText embeds JPEG data as is, but it unpacks every other format into raw pixels first: one
 * large PNG scan needs hundreds of MB of heap, and WebP/HEIC are not supported at all.
 */
fun interface ImagePreparer {
    /** [limit] null keeps the image's own resolution; only what memory requires is reduced. */
    fun prepare(path: String, workDir: File, limit: ImageLimit?): PreparedImage
}

class AndroidImagePreparer : ImagePreparer {

    override fun prepare(path: String, workDir: File, limit: ImageLimit?): PreparedImage {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        val orientation = exifOrientation(path)
        if (limit != null) return prepareLimited(path, workDir, bounds, orientation, limit)

        when (bounds.outMimeType) {
            "image/jpeg" -> {
                // Embedded without decoding; a plain EXIF rotation is applied on the page.
                val rotation = ROTATIONS[orientation]
                if (rotation != null) return PreparedImage(path, rotation, temporary = false)
            }
            "image/png", "image/gif", "image/bmp" -> {
                // Small enough for iText to unpack: keep it lossless.
                if (bounds.outWidth.toLong() * bounds.outHeight <= MAX_DIRECT_PIXELS) {
                    return PreparedImage(path, 0, temporary = false)
                }
            }
        }
        return reencode(path, workDir, bounds, orientation)
    }

    /**
     * Smaller file asked for: the image is scaled into [limit] and stored as JPEG. Small graphics
     * that already fit stay lossless, and an original JPEG is kept when the copy saves too little.
     */
    private fun prepareLimited(
        path: String,
        workDir: File,
        bounds: BitmapFactory.Options,
        orientation: Int,
        limit: ImageLimit,
    ): PreparedImage {
        val fits = bounds.outWidth > 0 && bounds.outHeight > 0 &&
            fitWithin(bounds.outWidth, bounds.outHeight, limit) == (bounds.outWidth to bounds.outHeight)
        if (fits && bounds.outMimeType in LOSSLESS_TYPES && bounds.outWidth.toLong() * bounds.outHeight <= MAX_DIRECT_PIXELS) {
            return PreparedImage(path, 0, temporary = false)
        }
        val copy = reencode(path, workDir, bounds, orientation, limit)
        val rotation = ROTATIONS[orientation]
        if (bounds.outMimeType == "image/jpeg" && rotation != null &&
            File(copy.path).length() > File(path).length() * MIN_SAVING_RATIO
        ) {
            File(copy.path).delete()
            return PreparedImage(path, rotation, temporary = false)
        }
        return copy
    }

    /** Decodes a downsampled copy (EXIF orientation applied) and stores it as JPEG. */
    private fun reencode(
        path: String,
        workDir: File,
        bounds: BitmapFactory.Options,
        orientation: Int,
        limit: ImageLimit? = null,
    ): PreparedImage {
        val name = File(path).name
        val maxPixels = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) MAX_DECODE_PIXELS else MAX_DECODE_PIXELS_OLD
        val sampleFor = { width: Int, height: Int ->
            val memorySample = sampleSize(width, height, maxPixels)
            if (limit == null) memorySample else maxOf(memorySample, limitSampleSize(width, height, limit))
        }
        var decoded = try {
            decode(path, bounds, orientation, sampleFor)
        } catch (e: IOException) {
            throw UnreadableImageException(name, e)
        } ?: throw UnreadableImageException(name)

        if (decoded.hasAlpha()) {
            // JPEG has no transparency; transparent areas would turn black.
            val flat = Bitmap.createBitmap(decoded.width, decoded.height, Bitmap.Config.ARGB_8888)
            Canvas(flat).apply {
                drawColor(Color.WHITE)
                drawBitmap(decoded, 0f, 0f, null)
            }
            decoded.recycle()
            decoded = flat
        }

        if (limit != null) {
            val (width, height) = fitWithin(decoded.width, decoded.height, limit)
            if (width < decoded.width || height < decoded.height) {
                val scaled = Bitmap.createScaledBitmap(decoded, width, height, true)
                if (scaled !== decoded) decoded.recycle()
                decoded = scaled
            }
        }

        workDir.mkdirs()
        val out = File.createTempFile("img_", ".jpg", workDir)
        try {
            out.outputStream().buffered().use { decoded.compress(Bitmap.CompressFormat.JPEG, limit?.jpegQuality ?: JPEG_QUALITY, it) }
        } finally {
            decoded.recycle()
        }
        return PreparedImage(out.absolutePath, 0, temporary = true)
    }

    private fun decode(
        path: String,
        bounds: BitmapFactory.Options,
        orientation: Int,
        sampleFor: (width: Int, height: Int) -> Int,
    ): Bitmap? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            // Reads HEIC too, and applies the EXIF orientation itself.
            return ImageDecoder.decodeBitmap(ImageDecoder.createSource(File(path))) { decoder, info, _ ->
                decoder.setTargetSampleSize(sampleFor(info.size.width, info.size.height))
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleFor(bounds.outWidth, bounds.outHeight)
        }
        val bitmap = BitmapFactory.decodeFile(path, options) ?: return null
        return applyOrientation(bitmap, orientation)
    }

    companion object {
        /** Above this, PNG/GIF/BMP are re-encoded instead of unpacked by iText (about 16 MB raw). */
        const val MAX_DIRECT_PIXELS = 4_000_000L
        /** Decode budget; bitmaps live outside the Java heap from Android 8. */
        const val MAX_DECODE_PIXELS = 24_000_000L
        const val MAX_DECODE_PIXELS_OLD = 12_000_000L
        const val JPEG_QUALITY = 92
        /** A scaled copy of a JPEG must be at least 10% smaller, or the original is kept. */
        const val MIN_SAVING_RATIO = 0.9

        private val LOSSLESS_TYPES = setOf("image/png", "image/gif", "image/bmp")

        /** EXIF orientations a JPEG can keep by rotating the page content; flips need re-encoding. */
        private val ROTATIONS = mapOf(
            ExifInterface.ORIENTATION_UNDEFINED to 0,
            ExifInterface.ORIENTATION_NORMAL to 0,
            ExifInterface.ORIENTATION_ROTATE_90 to 90,
            ExifInterface.ORIENTATION_ROTATE_180 to 180,
            ExifInterface.ORIENTATION_ROTATE_270 to 270,
        )

        /** Smallest power of two that brings the image under [maxPixels]. */
        fun sampleSize(width: Int, height: Int, maxPixels: Long): Int {
            var sample = 1
            while ((width.toLong() / sample) * (height.toLong() / sample) > maxPixels) sample *= 2
            return sample
        }

        /** Largest size of a [width] x [height] image that fits [limit], keeping the aspect ratio. */
        fun fitWithin(width: Int, height: Int, limit: ImageLimit): Pair<Int, Int> {
            val scale = minOf(1.0, limit.maxWidth.toDouble() / width, limit.maxHeight.toDouble() / height)
            if (scale >= 1.0) return width to height
            return (width * scale).roundToInt().coerceAtLeast(1) to (height * scale).roundToInt().coerceAtLeast(1)
        }

        /**
         * Largest power of two that still decodes at least the size [fitWithin] asks for. The
         * decoder may report the size before or after the EXIF rotation, so the less reducing of
         * both orientations is used; the exact size is reached by scaling afterwards.
         */
        fun limitSampleSize(width: Int, height: Int, limit: ImageLimit): Int {
            if (width <= 0 || height <= 0) return 1
            val asIs = fitWithin(width, height, limit).first.toDouble() / width
            val turned = fitWithin(height, width, limit).first.toDouble() / height
            val scale = maxOf(asIs, turned)
            var sample = 1
            while (scale * sample * 2 <= 1.0) sample *= 2
            return sample
        }

        fun exifOrientation(path: String): Int = try {
            ExifInterface(path).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        } catch (_: Exception) {
            ExifInterface.ORIENTATION_NORMAL
        }

        /** Turns a decoded bitmap upright; returns [bitmap] itself when no change is needed. */
        fun applyOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
            val matrix = orientationMatrix(orientation) ?: return bitmap
            return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
                .also { if (it !== bitmap) bitmap.recycle() }
        }
    }
}

private fun orientationMatrix(orientation: Int): Matrix? = when (orientation) {
    ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> Matrix().apply { setScale(-1f, 1f) }
    ExifInterface.ORIENTATION_ROTATE_180 -> Matrix().apply { setRotate(180f) }
    ExifInterface.ORIENTATION_FLIP_VERTICAL -> Matrix().apply { setScale(1f, -1f) }
    ExifInterface.ORIENTATION_TRANSPOSE -> Matrix().apply { setRotate(90f); postScale(-1f, 1f) }
    ExifInterface.ORIENTATION_ROTATE_90 -> Matrix().apply { setRotate(90f) }
    ExifInterface.ORIENTATION_TRANSVERSE -> Matrix().apply { setRotate(-90f); postScale(-1f, 1f) }
    ExifInterface.ORIENTATION_ROTATE_270 -> Matrix().apply { setRotate(270f) }
    else -> null
}
