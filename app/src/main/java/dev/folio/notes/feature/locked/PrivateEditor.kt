package dev.folio.notes.feature.locked

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import dev.folio.notes.R
import dev.folio.notes.core.contracts.MarkdownEngine
import dev.folio.notes.core.model.*
import dev.folio.notes.design.AppHaptic
import dev.folio.notes.design.AppIcons
import dev.folio.notes.design.LocalFolioHaptics
import dev.folio.notes.design.FolioAlertDialog
import dev.folio.notes.feature.editor.EditorFormattingToolbar
import dev.folio.notes.feature.editor.MarkdownTextField
import dev.folio.notes.feature.editor.MarkdownInputSession
import dev.folio.notes.feature.editor.domain.EditorSnapshot
import dev.folio.notes.feature.editor.domain.EditorUndoManager
import dev.folio.notes.feature.locked.data.VaultRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun PrivateEditor(
    vault: VaultRepository,
    writes: PrivateWrites,
    id: String,
    engine: MarkdownEngine,
    appearance: AppearanceSettings,
    actions: PrivateEditorActions,
    onClose: () -> Unit,
) {
    var note by remember { mutableStateOf<Note?>(null) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(id) {
        try {
            writes.flush()
            note = vault.getNote(id)
            if (note == null) failed = true
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) { failed = true }
    }
    if (failed) Text(stringResource(R.string.private_error))
    val initial = note ?: return
    val document = remember(initial) { initial.documentMarkdown }
    var body by remember { mutableStateOf(TextFieldValue(document)) }
    var layout by remember { mutableStateOf(engine.analyze(document)) }
    val history = remember { EditorUndoManager(EditorSnapshot(body.text, TextSelectionRange(0, 0))) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(id) {
        if (document.isEmpty()) focus.requestFocus()
    }
    var focused by remember { mutableStateOf(false) }
    val inputSession = remember { MarkdownInputSession() }
    var publish by remember { mutableStateOf(false) }
    var leaving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val haptics = LocalFolioHaptics.current
    fun update(next: TextFieldValue, discrete: Boolean, record: Boolean = true) {
        if (leaving || !vault.unlocked.value) return
        if (next.text != body.text) {
            try { writes.stage(id, "", next.text) } catch (_: Exception) {
                failed = true
                return
            }
        }
        val previousLineCount = layout.lines.size
        if (next.text != body.text) layout = engine.analyzeEdit(body.text, layout, next.text)
        if (record) {
            val snap = EditorSnapshot(next.text, TextSelectionRange(next.selection.start, next.selection.end))
            if (discrete) history.recordDiscreteChange(snap)
            else history.recordTyping(snap, lineCountChanged = previousLineCount != layout.lines.size)
        }
        body = next
    }
    fun restore(snap: EditorSnapshot?) {
        if (snap != null) update(TextFieldValue(snap.body, TextRange(snap.bodySelection.start, snap.bodySelection.end)), true, false)
    }
    fun format(edit: MarkdownEditResult) {
        if (body.composition != null) return
        update(TextFieldValue(edit.text, TextRange(edit.selection.start, edit.selection.end)), true)
    }
    fun organize(public: Boolean) {
        if (leaving) return
        leaving = true
        scope.launch {
            try {
                writes.flush()
                if (public) vault.moveOut(id) else vault.setTrashed(id, true)
                // Confirm only once the vault reports success; the press itself played a Tap.
                haptics.perform(AppHaptic.Confirm)
                onClose()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                failed = true
            } finally { leaving = false }
        }
    }
    DisposableEffect(actions, id) {
        actions.publish = { publish = true }
        actions.trash = { organize(false) }
        onDispose { actions.publish = null; actions.trash = null }
    }
    val selection = TextSelectionRange(body.selection.start, body.selection.end)
    val inline: (MarkdownInlineStyle) -> Unit = { format(engine.toggleInlineStyle(body.text, selection, it)) }
    Column(Modifier.fillMaxSize().imePadding()) {
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp)) {
            SideEffect { inputSession.onFieldSynced() }
            MarkdownTextField(
                state = body, onValueChange = { proposed ->
                    var discrete = false
                    val next = inputSession.apply(body, proposed, engine) { discrete = true }
                    update(next, discrete)
                },
                documentSource = body.text, documentLayout = layout, markdownEngine = engine,
                editorTextSize = appearance.editorTextSize, isReadOnly = leaving, isFocused = focused,
                focusRequester = focus, onFocusChanged = { focused = it },
                onToggleCheckbox = { format(engine.toggleTaskCheckbox(body.text, it)) },
                onToggleInlineStyle = inline, onUndo = { restore(history.undo()) }, onRedo = { restore(history.redo()) },
                onTextLayoutChanged = { _, _, _ -> },
            )
        }
        EditorFormattingToolbar(
            activeFormatting = engine.activeFormattingAt(body.text, selection, layout),
            canUndo = history.canUndo, canRedo = history.canRedo,
            onSetBlockType = { format(engine.setBlockType(body.text, selection, it)) },
            onToggleInlineStyle = inline, onUndo = { restore(history.undo()) }, onRedo = { restore(history.redo()) },
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
    }
    if (publish) FolioAlertDialog(
        onDismissRequest = { publish = false },
        title = stringResource(R.string.private_to_public),
        icon = AppIcons.LockRegular,
        text = { Text(stringResource(R.string.private_publish_explain)) },
        confirmButton = { Button(onClick = { dismiss(AppHaptic.Tap) { organize(true) } }) { Text(stringResource(R.string.private_to_public)) } },
        dismissButton = { TextButton(onClick = { dismiss(AppHaptic.Tap) }) { Text(stringResource(R.string.private_cancel)) } },
    )
}

/** Note actions shown in the private top app bar while an editor is open. */
@Stable
internal class PrivateEditorActions {
    var publish: (() -> Unit)? by mutableStateOf(null)
    var trash: (() -> Unit)? by mutableStateOf(null)
}
