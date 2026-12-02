package com.rejowan.pdfreaderpro.data.pdf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ImagePreparerTest {

    @Test
    fun `sampleSize keeps small images at full size`() {
        assertEquals(1, AndroidImagePreparer.sampleSize(4000, 6000, 24_000_000))
    }

    @Test
    fun `sampleSize halves until the image fits the pixel budget`() {
        // A 12000 x 9000 scan (108 MP) is decoded at a quarter of each side.
        val sample = AndroidImagePreparer.sampleSize(12_000, 9_000, 24_000_000)
        assertEquals(4, sample)
        assertTrue((12_000L / sample) * (9_000L / sample) <= 24_000_000)
        assertEquals(2, AndroidImagePreparer.sampleSize(6_000, 4_001, 12_000_000))
    }

    private val box = ImageLimit(maxWidth = 1090, maxHeight = 1604, jpegQuality = 75)

    @Test
    fun `fitWithin keeps images that already fit`() {
        assertEquals(800 to 1200, AndroidImagePreparer.fitWithin(800, 1200, box))
    }

    @Test
    fun `fitWithin scales down by the tighter side and keeps the aspect ratio`() {
        // Portrait scan, limited by width.
        assertEquals(1090 to 1453, AndroidImagePreparer.fitWithin(3000, 4000, box))
        // Landscape photo on a portrait page, limited by width as well.
        assertEquals(1090 to 818, AndroidImagePreparer.fitWithin(4000, 3000, box))
        // Tall strip, limited by height.
        assertEquals(401 to 1604, AndroidImagePreparer.fitWithin(1000, 4000, box))
    }

    @Test
    fun `limitSampleSize never decodes below the fitted size in either orientation`() {
        for ((w, h) in listOf(3000 to 4000, 4000 to 3000, 12_000 to 9_000, 1000 to 4000, 500 to 500)) {
            val sample = AndroidImagePreparer.limitSampleSize(w, h, box)
            // Whether or not the decoder turns the image, it is decoded at least as large as the
            // page needs (1 px of rounding allowed).
            for ((sw, sh) in listOf(w to h, h to w)) {
                val (fw, fh) = AndroidImagePreparer.fitWithin(sw, sh, box)
                assertTrue("$sw x $sh sample $sample", sw / sample >= fw - 1 && sh / sample >= fh - 1)
            }
        }
        // 3000 x 4000 needs about 36% of each side: decoded at half size, then scaled.
        assertEquals(2, AndroidImagePreparer.limitSampleSize(3000, 4000, box))
        assertEquals(1, AndroidImagePreparer.limitSampleSize(500, 500, box))
    }
}
