package com.rejowan.pdfreaderpro.presentation.components.filetransfer

import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.SdStorage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.rejowan.pdfreaderpro.R
import com.rejowan.pdfreaderpro.presentation.components.AppDragHandle
import com.rejowan.pdfreaderpro.util.AppError
import com.rejowan.pdfreaderpro.util.ConflictResolution
import com.rejowan.pdfreaderpro.util.ErrorUtils
import com.rejowan.pdfreaderpro.util.FolderBrowser
import com.rejowan.pdfreaderpro.util.FolderNameError
import com.rejowan.pdfreaderpro.util.StorageRoot
import com.rejowan.pdfreaderpro.util.TransferMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Renders the copy/move flow of [controller]: folder picker, conflict question, progress, result. */
@Composable
fun FileTransferHost(controller: FileTransferController) {
    val context = LocalContext.current
    val state by controller.state.collectAsState()

    LaunchedEffect(controller) {
        controller.results.collect { summary ->
            Toast.makeText(context, summaryMessage(context, summary), Toast.LENGTH_LONG).show()
        }
    }

    when (val current = state) {
        FileTransferController.State.Idle -> Unit
        is FileTransferController.State.PickingFolder -> FolderPickerSheet(
            paths = current.paths,
            mode = current.mode,
            startDir = current.startDir,
            onConfirm = controller::onFolderChosen,
            onDismiss = controller::cancel
        )
        is FileTransferController.State.Conflict -> ConflictDialog(
            fileName = current.fileName,
            othersPending = current.othersPending,
            onResolve = controller::onConflictResolved,
            onDismiss = controller::cancel
        )
        is FileTransferController.State.Running -> ProgressDialog(current)
    }
}

private fun summaryMessage(context: Context, summary: FileTransferController.Summary): String {
    val res = context.resources
    val parts = mutableListOf<String>()
    if (summary.succeeded > 0 || (summary.skipped == 0 && summary.failed == 0)) {
        val done = if (summary.mode == TransferMode.COPY) R.plurals.transfer_copied else R.plurals.transfer_moved
        parts += res.getQuantityString(done, summary.succeeded, summary.succeeded)
    }
    if (summary.skipped > 0) {
        parts += res.getQuantityString(R.plurals.transfer_skipped, summary.skipped, summary.skipped)
    }
    if (summary.failed > 0) {
        var failed = res.getQuantityString(R.plurals.transfer_failed, summary.failed, summary.failed)
        summary.firstError?.let { error ->
            val appError = ErrorUtils.classifyError(error)
            if (appError !is AppError.Unknown) failed += ": " + context.getString(appError.messageResId)
        }
        parts += failed
    }
    return parts.joinToString(" · ")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FolderPickerSheet(
    paths: List<String>,
    mode: TransferMode,
    startDir: String?,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val roots = remember { FolderBrowser.storageRoots(context) }
    val sourceParents = remember(paths) { paths.mapNotNull { File(it).parent }.toSet() }

    // null = the list of storages (only reachable when there is more than one).
    var currentDir by rememberSaveable {
        mutableStateOf(
            startDir?.takeIf { dir -> roots.any { dir.startsWith(it.path) } && File(dir).isDirectory }
                ?: roots.first().path
        )
    }
    var showStorages by rememberSaveable { mutableStateOf(false) }
    var showNewFolder by remember { mutableStateOf(false) }
    var reloadKey by remember { mutableIntStateOf(0) }

    val dir = File(currentDir)
    val root = roots.firstOrNull { currentDir.startsWith(it.path) } ?: roots.first()
    val atRoot = currentDir == root.path
    val canGoUp = showStorages.not() && (!atRoot || roots.size > 1)

    val folders by produceState<List<File>?>(null, currentDir, reloadKey, showStorages) {
        value = null
        value = withContext(Dispatchers.IO) { FolderBrowser.subfolders(dir) }
    }
    val canWrite by produceState(false, currentDir) {
        value = withContext(Dispatchers.IO) { dir.canWrite() }
    }
    val alreadyHere = mode == TransferMode.MOVE && sourceParents == setOf(dir.absolutePath)

    fun goUp() {
        if (atRoot) showStorages = true else currentDir = dir.parent ?: currentDir
    }

    BackHandler(enabled = canGoUp) { goUp() }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        dragHandle = { AppDragHandle() },
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.85f)
                .navigationBarsPadding()
        ) {
            // Title: "Move to" + what is being moved
            Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                Text(
                    text = stringResource(
                        if (mode == TransferMode.COPY) R.string.transfer_copy_title else R.string.transfer_move_title
                    ),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (paths.size == 1) File(paths.first()).name
                    else pluralStringResource(R.plurals.transfer_file_count, paths.size, paths.size),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Location bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 8.dp, end = 20.dp, top = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (canGoUp) {
                    IconButton(onClick = { goUp() }) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.transfer_folder_up),
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.width(12.dp))
                }
                Text(
                    text = if (showStorages) stringResource(R.string.transfer_choose_storage)
                    else locationLabel(root, dir),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Folders (or storages)
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when {
                    showStorages -> LazyColumn(modifier = Modifier.fillMaxSize()) {
                        items(roots, key = { it.path }) { storage ->
                            FolderRow(
                                icon = if (storage.isPrimary) Icons.Outlined.PhoneAndroid else Icons.Outlined.SdStorage,
                                name = storageName(storage),
                                onClick = {
                                    currentDir = storage.path
                                    showStorages = false
                                }
                            )
                        }
                    }
                    folders == null -> CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                    folders.orEmpty().isEmpty() -> Text(
                        text = stringResource(R.string.transfer_no_folders),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.Center)
                    )
                    else -> LazyColumn(modifier = Modifier.fillMaxSize()) {
                        items(folders.orEmpty(), key = { it.absolutePath }) { folder ->
                            FolderRow(
                                icon = Icons.Outlined.Folder,
                                name = folder.name,
                                onClick = { currentDir = folder.absolutePath }
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            if (!showStorages && (alreadyHere || !canWrite)) {
                Text(
                    text = stringResource(if (alreadyHere) R.string.transfer_already_here else R.string.transfer_not_writable),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp)
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = { showNewFolder = true },
                    enabled = !showStorages && canWrite
                ) {
                    Icon(Icons.Outlined.CreateNewFolder, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.transfer_new_folder), maxLines = 1)
                }
                Button(
                    onClick = { onConfirm(dir.absolutePath) },
                    enabled = !showStorages && canWrite && !alreadyHere,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = stringResource(
                            if (mode == TransferMode.COPY) R.string.transfer_copy_here else R.string.transfer_move_here
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }

    if (showNewFolder) {
        NewFolderDialog(
            parent = dir,
            onCreated = { created ->
                showNewFolder = false
                reloadKey++
                currentDir = created.absolutePath
            },
            onDismiss = { showNewFolder = false }
        )
    }
}

@Composable
private fun storageName(storage: StorageRoot): String = stringResource(
    if (storage.isPrimary) R.string.transfer_internal_storage else R.string.transfer_external_storage
)

/** "Internal storage › Documents › Work" */
@Composable
private fun locationLabel(root: StorageRoot, dir: File): String {
    val relative = dir.absolutePath.removePrefix(root.path).trim('/')
    val segments = listOf(storageName(root)) + relative.split('/').filter { it.isNotEmpty() }
    return segments.joinToString(" › ")
}

@Composable
private fun FolderRow(icon: ImageVector, name: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(24.dp)
        )
        Spacer(modifier = Modifier.width(16.dp))
        Text(
            text = name,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun NewFolderDialog(parent: File, onCreated: (File) -> Unit, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    var name by rememberSaveable { mutableStateOf("") }
    var touched by remember { mutableStateOf(false) }
    var createFailed by remember { mutableStateOf(false) }
    val error = FolderBrowser.validateFolderName(parent, name)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.transfer_new_folder)) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = {
                    name = it
                    touched = true
                    createFailed = false
                },
                label = { Text(stringResource(R.string.transfer_folder_name)) },
                singleLine = true,
                isError = (touched && error != null) || createFailed,
                supportingText = {
                    val message = when {
                        createFailed -> R.string.transfer_folder_create_failed
                        !touched -> null
                        error == FolderNameError.EMPTY -> R.string.transfer_folder_name_empty
                        error == FolderNameError.INVALID -> R.string.transfer_folder_name_invalid
                        error == FolderNameError.EXISTS -> R.string.transfer_folder_name_exists
                        else -> null
                    }
                    if (message != null) Text(stringResource(message))
                },
                shape = RoundedCornerShape(12.dp)
            )
        },
        confirmButton = {
            TextButton(
                enabled = error == null,
                onClick = {
                    scope.launch {
                        val result = withContext(Dispatchers.IO) { FolderBrowser.createFolder(parent, name) }
                        result.fold(onSuccess = onCreated, onFailure = { createFailed = true })
                    }
                }
            ) { Text(stringResource(R.string.transfer_create)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}

@Composable
private fun ConflictDialog(
    fileName: String,
    othersPending: Int,
    onResolve: (ConflictResolution, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var applyToAll by rememberSaveable { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.transfer_conflict_title)) },
        text = {
            Column {
                Text(
                    text = stringResource(R.string.transfer_conflict_message, fileName),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (othersPending > 0) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .toggleable(value = applyToAll, role = Role.Checkbox, onValueChange = { applyToAll = it }),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(checked = applyToAll, onCheckedChange = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = pluralStringResource(R.plurals.transfer_apply_to_all, othersPending, othersPending),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        },
        // Three choices: stacked so long translations never get cut off.
        confirmButton = {
            Column(horizontalAlignment = Alignment.End) {
                TextButton(onClick = { onResolve(ConflictResolution.KEEP_BOTH, applyToAll) }) {
                    Text(stringResource(R.string.transfer_keep_both))
                }
                TextButton(onClick = { onResolve(ConflictResolution.REPLACE, applyToAll) }) {
                    Text(stringResource(R.string.transfer_replace), color = MaterialTheme.colorScheme.error)
                }
                TextButton(onClick = { onResolve(ConflictResolution.SKIP, applyToAll) }) {
                    Text(stringResource(R.string.transfer_skip))
                }
            }
        }
    )
}

@Composable
private fun ProgressDialog(state: FileTransferController.State.Running) {
    AlertDialog(
        onDismissRequest = {},
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
        confirmButton = {},
        text = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(modifier = Modifier.size(28.dp))
                Spacer(modifier = Modifier.width(20.dp))
                Text(
                    text = stringResource(
                        if (state.mode == TransferMode.COPY) R.string.transfer_copying else R.string.transfer_moving,
                        state.done,
                        state.total
                    ),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    )
}
