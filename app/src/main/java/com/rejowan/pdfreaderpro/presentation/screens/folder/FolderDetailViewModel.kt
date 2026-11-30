package com.rejowan.pdfreaderpro.presentation.screens.folder

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rejowan.pdfreaderpro.data.repository.PathReferenceUpdater
import com.rejowan.pdfreaderpro.domain.model.PdfFile
import com.rejowan.pdfreaderpro.domain.model.SortOption
import com.rejowan.pdfreaderpro.domain.model.ViewMode
import com.rejowan.pdfreaderpro.domain.repository.FavoriteRepository
import com.rejowan.pdfreaderpro.domain.repository.PdfFileRepository
import com.rejowan.pdfreaderpro.domain.repository.PreferencesRepository
import com.rejowan.pdfreaderpro.domain.repository.RecentRepository
import com.rejowan.pdfreaderpro.presentation.components.filetransfer.FileTransferController
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class FolderDetailViewModel(
    private val pdfFileRepository: PdfFileRepository,
    private val favoriteRepository: FavoriteRepository,
    private val preferencesRepository: PreferencesRepository,
    private val recentRepository: RecentRepository,
    private val pathReferenceUpdater: PathReferenceUpdater
) : ViewModel() {

    /** Copy/move flow for the file menu and the selection bar. */
    val fileTransfer = FileTransferController(
        scope = viewModelScope,
        pdfFileRepository = pdfFileRepository,
        pathReferenceUpdater = pathReferenceUpdater,
        onFinished = ::exitSelectionMode
    )

    private val _files = MutableStateFlow<List<PdfFile>>(emptyList())
    val files: StateFlow<List<PdfFile>> = _files.asStateFlow()

    private val _isLoading = MutableStateFlow(true)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    private val _viewMode = MutableStateFlow(ViewMode.LIST)
    val viewMode: StateFlow<ViewMode> = _viewMode.asStateFlow()

    private val _sortOption = MutableStateFlow(SortOption.NAME_ASC)
    val sortOption: StateFlow<SortOption> = _sortOption.asStateFlow()

    // Multi-selection state
    private val _isSelectionMode = MutableStateFlow(false)
    val isSelectionMode: StateFlow<Boolean> = _isSelectionMode.asStateFlow()

    private val _selectedPaths = MutableStateFlow<Set<String>>(emptySet())
    val selectedPaths: StateFlow<Set<String>> = _selectedPaths.asStateFlow()

    private var currentFolderPath: String = ""

    init {
        loadPreferences()
    }

    private fun loadPreferences() {
        viewModelScope.launch {
            val prefs = preferencesRepository.preferences.first()
            _viewMode.value = prefs.defaultViewMode
            _sortOption.value = prefs.defaultSortOption
        }
    }

    fun loadFilesForFolder(folderPath: String) {
        currentFolderPath = folderPath
        viewModelScope.launch {
            _isLoading.value = true
            try {
                pdfFileRepository.getPdfsByFolder(folderPath).collect { files ->
                    _files.value = sortFiles(files, _sortOption.value)
                    _isLoading.value = false
                }
            } catch (e: Exception) {
                _isLoading.value = false
            }
        }
    }

    fun refreshFolder() {
        if (currentFolderPath.isBlank()) return
        viewModelScope.launch {
            _isRefreshing.value = true
            try {
                // Re-scan MediaStore so newly added/removed PDFs appear in this folder.
                pdfFileRepository.refreshPdfs()
                val files = pdfFileRepository.getPdfsByFolder(currentFolderPath).first()
                _files.value = sortFiles(files, _sortOption.value)
            } catch (_: Exception) {
                // Keep current list on failure; indicator still dismisses.
            } finally {
                _isRefreshing.value = false
            }
        }
    }

    /** Re-scans MediaStore without the pull-to-refresh indicator (used when the screen resumes). */
    fun silentRefresh() {
        viewModelScope.launch {
            try {
                pdfFileRepository.refreshPdfs()
            } catch (_: Exception) {
                // Keep the current list on failure.
            }
        }
    }

    fun setViewMode(mode: ViewMode) {
        _viewMode.value = mode
        viewModelScope.launch {
            preferencesRepository.setDefaultViewMode(mode)
        }
    }

    fun setSortOption(option: SortOption) {
        _sortOption.value = option
        _files.value = sortFiles(_files.value, option)
    }

    fun toggleFavorite(pdfFile: PdfFile) {
        viewModelScope.launch {
            favoriteRepository.toggleFavorite(pdfFile)
        }
    }

    suspend fun isFavorite(path: String): Boolean {
        return favoriteRepository.isFavorite(path)
    }

    // Multi-selection functions
    fun enterSelectionMode(initialPath: String? = null) {
        _isSelectionMode.value = true
        if (initialPath != null) {
            _selectedPaths.value = setOf(initialPath)
        }
    }

    fun exitSelectionMode() {
        _isSelectionMode.value = false
        _selectedPaths.value = emptySet()
    }

    fun toggleSelection(path: String) {
        _selectedPaths.value = if (path in _selectedPaths.value) {
            _selectedPaths.value - path
        } else {
            _selectedPaths.value + path
        }
        // Exit selection mode if nothing selected
        if (_selectedPaths.value.isEmpty()) {
            _isSelectionMode.value = false
        }
    }

    fun selectAll() {
        _selectedPaths.value = _files.value.map { it.path }.toSet()
    }

    fun getSelectedFiles(): List<PdfFile> {
        return _files.value.filter { it.path in _selectedPaths.value }
    }

    fun deleteSelectedFiles(onComplete: (Int, Int) -> Unit) {
        viewModelScope.launch {
            val paths = _selectedPaths.value.toList()
            var successCount = 0
            var failCount = 0

            // The repository refreshes the shared list, which updates the folder list and folder details.
            val results = pdfFileRepository.deletePdfs(paths)
            paths.zip(results).forEach { (path, result) ->
                if (result.isSuccess) {
                    favoriteRepository.removeFavorite(path)
                    recentRepository.removeRecent(path)
                    successCount++
                } else {
                    failCount++
                }
            }

            exitSelectionMode()
            onComplete(successCount, failCount)
        }
    }

    /**
     * Renames a file and moves its recents/favorites/bookmarks/annotations to the new path.
     */
    fun renameFile(oldPath: String, newName: String, onComplete: (Boolean) -> Unit) {
        viewModelScope.launch {
            val newPath = pdfFileRepository.renamePdf(oldPath, newName).getOrNull()
            if (newPath != null) {
                // Recents, favorites, bookmarks and annotations all follow the file.
                pathReferenceUpdater.onMoved(oldPath, newPath)
                onComplete(true)
            } else {
                onComplete(false)
            }
        }
    }

    /**
     * Deletes a file and removes it from favorites and recent databases.
     */
    fun deleteFile(path: String, onComplete: (Boolean) -> Unit) {
        viewModelScope.launch {
            // The repository refreshes the shared list, which updates the folder list and folder details.
            if (pdfFileRepository.deletePdf(path).isSuccess) {
                // Remove from favorites if present
                favoriteRepository.removeFavorite(path)
                // Remove from recent if present
                recentRepository.removeRecent(path)
                onComplete(true)
            } else {
                onComplete(false)
            }
        }
    }

    private fun sortFiles(files: List<PdfFile>, sortOption: SortOption): List<PdfFile> {
        return when (sortOption) {
            SortOption.NAME_ASC -> files.sortedBy { it.name.lowercase() }
            SortOption.NAME_DESC -> files.sortedByDescending { it.name.lowercase() }
            SortOption.DATE_DESC -> files.sortedByDescending { it.dateModified }
            SortOption.DATE_ASC -> files.sortedBy { it.dateModified }
            SortOption.SIZE_DESC -> files.sortedByDescending { it.size }
            SortOption.SIZE_ASC -> files.sortedBy { it.size }
        }
    }
}
