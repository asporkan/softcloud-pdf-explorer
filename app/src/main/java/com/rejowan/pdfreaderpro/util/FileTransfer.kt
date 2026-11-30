package com.rejowan.pdfreaderpro.util

import java.io.File
import java.io.FileNotFoundException
import java.io.IOException

/** Copy keeps the original; move removes it. */
enum class TransferMode { COPY, MOVE }

/** What to do when the destination folder already has a file with the same name. */
enum class ConflictResolution {
    /** Save the new file as "name (1).pdf". */
    KEEP_BOTH,

    /** Overwrite the existing file. */
    REPLACE,

    /** Leave both files untouched. */
    SKIP
}

/** Plain file-system copy/move (the app has all-files access), free of Android types for testing. */
object FileTransfer {

    private const val BUFFER_SIZE = 256 * 1024

    /** The file [source] would become in [destDir] under its own name. */
    fun target(source: File, destDir: File): File = File(destDir, source.name)

    /** True if [destDir] already has a different file with [source]'s name. */
    fun hasConflict(source: File, destDir: File): Boolean {
        val target = target(source, destDir)
        return target.exists() && !isSameFile(source, target)
    }

    /** First free "name (n).ext" in [destDir]. */
    fun uniqueTarget(destDir: File, fileName: String): File {
        val dot = fileName.lastIndexOf('.')
        val base = if (dot > 0) fileName.substring(0, dot) else fileName
        val extension = if (dot > 0) fileName.substring(dot) else ""
        var n = 1
        while (true) {
            val candidate = File(destDir, "$base ($n)$extension")
            if (!candidate.exists()) return candidate
            n++
        }
    }

    /**
     * Copies or moves [source] into [destDir] and returns the resulting file, or null when the
     * name is taken and [conflict] is [ConflictResolution.SKIP].
     *
     * The original is never lost: a copy is written to a hidden temporary file and only then
     * renamed into place; a move is a rename when possible (same storage) and otherwise a copy
     * followed by deleting the original, undone if the original cannot be deleted.
     *
     * @throws IOException when the file cannot be copied or moved; the source is then unchanged.
     */
    fun transfer(
        source: File,
        destDir: File,
        mode: TransferMode,
        conflict: ConflictResolution
    ): File? {
        if (!source.isFile) throw FileNotFoundException(source.path)
        if (!destDir.isDirectory) throw FileNotFoundException(destDir.path)

        var target = target(source, destDir)
        if (isSameFile(source, target)) {
            // Already in this folder: nothing to move; a copy gets a new name next to it.
            if (mode == TransferMode.MOVE) return source
            target = uniqueTarget(destDir, source.name)
        } else if (target.exists()) {
            when (conflict) {
                ConflictResolution.SKIP -> return null
                ConflictResolution.KEEP_BOTH -> target = uniqueTarget(destDir, source.name)
                ConflictResolution.REPLACE ->
                    if (target.isDirectory) throw IOException("A folder named ${target.name} exists")
            }
        }

        // Same storage: an atomic rename, which also replaces an existing target.
        if (mode == TransferMode.MOVE && source.renameTo(target)) return target

        copyInto(source, target)
        if (mode == TransferMode.MOVE) {
            target.setLastModified(source.lastModified())
            if (!source.delete()) {
                target.delete()
                throw IOException("Could not remove the original ${source.name}")
            }
        }
        return target
    }

    private fun copyInto(source: File, target: File) {
        val destDir = target.parentFile ?: throw IOException("No folder for ${target.path}")
        val free = destDir.usableSpace
        if (free in 1 until source.length()) throw IOException("Not enough space")

        val temp = File(destDir, ".${target.name}.${System.nanoTime()}.part")
        try {
            source.inputStream().use { input ->
                temp.outputStream().use { output ->
                    input.copyTo(output, BUFFER_SIZE)
                    output.fd.sync()
                }
            }
            if (!temp.renameTo(target)) throw IOException("Could not write ${target.name}")
        } catch (e: Exception) {
            temp.delete()
            throw e
        }
    }

    fun isSameFile(a: File, b: File): Boolean =
        runCatching { a.canonicalPath == b.canonicalPath }.getOrDefault(a.absolutePath == b.absolutePath)
}
