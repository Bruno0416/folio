package dev.folio.notes.feature.editor

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.FormatBold
import androidx.compose.material.icons.rounded.FormatItalic
import androidx.compose.material.icons.rounded.FormatListNumbered
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.FormatStrikethrough
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Title
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.folio.notes.R
import dev.folio.notes.core.model.ActiveFormattingState
import dev.folio.notes.core.model.MarkdownBlockType
import dev.folio.notes.core.model.MarkdownInlineStyle

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun EditorFormattingToolbar(
    activeFormatting: ActiveFormattingState,
    canUndo: Boolean,
    canRedo: Boolean,
    onSetBlockType: (MarkdownBlockType) -> Unit,
    onToggleInlineStyle: (MarkdownInlineStyle) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showBlockMenu by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }

    val isChecklistActive = activeFormatting.blockType == MarkdownBlockType.CHECKLIST_UNCHECKED ||
        activeFormatting.blockType == MarkdownBlockType.CHECKLIST_CHECKED
    val isHeadingOrBlockActive = activeFormatting.blockType != MarkdownBlockType.PARAGRAPH &&
        !isChecklistActive

    HorizontalFloatingToolbar(
        expanded = true,
        modifier = modifier.testTag(EDITOR_TOOLBAR_TAG),
        colors = FloatingToolbarDefaults.standardFloatingToolbarColors(),
    ) {
        // 1. Block format menu button
        Box {
            ToolbarFormatButton(
                icon = Icons.Rounded.Title,
                contentDescription = stringResource(R.string.editor_format_block),
                isActive = isHeadingOrBlockActive,
                onClick = { showBlockMenu = true },
                testTag = EDITOR_TOOLBAR_BLOCK_TAG,
            )
            DropdownMenu(
                expanded = showBlockMenu,
                onDismissRequest = { showBlockMenu = false },
            ) {
                BlockMenuItem(
                    label = stringResource(R.string.editor_format_paragraph),
                    selected = activeFormatting.blockType == MarkdownBlockType.PARAGRAPH,
                    onClick = {
                        showBlockMenu = false
                        onSetBlockType(MarkdownBlockType.PARAGRAPH)
                    },
                )
                BlockMenuItem(
                    label = stringResource(R.string.editor_format_heading_1),
                    selected = activeFormatting.blockType == MarkdownBlockType.HEADING_1,
                    onClick = {
                        showBlockMenu = false
                        onSetBlockType(MarkdownBlockType.HEADING_1)
                    },
                )
                BlockMenuItem(
                    label = stringResource(R.string.editor_format_heading_2),
                    selected = activeFormatting.blockType == MarkdownBlockType.HEADING_2,
                    onClick = {
                        showBlockMenu = false
                        onSetBlockType(MarkdownBlockType.HEADING_2)
                    },
                )
                BlockMenuItem(
                    label = stringResource(R.string.editor_format_heading_3),
                    selected = activeFormatting.blockType == MarkdownBlockType.HEADING_3,
                    onClick = {
                        showBlockMenu = false
                        onSetBlockType(MarkdownBlockType.HEADING_3)
                    },
                )
                BlockMenuItem(
                    label = stringResource(R.string.editor_format_bullet_list),
                    selected = activeFormatting.blockType == MarkdownBlockType.BULLET_LIST,
                    onClick = {
                        showBlockMenu = false
                        onSetBlockType(MarkdownBlockType.BULLET_LIST)
                    },
                )
                BlockMenuItem(
                    label = stringResource(R.string.editor_format_ordered_list),
                    selected = activeFormatting.blockType == MarkdownBlockType.ORDERED_LIST,
                    onClick = {
                        showBlockMenu = false
                        onSetBlockType(MarkdownBlockType.ORDERED_LIST)
                    },
                )
                BlockMenuItem(
                    label = stringResource(R.string.editor_format_quote),
                    selected = activeFormatting.blockType == MarkdownBlockType.QUOTE,
                    onClick = {
                        showBlockMenu = false
                        onSetBlockType(MarkdownBlockType.QUOTE)
                    },
                )
            }
        }

        // 2. Bold
        ToolbarFormatButton(
            icon = Icons.Rounded.FormatBold,
            contentDescription = stringResource(R.string.editor_format_bold),
            isActive = activeFormatting.isBold,
            onClick = { onToggleInlineStyle(MarkdownInlineStyle.BOLD) },
            testTag = EDITOR_TOOLBAR_BOLD_TAG,
        )

        // 3. Italic
        ToolbarFormatButton(
            icon = Icons.Rounded.FormatItalic,
            contentDescription = stringResource(R.string.editor_format_italic),
            isActive = activeFormatting.isItalic,
            onClick = { onToggleInlineStyle(MarkdownInlineStyle.ITALIC) },
            testTag = EDITOR_TOOLBAR_ITALIC_TAG,
        )

        // 4. Checklist
        ToolbarFormatButton(
            icon = Icons.Rounded.CheckBox,
            contentDescription = stringResource(R.string.editor_format_checklist),
            isActive = isChecklistActive,
            onClick = { onSetBlockType(MarkdownBlockType.CHECKLIST_UNCHECKED) },
            testTag = EDITOR_TOOLBAR_CHECKLIST_TAG,
        )

        // 5. Undo
        ToolbarFormatButton(
            icon = Icons.AutoMirrored.Rounded.Undo,
            contentDescription = stringResource(R.string.editor_format_undo),
            isActive = false,
            enabled = canUndo,
            onClick = onUndo,
            testTag = EDITOR_TOOLBAR_UNDO_TAG,
        )

        // 6. More menu (H1/H2/H3, Bullet, Ordered, Quote, Strikethrough, Inline Code, Redo)
        Box {
            ToolbarFormatButton(
                icon = Icons.Rounded.MoreHoriz,
                contentDescription = stringResource(R.string.editor_format_more),
                isActive = activeFormatting.isStrikethrough || activeFormatting.isInlineCode,
                onClick = { showMoreMenu = true },
                testTag = EDITOR_TOOLBAR_MORE_TAG,
            )
            DropdownMenu(
                expanded = showMoreMenu,
                onDismissRequest = { showMoreMenu = false },
            ) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.editor_format_heading_1)) },
                    leadingIcon = { Icon(Icons.Rounded.Title, contentDescription = null) },
                    trailingIcon = activeCheckIcon(activeFormatting.blockType == MarkdownBlockType.HEADING_1),
                    onClick = {
                        showMoreMenu = false
                        onSetBlockType(MarkdownBlockType.HEADING_1)
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.editor_format_heading_2)) },
                    leadingIcon = { Icon(Icons.Rounded.Title, contentDescription = null) },
                    trailingIcon = activeCheckIcon(activeFormatting.blockType == MarkdownBlockType.HEADING_2),
                    onClick = {
                        showMoreMenu = false
                        onSetBlockType(MarkdownBlockType.HEADING_2)
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.editor_format_heading_3)) },
                    leadingIcon = { Icon(Icons.Rounded.Title, contentDescription = null) },
                    trailingIcon = activeCheckIcon(activeFormatting.blockType == MarkdownBlockType.HEADING_3),
                    onClick = {
                        showMoreMenu = false
                        onSetBlockType(MarkdownBlockType.HEADING_3)
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.editor_format_bullet_list)) },
                    leadingIcon = { Icon(Icons.AutoMirrored.Rounded.FormatListBulleted, contentDescription = null) },
                    trailingIcon = activeCheckIcon(activeFormatting.blockType == MarkdownBlockType.BULLET_LIST),
                    onClick = {
                        showMoreMenu = false
                        onSetBlockType(MarkdownBlockType.BULLET_LIST)
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.editor_format_ordered_list)) },
                    leadingIcon = { Icon(Icons.Rounded.FormatListNumbered, contentDescription = null) },
                    trailingIcon = activeCheckIcon(activeFormatting.blockType == MarkdownBlockType.ORDERED_LIST),
                    onClick = {
                        showMoreMenu = false
                        onSetBlockType(MarkdownBlockType.ORDERED_LIST)
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.editor_format_quote)) },
                    leadingIcon = { Icon(Icons.Rounded.FormatQuote, contentDescription = null) },
                    trailingIcon = activeCheckIcon(activeFormatting.blockType == MarkdownBlockType.QUOTE),
                    onClick = {
                        showMoreMenu = false
                        onSetBlockType(MarkdownBlockType.QUOTE)
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.editor_format_strikethrough)) },
                    leadingIcon = { Icon(Icons.Rounded.FormatStrikethrough, contentDescription = null) },
                    trailingIcon = activeCheckIcon(activeFormatting.isStrikethrough),
                    onClick = {
                        showMoreMenu = false
                        onToggleInlineStyle(MarkdownInlineStyle.STRIKETHROUGH)
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.editor_format_inline_code)) },
                    leadingIcon = { Icon(Icons.Rounded.Code, contentDescription = null) },
                    trailingIcon = activeCheckIcon(activeFormatting.isInlineCode),
                    onClick = {
                        showMoreMenu = false
                        onToggleInlineStyle(MarkdownInlineStyle.INLINE_CODE)
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.editor_format_redo)) },
                    leadingIcon = { Icon(Icons.AutoMirrored.Rounded.Redo, contentDescription = null) },
                    enabled = canRedo,
                    onClick = {
                        showMoreMenu = false
                        onRedo()
                    },
                )
            }
        }
    }
}

@Composable
private fun ToolbarFormatButton(
    icon: ImageVector,
    contentDescription: String,
    isActive: Boolean,
    onClick: () -> Unit,
    testTag: String,
    enabled: Boolean = true,
) {
    val colorScheme = MaterialTheme.colorScheme
    val containerColor = if (isActive) colorScheme.secondaryContainer else Color.Transparent
    val contentColor = if (isActive) colorScheme.onSecondaryContainer else colorScheme.onSurfaceVariant

    IconButton(
        onClick = onClick,
        enabled = enabled,
        colors = IconButtonDefaults.iconButtonColors(
            containerColor = containerColor,
            contentColor = contentColor,
            disabledContentColor = colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
        ),
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .focusProperties { canFocus = false }
            .testTag(testTag),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            modifier = Modifier.size(22.dp),
        )
    }
}

@Composable
private fun BlockMenuItem(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    DropdownMenuItem(
        text = { Text(label) },
        trailingIcon = activeCheckIcon(selected),
        onClick = onClick,
    )
}

private fun activeCheckIcon(selected: Boolean): (@Composable () -> Unit)? = if (selected) {
    { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
} else {
    null
}

const val EDITOR_TOOLBAR_TAG = "editor_formatting_toolbar"
const val EDITOR_TOOLBAR_BLOCK_TAG = "editor_toolbar_block"
const val EDITOR_TOOLBAR_BOLD_TAG = "editor_toolbar_bold"
const val EDITOR_TOOLBAR_ITALIC_TAG = "editor_toolbar_italic"
const val EDITOR_TOOLBAR_CHECKLIST_TAG = "editor_toolbar_checklist"
const val EDITOR_TOOLBAR_UNDO_TAG = "editor_toolbar_undo"
const val EDITOR_TOOLBAR_MORE_TAG = "editor_toolbar_more"
