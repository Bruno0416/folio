package dev.folio.notes.feature.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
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

internal enum class GroupPosition { First, Middle, Last }

@Composable
internal fun PreferenceRow(
    title: String,
    value: String,
    icon: ImageVector,
    position: GroupPosition,
    enabled: Boolean,
    onClick: () -> Unit,
    trailing: @Composable () -> Unit,
) {
    val top = if (position == GroupPosition.First) 20.dp else 4.dp
    val bottom = if (position == GroupPosition.Last) 20.dp else 4.dp
    ListItem(
        modifier = Modifier.clip(RoundedCornerShape(top, top, bottom, bottom)).clickable(enabled, onClick = onClick),
        headlineContent = { Text(title) },
        supportingContent = { Text(value) },
        leadingContent = { Icon(icon, null) },
        trailingContent = trailing,
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun <T> PreferenceChoice(
    title: String,
    icon: ImageVector,
    selected: T,
    options: List<T>,
    labels: List<Int>,
    position: GroupPosition,
    enabled: Boolean = true,
    disabledValue: String = "",
    onSelect: (T) -> Unit,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    PreferenceRow(
        title, if (enabled) stringResource(labels[options.indexOf(selected)]) else disabledValue,
        icon, position, enabled, onClick = { open = true },
    ) { Icon(AppIcons.OpenChoice, null) }
    if (open && enabled) {
        ModalBottomSheet(onDismissRequest = { open = false }) {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(title, Modifier.padding(horizontal = 24.dp), style = MaterialTheme.typography.titleLarge)
                options.forEachIndexed { index, option ->
                    ListItem(
                        modifier = Modifier.selectable(selected == option, role = Role.RadioButton) {
                            open = false
                            onSelect(option)
                        },
                        headlineContent = { Text(stringResource(labels[index])) },
                        trailingContent = { RadioButton(selected == option, onClick = null) },
                    )
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}
