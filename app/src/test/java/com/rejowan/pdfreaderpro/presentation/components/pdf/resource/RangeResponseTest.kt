package com.rejowan.pdfreaderpro.presentation.components.pdf.resource

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.IOException

class RangeResponseTest {

    @Test
    fun `parse reads first-last and clamps the end to the document`() {
        assertEquals(0L..65535L, RangeResponse.parse("0-65535", 1_000_000))
        assertEquals(500L..999L, RangeResponse.parse("500-5000", 1000))
        // Offsets past 2 GB (a 2.3 GB scan) are plain longs.
        assertEquals(2_400_000_000L..2_400_065_535L, RangeResponse.parse("2400000000-2400065535", 2_500_000_000))
    }

    @Test
    fun `parse rejects ranges it cannot serve`() {
        assertNull(RangeResponse.parse(null, 1000))
        assertNull(RangeResponse.parse("1000-1100", 1000)) // starts past the end
        assertNull(RangeResponse.parse("50-10", 1000))
        assertNull(RangeResponse.parse("-10", 1000))
        assertNull(RangeResponse.parse("abc", 1000))
        assertNull(RangeResponse.parse("0-9", 0))
    }

    @Test
    fun `skipFully then BoundedStream returns exactly the asked bytes`() {
        val data = ByteArray(1000) { (it % 251).toByte() }
        val source = ByteArrayInputStream(data)

        RangeResponse.skipFully(source, 100)
        val out = BoundedStream(source, 100).readBytes()

        assertArrayEquals(data.copyOfRange(100, 200), out)
    }

    @Test
    fun `skipFully fails when the range starts past the end`() {
        assertThrows(IOException::class.java) { RangeResponse.skipFully(ByteArrayInputStream(ByteArray(10)), 20) }
    }

    @Test
    fun `BoundedStream stops at its limit`() {
        val stream = BoundedStream(ByteArrayInputStream(ByteArray(50) { it.toByte() }), 20)
        assertEquals(20, stream.readBytes().size)
        assertEquals(-1, stream.read())
    }
}
