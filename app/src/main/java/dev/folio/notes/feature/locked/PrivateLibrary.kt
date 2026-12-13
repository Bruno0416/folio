package dev.folio.notes.feature.locked

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.folio.notes.R
import dev.folio.notes.core.contracts.MarkdownEngine
import dev.folio.notes.core.model.AppearanceSettings
import dev.folio.notes.core.model.LibraryLayoutMode
import dev.folio.notes.core.model.Note
import dev.folio.notes.core.model.noteTitleAndExcerpt
import dev.folio.notes.design.AppHaptic
import dev.folio.notes.design.AppIcons
import dev.folio.notes.design.FolioEmptyState
import dev.folio.notes.design.FolioLoadingState
import dev.folio.notes.design.LocalFolioHaptics
import dev.folio.notes.design.LocalFolioSpacing
import dev.folio.notes.design.NoteCard
import dev.folio.notes.design.NoteCardContent
import dev.folio.notes.design.rememberFolioMotion
import dev.folio.notes.design.withFeedback
import dev.folio.notes.feature.locked.data.VaultRepository
import io.github.bruno0416.motion.MotionPreset
import kotlinx.coroutines.CancellationException

private sealed interface PrivateContent {
    data object Loading : PrivateContent
    data object Failed : PrivateContent
    data object Empty : PrivateContent
    data object NoMatch : PrivateContent
    data object Notes : PrivateContent
}

/**
 * Private library. The query is owned by the caller, held only in memory and cleared on lock.
 * Decrypted notes live only in this composition's state.
 */
@Composable
internal fun PrivateLibrary(
    vault: VaultRepository,
    writes: PrivateWrites,
    refresh: Int,
    trash: Boolean,
    query: String,
    appearance: AppearanceSettings,
    engine: MarkdownEngine,
    onOpen: (String) -> Unit,
    onNew: () -> Unit,
    onRefresh: () -> Unit,
    act: (suspend () -> Unit) -> Unit,
) {
    var notes by remember { mutableStateOf<List<Note>?>(null) }
    var readFailed by remember { mutableStateOf(false) }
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
    val state = when {
        readFailed -> PrivateContent.Failed
        visible == null -> PrivateContent.Loading
        visible.isNotEmpty() -> PrivateContent.Notes
        query.isNotBlank() -> PrivateContent.NoMatch
        else -> PrivateContent.Empty
    }
    val motion = rememberFolioMotion(MotionPreset.Smooth)
    val haptics = LocalFolioHaptics.current
    Box(Modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = state,
            transitionSpec = {
                motion.content {
                    (fadeIn(motion.effects()) + scaleIn(motion.spatial(), initialScale = 0.96f))
                        .togetherWith(fadeOut(motion.effects()))
                }
            },
            label = "Private library content",
        ) { content ->
            when (content) {
                PrivateContent.Loading -> FolioLoadingState(Modifier.fillMaxSize())
                PrivateContent.Failed -> FolioEmptyState(
                    icon = AppIcons.Warning,
                    title = stringResource(R.string.private_error),
                    subtitle = null,
                    actionLabel = stringResource(R.string.private_retry),
                    onAction = onRefresh,
                    modifier = Modifier.fillMaxSize(),
                )
                PrivateContent.Empty -> FolioEmptyState(
                    icon = if (trash) AppIcons.Delete else AppIcons.Lock,
                    title = stringResource(if (trash) R.string.private_trash_empty else R.string.private_empty_title),
                    subtitle = stringResource(if (trash) R.string.private_trash_empty_detail else R.string.private_empty_detail),
                    modifier = Modifier.fillMaxSize(),
                )
                PrivateContent.NoMatch -> FolioEmptyState(
                    icon = AppIcons.Search,
                    title = stringResource(R.string.private_nomatch),
                    subtitle = stringResource(R.string.private_nomatch_detail, query),
                    modifier = Modifier.fillMaxSize(),
                )
                PrivateContent.Notes -> PrivateNoteGrid(
                    notes = visible.orEmpty(),
                    trash = trash,
                    appearance = appearance,
                    engine = engine,
                    onOpen = onOpen,
                    onRestore = { id ->
                        act {
                            vault.setTrashed(id, false)
                            haptics.perform(AppHaptic.Confirm)
                            onRefresh()
                        }
                    },
                )
            }
        }
        if (!trash) {
            val label = stringResource(R.string.private_new_note)
            ExtendedFloatingActionButton(
                onClick = haptics.withFeedback(AppHaptic.Tap, onNew),
                modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp).semantics { contentDescription = label },
                icon = { Icon(AppIcons.Edit, null) },
                text = { Text(label) },
            )
        }
    }
}

@Composable
private fun PrivateNoteGrid(
    notes: List<Note>,
    trash: Boolean,
    appearance: AppearanceSettings,
    engine: MarkdownEngine,
    onOpen: (String) -> Unit,
    onRestore: (String) -> Unit,
) {
    val spacing = LocalFolioSpacing.current
    // Expressive keeps the default item animation; reduced modes place, add and remove items at once.
    val reduced = rememberFolioMotion().reduced
    val list = appearance.layoutMode == LibraryLayoutMode.LIST
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // Same column rule as the public library.
        val fontScale = LocalDensity.current.fontScale
        val available = (maxWidth - spacing.screenMargin * 2).coerceAtLeast(152.dp)
        val columns = if (list || fontScale >= 1.6f) 1 else ((available + spacing.noteItemGap) / (152.dp + spacing.noteItemGap)).toInt().coerceAtLeast(1)
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            horizontalArrangement = Arrangement.spacedBy(spacing.noteItemGap),
            verticalArrangement = Arrangement.spacedBy(spacing.noteItemGap),
            contentPadding = PaddingValues(start = spacing.screenMargin, end = spacing.screenMargin, top = 8.dp, bottom = 96.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            items(notes, key = { it.id }) { note ->
                val content = remember(note.title, note.bodyMarkdown, list) {
                    val source = note.bodyMarkdown
                    val start = source.indexOfFirst { !it.isWhitespace() }.let { if (it < 0) source.length else it }
                    val previewSource = source.substring(start, (start + 1024).coerceAtMost(source.length))
                    val (title, preview) = noteTitleAndExcerpt(note.title, engine.extractPreview(previewSource).visibleText)
                    val body = if (list) preview.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.joinToString(" · ") else preview
                    NoteCardContent(title, body, pinned = false, favorite = false)
                }
                NoteCard(
                    content = content,
                    list = list,
                    enabled = !trash,
                    onClick = { onOpen(note.id) },
                    modifier = if (reduced) Modifier.animateItem(null, null, null) else Modifier.animateItem(),
                    footer = if (trash) {
                        { TextButton(onClick = { onRestore(note.id) }) { Text(stringResource(R.string.private_trash_restore)) } }
                    } else null,
                )
            }
        }
    }
}
