package com.rejowan.pdfreaderpro.presentation.components.pdf.resource

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.webkit.WebResourceResponse
import androidx.webkit.WebViewAssetLoader
import java.io.FileNotFoundException

internal class ContentResourceLoader(
    private val context: Context,
    private val onError: (Exception) -> Unit,
) : ResourceLoader {

    companion object {
        const val PATH = "/content/"
    }

    private val assetLoader = WebViewAssetLoader.Builder()
        .setDomain(ResourceLoader.RESOURCE_DOMAIN)
        .addPathHandler(
            PATH,
            ContentUriPathHandler(context, onError)
        )
        .build()

    override fun canHandle(uri: Uri) =
        uri.host == ResourceLoader.RESOURCE_DOMAIN && uri.path?.startsWith(PATH) == true

    override fun shouldInterceptRequest(uri: Uri): WebResourceResponse? {
        if (uri.query != null) rangeResponse(uri)?.let { return it }
        return assetLoader.shouldInterceptRequest(uri)
    }

    /**
     * Size and byte-range requests of PDF.js; see [RangeResponse]. A provider that cannot tell
     * the size (a pipe from another app) gets null here, and PDF.js then reads the whole stream.
     */
    @SuppressLint("UseKtx")
    private fun rangeResponse(uri: Uri): WebResourceResponse? = try {
        val contentUri = Uri.parse(uri.path?.substringAfter(PATH) ?: return null)
        val resolver = context.contentResolver
        val size = resolver.openFileDescriptor(contentUri, "r")?.use { it.statSize } ?: -1L
        if (size <= 0) {
            null
        } else {
            RangeResponse.handle(uri, resolver.getType(contentUri) ?: "application/pdf", size) {
                // A file descriptor stream skips with a seek.
                ParcelFileDescriptor.AutoCloseInputStream(
                    resolver.openFileDescriptor(contentUri, "r") ?: throw FileNotFoundException(contentUri.toString())
                )
            }
        }
    } catch (e: Exception) {
        onError(e)
        null
    }

    override fun createSharableUri(context: Context, authority: String, source: String): Uri? {
        @SuppressLint("UseKtx")
        return Uri.parse(Uri.parse(source).path?.substringAfter(PATH))
    }

}

private class ContentUriPathHandler(
    private val context: Context,
    private val onError: (Exception) -> Unit,
) : WebViewAssetLoader.PathHandler {

    @SuppressLint("UseKtx")
    override fun handle(path: String): WebResourceResponse? {
        return try {
            val uri = Uri.parse(path)
            val mimeType = context.contentResolver.getType(uri) ?: "application/octet-stream"
            val inputStream = context.contentResolver.openInputStream(uri)
            WebResourceResponse(mimeType, "UTF-8", inputStream)
        } catch (e: Exception) {
            onError(e)
            null
        }
    }

}
