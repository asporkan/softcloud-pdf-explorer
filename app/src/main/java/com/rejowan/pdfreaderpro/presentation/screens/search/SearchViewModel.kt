package com.rejowan.pdfreaderpro.presentation.screens.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rejowan.pdfreaderpro.data.repository.PathReferenceUpdater
import com.rejowan.pdfreaderpro.domain.model.PdfFile
import com.rejowan.pdfreaderpro.domain.repository.FavoriteRepository
import com.rejowan.pdfreaderpro.domain.repository.PdfFileRepository
import com.rejowan.pdfreaderpro.domain.repository.RecentRepository
import com.rejowan.pdfreaderpro.presentation.components.filetransfer.FileTransferController
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SearchViewModel(
    private val pdfFileRepository: PdfFileRepository,
    private val favoriteRepository: FavoriteRepository,
    private val recentRepository: RecentRepository,
    private val pathReferenceUpdater: PathReferenceUpdater
) : ViewModel() {

    /** Copy/move flow for the file menu. */
    val fileTransfer = FileTransferController(
        scope = viewModelScope,
        pdfFileRepository = pdfFileRepository,
        pathReferenceUpdater = pathReferenceUpdater
    )

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _isSearching = MutableStateFlow(false)
    val isSearching: StateFlow<Boolean> = _isSearching.asStateFlow()

    @OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
    val searchResults: StateFlow<List<PdfFile>> = _searchQuery
        .debounce(300)
        .flatMapLatest { query ->
            if (query.isBlank()) {
                _isSearching.value = false
                flowOf(emptyList())
            } else {
                pdfFileRepository.searchPdfs(query)
                    .onEach { _isSearching.value = false }
            }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    fun setSearchQuery(query: String) {
        // Show loading immediately when user types (before debounce)
        if (query.isNotBlank() && _searchQuery.value != query) {
            _isSearching.value = true
        }
        _searchQuery.value = query
    }

    fun clearSearch() {
        _searchQuery.value = ""
    }

    fun toggleFavorite(pdfFile: PdfFile) {
        viewModelScope.launch {
            favoriteRepository.toggleFavorite(pdfFile)
        }
    }

    suspend fun isFavorite(path: String): Boolean {
        return favoriteRepository.isFavorite(path)
    }

    /**
     * Renames a file and moves its recents/favorites/bookmarks/annotations to the new path.
     */
    fun renameFile(oldPath: String, newName: String, onComplete: (Boolean) -> Unit) {
        viewModelScope.launch {
            // The repository refreshes the shared list, so the search results update on their own.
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
            // The repository refreshes the shared list, so the search results update on their own.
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
}
