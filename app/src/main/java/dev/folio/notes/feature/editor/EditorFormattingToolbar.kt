package dev.folio.notes.feature.editor

import dev.folio.notes.design.AppHaptic
import dev.folio.notes.design.LocalFolioHaptics
import dev.folio.notes.design.rememberFolioMotion
import dev.folio.notes.design.toggle
import dev.folio.notes.design.withFeedback
import androidx.compose.animation.animateColorAsState
import io.github.bruno0416.motion.MotionPreset
import dev.folio.notes.design.AppIcons
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import dev.folio.notes.design.FolioMenu
import dev.folio.notes.design.FolioMenuItem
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
    // One haptic per explicit formatting action, however many lines the action transforms. Menu
    // items that call these pass `haptic = null` so the menu does not add a second event.
    val haptics = LocalFolioHaptics.current
    val inline: (MarkdownInlineStyle) -> Unit = { style ->
        val active = when (style) {
            MarkdownInlineStyle.BOLD -> activeFormatting.isBold
            MarkdownInlineStyle.ITALIC -> activeFormatting.isItalic
            MarkdownInlineStyle.STRIKETHROUGH -> activeFormatting.isStrikethrough
            MarkdownInlineStyle.INLINE_CODE -> activeFormatting.isInlineCode
        }
        haptics.toggle(!active)
        onToggleInlineStyle(style)
    }
    // Choosing a heading or block type from a menu is a selection.
    // Choosing Paragraph on a paragraph changes nothing, so it stays silent.
    val block: (MarkdownBlockType) -> Unit = { type ->
        val unchanged = type == MarkdownBlockType.PARAGRAPH && activeFormatting.blockType == MarkdownBlockType.PARAGRAPH
        if (!unchanged) haptics.perform(AppHaptic.Selection)
        onSetBlockType(type)
    }
    // The checklist button converts every selected line at once and toggles back when already on.
    val checklist: () -> Unit = {
        val current = activeFormatting.blockType
        val isOn = current == MarkdownBlockType.CHECKLIST_UNCHECKED || current == MarkdownBlockType.CHECKLIST_CHECKED
        haptics.toggle(!isOn)
        onSetBlockType(MarkdownBlockType.CHECKLIST_UNCHECKED)
    }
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
                icon = AppIcons.Title,
                contentDescription = stringResource(R.string.editor_format_block),
                isActive = isHeadingOrBlockActive,
                onClick = haptics.withFeedback(AppHaptic.Tap) { showBlockMenu = true },
                testTag = EDITOR_TOOLBAR_BLOCK_TAG,
            )
            FolioMenu(
                expanded = showBlockMenu,
                onDismissRequest = { showBlockMenu = false },
            ) {
                FolioMenuItem(
                    first = true,
                    text = { Text(stringResource(R.string.editor_format_paragraph)) },
                    selected = activeFormatting.blockType == MarkdownBlockType.PARAGRAPH,
                    haptic = null,
                    onClick = {
                        showBlockMenu = false
                        block(MarkdownBlockType.PARAGRAPH)
                    },
                )
                FolioMenuItem(
                    text = { Text(stringResource(R.string.editor_format_heading_1)) },
                    selected = activeFormatting.blockType == MarkdownBlockType.HEADING_1,
                    haptic = null,
                    onClick = {
                        showBlockMenu = false
                        block(MarkdownBlockType.HEADING_1)
                    },
                )
                FolioMenuItem(
                    text = { Text(stringResource(R.string.editor_format_heading_2)) },
                    selected = activeFormatting.blockType == MarkdownBlockType.HEADING_2,
                    haptic = null,
                    onClick = {
                        showBlockMenu = false
                        block(MarkdownBlockType.HEADING_2)
                    },
                )
                FolioMenuItem(
                    text = { Text(stringResource(R.string.editor_format_heading_3)) },
                    selected = activeFormatting.blockType == MarkdownBlockType.HEADING_3,
                    haptic = null,
                    onClick = {
                        showBlockMenu = false
                        block(MarkdownBlockType.HEADING_3)
                    },
                )
                FolioMenuItem(
                    text = { Text(stringResource(R.string.editor_format_bullet_list)) },
                    selected = activeFormatting.blockType == MarkdownBlockType.BULLET_LIST,
                    haptic = null,
                    onClick = {
                        showBlockMenu = false
                        block(MarkdownBlockType.BULLET_LIST)
                    },
                )
                FolioMenuItem(
                    text = { Text(stringResource(R.string.editor_format_ordered_list)) },
                    selected = activeFormatting.blockType == MarkdownBlockType.ORDERED_LIST,
                    haptic = null,
                    onClick = {
                        showBlockMenu = false
                        block(MarkdownBlockType.ORDERED_LIST)
                    },
                )
                FolioMenuItem(
                    last = true,
                    text = { Text(stringResource(R.string.editor_format_quote)) },
                    selected = activeFormatting.blockType == MarkdownBlockType.QUOTE,
                    haptic = null,
                    onClick = {
                        showBlockMenu = false
                        block(MarkdownBlockType.QUOTE)
                    },
                )
            }
        }

        // 2. Bold
        ToolbarFormatButton(
            icon = AppIcons.FormatBold,
            contentDescription = stringResource(R.string.editor_format_bold),
            isActive = activeFormatting.isBold,
            onClick = { inline(MarkdownInlineStyle.BOLD) },
            testTag = EDITOR_TOOLBAR_BOLD_TAG,
        )

        // 3. Italic
        ToolbarFormatButton(
            icon = AppIcons.FormatItalic,
            contentDescription = stringResource(R.string.editor_format_italic),
            isActive = activeFormatting.isItalic,
            onClick = { inline(MarkdownInlineStyle.ITALIC) },
            testTag = EDITOR_TOOLBAR_ITALIC_TAG,
        )

        // 4. Checklist
        ToolbarFormatButton(
            icon = AppIcons.CheckBox,
            contentDescription = stringResource(R.string.editor_format_checklist),
            isActive = isChecklistActive,
            onClick = checklist,
            testTag = EDITOR_TOOLBAR_CHECKLIST_TAG,
        )

        // 5. Undo
        ToolbarFormatButton(
            icon = AppIcons.Undo,
            contentDescription = stringResource(R.string.editor_format_undo),
            isActive = false,
            enabled = canUndo,
            onClick = haptics.withFeedback(AppHaptic.Tap, onUndo),
            testTag = EDITOR_TOOLBAR_UNDO_TAG,
        )

        // 6. More menu (H1/H2/H3, Bullet, Ordered, Quote, Strikethrough, Inline Code, Redo)
        Box {
            ToolbarFormatButton(
                icon = AppIcons.MoreHoriz,
                contentDescription = stringResource(R.string.editor_format_more),
                isActive = activeFormatting.isStrikethrough || activeFormatting.isInlineCode,
                onClick = haptics.withFeedback(AppHaptic.Tap) { showMoreMenu = true },
                testTag = EDITOR_TOOLBAR_MORE_TAG,
            )
            FolioMenu(
                expanded = showMoreMenu,
                onDismissRequest = { showMoreMenu = false },
            ) {
                FolioMenuItem(
                    first = true,
                    text = { Text(stringResource(R.string.editor_format_heading_1)) },
                    leadingIcon = { Icon(AppIcons.Title, contentDescription = null) },
                    selected = activeFormatting.blockType == MarkdownBlockType.HEADING_1,
                    haptic = null,
                    onClick = {
                        showMoreMenu = false
                        block(MarkdownBlockType.HEADING_1)
                    },
                )
                FolioMenuItem(
                    text = { Text(stringResource(R.string.editor_format_heading_2)) },
                    leadingIcon = { Icon(AppIcons.Title, contentDescription = null) },
                    selected = activeFormatting.blockType == MarkdownBlockType.HEADING_2,
                    haptic = null,
                    onClick = {
                        showMoreMenu = false
                        block(MarkdownBlockType.HEADING_2)
                    },
                )
                FolioMenuItem(
                    text = { Text(stringResource(R.string.editor_format_heading_3)) },
                    leadingIcon = { Icon(AppIcons.Title, contentDescription = null) },
                    selected = activeFormatting.blockType == MarkdownBlockType.HEADING_3,
                    haptic = null,
                    onClick = {
                        showMoreMenu = false
                        block(MarkdownBlockType.HEADING_3)
                    },
                )
                FolioMenuItem(
                    text = { Text(stringResource(R.string.editor_format_bullet_list)) },
                    leadingIcon = { Icon(AppIcons.FormatListBulleted, contentDescription = null) },
                    selected = activeFormatting.blockType == MarkdownBlockType.BULLET_LIST,
                    haptic = null,
                    onClick = {
                        showMoreMenu = false
                        block(MarkdownBlockType.BULLET_LIST)
                    },
                )
                FolioMenuItem(
                    text = { Text(stringResource(R.string.editor_format_ordered_list)) },
                    leadingIcon = { Icon(AppIcons.FormatListNumbered, contentDescription = null) },
                    selected = activeFormatting.blockType == MarkdownBlockType.ORDERED_LIST,
                    haptic = null,
                    onClick = {
                        showMoreMenu = false
                        block(MarkdownBlockType.ORDERED_LIST)
                    },
                )
                FolioMenuItem(
                    text = { Text(stringResource(R.string.editor_format_quote)) },
                    leadingIcon = { Icon(AppIcons.FormatQuote, contentDescription = null) },
                    selected = activeFormatting.blockType == MarkdownBlockType.QUOTE,
                    haptic = null,
                    onClick = {
                        showMoreMenu = false
                        block(MarkdownBlockType.QUOTE)
                    },
                )
                FolioMenuItem(
                    text = { Text(stringResource(R.string.editor_format_strikethrough)) },
                    leadingIcon = { Icon(AppIcons.FormatStrikethrough, contentDescription = null) },
                    selected = activeFormatting.isStrikethrough,
                    haptic = null,
                    onClick = {
                        showMoreMenu = false
                        inline(MarkdownInlineStyle.STRIKETHROUGH)
                    },
                )
                FolioMenuItem(
                    text = { Text(stringResource(R.string.editor_format_inline_code)) },
                    leadingIcon = { Icon(AppIcons.Code, contentDescription = null) },
                    selected = activeFormatting.isInlineCode,
                    haptic = null,
                    onClick = {
                        showMoreMenu = false
                        inline(MarkdownInlineStyle.INLINE_CODE)
                    },
                )
                FolioMenuItem(
                    last = true,
                    text = { Text(stringResource(R.string.editor_format_redo)) },
                    leadingIcon = { Icon(AppIcons.Redo, contentDescription = null) },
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
    // Reduced motion: the active colours land at once.
    val motion = rememberFolioMotion(MotionPreset.Snappy)
    val containerColor by animateColorAsState(
        if (isActive) colorScheme.secondaryContainer else colorScheme.secondaryContainer.copy(alpha = 0f), motion.effects(), label = "Format container",
    )
    val contentColor by animateColorAsState(
        if (isActive) colorScheme.onSecondaryContainer else colorScheme.onSurfaceVariant, motion.effects(), label = "Format content",
    )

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

const val EDITOR_TOOLBAR_TAG = "editor_formatting_toolbar"
const val EDITOR_TOOLBAR_BLOCK_TAG = "editor_toolbar_block"
const val EDITOR_TOOLBAR_BOLD_TAG = "editor_toolbar_bold"
const val EDITOR_TOOLBAR_ITALIC_TAG = "editor_toolbar_italic"
const val EDITOR_TOOLBAR_CHECKLIST_TAG = "editor_toolbar_checklist"
const val EDITOR_TOOLBAR_UNDO_TAG = "editor_toolbar_undo"
const val EDITOR_TOOLBAR_MORE_TAG = "editor_toolbar_more"
