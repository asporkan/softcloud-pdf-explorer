package com.rejowan.pdfreaderpro.presentation.components.pdf.resource

import android.net.Uri
import android.webkit.WebResourceResponse
import java.io.ByteArrayInputStream
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream

/**
 * Serves a local document to PDF.js piece by piece.
 *
 * Without ranges PDF.js reads the whole file before it can show anything, which takes minutes
 * for a document of several hundred MB. `helper_methods.js` therefore asks for the size first
 * (`?size`) and then for byte ranges (`?range=first-last`) through a `PDFDataRangeTransport`.
 *
 * The range travels in the query, not in an HTTP `Range` header: WebView applies a `Range`
 * header to an intercepted response on its own (it skips with an `int` size check, so nothing
 * past 2 GB, reads to the end of the stream and adds its own `Content-Length`). With a query
 * parameter the response is a plain 200 whose bytes are chosen here.
 */
internal object RangeResponse {

    const val SIZE_PARAM = "size"
    const val RANGE_PARAM = "range"
    const val SIZE_HEADER = "X-Document-Size"

    private val RANGE = Regex("""^(\d+)-(\d+)$""")

    /** Inclusive range from a `first-last` query value, clamped to [size]; null when invalid. */
    fun parse(value: String?, size: Long): LongRange? {
        if (value == null || size <= 0) return null
        val match = RANGE.matchEntire(value.trim()) ?: return null
        val first = match.groupValues[1].toLongOrNull() ?: return null
        val last = (match.groupValues[2].toLongOrNull() ?: return null).coerceAtMost(size - 1)
        return if (first >= size || last < first) null else first..last
    }

    /**
     * Answers a document request, or returns null when it is a plain request that the caller
     * serves as before (whole stream).
     *
     * @param open opens the document from byte 0; only called for a range.
     */
    fun handle(uri: Uri, mimeType: String, size: Long, open: () -> InputStream): WebResourceResponse? {
        if (uri.getQueryParameter(SIZE_PARAM) != null) {
            return WebResourceResponse(
                "text/plain", "UTF-8", 200, "OK",
                mapOf(SIZE_HEADER to size.toString(), "Cache-Control" to "no-store"),
                ByteArrayInputStream(size.toString().toByteArray())
            )
        }
        val rangeValue = uri.getQueryParameter(RANGE_PARAM) ?: return null
        val range = parse(rangeValue, size)
            ?: return WebResourceResponse(mimeType, null, 416, "Range Not Satisfiable", emptyMap(), ByteArrayInputStream(ByteArray(0)))
        val stream = open()
        try {
            skipFully(stream, range.first)
        } catch (e: IOException) {
            stream.close()
            throw e
        }
        return WebResourceResponse(
            mimeType, null, 200, "OK", mapOf("Cache-Control" to "no-store"),
            BoundedStream(stream, range.last - range.first + 1)
        )
    }

    /** File streams skip with a seek, so this is fast even at several GB. */
    fun skipFully(stream: InputStream, count: Long) {
        var left = count
        while (left > 0) {
            val skipped = stream.skip(left)
            if (skipped <= 0) {
                if (stream.read() < 0) throw IOException("Range starts past the end of the document")
                left--
            } else {
                left -= skipped
            }
        }
    }
}

/** Reads at most [limit] bytes from [source]; closing it closes the source. */
internal class BoundedStream(source: InputStream, private var limit: Long) : FilterInputStream(source) {

    override fun read(): Int {
        if (limit <= 0) return -1
        val b = super.read()
        if (b >= 0) limit--
        return b
    }

    override fun read(b: ByteArray, off: Int, len: Int): Int {
        if (len == 0) return 0
        if (limit <= 0) return -1
        val n = super.read(b, off, minOf(len.toLong(), limit).toInt())
        if (n > 0) limit -= n
        return n
    }

    override fun skip(n: Long): Long {
        val skipped = super.skip(minOf(n, limit))
        if (skipped > 0) limit -= skipped
        return skipped
    }

    override fun available(): Int = minOf(super.available().toLong(), limit).toInt()

    override fun markSupported(): Boolean = false
}
