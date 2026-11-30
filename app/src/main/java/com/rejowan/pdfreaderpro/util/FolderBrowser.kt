package com.rejowan.pdfreaderpro.util

import android.content.Context
import android.os.Environment
import java.io.File
import java.io.IOException

/** A top-level storage the folder picker can start from. */
data class StorageRoot(val path: String, val isPrimary: Boolean)

/** Why a new folder name was rejected. */
enum class FolderNameError { EMPTY, INVALID, EXISTS }

/** Folder listing and creation for the copy/move destination picker (all-files access). */
object FolderBrowser {

    private val INVALID_CHARS = charArrayOf('/', '\\', ':', '*', '?', '"', '<', '>', '|')

    /** App-private trees other apps' files live in; not accessible (Android 11+) and not useful. */
    private val HIDDEN_ANDROID_DIRS = setOf("data", "obb")

    /** Internal storage first, then removable volumes (SD card, USB) that are mounted. */
    fun storageRoots(context: Context): List<StorageRoot> {
        val primary = Environment.getExternalStorageDirectory()
        val roots = mutableListOf(StorageRoot(primary.absolutePath, isPrimary = true))
        // getExternalFilesDirs returns ".../<volume>/Android/data/<pkg>/files" for each volume.
        context.getExternalFilesDirs(null).filterNotNull().forEach { appDir ->
            val volumePath = appDir.absolutePath.substringBefore("/Android/data/", missingDelimiterValue = "")
            if (volumePath.isNotEmpty() && volumePath != primary.absolutePath) {
                val volume = File(volumePath)
                if (volume.isDirectory && volume.canRead()) {
                    roots += StorageRoot(volume.absolutePath, isPrimary = false)
                }
            }
        }
        return roots
    }

    /** Visible sub-folders of [dir], sorted by name. */
    fun subfolders(dir: File): List<File> =
        dir.listFiles()
            ?.filter { it.isDirectory && !it.name.startsWith(".") && !isHiddenAndroidDir(it) }
            ?.sortedBy { it.name.lowercase() }
            ?: emptyList()

    private fun isHiddenAndroidDir(dir: File): Boolean =
        dir.name in HIDDEN_ANDROID_DIRS && dir.parentFile?.name == "Android"

    fun validateFolderName(parent: File, name: String): FolderNameError? {
        val trimmed = name.trim()
        return when {
            trimmed.isEmpty() -> FolderNameError.EMPTY
            trimmed == "." || trimmed == ".." || trimmed.any { it in INVALID_CHARS } ||
                trimmed.toByteArray().size > 255 -> FolderNameError.INVALID
            File(parent, trimmed).exists() -> FolderNameError.EXISTS
            else -> null
        }
    }

    /** Creates [name] inside [parent]; fails if the name is invalid, taken or not writable. */
    fun createFolder(parent: File, name: String): Result<File> {
        validateFolderName(parent, name)?.let { error ->
            return Result.failure(IllegalArgumentException(error.name))
        }
        val folder = File(parent, name.trim())
        return if (folder.mkdir()) Result.success(folder)
        else Result.failure(IOException("Could not create ${folder.path}"))
    }
}
