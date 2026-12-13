package dev.folio.notes.feature.library

import dev.folio.notes.design.AppIcons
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectableGroup
import dev.folio.notes.design.ExpressiveRadioListItem
import dev.folio.notes.design.ExpressiveSheetAction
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
import dev.folio.notes.design.AppHaptic
import dev.folio.notes.design.FolioAlertDialog
import dev.folio.notes.design.FolioDialogScope
import dev.folio.notes.design.FolioTextField
import dev.folio.notes.design.FolioTextFieldVariant
import dev.folio.notes.design.LocalFolioHaptics
import dev.folio.notes.design.selection
import dev.folio.notes.design.toggle
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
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
    val haptics = LocalFolioHaptics.current
    LibraryActionSheet(onDismiss) { finish ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            val (displayTitle, _) = note.displayTitleAndPreview()
            Text(
                text = displayTitle ?: stringResource(R.string.note_untitled),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
            )

            if (note.isTrashed) {
                ExpressiveSheetAction(stringResource(R.string.action_restore), AppIcons.RestoreFromTrash, 0, 2, { haptics.perform(AppHaptic.Confirm); finish(onRestore) })
                ExpressiveSheetAction(stringResource(R.string.action_delete_permanently), AppIcons.DeleteForever, 1, 2, { finish(onDeletePermanently) }, destructive = true)
            } else {
                if (!note.isArchived) {
                    ExpressiveSheetAction(stringResource(if (note.isPinned) R.string.action_unpin else R.string.action_pin), AppIcons.PushPin, 0, 4, { haptics.toggle(!note.isPinned); finish(onTogglePin) })
                    ExpressiveSheetAction(stringResource(if (note.isFavorite) R.string.action_unfavorite else R.string.action_favorite),
                        if (note.isFavorite) AppIcons.Star else AppIcons.StarOutline, 1, 4, { haptics.toggle(!note.isFavorite); finish(onToggleFavorite) })
                    ExpressiveSheetAction(stringResource(R.string.action_move_folder), AppIcons.DriveFileMove, 2, 4, { finish(onMoveFolder) })
                }
                ExpressiveSheetAction(stringResource(R.string.action_reminder), AppIcons.NotificationsActive,
                    if (note.isArchived) 0 else 3, if (note.isArchived) 1 else 4, { finish(onReminder) })
                Spacer(Modifier.height(6.dp))
                ExpressiveSheetAction(stringResource(R.string.action_lock_note), AppIcons.Lock, 0, 1, { finish(onLockNote) })
                Spacer(Modifier.height(6.dp))
                ExpressiveSheetAction(stringResource(if (note.isArchived) R.string.action_unarchive else R.string.action_archive),
                    if (note.isArchived) AppIcons.Unarchive else AppIcons.Archive, 0, 2, { finish(onToggleArchive) })
                ExpressiveSheetAction(stringResource(R.string.action_move_to_trash), AppIcons.Delete, 1, 2, { finish(onMoveToTrash) }, destructive = true)
            }
        }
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
    val haptics = LocalFolioHaptics.current
    LibraryActionSheet(onDismiss) { finish ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = stringResource(R.string.move_folder_title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
            )
            LazyColumn(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                item(key = "unfiled") {
                    ExpressiveRadioListItem(
                        index = 0, count = folders.size + 1, icon = AppIcons.FolderOff,
                        label = unfiledName,
                        selected = currentFolderId == null,
                        onSelect = { haptics.selection(currentFolderId, null); finish { onSelectFolder(null, unfiledName) } },
                    )
                }
                itemsIndexed(folders, key = { _, item -> item.folder.id }) { index, item ->
                    ExpressiveRadioListItem(
                        index = index + 1, count = folders.size + 1, icon = AppIcons.Folder,
                        label = item.folder.name,
                        selected = currentFolderId == item.folder.id,
                        onSelect = { haptics.selection(currentFolderId, item.folder.id); finish { onSelectFolder(item.folder.id, item.folder.name) } },
                    )
                }
            }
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
    val haptics = LocalFolioHaptics.current
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    var submitting by remember { mutableStateOf(false) }
    // Shared by the confirm button and the keyboard's Done action; one request at a time.
    fun FolioDialogScope.submit() {
        if (submitting) return
        submitting = true
        scope.launch {
            try {
                when (onSubmit(name)) {
                    is FolderActionResult.Success -> dismiss { haptics.perform(AppHaptic.Confirm) }
                    FolderActionResult.EmptyName -> { errorRes = R.string.folder_error_empty; haptics.perform(AppHaptic.Reject) }
                    FolderActionResult.DuplicateName -> { errorRes = R.string.folder_error_duplicate; haptics.perform(AppHaptic.Reject) }
                    FolderActionResult.NotFound -> dismiss()
                }
            } finally {
                submitting = false
            }
        }
    }

    FolioAlertDialog(
        onDismissRequest = onDismiss,
        title = title,
        icon = AppIcons.Folder,
        text = {
            FolioTextField(
                value = name,
                onValueChange = {
                    name = it
                    errorRes = null
                },
                variant = FolioTextFieldVariant.Outlined,
                label = stringResource(R.string.folder_name_label),
                isError = errorRes != null,
                supportingText = errorRes?.let { stringResource(it) },
                onClear = { name = ""; errorRes = null },
                clearContentDescription = stringResource(R.string.cd_clear_text),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { submit() }),
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp).focusRequester(focus),
            )
        },
        confirmButton = {
            TextButton(
                onClick = { submit() },
            ) {
                Text(text = confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = { dismiss() }) {
                Text(text = stringResource(R.string.action_cancel))
            }
        },
    )
}

@Composable
private fun DestructiveConfirmDialog(
    title: String,
    body: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val haptics = LocalFolioHaptics.current
    FolioAlertDialog(
        onDismissRequest = onDismiss,
        title = title,
        text = { Text(body) },
        confirmButton = {
            TextButton(onClick = { dismiss { haptics.perform(AppHaptic.Confirm); onConfirm() } }) {
                Text(text = confirmLabel, color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(onClick = { dismiss() }) { Text(text = stringResource(R.string.action_cancel)) }
        },
    )
}

@Composable
fun DeleteFolderConfirmDialog(
    folder: Folder,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) = DestructiveConfirmDialog(
    title = stringResource(R.string.folder_delete_title, folder.name),
    body = stringResource(R.string.folder_delete_body),
    confirmLabel = stringResource(R.string.action_delete),
    onConfirm = onConfirm,
    onDismiss = onDismiss,
)

@Composable
fun TrashReminderWarningDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) = DestructiveConfirmDialog(
    title = stringResource(R.string.dialog_trash_reminder_title),
    body = stringResource(R.string.dialog_trash_reminder_body),
    confirmLabel = stringResource(R.string.action_move_to_trash),
    onConfirm = onConfirm,
    onDismiss = onDismiss,
)

@Composable
fun PermanentDeleteConfirmDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) = DestructiveConfirmDialog(
    title = stringResource(R.string.dialog_permanent_delete_title),
    body = stringResource(R.string.dialog_permanent_delete_body),
    confirmLabel = stringResource(R.string.action_delete_permanently),
    onConfirm = onConfirm,
    onDismiss = onDismiss,
)
