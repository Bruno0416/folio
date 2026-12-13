package dev.folio.notes.design

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.folio.notes.R

/** Presentation of a note card shared by the public and private libraries. */
internal data class NoteCardContent(
    val title: String?,
    val preview: String,
    val pinned: Boolean,
    val favorite: Boolean,
)

/**
 * Note card used in grid and list layouts.
 *
 * With pin or favorite indicators, they share the first row with the overflow action, and the title
 * and preview use the full card width below. Without indicators, the overflow action sits beside the
 * title only, and the preview still uses the full width. The ripple follows the card's corners.
 */
@Composable
internal fun NoteCard(
    content: NoteCardContent,
    list: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenActions: (() -> Unit)? = null,
    enabled: Boolean = true,
    emphasized: Boolean = content.pinned,
    footer: (@Composable ColumnScope.() -> Unit)? = null,
) {
    val spacing = LocalFolioSpacing.current
    val shape = RoundedCornerShape(spacing.cardRadius)
    val colors = MaterialTheme.colorScheme
    val hasStatus = content.pinned || content.favorite
    val actionsLabel = stringResource(R.string.cd_note_actions)
    val haptics = LocalFolioHaptics.current
    Surface(
        color = if (emphasized) colors.surfaceContainerHigh else colors.surfaceContainer,
        shape = shape,
        modifier = modifier
            .fillMaxWidth()
            .shapedClickable(
                shape = shape,
                enabled = enabled,
                onLongClickLabel = if (onOpenActions != null) actionsLabel else null,
                // Long press keeps Compose's own long-press haptic, gated by Folio's preference.
                onLongClick = onOpenActions,
                onClick = haptics.withFeedback(AppHaptic.Tap, onClick),
            ),
    ) {
        // The overflow button brings its own 48 dp target; the end padding keeps its icon optically
        // aligned with the start padding instead of doubling the inset.
        val endPadding = if (onOpenActions != null) 4.dp else spacing.cardPaddingHorizontal
        val vertical = if (list) spacing.listRowPaddingVertical else spacing.cardPaddingVertical
        Column(
            modifier = Modifier.padding(
                start = spacing.cardPaddingHorizontal,
                end = endPadding,
                top = if (onOpenActions != null) vertical - 4.dp else vertical,
                bottom = vertical,
            ),
            verticalArrangement = Arrangement.spacedBy(if (list) 4.dp else 6.dp),
        ) {
            val contentEnd = Modifier.padding(end = spacing.cardPaddingHorizontal - endPadding)
            if (hasStatus && onOpenActions != null) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    NoteStatusIcons(content.pinned, content.favorite)
                    Spacer(Modifier.weight(1f))
                    NoteOverflowButton(onOpenActions, actionsLabel)
                }
                NoteTitle(content.title, list, contentEnd)
            } else if (onOpenActions != null) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                    NoteTitle(content.title, list, Modifier.weight(1f).padding(top = 9.dp))
                    NoteOverflowButton(onOpenActions, actionsLabel)
                }
            } else {
                if (hasStatus) NoteStatusIcons(content.pinned, content.favorite)
                NoteTitle(content.title, list, contentEnd)
            }
            if (content.preview.isNotBlank()) {
                Text(
                    text = content.preview,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                    maxLines = if (list) 2 else 4,
                    overflow = TextOverflow.Ellipsis,
                    modifier = contentEnd,
                )
            }
            if (footer != null) {
                Column(contentEnd.padding(top = 2.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) { footer() }
            }
        }
    }
}

@Composable
private fun NoteTitle(title: String?, list: Boolean, modifier: Modifier) {
    Text(
        text = title ?: stringResource(R.string.note_untitled),
        style = MaterialTheme.typography.titleMedium,
        color = if (title != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = if (list) 1 else 2,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

@Composable
private fun NoteOverflowButton(onClick: () -> Unit, label: String) {
    val haptics = LocalFolioHaptics.current
    // The button consumes the press, so the card's own Tap never plays as well.
    IconButton(onClick = haptics.withFeedback(AppHaptic.Tap, onClick), modifier = Modifier.size(40.dp)) {
        Icon(
            imageVector = AppIcons.MoreVert,
            contentDescription = label,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
internal fun NoteStatusIcons(pinned: Boolean, favorite: Boolean, tint: Color = MaterialTheme.colorScheme.primary) {
    if (!pinned && !favorite) return
    Row(
        modifier = Modifier.heightIn(min = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (pinned) {
            Icon(AppIcons.PushPin, stringResource(R.string.cd_note_pinned), Modifier.size(16.dp), tint = tint)
        }
        if (favorite) {
            Icon(AppIcons.Star, stringResource(R.string.cd_note_favorite), Modifier.size(16.dp), tint = tint)
        }
    }
}
