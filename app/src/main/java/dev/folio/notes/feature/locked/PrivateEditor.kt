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
import dev.folio.notes.design.AppIcons
import dev.folio.notes.design.FolioMenu
import dev.folio.notes.design.FolioMenuItem
import dev.folio.notes.feature.editor.EditorFormattingToolbar
import dev.folio.notes.feature.editor.MarkdownTextField
import dev.folio.notes.feature.editor.applyMarkdownInput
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
    var title by remember { mutableStateOf(initial.title) }
    var body by remember { mutableStateOf(TextFieldValue(initial.bodyMarkdown)) }
    var layout by remember { mutableStateOf(engine.analyze(initial.bodyMarkdown)) }
    val history = remember { EditorUndoManager(EditorSnapshot(title, body.text, TextSelectionRange(0, 0))) }
    val focus = remember { FocusRequester() }
    var focused by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var publish by remember { mutableStateOf(false) }
    var leaving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    fun update(nextTitle: String, next: TextFieldValue, discrete: Boolean, record: Boolean = true) {
        if (leaving || !vault.unlocked.value) return
        if (nextTitle != title || next.text != body.text) {
            try { writes.stage(id, nextTitle, next.text) } catch (_: Exception) {
                failed = true
                return
            }
        }
        if (next.text != body.text) layout = engine.analyzeEdit(body.text, layout, next.text)
        if (record) {
            val snap = EditorSnapshot(nextTitle, next.text, TextSelectionRange(next.selection.start, next.selection.end))
            if (discrete) history.recordDiscreteChange(snap) else history.recordTyping(snap)
        }
        title = nextTitle
        body = next
    }
    fun restore(snap: EditorSnapshot?) {
        if (snap != null) update(snap.title, TextFieldValue(snap.body, TextRange(snap.bodySelection.start, snap.bodySelection.end)), true, false)
    }
    fun format(edit: MarkdownEditResult) {
        if (body.composition != null) return
        update(title, TextFieldValue(edit.text, TextRange(edit.selection.start, edit.selection.end)), true)
    }
    fun organize(public: Boolean) {
        if (leaving) return
        leaving = true
        scope.launch {
            try {
                writes.flush()
                if (public) vault.moveOut(id) else vault.setTrashed(id, true)
                onClose()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                failed = true
            } finally { leaving = false }
        }
    }
    val selection = TextSelectionRange(body.selection.start, body.selection.end)
    val inline: (MarkdownInlineStyle) -> Unit = { format(engine.toggleInlineStyle(body.text, selection, it)) }
    Column(Modifier.fillMaxSize().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(title, { update(it, body, false) }, Modifier.weight(1f), label = { Text(stringResource(R.string.private_title)) }, singleLine = true)
            Box {
                IconButton(onClick = { menu = true }) { Icon(AppIcons.MoreVert, stringResource(R.string.private_actions)) }
                FolioMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    FolioMenuItem(text = { Text(stringResource(R.string.private_to_public)) }, first = true, onClick = { menu = false; publish = true })
                    FolioMenuItem(text = { Text(stringResource(R.string.private_trash_action)) }, last = true, destructive = true, onClick = { menu = false; organize(false) })
                }
            }
        }
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp)) {
            MarkdownTextField(
                state = body, onValueChange = { proposed ->
                    var discrete = false
                    val next = applyMarkdownInput(body, proposed, engine) { discrete = true }
                    update(title, next, discrete)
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
    if (publish) AlertDialog(
        onDismissRequest = { publish = false },
        title = { Text(stringResource(R.string.private_to_public)) },
        text = { Text(stringResource(R.string.private_publish_explain)) },
        confirmButton = { Button(onClick = { publish = false; organize(true) }) { Text(stringResource(R.string.private_to_public)) } },
        dismissButton = { TextButton(onClick = { publish = false }) { Text(stringResource(R.string.private_cancel)) } },
    )
}
