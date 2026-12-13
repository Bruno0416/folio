package dev.folio.notes.design

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp

@Composable
private fun SheetIcon(icon: ImageVector, destructive: Boolean = false) = SettingsIcon(icon, destructive)

/** Sheet rows share the settings rule: equal horizontal and vertical content padding. */
private val SheetRowPadding = PaddingValues(SettingsGeometry.ContentPadding)

@Composable
internal fun ExpressiveRadioListItem(
    label: String,
    selected: Boolean,
    index: Int,
    count: Int,
    onSelect: () -> Unit,
    icon: ImageVector? = null,
    supporting: String? = null,
    enabled: Boolean = true,
    haptic: AppHaptic = AppHaptic.Selection,
) {
    val haptics = LocalFolioHaptics.current
    SegmentedListItem(
        selected = selected,
        // Choosing the value that is already selected stays silent.
        onClick = {
            if (!selected) haptics.perform(haptic)
            onSelect()
        },
        shapes = ListItemDefaults.segmentedShapes(index, count),
        modifier = Modifier.heightIn(min = 56.dp),
        contentPadding = SheetRowPadding,
        enabled = enabled,
        leadingContent = icon?.let { { SheetIcon(it) } },
        supportingContent = supporting?.let { { Text(it) } },
        trailingContent = { RadioButton(selected, onClick = null, enabled = enabled) },
    ) { Text(label) }
}

@Composable
internal fun ExpressiveSheetAction(
    label: String,
    icon: ImageVector,
    index: Int,
    count: Int,
    onClick: () -> Unit,
    destructive: Boolean = false,
    haptic: AppHaptic? = AppHaptic.Tap,
) {
    val haptics = LocalFolioHaptics.current
    SegmentedListItem(
        onClick = {
            haptic?.let(haptics::perform)
            onClick()
        },
        shapes = ListItemDefaults.segmentedShapes(index, count),
        modifier = Modifier.heightIn(min = 56.dp),
        contentPadding = SheetRowPadding,
        leadingContent = { SheetIcon(icon, destructive) },
    ) {
        Text(label, color = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
    }
}
