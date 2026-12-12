package dev.folio.notes.design

import androidx.compose.foundation.background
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
private fun SheetIcon(icon: ImageVector, destructive: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier.size(36.dp).background(
            if (destructive) colors.errorContainer else colors.secondaryContainer,
            RoundedCornerShape(12.dp),
        ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, Modifier.size(20.dp), tint = if (destructive) colors.onErrorContainer else colors.onSecondaryContainer)
    }
}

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
) {
    SegmentedListItem(
        selected = selected,
        onClick = onSelect,
        shapes = ListItemDefaults.segmentedShapes(index, count),
        modifier = Modifier.heightIn(min = 56.dp),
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
) {
    SegmentedListItem(
        onClick = onClick,
        shapes = ListItemDefaults.segmentedShapes(index, count),
        modifier = Modifier.heightIn(min = 56.dp),
        leadingContent = { SheetIcon(icon, destructive) },
    ) {
        Text(label, color = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
    }
}
