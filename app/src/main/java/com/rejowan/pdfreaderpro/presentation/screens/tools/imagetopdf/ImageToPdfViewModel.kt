package com.rejowan.pdfreaderpro.presentation.screens.tools.imagetopdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rejowan.pdfreaderpro.R
import com.rejowan.pdfreaderpro.data.pdf.AndroidImagePreparer
import com.rejowan.pdfreaderpro.data.pdf.UnreadableImageException
import com.rejowan.pdfreaderpro.domain.repository.PdfToolsRepository
import com.rejowan.pdfreaderpro.presentation.screens.tools.common.ToolOutputWriter
import com.rejowan.pdfreaderpro.presentation.screens.tools.compress.CompressionLevel
import com.rejowan.pdfreaderpro.util.SafOutputHelper
import com.rejowan.pdfreaderpro.util.ToolOutOfMemoryException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/** How the pictures are compressed in the new PDF; the levels are those of the Compress tool. */
enum class ImageCompression(
    @StringRes val labelRes: Int,
    @StringRes val descriptionRes: Int,
    /** Passed to [PdfToolsRepository.imagesToPdf]; null keeps the pictures at full size. */
    val quality: Float?
) {
    NONE(R.string.compression_none, R.string.images_compression_none_desc, null),
    LOW(R.string.compression_low, R.string.tools_compress_low_desc, CompressionLevel.LOW.quality),
    MEDIUM(R.string.compression_medium, R.string.tools_compress_medium_desc, CompressionLevel.MEDIUM.quality),
    HIGH(R.string.compression_high, R.string.tools_compress_high_desc, CompressionLevel.HIGH.quality)
}

data class ImageItem(
    val id: String,
    val uri: Uri,
    val path: String,
    val name: String,
    val size: Long,
    val thumbnail: Bitmap? = null
)

data class ImageToPdfState(
    val images: List<ImageItem> = emptyList(),
    val outputFileName: String = "",
    val compression: ImageCompression = ImageCompression.NONE,
    val isLoading: Boolean = false,
    val isProcessing: Boolean = false,
    val progress: Float = 0f,
    val error: String? = null,
    val result: ImageToPdfResult? = null
)

data class ImageToPdfResult(
    val outputPath: String,
    val displayName: String,
    val pageCount: Int,
    val fileSize: Long,
    val locationLabel: String = ""
)

class ImageToPdfViewModel(
    private val pdfToolsRepository: PdfToolsRepository,
    private val context: Context
) : ViewModel() {

    private val _state = MutableStateFlow(ImageToPdfState())
    val state: StateFlow<ImageToPdfState> = _state.asStateFlow()

    /** Copies of the picked images; iText needs files. Each copy sits in its own folder. */
    private val imageCacheDir get() = File(context.cacheDir, "imagetopdf_temp")

    /** Copies left by an earlier visit (they used to pile up to several GB). */
    private val staleCleanup = viewModelScope.launch(Dispatchers.IO) { imageCacheDir.deleteRecursively() }

    init {
        generateDefaultFileName()
    }

    override fun onCleared() {
        super.onCleared()
        val dir = imageCacheDir
        Thread { dir.deleteRecursively() }.start()
    }

    private fun generateDefaultFileName() {
        val dateFormat = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault())
        val timestamp = dateFormat.format(Date())
        _state.update { it.copy(outputFileName = "images_$timestamp") }
    }

    fun addImages(uris: List<Uri>) {
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true) }

            val newImages = uris.mapNotNull { uri ->
                processImage(uri)
            }

            _state.update { current ->
                current.copy(
                    images = current.images + newImages,
                    isLoading = false
                )
            }
        }
    }

    private suspend fun processImage(uri: Uri): ImageItem? = withContext(Dispatchers.IO) {
        staleCleanup.join()
        try {
            val path = copyImageToCache(uri) ?: return@withContext null
            val file = File(path)
            val thumbnail = generateThumbnail(path)

            ImageItem(
                id = "${System.currentTimeMillis()}_${uri.hashCode()}",
                uri = uri,
                path = path,
                name = getFileNameFromUri(uri) ?: file.name,
                size = file.length(),
                thumbnail = thumbnail
            )
        } catch (e: Exception) {
            Timber.e(e, "Failed to process image")
            null
        }
    }

    private fun generateThumbnail(path: String): Bitmap? {
        return try {
            val options = BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }
            BitmapFactory.decodeFile(path, options)

            val targetSize = 300
            val scale = maxOf(
                options.outWidth / targetSize,
                options.outHeight / targetSize
            ).coerceAtLeast(1)

            val decodeOptions = BitmapFactory.Options().apply {
                inSampleSize = scale
                inPreferredConfig = Bitmap.Config.RGB_565 // half the memory; hundreds of thumbnails
            }
            // Upright like the page will be (photos often store their rotation in EXIF).
            BitmapFactory.decodeFile(path, decodeOptions)?.let {
                AndroidImagePreparer.applyOrientation(it, AndroidImagePreparer.exifOrientation(path))
            }
        } catch (e: Exception) {
            Timber.e(e, "Failed to generate thumbnail")
            null
        }
    }

    fun removeImage(id: String) {
        val removed = _state.value.images.firstOrNull { it.id == id }
        _state.update { current ->
            current.copy(images = current.images.filter { it.id != id })
        }
        removed?.let { deleteCachedCopy(it.path) }
    }

    private fun deleteCachedCopy(path: String) {
        val folder = File(path).parentFile ?: return
        if (folder.parentFile == imageCacheDir) {
            viewModelScope.launch(Dispatchers.IO) { folder.deleteRecursively() }
        }
    }

    fun moveImage(fromIndex: Int, toIndex: Int) {
        _state.update { current ->
            if (fromIndex !in current.images.indices || toIndex !in current.images.indices) return@update current
            val mutableList = current.images.toMutableList()
            val item = mutableList.removeAt(fromIndex)
            mutableList.add(toIndex, item)
            current.copy(images = mutableList)
        }
    }

    /** Drag and drop in the grid: moves [fromId] to the place of [toId]. Unknown ids are ignored. */
    fun moveImageById(fromId: String, toId: String) {
        val images = _state.value.images
        moveImage(images.indexOfFirst { it.id == fromId }, images.indexOfFirst { it.id == toId })
    }

    fun setCompression(compression: ImageCompression) {
        _state.update { it.copy(compression = compression) }
    }

    fun setOutputFileName(name: String) {
        _state.update { it.copy(outputFileName = name) }
    }

    /**
     * Validates inputs. Save As destination is chosen by the screen via CreateDocument
     * then [convertToPdfToUri].
     */
    fun convertToPdf(): Boolean {
        val currentState = _state.value

        if (currentState.images.isEmpty()) {
            _state.update { it.copy(error = context.getString(R.string.tool_error_add_at_least_one_image)) }
            return false
        }

        if (currentState.outputFileName.isBlank()) {
            _state.update { it.copy(error = context.getString(R.string.tool_error_enter_output_name)) }
            return false
        }

        return true
    }

    fun convertToPdfToUri(destinationUri: Uri) {
        val currentState = _state.value
        if (!convertToPdf()) {
            SafOutputHelper.deleteDocumentQuietly(context, destinationUri)
            return
        }

        viewModelScope.launch {
            _state.update { it.copy(isProcessing = true, progress = 0f, error = null) }

            val tempFile = File(context.cacheDir, "imagetopdf_out_${System.currentTimeMillis()}.pdf")
            val imagePaths = currentState.images.map { it.path }

            val result = pdfToolsRepository.imagesToPdf(
                imagePaths = imagePaths,
                outputPath = tempFile.absolutePath,
                quality = currentState.compression.quality,
                onProgress = { progress ->
                    _state.update { it.copy(progress = progress) }
                }
            )

            result.fold(
                onSuccess = {
                    val committed = ToolOutputWriter.commit(context, tempFile, destinationUri)
                    if (committed == null) {
                        _state.update {
                            it.copy(
                                isProcessing = false,
                                error = context.getString(R.string.tool_error_replace_original)
                            )
                        }
                        return@launch
                    }

                    _state.update {
                        it.copy(
                            isProcessing = false,
                            progress = 1f,
                            result = ImageToPdfResult(
                                outputPath = committed.localCopy.absolutePath,
                                displayName = committed.displayName,
                                pageCount = currentState.images.size,
                                fileSize = committed.localCopy.length(),
                                locationLabel = committed.locationLabel
                            )
                        )
                    }
                },
                onFailure = { error ->
                    tempFile.delete()
                    SafOutputHelper.deleteDocumentQuietly(context, destinationUri)
                    Timber.e(error, "Image to PDF conversion failed")
                    _state.update {
                        it.copy(
                            isProcessing = false,
                            error = when (error) {
                                is ToolOutOfMemoryException -> error.message
                                is UnreadableImageException ->
                                    context.getString(R.string.tool_error_image_unreadable, error.fileName)
                                else -> null
                            } ?: context.getString(R.string.tool_error_convert_images_failed)
                        )
                    }
                }
            )
        }
    }

    fun clearError() {
        _state.update { it.copy(error = null) }
    }

    fun reset() {
        // The compression choice stays for the next PDF.
        _state.update { ImageToPdfState(compression = it.compression) }
        generateDefaultFileName()
        viewModelScope.launch(Dispatchers.IO) { imageCacheDir.deleteRecursively() }
    }

    private suspend fun copyImageToCache(uri: Uri): String? = withContext(Dispatchers.IO) {
        try {
            if (uri.scheme == "file") {
                return@withContext uri.path
            }

            val inputStream = context.contentResolver.openInputStream(uri) ?: return@withContext null
            inputStream.use { stream ->
                val fileName = getFileNameFromUri(uri) ?: "image_${System.currentTimeMillis()}.jpg"
                // Same-named images from different folders must not overwrite each other.
                val cacheFile = File(imageCacheDir, "${UUID.randomUUID()}/$fileName")
                cacheFile.parentFile?.mkdirs()

                cacheFile.outputStream().use { output ->
                    stream.copyTo(output)
                }

                cacheFile.absolutePath
            }
        } catch (e: Exception) {
            Timber.e(e, "Failed to copy image to cache")
            null
        }
    }

    private fun getFileNameFromUri(uri: Uri): String? {
        return try {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val nameIndex = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                if (cursor.moveToFirst() && nameIndex >= 0) {
                    cursor.getString(nameIndex)
                } else null
            }
        } catch (e: Exception) {
            null
        }
    }
}
