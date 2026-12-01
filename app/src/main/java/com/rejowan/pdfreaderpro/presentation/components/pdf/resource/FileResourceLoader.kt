package com.rejowan.pdfreaderpro.presentation.components.pdf.resource

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.webkit.MimeTypeMap
import android.webkit.WebResourceResponse
import androidx.core.content.FileProvider
import androidx.webkit.WebViewAssetLoader
import java.io.File
import java.io.FileInputStream

internal class FileResourceLoader(
    private val onError: (Exception) -> Unit,
) : ResourceLoader {

    companion object {
        const val PATH = "/file/"
    }

    private val assetLoader = WebViewAssetLoader.Builder()
        .setDomain(ResourceLoader.RESOURCE_DOMAIN)
        .addPathHandler(
            PATH,
            FileUriPathHandler(onError)
        )
        .build()

    override fun canHandle(uri: Uri) =
        uri.host == ResourceLoader.RESOURCE_DOMAIN && uri.path?.startsWith(PATH) == true

    override fun shouldInterceptRequest(uri: Uri): WebResourceResponse? {
        if (uri.query != null) rangeResponse(uri)?.let { return it }
        return assetLoader.shouldInterceptRequest(uri)
    }

    /** Size and byte-range requests of PDF.js; see [RangeResponse]. */
    @SuppressLint("UseKtx")
    private fun rangeResponse(uri: Uri): WebResourceResponse? = try {
        val file = File(Uri.decode(uri.path?.substringAfter(PATH) ?: return null))
        RangeResponse.handle(uri, file.mimeType ?: "application/pdf", file.length()) { FileInputStream(file) }
    } catch (e: Exception) {
        onError(e)
        null
    }

    override fun createSharableUri(context: Context, authority: String, source: String): Uri? {
        @SuppressLint("UseKtx")
        return FileProvider.getUriForFile(
            context,
            authority,
            File(Uri.parse(source).path?.substringAfter(PATH) ?: return null)
        )
    }

}

private class FileUriPathHandler(
    private val onError: (Exception) -> Unit,
) : WebViewAssetLoader.PathHandler {

    @SuppressLint("UseKtx")
    override fun handle(path: String): WebResourceResponse? {
        return try {
            val filePath = Uri.decode(path)
            val file = File(filePath)
            val mimeType = file.mimeType ?: "application/octet-stream"
            val inputStream = file.inputStream()
            WebResourceResponse(mimeType, "UTF-8", inputStream)
        } catch (e: Exception) {
            onError(e)
            null
        }
    }

}

private val File.mimeType: String?
    get() {
        val fileExtension = MimeTypeMap.getFileExtensionFromUrl(name)
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(fileExtension?.lowercase())
    }
