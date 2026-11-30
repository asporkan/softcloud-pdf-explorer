package com.rejowan.pdfreaderpro.data.repository

import android.net.Uri
import com.rejowan.pdfreaderpro.data.local.database.dao.FavoriteDao
import com.rejowan.pdfreaderpro.data.local.database.entity.FavoriteEntity
import com.rejowan.pdfreaderpro.domain.model.PdfFile
import com.rejowan.pdfreaderpro.domain.repository.FavoriteRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File

class FavoriteRepositoryImpl(
    private val favoriteDao: FavoriteDao,
    /** False while the app cannot see other apps' files; then absence proves nothing. */
    private val canVerifyFiles: () -> Boolean = { true }
) : FavoriteRepository {

    override fun getFavorites(): Flow<List<PdfFile>> {
        return favoriteDao.getAllFavorites().map { entities ->
            entities.map { it.toDomain() }
        }
    }

    override fun isFavoriteFlow(path: String): Flow<Boolean> {
        return favoriteDao.isFavoriteFlow(path)
    }

    override suspend fun addFavorite(pdfFile: PdfFile) {
        val entity = FavoriteEntity(
            name = pdfFile.name,
            path = pdfFile.path,
            size = pdfFile.size,
            dateModified = pdfFile.dateModified,
            parentFolder = pdfFile.parentFolder
        )
        favoriteDao.insert(entity)
    }

    override suspend fun removeFavorite(path: String) {
        favoriteDao.deleteByPath(path)
    }

    override suspend fun isFavorite(path: String): Boolean {
        return favoriteDao.isFavorite(path)
    }

    override suspend fun toggleFavorite(pdfFile: PdfFile) {
        if (isFavorite(pdfFile.path)) {
            removeFavorite(pdfFile.path)
        } else {
            addFavorite(pdfFile)
        }
    }

    override suspend fun clearAllFavorites() {
        favoriteDao.clearAll()
    }

    override suspend fun getFavoriteCount(): Int {
        return favoriteDao.getCount()
    }

    override suspend fun updatePath(oldPath: String, newPath: String, newName: String) {
        // parentFolder must follow too, or a moved favorite keeps showing its old folder.
        favoriteDao.updatePath(oldPath, newPath, newName, File(newPath).parent.orEmpty())
    }

    override suspend fun cleanupMissingFiles() {
        // Without storage access File.exists() is false for files that exist; never wipe favorites on that basis.
        if (!canVerifyFiles()) {
            Timber.d("Skipping favorites cleanup: storage access unavailable")
            return
        }
        withContext(Dispatchers.IO) {
            val favorites = favoriteDao.getAllFavoritesSync()
            Timber.d("Checking ${favorites.size} favorites for missing files")
            favorites.forEach { entity ->
                val file = File(entity.path)
                if (!file.exists()) {
                    Timber.d("Removing missing favorite: ${entity.path}")
                    favoriteDao.deleteByPath(entity.path)
                }
            }
        }
    }

    private fun FavoriteEntity.toDomain(): PdfFile {
        return PdfFile(
            id = id,
            name = name,
            path = path,
            uri = Uri.parse("file://$path"),
            size = size,
            dateModified = dateModified,
            dateAdded = dateModified,
            parentFolder = parentFolder,
            isFavorite = true
        )
    }
}
