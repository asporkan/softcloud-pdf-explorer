package com.rejowan.pdfreaderpro.data.repository

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.media.MediaScannerConnection
import android.os.ParcelFileDescriptor
import com.itextpdf.io.image.ImageDataFactory
import com.rejowan.pdfreaderpro.data.pdf.AndroidImagePreparer
import com.rejowan.pdfreaderpro.data.pdf.AndroidJpegEncoder
import com.rejowan.pdfreaderpro.data.pdf.ImageCompressionSettings
import com.rejowan.pdfreaderpro.data.pdf.JpegEncoder
import com.rejowan.pdfreaderpro.data.pdf.PdfImageCompressor
import com.rejowan.pdfreaderpro.data.pdf.ImageLimit
import com.rejowan.pdfreaderpro.data.pdf.ImagePreparer
import com.rejowan.pdfreaderpro.data.pdf.UnicodePdfFont
import com.itextpdf.kernel.geom.PageSize
import com.itextpdf.kernel.geom.Rectangle
import com.itextpdf.kernel.pdf.PdfDocument
import com.itextpdf.kernel.pdf.navigation.PdfExplicitDestination
import com.itextpdf.kernel.pdf.PdfString
import com.itextpdf.kernel.pdf.PdfOutline
import com.itextpdf.kernel.pdf.PdfObject
import com.itextpdf.kernel.pdf.PdfName
import com.itextpdf.kernel.pdf.PdfIndirectReference
import com.itextpdf.kernel.pdf.PdfDictionary
import com.itextpdf.kernel.pdf.PdfArray
import com.itextpdf.kernel.pdf.PdfPage
import com.itextpdf.kernel.pdf.PdfReader
import com.itextpdf.kernel.pdf.PdfWriter
import com.itextpdf.kernel.pdf.ReaderProperties
import com.itextpdf.kernel.pdf.WriterProperties
import com.itextpdf.kernel.pdf.EncryptionConstants
import com.itextpdf.kernel.colors.ColorConstants
import com.itextpdf.kernel.colors.DeviceRgb
import com.itextpdf.kernel.pdf.canvas.PdfCanvas
import com.itextpdf.kernel.pdf.extgstate.PdfExtGState
import com.itextpdf.kernel.pdf.xobject.PdfImageXObject
import com.itextpdf.kernel.utils.PdfMerger
import com.itextpdf.layout.element.Paragraph
import com.itextpdf.layout.properties.TextAlignment
import com.itextpdf.layout.properties.VerticalAlignment
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import com.rejowan.pdfreaderpro.R
import com.rejowan.pdfreaderpro.domain.repository.PdfToolsRepository
import com.rejowan.pdfreaderpro.util.ErrorUtils
import com.rejowan.pdfreaderpro.util.ToolOutOfMemoryException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

class PdfToolsRepositoryImpl(
    private val context: Context,
    private val imagePreparer: ImagePreparer = AndroidImagePreparer(),
    private val jpegEncoder: JpegEncoder = AndroidJpegEncoder(),
) : PdfToolsRepository {

    /**
     * Copies [pages] (1-based, in the given order) of [source] to the end of [dest] a few pages at a
     * time and writes each copied page to disk before the next batch. Without this iText keeps every
     * copied page (and its images) in memory until [dest] is closed, so heap use grows with the file
     * size: a 500-page / 600 MB scan ran out of memory on a 512 MB heap in every copying tool.
     *
     * [onPage] may modify a copied page (rotate, stamp text/images) before it is flushed.
     * PdfPage.flush(true) is used instead of flushCopiedObjects(), which breaks tagged PDFs.
     */
    private fun copyPagesFlushing(
        source: PdfDocument,
        dest: PdfDocument,
        pages: List<Int>,
        merger: PdfMerger? = null,
        onProgress: (copied: Int) -> Unit = {},
        onPage: (page: PdfPage, sourcePageNumber: Int) -> Unit = { _, _ -> }
    ) {
        // Where each source page landed (first copy wins), to rebuild bookmarks afterwards.
        val copiedPages = HashMap<Int, PdfIndirectReference>()
        var copied = 0
        pages.chunked(COPY_BATCH_PAGES).forEach { batch ->
            val firstNewPage = dest.numberOfPages + 1
            if (merger != null) merger.merge(source, batch) else source.copyPagesTo(batch, dest)
            batch.forEachIndexed { i, sourcePageNumber ->
                val page = dest.getPage(firstNewPage + i)
                onPage(page, sourcePageNumber)
                copiedPages.putIfAbsent(sourcePageNumber, page.pdfObject.indirectReference)
                page.flush(true)
            }
            copied += batch.size
            onProgress(copied)
        }
        // PdfMerger copies bookmarks itself. copyPagesTo's own bookmark copying cannot be used:
        // across batches it duplicates parents and loses children, so the tree is rebuilt here.
        if (merger == null) copyBookmarks(source, dest, copiedPages)
    }

    /**
     * Rebuilds [source]'s bookmark tree in [dest], in the original order, for the pages that were
     * copied ([copiedPages]: source page number → page in [dest]). A bookmark keeps its view
     * (position/zoom) and points at its page's new place; one whose page is gone but has a
     * surviving child points at that child's page; a branch with no surviving page is dropped.
     *
     * The source tree is read straight from the outline dictionaries: PdfDocument.getOutlines()
     * would switch on iText's own bookmark copying for every later copyPagesTo from [source]
     * (e.g. the next Split part), which then adds broken duplicates.
     */
    private fun copyBookmarks(
        source: PdfDocument,
        dest: PdfDocument,
        copiedPages: Map<Int, PdfIndirectReference>
    ) {
        if (copiedPages.isEmpty()) return
        val outlinesRoot = source.catalog.pdfObject.getAsDictionary(PdfName.Outlines) ?: return
        val names = source.catalog.getNameTree(PdfName.Dests)
        val visited = HashSet<PdfDictionary>()

        /** Siblings starting at [first], following /Next; guards against cyclic or very deep trees. */
        fun children(parent: PdfDictionary, depth: Int): List<PdfDictionary> {
            if (depth > MAX_BOOKMARK_DEPTH) return emptyList()
            val result = mutableListOf<PdfDictionary>()
            var item = parent.getAsDictionary(PdfName.First)
            while (item != null && visited.add(item)) {
                result += item
                item = item.getAsDictionary(PdfName.Next)
            }
            return result
        }

        /** The bookmark's destination array in [source] (explicit, named or GoTo action). */
        fun destinationArray(item: PdfDictionary): PdfArray? {
            var target: PdfObject? = item.get(PdfName.Dest)
                ?: item.getAsDictionary(PdfName.A)
                    ?.takeIf { it.getAsName(PdfName.S) == PdfName.GoTo }
                    ?.get(PdfName.D)
            if (target is PdfString || target is PdfName) {
                val key = if (target is PdfName) PdfString(target.value) else target as PdfString
                target = names.getEntry(key)
            }
            if (target is PdfDictionary) target = target.get(PdfName.D)
            return target as? PdfArray
        }

        // getPageNumber scans the page list, so resolve each bookmark once.
        val targets = HashMap<PdfDictionary, PdfIndirectReference?>()
        fun targetPage(item: PdfDictionary): PdfIndirectReference? = targets.getOrPut(item) {
            val pageDict = destinationArray(item)?.getAsDictionary(0)
            pageDict?.let { copiedPages[source.getPageNumber(it)] }
        }

        // Read the whole tree first (children() marks items as visited).
        class Node(val item: PdfDictionary, val children: List<Node>)
        fun read(parent: PdfDictionary, depth: Int): List<Node> =
            children(parent, depth).map { Node(it, read(it, depth + 1)) }

        fun firstSurvivingPage(node: Node): PdfIndirectReference? =
            targetPage(node.item) ?: node.children.firstNotNullOfOrNull { firstSurvivingPage(it) }

        fun write(nodes: List<Node>, to: PdfOutline) {
            for (node in nodes) {
                val item = node.item
                val ownPage = targetPage(item)
                val page = ownPage ?: firstSurvivingPage(node) ?: continue
                val outline = to.addOutline(item.getAsString(PdfName.Title)?.toUnicodeString().orEmpty())
                val view = destinationArray(item)
                val destination = PdfArray().apply {
                    add(page)
                    if (ownPage != null && view != null && view.size() > 1) {
                        for (i in 1 until view.size()) add(view.get(i).clone())
                    } else {
                        add(PdfName.Fit)
                    }
                }
                outline.addDestination(PdfExplicitDestination(destination))
                item.getAsArray(PdfName.C)?.let { outline.content.put(PdfName.C, it.clone()) }
                item.getAsNumber(PdfName.F)?.let { outline.content.put(PdfName.F, it.clone()) }
                outline.setOpen((item.getAsNumber(PdfName.Count)?.intValue() ?: 0) > 0)
                write(node.children, outline)
            }
        }

        val tree = read(outlinesRoot, 0)
        if (tree.none { firstSurvivingPage(it) != null }) return
        write(tree, dest.getOutlines(false))
    }

    /**
     * A file too large for the heap is a foreseeable limit, not a bug: report it as a tool error
     * with a localized message (screens show error.message) instead of killing the app.
     */
    private fun outOfMemoryFailure(e: OutOfMemoryError, operation: String): Result<Nothing> {
        Timber.e(e, "Out of memory: %s", operation)
        val message = context.getString(R.string.error_out_of_memory) + ". " +
            context.getString(R.string.error_hint_out_of_memory)
        return Result.failure(ToolOutOfMemoryException(message, e))
    }

    override suspend fun mergePdfs(
        inputPaths: List<String>,
        outputPath: String,
        onProgress: (Float) -> Unit
    ): Result<Unit> {
        if (inputPaths.size < 2) {
            return Result.failure(IllegalArgumentException("At least 2 PDFs required for merging"))
        }
        return mergePdfsWithSelection(
            selections = inputPaths.map { PdfToolsRepository.PdfPageSelection(path = it) },
            outputPath = outputPath,
            onProgress = onProgress
        )
    }

    override suspend fun mergePdfsWithSelection(
        selections: List<PdfToolsRepository.PdfPageSelection>,
        outputPath: String,
        onProgress: (Float) -> Unit
    ): Result<Unit> = withContext(Dispatchers.IO) {
        var pdfDoc: PdfDocument? = null
        try {
            require(selections.isNotEmpty()) { "At least 1 PDF required for merging" }

            // Pre-flight storage check
            val estimatedSize = selections.sumOf { File(it.path).length() } * 11 / 10
            if (!ErrorUtils.hasEnoughStorage(estimatedSize)) {
                return@withContext Result.failure(IOException("Storage is full. Free up space and try again."))
            }

            val outputDoc = PdfDocument(PdfWriter(outputPath))
            pdfDoc = outputDoc
            val merger = PdfMerger(outputDoc)
            val totalSelections = selections.size

            selections.forEachIndexed { index, selection ->
                val sourceDoc = PdfDocument(PdfReader(selection.path))
                try {
                    val totalPages = sourceDoc.numberOfPages
                    val pages = selection.pages?.filter { it in 1..totalPages }
                        ?: (1..totalPages).toList()
                    copyPagesFlushing(sourceDoc, outputDoc, pages, merger = merger)
                } finally {
                    sourceDoc.close()
                }
                onProgress((index + 1).toFloat() / totalSelections)
            }

            pdfDoc = null
            outputDoc.close()
            Result.success(Unit)
        } catch (e: Exception) {
            Timber.e(e, "Failed to merge PDFs with selection")
            Result.failure(e)
        } catch (e: OutOfMemoryError) {
            outOfMemoryFailure(e, "merge")
        } finally {
            pdfDoc?.let { doc -> runCatching { doc.close() } }
        }
    }

    override suspend fun splitPdf(
        inputPath: String,
        outputDir: String,
        ranges: List<String>,
        onProgress: (Float) -> Unit
    ): Result<List<String>> = withContext(Dispatchers.IO) {
        try {
            val sourceDoc = PdfDocument(PdfReader(inputPath))
            val totalPages = sourceDoc.numberOfPages
            val createdFiles = mutableListOf<String>()
            val baseName = File(inputPath).nameWithoutExtension

            ranges.forEachIndexed { index, range ->
                val (start, end) = parseRange(range, totalPages)
                val outputPath = "$outputDir/${baseName}_part${index + 1}.pdf"

                val destDoc = PdfDocument(PdfWriter(outputPath))
                copyPagesFlushing(sourceDoc, destDoc, (start..end).toList())
                destDoc.close()

                createdFiles.add(outputPath)
                onProgress((index + 1).toFloat() / ranges.size)
            }

            sourceDoc.close()
            Result.success(createdFiles)
        } catch (e: Exception) {
            Timber.e(e, "Failed to split PDF")
            Result.failure(e)
        } catch (e: OutOfMemoryError) {
            outOfMemoryFailure(e, "split")
        }
    }

    override suspend fun splitIntoPages(
        inputPath: String,
        outputDir: String,
        onProgress: (Float) -> Unit
    ): Result<List<String>> = withContext(Dispatchers.IO) {
        try {
            val sourceDoc = PdfDocument(PdfReader(inputPath))
            val totalPages = sourceDoc.numberOfPages
            val createdFiles = mutableListOf<String>()
            val baseName = File(inputPath).nameWithoutExtension

            for (pageNum in 1..totalPages) {
                val outputPath = "$outputDir/${baseName}_page$pageNum.pdf"
                val destDoc = PdfDocument(PdfWriter(outputPath))
                sourceDoc.copyPagesTo(pageNum, pageNum, destDoc)
                destDoc.close()
                createdFiles.add(outputPath)
                onProgress(pageNum.toFloat() / totalPages)
            }

            sourceDoc.close()
            Result.success(createdFiles)
        } catch (e: Exception) {
            Timber.e(e, "Failed to split PDF into pages")
            Result.failure(e)
        } catch (e: OutOfMemoryError) {
            outOfMemoryFailure(e, "splitPages")
        }
    }

    override suspend fun extractPages(
        inputPath: String,
        outputPath: String,
        pages: List<Int>,
        onProgress: (Float) -> Unit
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            require(pages.isNotEmpty()) { "At least one page must be selected" }

            val sourceDoc = PdfDocument(PdfReader(inputPath))
            val destDoc = PdfDocument(PdfWriter(outputPath))

            copyPagesFlushing(sourceDoc, destDoc, pages, onProgress = { done ->
                onProgress(done.toFloat() / pages.size)
            })

            sourceDoc.close()
            destDoc.close()
            Result.success(Unit)
        } catch (e: Exception) {
            Timber.e(e, "Failed to extract pages")
            Result.failure(e)
        } catch (e: OutOfMemoryError) {
            outOfMemoryFailure(e, "extract")
        }
    }

    override suspend fun rotatePages(
        inputPath: String,
        outputPath: String,
        rotation: Int,
        pages: List<Int>?,
        onProgress: (Float) -> Unit
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            require(rotation in listOf(90, 180, 270)) { "Rotation must be 90, 180, or 270" }

            val sourceDoc = PdfDocument(PdfReader(inputPath))
            val destDoc = PdfDocument(PdfWriter(outputPath))
            val totalPages = sourceDoc.numberOfPages

            val pagesToRotate = pages?.toSet()
            copyPagesFlushing(
                sourceDoc, destDoc, (1..totalPages).toList(),
                onProgress = { done -> onProgress(done.toFloat() / totalPages) }
            ) { page, pageNum ->
                if (pagesToRotate == null || pageNum in pagesToRotate) {
                    page.setRotation((page.rotation + rotation) % 360)
                }
            }

            sourceDoc.close()
            destDoc.close()
            Result.success(Unit)
        } catch (e: Exception) {
            Timber.e(e, "Failed to rotate pages")
            Result.failure(e)
        } catch (e: OutOfMemoryError) {
            outOfMemoryFailure(e, "rotate")
        }
    }

    override suspend fun reorderPages(
        inputPath: String,
        outputPath: String,
        newOrder: List<Int>,
        onProgress: (Float) -> Unit
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val sourceDoc = PdfDocument(PdfReader(inputPath))
            val destDoc = PdfDocument(PdfWriter(outputPath))

            copyPagesFlushing(sourceDoc, destDoc, newOrder, onProgress = { done ->
                onProgress(done.toFloat() / newOrder.size)
            })

            sourceDoc.close()
            destDoc.close()
            Result.success(Unit)
        } catch (e: Exception) {
            Timber.e(e, "Failed to reorder pages")
            Result.failure(e)
        } catch (e: OutOfMemoryError) {
            outOfMemoryFailure(e, "reorder")
        }
    }

    override suspend fun compressPdf(
        inputPath: String,
        outputPath: String,
        quality: Float,
        onProgress: (Float) -> Unit
    ): Result<Long> = withContext(Dispatchers.IO) {
        try {
            val writerProperties = WriterProperties()
                .setCompressionLevel(9) // Max compression for streams
                .setFullCompressionMode(true)

            val sourceDoc = PdfDocument(PdfReader(inputPath))
            val destDoc = PdfDocument(PdfWriter(outputPath, writerProperties))
            val totalPages = sourceDoc.numberOfPages
            // The level decides how far images are scaled down and re-encoded; streams are
            // always recompressed losslessly on top of that.
            val imageSettings = ImageCompressionSettings.forQuality(quality)
            val imageCompressor = PdfImageCompressor(jpegEncoder)

            copyPagesFlushing(
                sourceDoc, destDoc, (1..totalPages).toList(),
                onProgress = { done -> onProgress(done.toFloat() / totalPages) },
                onPage = { page, _ -> imageCompressor.processPage(page, imageSettings) }
            )

            sourceDoc.close()
            destDoc.close()

            val outputFile = File(outputPath)
            Result.success(outputFile.length())
        } catch (e: Exception) {
            Timber.e(e, "Failed to compress PDF")
            Result.failure(e)
        } catch (e: OutOfMemoryError) {
            outOfMemoryFailure(e, "compress")
        }
    }

    override suspend fun imagesToPdf(
        imagePaths: List<String>,
        outputPath: String,
        quality: Float?,
        onProgress: (Float) -> Unit
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            require(imagePaths.isNotEmpty()) { "At least one image required" }

            val pdfDoc = PdfDocument(PdfWriter(outputPath))
            // Re-encoded copies (large PNG, WebP, HEIC...) live next to the output, one at a time.
            val workDir = File(File(outputPath).absoluteFile.parentFile, "imagetopdf_work")

            // Drawn directly instead of through layout's Document: Document keeps every added
            // element (and its image) referenced until close, so large photo sets ran out of
            // memory. Placement matches the previous layout: A4, 36 pt margins, scaled to fit
            // (keeping aspect ratio), top-left aligned.
            val pageSize = PageSize.A4
            val margin = 36f
            val availableWidth = pageSize.width - 2 * margin
            val availableHeight = pageSize.height - 2 * margin
            // Same levels as Compress: the image keeps at most maxDpi over the box it is shown in.
            val limit = quality?.let {
                val settings = ImageCompressionSettings.forQuality(it)
                ImageLimit(
                    maxWidth = (availableWidth * settings.maxDpi / POINTS_PER_INCH).roundToInt(),
                    maxHeight = (availableHeight * settings.maxDpi / POINTS_PER_INCH).roundToInt(),
                    jpegQuality = settings.jpegQuality,
                )
            }

            imagePaths.forEachIndexed { index, imagePath ->
                val prepared = imagePreparer.prepare(imagePath, workDir, limit)
                try {
                    val imageXObject = PdfImageXObject(ImageDataFactory.create(prepared.path))
                    val rotation = prepared.rotationDegrees
                    // Size as shown: a quarter turn swaps width and height.
                    val shownWidth = if (rotation % 180 == 0) imageXObject.width else imageXObject.height
                    val shownHeight = if (rotation % 180 == 0) imageXObject.height else imageXObject.width
                    val scaleFactor = minOf(availableWidth / shownWidth, availableHeight / shownHeight)
                    val width = shownWidth * scaleFactor
                    val height = shownHeight * scaleFactor
                    val x = margin
                    val y = pageSize.height - margin - height

                    val page = pdfDoc.addNewPage(pageSize)
                    // Maps the image unit square onto the box, turned clockwise by `rotation`.
                    val (a, b, c, d) = when (rotation) {
                        90 -> listOf(0f, -height, width, 0f)
                        180 -> listOf(-width, 0f, 0f, -height)
                        270 -> listOf(0f, height, -width, 0f)
                        else -> listOf(width, 0f, 0f, height)
                    }
                    val (tx, ty) = when (rotation) {
                        90 -> x to y + height
                        180 -> x + width to y + height
                        270 -> x + width to y
                        else -> x to y
                    }
                    PdfCanvas(page).addXObjectWithTransformationMatrix(imageXObject, a, b, c, d, tx, ty)
                    // Write the page and its image now; nothing of this image stays in memory.
                    page.flush(true)
                } finally {
                    if (prepared.temporary) File(prepared.path).delete()
                }

                onProgress((index + 1).toFloat() / imagePaths.size)
            }

            pdfDoc.close()
            workDir.delete()
            Result.success(Unit)
        } catch (e: Exception) {
            Timber.e(e, "Failed to convert images to PDF")
            Result.failure(e)
        } catch (e: OutOfMemoryError) {
            outOfMemoryFailure(e, "imagesToPdf")
        }
    }

    override suspend fun pdfToImages(
        inputPath: String,
        outputDir: String,
        format: String,
        pages: List<Int>?,
        onProgress: (Float) -> Unit
    ): Result<List<String>> = withContext(Dispatchers.IO) {
        try {
            val file = File(inputPath)
            val fd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            val renderer = PdfRenderer(fd)
            val totalPages = renderer.pageCount
            val pagesToExport = pages ?: (1..totalPages).toList()
            val createdFiles = mutableListOf<String>()
            val baseName = file.nameWithoutExtension

            pagesToExport.forEachIndexed { index, pageNum ->
                val pageIndex = pageNum - 1 // PdfRenderer uses 0-based index
                if (pageIndex in 0 until totalPages) {
                    val page = renderer.openPage(pageIndex)

                    // Create bitmap at 2x scale for better quality, capped so a poster-size page
                    // cannot need a bitmap larger than the heap.
                    val scale = minOf(2f, MAX_EXPORT_IMAGE_SIDE_PX / maxOf(page.width, page.height).toFloat())
                    val bitmap = Bitmap.createBitmap(
                        (page.width * scale).toInt().coerceAtLeast(1),
                        (page.height * scale).toInt().coerceAtLeast(1),
                        Bitmap.Config.ARGB_8888
                    )

                    // Fill with white background to avoid black edges
                    val canvas = Canvas(bitmap)
                    canvas.drawColor(Color.WHITE)

                    page.render(
                        bitmap,
                        null,
                        null,
                        PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY
                    )
                    page.close()

                    val extension = if (format.lowercase() == "jpg") "jpg" else "png"
                    val outputPath = "$outputDir/${baseName}_page$pageNum.$extension"

                    FileOutputStream(outputPath).use { out ->
                        val compressFormat = if (format.lowercase() == "jpg") {
                            Bitmap.CompressFormat.JPEG
                        } else {
                            Bitmap.CompressFormat.PNG
                        }
                        bitmap.compress(compressFormat, 90, out)
                    }

                    bitmap.recycle()
                    createdFiles.add(outputPath)
                }
                onProgress((index + 1).toFloat() / pagesToExport.size)
            }

            renderer.close()
            fd.close()

            // Scan files so they appear in gallery
            MediaScannerConnection.scanFile(
                context,
                createdFiles.toTypedArray(),
                null,
                null
            )

            Result.success(createdFiles)
        } catch (e: Exception) {
            Timber.e(e, "Failed to export PDF to images")
            Result.failure(e)
        } catch (e: OutOfMemoryError) {
            outOfMemoryFailure(e, "pdfToImages")
        }
    }

    override suspend fun getPageCount(inputPath: String): Result<Int> = withContext(Dispatchers.IO) {
        // PdfRenderer matches home-list counting; iText open failures were mapped to 0 by tools.
        try {
            val file = File(inputPath)
            if (!file.exists()) {
                return@withContext Result.failure(IllegalArgumentException("PDF file not found: $inputPath"))
            }
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
                PdfRenderer(fd).use { renderer ->
                    Result.success(renderer.pageCount)
                }
            }
        } catch (e: Exception) {
            Timber.e(e, "Failed to get page count")
            Result.failure(e)
        }
    }

    override suspend fun analyzeCompressionPotential(
        inputPath: String
    ): Result<PdfToolsRepository.CompressionAnalysis> = withContext(Dispatchers.IO) {
        try {
            val file = File(inputPath)
            val fileSize = file.length()

            val pdfDoc = PdfDocument(PdfReader(inputPath))
            val pageCount = pdfDoc.numberOfPages

            // Calculate bytes per page
            val bytesPerPage = if (pageCount > 0) fileSize / pageCount else fileSize

            // Check for images by scanning PDF objects
            var hasImages = false
            var imageCount = 0
            var totalImageBytes = 0L

            for (i in 1..pdfDoc.numberOfPages) {
                val page = pdfDoc.getPage(i)
                val resources = page.resources

                // Check for XObject (images are stored as XObjects)
                val xObjects = resources?.getResource(com.itextpdf.kernel.pdf.PdfName.XObject)
                if (xObjects != null) {
                    for (key in xObjects.keySet()) {
                        val xObject = xObjects.getAsStream(key)
                        if (xObject != null) {
                            val subtype = xObject.getAsName(com.itextpdf.kernel.pdf.PdfName.Subtype)
                            if (subtype == com.itextpdf.kernel.pdf.PdfName.Image) {
                                hasImages = true
                                imageCount++
                                // Estimate image size from stream length
                                xObject.getAsNumber(com.itextpdf.kernel.pdf.PdfName.Length)?.let {
                                    totalImageBytes += it.longValue()
                                }
                            }
                        }
                    }
                }
            }

            pdfDoc.close()

            // Determine if already optimized based on bytes per page
            // Well-optimized PDFs typically have lower bytes per page
            val isAlreadyOptimized = bytesPerPage < 30_000 && !hasImages

            // Calculate estimated compression ratios based on content analysis
            val (ratioLow, ratioMedium, ratioHigh) = when {
                // Scanned/image-heavy PDFs (>500KB per page)
                bytesPerPage > 500_000 -> Triple(0.70f, 0.50f, 0.35f)

                // Image-heavy PDFs (200-500KB per page)
                bytesPerPage > 200_000 -> Triple(0.80f, 0.60f, 0.45f)

                // Mixed content (100-200KB per page)
                bytesPerPage > 100_000 -> Triple(0.85f, 0.70f, 0.55f)

                // Light images or formatted text (50-100KB per page)
                bytesPerPage > 50_000 -> Triple(0.90f, 0.80f, 0.70f)

                // Mostly text (30-50KB per page)
                bytesPerPage > 30_000 -> Triple(0.95f, 0.88f, 0.80f)

                // Already compact/optimized (<30KB per page)
                else -> Triple(0.98f, 0.95f, 0.90f)
            }

            // Adjust if has images (more potential for compression)
            val adjustedRatios = if (hasImages && imageCount > pageCount / 2) {
                // Many images - more compression potential
                Triple(
                    (ratioLow - 0.05f).coerceAtLeast(0.5f),
                    (ratioMedium - 0.10f).coerceAtLeast(0.4f),
                    (ratioHigh - 0.15f).coerceAtLeast(0.3f)
                )
            } else {
                Triple(ratioLow, ratioMedium, ratioHigh)
            }

            Timber.d("PDF Analysis: ${file.name} - ${bytesPerPage / 1024}KB/page, images=$hasImages ($imageCount), optimized=$isAlreadyOptimized")
            Timber.d("Estimated ratios: low=${adjustedRatios.first}, medium=${adjustedRatios.second}, high=${adjustedRatios.third}")

            Result.success(
                PdfToolsRepository.CompressionAnalysis(
                    bytesPerPage = bytesPerPage,
                    hasImages = hasImages,
                    isAlreadyOptimized = isAlreadyOptimized,
                    estimatedRatioLow = adjustedRatios.first,
                    estimatedRatioMedium = adjustedRatios.second,
                    estimatedRatioHigh = adjustedRatios.third
                )
            )
        } catch (e: Exception) {
            Timber.e(e, "Failed to analyze PDF")
            Result.failure(e)
        }
    }

    override suspend fun lockPdf(
        inputPath: String,
        outputPath: String,
        userPassword: String,
        ownerPassword: String,
        permissions: PdfToolsRepository.PdfPermissions,
        onProgress: (Float) -> Unit
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            require(ownerPassword.isNotEmpty()) { "Owner password is required" }

            onProgress(0.1f)

            // Calculate permissions bitmask
            var permissionFlags = 0
            if (permissions.allowPrinting) {
                permissionFlags = permissionFlags or EncryptionConstants.ALLOW_PRINTING
            }
            if (permissions.allowCopying) {
                permissionFlags = permissionFlags or EncryptionConstants.ALLOW_COPY
            }
            if (permissions.allowModifying) {
                permissionFlags = permissionFlags or EncryptionConstants.ALLOW_MODIFY_CONTENTS
            }
            if (permissions.allowAnnotations) {
                permissionFlags = permissionFlags or EncryptionConstants.ALLOW_MODIFY_ANNOTATIONS
            }

            onProgress(0.2f)

            // Set up writer with encryption
            val writerProperties = WriterProperties()
                .setStandardEncryption(
                    userPassword.toByteArray(),
                    ownerPassword.toByteArray(),
                    permissionFlags,
                    EncryptionConstants.ENCRYPTION_AES_256
                )

            onProgress(0.3f)

            // Read source and write encrypted PDF
            val reader = PdfReader(inputPath)
            val writer = PdfWriter(outputPath, writerProperties)
            val pdfDoc = PdfDocument(reader, writer)

            val totalPages = pdfDoc.numberOfPages
            onProgress(0.5f)

            // Copy all pages (encryption is applied automatically)
            for (i in 1..totalPages) {
                onProgress(0.5f + (0.4f * i / totalPages))
            }

            pdfDoc.close()
            onProgress(1f)

            Timber.d("PDF locked successfully: $outputPath")
            Result.success(Unit)
        } catch (e: Exception) {
            Timber.e(e, "Failed to lock PDF")
            Result.failure(e)
        } catch (e: OutOfMemoryError) {
            outOfMemoryFailure(e, "lock")
        }
    }

    override suspend fun unlockPdf(
        inputPath: String,
        outputPath: String,
        password: String,
        onProgress: (Float) -> Unit
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            onProgress(0.1f)

            // Set up reader with password
            val readerProperties = ReaderProperties()
                .setPassword(password.toByteArray())

            onProgress(0.2f)

            // Open encrypted PDF with password
            val reader = PdfReader(inputPath, readerProperties)
            reader.setUnethicalReading(true) // Allow reading even with restrictions

            onProgress(0.3f)

            // Create new PDF without encryption
            val writer = PdfWriter(outputPath)
            val pdfDoc = PdfDocument(reader, writer)

            val totalPages = pdfDoc.numberOfPages
            onProgress(0.5f)

            // Pages are automatically copied
            for (i in 1..totalPages) {
                onProgress(0.5f + (0.4f * i / totalPages))
            }

            pdfDoc.close()
            onProgress(1f)

            Timber.d("PDF unlocked successfully: $outputPath")
            Result.success(Unit)
        } catch (e: com.itextpdf.kernel.exceptions.BadPasswordException) {
            Timber.e(e, "Wrong password for PDF")
            Result.failure(Exception(context.getString(R.string.incorrect_password)))
        } catch (e: Exception) {
            Timber.e(e, "Failed to unlock PDF")
            Result.failure(e)
        } catch (e: OutOfMemoryError) {
            outOfMemoryFailure(e, "unlock")
        }
    }

    override suspend fun isPasswordProtected(inputPath: String): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            // Need to create PdfDocument to actually read the PDF and check encryption
            val reader = PdfReader(inputPath)
            val pdfDoc = PdfDocument(reader)
            val isEncrypted = reader.isEncrypted
            pdfDoc.close()
            Result.success(isEncrypted)
        } catch (e: com.itextpdf.kernel.exceptions.BadPasswordException) {
            // If we get a BadPasswordException, the PDF is password protected
            Result.success(true)
        } catch (e: Exception) {
            Timber.e(e, "Failed to check PDF encryption")
            Result.failure(e)
        }
    }

    override suspend fun removePages(
        inputPath: String,
        outputPath: String,
        pagesToRemove: List<Int>,
        onProgress: (Float) -> Unit
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            require(pagesToRemove.isNotEmpty()) { "At least one page must be selected for removal" }

            onProgress(0.1f)

            val sourceDoc = PdfDocument(PdfReader(inputPath))
            val totalPages = sourceDoc.numberOfPages

            // Validate pages to remove
            val validPagesToRemove = pagesToRemove.filter { it in 1..totalPages }.toSet()
            require(validPagesToRemove.size < totalPages) { "Cannot remove all pages from PDF" }

            onProgress(0.2f)

            // Calculate pages to keep
            val pagesToKeep = (1..totalPages).filter { it !in validPagesToRemove }

            onProgress(0.3f)

            // Create new PDF with only the pages to keep
            val destDoc = PdfDocument(PdfWriter(outputPath))

            copyPagesFlushing(sourceDoc, destDoc, pagesToKeep, onProgress = { done ->
                onProgress(0.3f + (0.6f * done / pagesToKeep.size))
            })

            sourceDoc.close()
            destDoc.close()

            onProgress(1f)

            Timber.d("Removed ${validPagesToRemove.size} pages from PDF: $outputPath")
            Result.success(Unit)
        } catch (e: Exception) {
            Timber.e(e, "Failed to remove pages from PDF")
            Result.failure(e)
        } catch (e: OutOfMemoryError) {
            outOfMemoryFailure(e, "removePages")
        }
    }

    override suspend fun addTextWatermark(
        inputPath: String,
        outputPath: String,
        config: PdfToolsRepository.TextWatermarkConfig,
        pages: List<Int>?,
        onProgress: (Float) -> Unit
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            onProgress(0.1f)

            val sourceDoc = PdfDocument(PdfReader(inputPath))
            val destDoc = PdfDocument(PdfWriter(outputPath))
            val totalPages = sourceDoc.numberOfPages

            onProgress(0.3f)

            // Determine which pages to watermark
            val pagesToWatermark = (pages?.filter { it in 1..totalPages } ?: (1..totalPages).toList()).toSet()

            // Extract color components from the Int color
            val alpha = ((config.color shr 24) and 0xFF) / 255f
            val red = ((config.color shr 16) and 0xFF) / 255f
            val green = ((config.color shr 8) and 0xFF) / 255f
            val blue = (config.color and 0xFF) / 255f

            val color = DeviceRgb(red, green, blue)
            val font = UnicodePdfFont.create()

            // Calculate effective opacity (config opacity * color alpha)
            val effectiveOpacity = (config.opacity / 100f) * alpha

            copyPagesFlushing(
                sourceDoc, destDoc, (1..totalPages).toList(),
                onProgress = { done -> onProgress(0.3f + (0.6f * done / totalPages)) }
            ) { page, pageNum ->
                if (pageNum !in pagesToWatermark) return@copyPagesFlushing
                val pageSize = page.pageSize
                val canvas = PdfCanvas(page)

                // Set transparency
                val gs = PdfExtGState()
                gs.setFillOpacity(effectiveOpacity)
                canvas.setExtGState(gs)

                canvas.saveState()

                when (config.position) {
                    PdfToolsRepository.WatermarkPosition.TILED -> {
                        // Draw tiled watermarks
                        val textWidth = font.getWidth(config.text, config.fontSize)
                        val textHeight = config.fontSize
                        val spacingX = textWidth + 100
                        val spacingY = textHeight + 100

                        var y = 0f
                        while (y < pageSize.height + spacingY) {
                            var x = 0f
                            while (x < pageSize.width + spacingX) {
                                canvas.saveState()
                                canvas.concatMatrix(
                                    cos(Math.toRadians(config.rotation.toDouble())),
                                    sin(Math.toRadians(config.rotation.toDouble())),
                                    -sin(Math.toRadians(config.rotation.toDouble())),
                                    cos(Math.toRadians(config.rotation.toDouble())),
                                    x.toDouble(),
                                    y.toDouble()
                                )
                                canvas.beginText()
                                    .setFontAndSize(font, config.fontSize)
                                    .setColor(color, true)
                                    .moveText(0.0, 0.0)
                                    .showText(config.text)
                                    .endText()
                                canvas.restoreState()
                                x += spacingX
                            }
                            y += spacingY
                        }
                    }
                    else -> {
                        // Calculate position
                        val (x, y) = calculateTextPosition(
                            config.position,
                            pageSize.width,
                            pageSize.height,
                            font.getWidth(config.text, config.fontSize),
                            config.fontSize
                        )

                        // Apply rotation around the text center
                        canvas.concatMatrix(
                            cos(Math.toRadians(config.rotation.toDouble())),
                            sin(Math.toRadians(config.rotation.toDouble())),
                            -sin(Math.toRadians(config.rotation.toDouble())),
                            cos(Math.toRadians(config.rotation.toDouble())),
                            x.toDouble(),
                            y.toDouble()
                        )

                        canvas.beginText()
                            .setFontAndSize(font, config.fontSize)
                            .setColor(color, true)
                            .moveText(0.0, 0.0)
                            .showText(config.text)
                            .endText()
                    }
                }

                canvas.restoreState()
            }

            sourceDoc.close()
            destDoc.close()
            onProgress(1f)

            Timber.d("Text watermark added successfully: $outputPath")
            Result.success(Unit)
        } catch (e: Exception) {
            Timber.e(e, "Failed to add text watermark")
            Result.failure(e)
        } catch (e: OutOfMemoryError) {
            outOfMemoryFailure(e, "textWatermark")
        }
    }

    override suspend fun addImageWatermark(
        inputPath: String,
        outputPath: String,
        config: PdfToolsRepository.ImageWatermarkConfig,
        pages: List<Int>?,
        onProgress: (Float) -> Unit
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            onProgress(0.1f)

            val sourceDoc = PdfDocument(PdfReader(inputPath))
            val destDoc = PdfDocument(PdfWriter(outputPath))
            val totalPages = sourceDoc.numberOfPages

            onProgress(0.3f)

            // Load the watermark image once; every page (and tile) references the same XObject
            // instead of embedding its own copy of the image.
            val imageData = ImageDataFactory.create(config.imagePath)
            val imageXObject = PdfImageXObject(imageData)

            // Determine which pages to watermark
            val pagesToWatermark = (pages?.filter { it in 1..totalPages } ?: (1..totalPages).toList()).toSet()

            copyPagesFlushing(
                sourceDoc, destDoc, (1..totalPages).toList(),
                onProgress = { done -> onProgress(0.3f + (0.6f * done / totalPages)) }
            ) { page, pageNum ->
                if (pageNum !in pagesToWatermark) return@copyPagesFlushing
                val pageSize = page.pageSize
                val canvas = PdfCanvas(page)

                // Set transparency
                val gs = PdfExtGState()
                gs.setFillOpacity(config.opacity / 100f)
                canvas.setExtGState(gs)

                // Calculate image size based on scale
                val maxDimension = minOf(pageSize.width, pageSize.height) * (config.scale / 100f)
                val aspectRatio = imageData.width / imageData.height
                val imageWidth: Float
                val imageHeight: Float
                if (aspectRatio > 1) {
                    imageWidth = maxDimension
                    imageHeight = maxDimension / aspectRatio
                } else {
                    imageHeight = maxDimension
                    imageWidth = maxDimension * aspectRatio
                }

                when (config.position) {
                    PdfToolsRepository.WatermarkPosition.TILED -> {
                        // Draw tiled watermarks
                        val spacingX = imageWidth + 50
                        val spacingY = imageHeight + 50

                        var y = 0f
                        while (y < pageSize.height) {
                            var x = 0f
                            while (x < pageSize.width) {
                                canvas.addXObjectWithTransformationMatrix(
                                    imageXObject,
                                    imageWidth,
                                    0f,
                                    0f,
                                    imageHeight,
                                    x,
                                    y
                                )
                                x += spacingX
                            }
                            y += spacingY
                        }
                    }
                    else -> {
                        // Calculate position
                        val (x, y) = calculateImagePosition(
                            config.position,
                            pageSize.width,
                            pageSize.height,
                            imageWidth,
                            imageHeight
                        )

                        canvas.addXObjectWithTransformationMatrix(
                            imageXObject,
                            imageWidth,
                            0f,
                            0f,
                            imageHeight,
                            x,
                            y
                        )
                    }
                }

            }

            sourceDoc.close()
            destDoc.close()
            onProgress(1f)

            Timber.d("Image watermark added successfully: $outputPath")
            Result.success(Unit)
        } catch (e: Exception) {
            Timber.e(e, "Failed to add image watermark")
            Result.failure(e)
        } catch (e: OutOfMemoryError) {
            outOfMemoryFailure(e, "imageWatermark")
        }
    }

    private fun calculateTextPosition(
        position: PdfToolsRepository.WatermarkPosition,
        pageWidth: Float,
        pageHeight: Float,
        textWidth: Float,
        textHeight: Float
    ): Pair<Float, Float> {
        val margin = 50f
        return when (position) {
            PdfToolsRepository.WatermarkPosition.CENTER ->
                Pair(pageWidth / 2 - textWidth / 2, pageHeight / 2)
            PdfToolsRepository.WatermarkPosition.TOP_LEFT ->
                Pair(margin, pageHeight - margin - textHeight)
            PdfToolsRepository.WatermarkPosition.TOP_CENTER ->
                Pair(pageWidth / 2 - textWidth / 2, pageHeight - margin - textHeight)
            PdfToolsRepository.WatermarkPosition.TOP_RIGHT ->
                Pair(pageWidth - margin - textWidth, pageHeight - margin - textHeight)
            PdfToolsRepository.WatermarkPosition.BOTTOM_LEFT ->
                Pair(margin, margin)
            PdfToolsRepository.WatermarkPosition.BOTTOM_CENTER ->
                Pair(pageWidth / 2 - textWidth / 2, margin)
            PdfToolsRepository.WatermarkPosition.BOTTOM_RIGHT ->
                Pair(pageWidth - margin - textWidth, margin)
            PdfToolsRepository.WatermarkPosition.TILED ->
                Pair(0f, 0f) // Handled separately
        }
    }

    override suspend fun addPageNumbers(
        inputPath: String,
        outputPath: String,
        config: PdfToolsRepository.PageNumberConfig,
        pages: List<Int>?,
        onProgress: (Float) -> Unit
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            onProgress(0.1f)

            val sourceDoc = PdfDocument(PdfReader(inputPath))
            val destDoc = PdfDocument(PdfWriter(outputPath))
            val totalPages = sourceDoc.numberOfPages

            onProgress(0.3f)

            // Determine which pages to number
            val pagesToNumber = (pages?.filter { it in 1..totalPages } ?: (1..totalPages).toList()).toSet()

            // Extract color components
            val red = ((config.color shr 16) and 0xFF) / 255f
            val green = ((config.color shr 8) and 0xFF) / 255f
            val blue = (config.color and 0xFF) / 255f

            val color = DeviceRgb(red, green, blue)
            val font = UnicodePdfFont.create()

            copyPagesFlushing(
                sourceDoc, destDoc, (1..totalPages).toList(),
                onProgress = { done -> onProgress(0.3f + (0.6f * done / totalPages)) }
            ) { page, pageNum ->
                if (pageNum !in pagesToNumber) return@copyPagesFlushing
                val pageSize = page.pageSize
                val canvas = PdfCanvas(page)

                // Calculate the display number (respecting startNumber)
                val displayNumber = config.startNumber + (pageNum - 1)

                // Format the page number text
                val numberText = formatPageNumber(
                    format = config.format,
                    currentPage = displayNumber,
                    totalPages = totalPages + config.startNumber - 1,
                    prefix = config.prefix,
                    suffix = config.suffix
                )

                // Calculate text width for centering
                val textWidth = font.getWidth(numberText, config.fontSize)

                // Calculate position
                val (x, y) = calculatePageNumberPosition(
                    position = config.position,
                    pageWidth = pageSize.width,
                    pageHeight = pageSize.height,
                    textWidth = textWidth,
                    marginX = config.marginX,
                    marginY = config.marginY
                )

                canvas.beginText()
                    .setFontAndSize(font, config.fontSize)
                    .setColor(color, true)
                    .moveText(x.toDouble(), y.toDouble())
                    .showText(numberText)
                    .endText()

            }

            sourceDoc.close()
            destDoc.close()
            onProgress(1f)

            Timber.d("Page numbers added successfully: $outputPath")
            Result.success(Unit)
        } catch (e: Exception) {
            Timber.e(e, "Failed to add page numbers")
            Result.failure(e)
        } catch (e: OutOfMemoryError) {
            outOfMemoryFailure(e, "pageNumbers")
        }
    }

    private fun formatPageNumber(
        format: PdfToolsRepository.PageNumberFormat,
        currentPage: Int,
        totalPages: Int,
        prefix: String,
        suffix: String
    ): String {
        // Same localized strings as the screen's preview, so "Sayfa 1" / "1 / 10" is what gets
        // stamped in Turkish (it used to be English "Page 1" / "1 of 10" regardless of language).
        return when (format) {
            PdfToolsRepository.PageNumberFormat.NUMBER_ONLY -> "$currentPage"
            PdfToolsRepository.PageNumberFormat.PAGE_X ->
                context.getString(R.string.page_number_title, currentPage)
            PdfToolsRepository.PageNumberFormat.X_OF_Y ->
                context.getString(R.string.format_x_of_y_preview, currentPage, totalPages)
            PdfToolsRepository.PageNumberFormat.DASH_X_DASH ->
                context.getString(R.string.format_dash_preview, currentPage)
            PdfToolsRepository.PageNumberFormat.CUSTOM -> "$prefix$currentPage$suffix"
        }
    }

    private fun calculatePageNumberPosition(
        position: PdfToolsRepository.PageNumberPosition,
        pageWidth: Float,
        pageHeight: Float,
        textWidth: Float,
        marginX: Float,
        marginY: Float
    ): Pair<Float, Float> {
        return when (position) {
            PdfToolsRepository.PageNumberPosition.TOP_LEFT ->
                Pair(marginX, pageHeight - marginY)
            PdfToolsRepository.PageNumberPosition.TOP_CENTER ->
                Pair(pageWidth / 2 - textWidth / 2, pageHeight - marginY)
            PdfToolsRepository.PageNumberPosition.TOP_RIGHT ->
                Pair(pageWidth - marginX - textWidth, pageHeight - marginY)
            PdfToolsRepository.PageNumberPosition.BOTTOM_LEFT ->
                Pair(marginX, marginY)
            PdfToolsRepository.PageNumberPosition.BOTTOM_CENTER ->
                Pair(pageWidth / 2 - textWidth / 2, marginY)
            PdfToolsRepository.PageNumberPosition.BOTTOM_RIGHT ->
                Pair(pageWidth - marginX - textWidth, marginY)
        }
    }

    private fun calculateImagePosition(
        position: PdfToolsRepository.WatermarkPosition,
        pageWidth: Float,
        pageHeight: Float,
        imageWidth: Float,
        imageHeight: Float
    ): Pair<Float, Float> {
        val margin = 50f
        return when (position) {
            PdfToolsRepository.WatermarkPosition.CENTER ->
                Pair(pageWidth / 2 - imageWidth / 2, pageHeight / 2 - imageHeight / 2)
            PdfToolsRepository.WatermarkPosition.TOP_LEFT ->
                Pair(margin, pageHeight - margin - imageHeight)
            PdfToolsRepository.WatermarkPosition.TOP_CENTER ->
                Pair(pageWidth / 2 - imageWidth / 2, pageHeight - margin - imageHeight)
            PdfToolsRepository.WatermarkPosition.TOP_RIGHT ->
                Pair(pageWidth - margin - imageWidth, pageHeight - margin - imageHeight)
            PdfToolsRepository.WatermarkPosition.BOTTOM_LEFT ->
                Pair(margin, margin)
            PdfToolsRepository.WatermarkPosition.BOTTOM_CENTER ->
                Pair(pageWidth / 2 - imageWidth / 2, margin)
            PdfToolsRepository.WatermarkPosition.BOTTOM_RIGHT ->
                Pair(pageWidth - margin - imageWidth, margin)
            PdfToolsRepository.WatermarkPosition.TILED ->
                Pair(0f, 0f) // Handled separately
        }
    }

    private fun parseRange(range: String, maxPages: Int): Pair<Int, Int> {
        val parts = range.trim().split("-")
        return when (parts.size) {
            1 -> {
                val page = parts[0].toInt().coerceIn(1, maxPages)
                page to page
            }
            2 -> {
                val start = parts[0].toInt().coerceIn(1, maxPages)
                val end = parts[1].toInt().coerceIn(start, maxPages)
                start to end
            }
            else -> throw IllegalArgumentException("Invalid range format: $range")
        }
    }

    private companion object {
        /** Pages copied before each flush; bounds heap use to a few pages regardless of file size. */
        const val COPY_BATCH_PAGES = 8

        /** Deeper bookmark nesting than this is treated as corrupt and cut off. */
        const val MAX_BOOKMARK_DEPTH = 64

        /** Longest side of an exported page image; 2x of A4 (1684 px) is well below it. */
        const val MAX_EXPORT_IMAGE_SIDE_PX = 4096f

        const val POINTS_PER_INCH = 72f
    }
}
