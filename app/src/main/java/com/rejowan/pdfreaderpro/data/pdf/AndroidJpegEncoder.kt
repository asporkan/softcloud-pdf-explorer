package com.rejowan.pdfreaderpro.data.pdf

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import java.io.ByteArrayOutputStream

/** [JpegEncoder] with Android's decoder and encoder; memory stays near the size of the target image. */
class AndroidJpegEncoder : JpegEncoder {

    override fun encode(source: SourceImage, targetWidth: Int, targetHeight: Int, quality: Int): ByteArray? {
        val bitmap = when (source) {
            is SourceImage.Jpeg -> decodeJpeg(source, targetWidth)
            is SourceImage.Raw -> rawToBitmap(source, targetWidth, targetHeight)
        } ?: return null
        val sized = if (bitmap.width == targetWidth && bitmap.height == targetHeight) {
            bitmap
        } else {
            Bitmap.createScaledBitmap(bitmap, targetWidth, targetHeight, true).also { bitmap.recycle() }
        }
        return try {
            ByteArrayOutputStream().use { out ->
                if (!sized.compress(Bitmap.CompressFormat.JPEG, quality, out)) null else out.toByteArray()
            }
        } finally {
            sized.recycle()
        }
    }

    /** Decodes at the smallest power-of-two reduction that is still at least as wide as the target. */
    private fun decodeJpeg(source: SourceImage.Jpeg, targetWidth: Int): Bitmap? {
        var sample = 1
        while (source.width / (sample * 2) >= targetWidth) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeByteArray(source.bytes, 0, source.bytes.size, options)
    }

    /**
     * Builds the bitmap straight from the samples, picking every n-th pixel down to about twice the
     * target size (the final filtered scale then smooths it) so the full image is never allocated.
     */
    private fun rawToBitmap(source: SourceImage.Raw, targetWidth: Int, targetHeight: Int): Bitmap? {
        val width = minOf(source.width, targetWidth * 2)
        val height = minOf(source.height, targetHeight * 2)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val row = IntArray(width)
        val c = source.components
        val px = source.pixels
        for (y in 0 until height) {
            val sy = (y.toLong() * source.height / height).toInt()
            val rowStart = sy.toLong() * source.width * c
            for (x in 0 until width) {
                val sx = (x.toLong() * source.width / width).toInt()
                val i = (rowStart + sx.toLong() * c).toInt()
                row[x] = if (c == 1) {
                    val g = px[i].toInt() and 0xFF
                    Color.rgb(g, g, g)
                } else {
                    Color.rgb(px[i].toInt() and 0xFF, px[i + 1].toInt() and 0xFF, px[i + 2].toInt() and 0xFF)
                }
            }
            bitmap.setPixels(row, 0, width, 0, y, width, 1)
        }
        return bitmap
    }
}
