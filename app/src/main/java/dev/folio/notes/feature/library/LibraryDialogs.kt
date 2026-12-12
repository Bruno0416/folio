package dev.folio.notes.feature.library

import dev.folio.notes.design.AppIcons
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.folio.notes.R
import dev.folio.notes.core.contracts.FolderActionResult
import dev.folio.notes.core.model.Folder
import dev.folio.notes.core.model.FolderWithCount
import dev.folio.notes.core.model.NoteSummary
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LibraryActionSheet(onDismiss: () -> Unit, content: @Composable (finish: (() -> Unit) -> Unit) -> Unit) {
    val state = rememberBottomSheetState(initialValue = SheetValue.Hidden)
    val scope = rememberCoroutineScope()
    var closing by remember { mutableStateOf(false) }
    ModalBottomSheet(sheetState = state, onDismissRequest = onDismiss) {
        content { action ->
            if (!closing) {
                closing = true
                scope.launch {
                    try {
                        state.hide()
                        onDismiss()
                        action()
                    } finally {
                        closing = false
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NoteActionsBottomSheet(
    note: NoteSummary,
    onDismiss: () -> Unit,
    onTogglePin: () -> Unit,
    onToggleFavorite: () -> Unit,
    onMoveFolder: () -> Unit,
    onReminder: () -> Unit,
    onToggleArchive: () -> Unit,
    onMoveToTrash: () -> Unit,
    onRestore: () -> Unit,
    onDeletePermanently: () -> Unit,
    onLockNote: () -> Unit,
) {
    LibraryActionSheet(onDismiss) { finish ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 24.dp),
        ) {
            val (displayTitle, _) = note.displayTitleAndPreview()
            Text(
                text = displayTitle ?: stringResource(R.string.note_untitled),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            )

            if (!note.isTrashed) {
                SheetActionItem(
                    icon = AppIcons.Lock,
                    label = stringResource(R.string.action_lock_note),
                    onClick = { finish(onLockNote) },
                )
            }
            if (note.isTrashed) {
                SheetActionItem(
                    icon = AppIcons.RestoreFromTrash,
                    label = stringResource(R.string.action_restore),
                    onClick = { finish(onRestore) },
                )
                SheetActionItem(
                    icon = AppIcons.DeleteForever,
                    label = stringResource(R.string.action_delete_permanently),
                    isDestructive = true,
                    onClick = { finish(onDeletePermanently) },
                )
            } else if (note.isArchived) {
                SheetActionItem(
                    icon = AppIcons.Unarchive,
                    label = stringResource(R.string.action_unarchive),
                    onClick = { finish(onToggleArchive) },
                )
                SheetActionItem(
                    icon = AppIcons.NotificationsActive,
                    label = stringResource(R.string.action_reminder),
                    onClick = { finish(onReminder) },
                )
                SheetActionItem(
                    icon = AppIcons.Delete,
                    label = stringResource(R.string.action_move_to_trash),
                    isDestructive = true,
                    onClick = { finish(onMoveToTrash) },
                )
            } else {
                SheetActionItem(
                    icon = AppIcons.PushPin,
                    label = if (note.isPinned) {
                        stringResource(R.string.action_unpin)
                    } else {
                        stringResource(R.string.action_pin)
                    },
                    onClick = { finish(onTogglePin) },
                )
                SheetActionItem(
                    icon = if (note.isFavorite) AppIcons.Star else AppIcons.StarOutline,
                    label = if (note.isFavorite) {
                        stringResource(R.string.action_unfavorite)
                    } else {
                        stringResource(R.string.action_favorite)
                    },
                    onClick = { finish(onToggleFavorite) },
                )
                SheetActionItem(
                    icon = AppIcons.DriveFileMove,
                    label = stringResource(R.string.action_move_folder),
                    onClick = { finish(onMoveFolder) },
                )
                SheetActionItem(
                    icon = AppIcons.NotificationsActive,
                    label = stringResource(R.string.action_reminder),
                    onClick = { finish(onReminder) },
                )
                SheetActionItem(
                    icon = AppIcons.Archive,
                    label = stringResource(R.string.action_archive),
                    onClick = { finish(onToggleArchive) },
                )
                SheetActionItem(
                    icon = AppIcons.Delete,
                    label = stringResource(R.string.action_move_to_trash),
                    isDestructive = true,
                    onClick = { finish(onMoveToTrash) },
                )
            }
        }
    }
}

@Composable
private fun SheetActionItem(
    icon: ImageVector,
    label: String,
    isDestructive: Boolean = false,
    onClick: () -> Unit,
) {
    val contentColor = if (isDestructive) {
        MaterialTheme.colorScheme.error
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(22.dp),
        )
        Spacer(modifier = Modifier.width(16.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = contentColor,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoveToFolderSheet(
    currentFolderId: String?,
    folders: List<FolderWithCount>,
    onSelectFolder: (folderId: String?, folderDisplayName: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val unfiledName = stringResource(R.string.scope_unfiled)
    LibraryActionSheet(onDismiss) { finish ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 24.dp),
        ) {
            Text(
                text = stringResource(R.string.move_folder_title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            )
            LazyColumn {
                item(key = "unfiled") {
                    FolderPickRow(
                        icon = AppIcons.FolderOff,
                        label = unfiledName,
                        selected = currentFolderId == null,
                        onClick = { finish { onSelectFolder(null, unfiledName) } },
                    )
                }
                items(folders, key = { it.folder.id }) { item ->
                    FolderPickRow(
                        icon = AppIcons.Folder,
                        label = item.folder.name,
                        selected = currentFolderId == item.folder.id,
                        onClick = { finish { onSelectFolder(item.folder.id, item.folder.name) } },
                    )
                }
            }
        }
    }
}

@Composable
private fun FolderPickRow(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.width(16.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        if (selected) {
            Icon(
                imageVector = AppIcons.Check,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
fun FolderNameDialog(
    title: String,
    confirmLabel: String,
    initialName: String = "",
    onSubmit: suspend (String) -> FolderActionResult,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf(initialName) }
    var errorRes by remember { mutableStateOf<Int?>(null) }
    val scope = rememberCoroutineScope()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        errorRes = null
                    },
                    label = { Text(text = stringResource(R.string.folder_name_label)) },
                    singleLine = true,
                    isError = errorRes != null,
                    supportingText = errorRes?.let { res ->
                        { Text(text = stringResource(res)) }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    scope.launch {
                        when (onSubmit(name)) {
                            is FolderActionResult.Success -> onDismiss()
                            FolderActionResult.EmptyName -> errorRes = R.string.folder_error_empty
                            FolderActionResult.DuplicateName -> errorRes = R.string.folder_error_duplicate
                            FolderActionResult.NotFound -> onDismiss()
                        }
                    }
                },
            ) {
                Text(text = confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.action_cancel))
            }
        },
    )
}

@Composable
fun DeleteFolderConfirmDialog(
    folder: Folder,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.folder_delete_title, folder.name)) },
        text = { Text(text = stringResource(R.string.folder_delete_body)) },
        confirmButton = {
            TextButton(onClick = {
                onConfirm()
                onDismiss()
            }) {
                Text(
                    text = stringResource(R.string.action_delete),
                    color = MaterialTheme.colorScheme.error,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.action_cancel))
            }
        },
    )
}

@Composable
fun TrashReminderWarningDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.dialog_trash_reminder_title)) },
        text = { Text(text = stringResource(R.string.dialog_trash_reminder_body)) },
        confirmButton = {
            TextButton(onClick = {
                onConfirm()
                onDismiss()
            }) {
                Text(
                    text = stringResource(R.string.action_move_to_trash),
                    color = MaterialTheme.colorScheme.error,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.action_cancel))
            }
        },
    )
}

@Composable
fun PermanentDeleteConfirmDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.dialog_permanent_delete_title)) },
        text = { Text(text = stringResource(R.string.dialog_permanent_delete_body)) },
        confirmButton = {
            TextButton(onClick = {
                onConfirm()
                onDismiss()
            }) {
                Text(
                    text = stringResource(R.string.action_delete_permanently),
                    color = MaterialTheme.colorScheme.error,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.action_cancel))
            }
        },
    )
}
