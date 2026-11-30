package com.rejowan.pdfreaderpro.presentation.components.filetransfer

import com.rejowan.pdfreaderpro.data.repository.PathReferenceUpdater
import com.rejowan.pdfreaderpro.domain.repository.PdfFileRepository
import com.rejowan.pdfreaderpro.util.ConflictResolution
import com.rejowan.pdfreaderpro.util.FileTransfer
import com.rejowan.pdfreaderpro.util.TransferMode
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File

/**
 * Copy/move flow shared by the file lists: pick a folder → resolve name conflicts → transfer →
 * summary. Owned by a ViewModel (its scope); [FileTransferHost] renders [state] and [results].
 */
class FileTransferController(
    private val scope: CoroutineScope,
    private val pdfFileRepository: PdfFileRepository,
    private val pathReferenceUpdater: PathReferenceUpdater,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val onFinished: () -> Unit = {}
) {

    sealed interface State {
        data object Idle : State

        /** [paths] are the files to transfer; [startDir] is where the picker opens. */
        data class PickingFolder(
            val paths: List<String>,
            val mode: TransferMode,
            val startDir: String?
        ) : State

        /** [fileName] exists in the destination; [othersPending] more conflicts follow it. */
        data class Conflict(
            val mode: TransferMode,
            val fileName: String,
            val othersPending: Int
        ) : State

        data class Running(val mode: TransferMode, val done: Int, val total: Int) : State
    }

    data class Summary(
        val mode: TransferMode,
        val succeeded: Int,
        val skipped: Int,
        val failed: Int,
        val firstError: Throwable?
    )

    private val _state = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = _state.asStateFlow()

    private val _results = MutableSharedFlow<Summary>(extraBufferCapacity = 1)
    val results: SharedFlow<Summary> = _results.asSharedFlow()

    private var paths: List<String> = emptyList()
    private var mode = TransferMode.COPY
    private var destDir: String? = null
    private val pendingConflicts = ArrayDeque<String>()
    private val resolutions = mutableMapOf<String, ConflictResolution>()

    fun start(paths: List<String>, mode: TransferMode) {
        if (paths.isEmpty() || _state.value != State.Idle) return
        this.paths = paths.distinct()
        this.mode = mode
        destDir = null
        pendingConflicts.clear()
        resolutions.clear()
        _state.value = State.PickingFolder(this.paths, mode, File(this.paths.first()).parent)
    }

    /** Closes the picker or a conflict question; a running transfer cannot be cancelled. */
    fun cancel() {
        if (_state.value !is State.Running) _state.value = State.Idle
    }

    fun onFolderChosen(dir: String) {
        if (_state.value !is State.PickingFolder) return
        destDir = dir
        scope.launch {
            val conflicts = withContext(ioDispatcher) {
                paths.filter { FileTransfer.hasConflict(File(it), File(dir)) }
            }
            pendingConflicts.addAll(conflicts)
            askNextConflictOrRun()
        }
    }

    fun onConflictResolved(resolution: ConflictResolution, applyToAll: Boolean) {
        if (_state.value !is State.Conflict || pendingConflicts.isEmpty()) return
        resolutions[pendingConflicts.removeFirst()] = resolution
        if (applyToAll) {
            while (pendingConflicts.isNotEmpty()) resolutions[pendingConflicts.removeFirst()] = resolution
        }
        askNextConflictOrRun()
    }

    private fun askNextConflictOrRun() {
        val next = pendingConflicts.firstOrNull()
        if (next != null) {
            _state.value = State.Conflict(mode, File(next).name, pendingConflicts.size - 1)
        } else {
            run()
        }
    }

    private fun run() {
        val dir = destDir ?: return
        val batch = paths
        val batchMode = mode
        val batchResolutions = resolutions.toMap()
        _state.value = State.Running(batchMode, 0, batch.size)

        scope.launch {
            var succeeded = 0
            var skipped = 0
            var failed = 0
            var firstError: Throwable? = null

            batch.forEachIndexed { index, path ->
                // Files without a conflict when checked get a fresh name if one appears meanwhile.
                val resolution = batchResolutions[path] ?: ConflictResolution.KEEP_BOTH
                pdfFileRepository.transferPdf(path, dir, batchMode, resolution).fold(
                    onSuccess = { newPath ->
                        if (newPath == null || newPath == path) {
                            skipped++ // name taken and skipped, or moved onto itself
                        } else {
                            succeeded++
                            updateReferences(batchMode, path, newPath, resolution)
                        }
                    },
                    onFailure = { error ->
                        failed++
                        if (firstError == null) firstError = error
                    }
                )
                _state.value = State.Running(batchMode, index + 1, batch.size)
            }

            pdfFileRepository.refreshPdfs()
            _state.value = State.Idle
            _results.tryEmit(Summary(batchMode, succeeded, skipped, failed, firstError))
            onFinished()
        }
    }

    private suspend fun updateReferences(
        mode: TransferMode,
        oldPath: String,
        newPath: String,
        resolution: ConflictResolution
    ) {
        try {
            when {
                mode == TransferMode.MOVE -> pathReferenceUpdater.onMoved(oldPath, newPath)
                resolution == ConflictResolution.REPLACE -> pathReferenceUpdater.onReplaced(newPath)
            }
        } catch (e: Exception) {
            // The file itself was transferred; stale list entries are cleaned up on the next launch.
            Timber.e(e, "Could not update stored paths for %s", newPath)
        }
    }
}
