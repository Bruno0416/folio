package dev.folio.notes.feature.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.selection.toggleable
import dev.folio.notes.design.ExpressiveRadioListItem
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Surface
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.folio.notes.design.AppIcons

internal enum class GroupPosition { Single, First, Middle, Last }

@Composable
internal fun PreferenceRow(
    title: String,
    value: String,
    icon: ImageVector,
    position: GroupPosition,
    enabled: Boolean,
    onClick: () -> Unit,
    checked: Boolean? = null,
    trailing: @Composable () -> Unit,
) {
    val top = if (position == GroupPosition.First || position == GroupPosition.Single) 24.dp else 4.dp
    val bottom = if (position == GroupPosition.Last || position == GroupPosition.Single) 24.dp else 4.dp
    val shape = RoundedCornerShape(top, top, bottom, bottom)
    val action = if (checked == null) Modifier.clickable(enabled, onClick = onClick)
        else Modifier.toggleable(checked, enabled = enabled, role = Role.Switch) { onClick() }
    val largeText = LocalDensity.current.fontScale >= 1.5f
    Surface(modifier = Modifier.clip(shape).then(action), shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainer) {
        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(36.dp).background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer)
            }
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(value, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (largeText) trailing()
            }
            if (!largeText) trailing()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun <T> PreferenceChoice(
    title: String,
    description: String,
    icon: ImageVector,
    selected: T,
    options: List<T>,
    labels: List<Int>,
    position: GroupPosition,
    enabled: Boolean = true,
    onSelect: (T) -> Unit,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    PreferenceRow(
        title, description,
        icon, position, enabled, onClick = { open = true },
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(labels[options.indexOf(selected)]),
                style = MaterialTheme.typography.labelMedium,
                color = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (enabled) Icon(AppIcons.OpenChoice, null, Modifier.size(18.dp))
        }
    }
    if (open && enabled) {
        val sheet = rememberBottomSheetState(initialValue = SheetValue.Hidden)
        val scope = rememberCoroutineScope()
        ModalBottomSheet(sheetState = sheet, onDismissRequest = { open = false }) {
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).selectableGroup(),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(title, Modifier.padding(start = 4.dp, bottom = 10.dp), style = MaterialTheme.typography.titleLarge)
                options.forEachIndexed { index, option ->
                    ExpressiveRadioListItem(
                        label = stringResource(labels[index]),
                        selected = selected == option,
                        index = index,
                        count = options.size,
                        onSelect = {
                            onSelect(option)
                            scope.launch { sheet.hide(); open = false }
                        },
                    )
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}
