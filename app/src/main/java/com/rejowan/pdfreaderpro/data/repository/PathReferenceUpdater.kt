package com.rejowan.pdfreaderpro.data.repository

import com.rejowan.pdfreaderpro.data.local.database.dao.AnnotationDao
import com.rejowan.pdfreaderpro.data.local.database.dao.BookmarkDao
import com.rejowan.pdfreaderpro.domain.repository.FavoriteRepository
import com.rejowan.pdfreaderpro.domain.repository.RecentRepository
import java.io.File

/**
 * Keeps everything the app stores per file path (recents, favorites, bookmarks, annotations)
 * in step with renames, moves and overwrites.
 */
class PathReferenceUpdater(
    private val favoriteRepository: FavoriteRepository,
    private val recentRepository: RecentRepository,
    private val bookmarkDao: BookmarkDao,
    private val annotationDao: AnnotationDao
) {

    /** The document that was at [oldPath] is now at [newPath] (rename or move). */
    suspend fun onMoved(oldPath: String, newPath: String) {
        if (oldPath == newPath) return
        // Rows for newPath belong to a file that no longer exists there (or was just replaced);
        // drop them first: recents and favorites have a unique index on path.
        onReplaced(newPath)
        val newName = File(newPath).name
        favoriteRepository.updatePath(oldPath, newPath, newName)
        recentRepository.updatePath(oldPath, newPath, newName)
        bookmarkDao.updatePath(oldPath, newPath)
        annotationDao.updatePath(oldPath, newPath)
    }

    /** The file at [path] was overwritten by a different document; its history no longer applies. */
    suspend fun onReplaced(path: String) {
        favoriteRepository.removeFavorite(path)
        recentRepository.removeRecent(path)
        bookmarkDao.deleteAllForPdf(path)
        annotationDao.deleteAllForPdf(path)
    }
}
