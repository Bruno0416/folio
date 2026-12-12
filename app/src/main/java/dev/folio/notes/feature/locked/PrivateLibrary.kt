package dev.folio.notes.feature.locked

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.folio.notes.R
import dev.folio.notes.core.contracts.MarkdownEngine
import dev.folio.notes.core.model.AppearanceSettings
import dev.folio.notes.core.model.LibraryLayoutMode
import dev.folio.notes.core.model.Note
import dev.folio.notes.core.model.noteTitleAndExcerpt
import dev.folio.notes.design.AppIcons
import dev.folio.notes.feature.locked.data.VaultRepository
import kotlinx.coroutines.CancellationException

@Composable
internal fun PrivateLibrary(
    vault: VaultRepository,
    writes: PrivateWrites,
    refresh: Int,
    trash: Boolean,
    appearance: AppearanceSettings,
    engine: MarkdownEngine,
    onOpen: (String) -> Unit,
    onNew: () -> Unit,
    onRefresh: () -> Unit,
    act: (suspend () -> Unit) -> Unit,
) {
    var notes by remember { mutableStateOf<List<Note>?>(null) }
    var readFailed by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var search by remember { mutableStateOf(false) }
    LaunchedEffect(refresh) {
        try {
            writes.flush()
            notes = vault.listNotes()
            readFailed = false
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) { readFailed = true }
    }
    val visible = remember(notes, query, trash) {
        notes?.filter { it.isTrashed == trash && (query.isBlank() || it.title.contains(query, true) || it.bodyMarkdown.contains(query, true)) }
    }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            if (search) OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true,
                label = { Text(stringResource(R.string.private_search)) },
                trailingIcon = { IconButton(onClick = { search = false; query = "" }) { Icon(AppIcons.Close, stringResource(R.string.private_cancel)) } })
            else IconButton(onClick = { search = true }) { Icon(AppIcons.Search, stringResource(R.string.private_show_search)) }
            when {
                readFailed -> TextButton(onClick = onRefresh) { Text(stringResource(R.string.private_error)) }
                visible == null -> CircularProgressIndicator()
                visible.isEmpty() -> GateHeading(stringResource(if (query.isNotBlank()) R.string.private_nomatch else if (trash) R.string.private_trash_empty else R.string.private_empty))
                else -> LazyVerticalGrid(
                    columns = if (appearance.layoutMode == LibraryLayoutMode.GRID) GridCells.Adaptive(144.dp) else GridCells.Fixed(1),
                    horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 96.dp),
                ) {
                    items(visible, key = { it.id }) { note ->
                        Card {
                            Column(Modifier.fillMaxWidth().clickable(enabled = !trash) { onOpen(note.id) }.padding(12.dp)) {
                                val (title, preview) = remember(note.title, note.bodyMarkdown) {
                                    val source = note.bodyMarkdown
                                    val start = source.indexOfFirst { !it.isWhitespace() }.let { if (it < 0) source.length else it }
                                    val previewSource = source.substring(start, (start + 1024).coerceAtMost(source.length))
                                    noteTitleAndExcerpt(note.title, engine.extractPreview(previewSource).visibleText)
                                }
                                Text(title ?: stringResource(R.string.private_untitled), maxLines = 2, style = MaterialTheme.typography.titleMedium)
                                if (preview.isNotBlank()) Text(preview, maxLines = 3)
                                if (trash) TextButton(onClick = {
                                    act { vault.setTrashed(note.id, false); onRefresh() }
                                }) { Text(stringResource(R.string.private_trash_restore)) }
                            }
                        }
                    }
                }
            }
        }
        if (!trash) {
            val label = stringResource(R.string.private_new_note)
            ExtendedFloatingActionButton(
                onClick = onNew,
                modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp).semantics { contentDescription = label },
                icon = { Icon(AppIcons.Edit, null) },
                text = { Text(label) },
            )
        }
    }
}
