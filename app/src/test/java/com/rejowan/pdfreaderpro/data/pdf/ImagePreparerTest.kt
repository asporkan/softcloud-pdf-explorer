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
}
