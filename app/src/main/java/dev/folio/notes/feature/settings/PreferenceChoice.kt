package dev.folio.notes.feature.settings

import dev.folio.notes.design.ReducedMaterialMotionInside
import dev.folio.notes.design.InstantMaterialMotionWhenReduced
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.folio.notes.design.AppIcons
import dev.folio.notes.design.ExpressiveRadioListItem
import dev.folio.notes.design.GroupPosition
import dev.folio.notes.design.SettingsListItem
import kotlinx.coroutines.launch

/** Settings row with a chevron that opens a bottom sheet of single choices. */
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
    val resolved = labels.map { stringResource(it) }
    PreferenceChoice(title, description, icon, selected, options, { resolved[options.indexOf(it)] }, position, enabled, onSelect = onSelect)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun <T> PreferenceChoice(
    title: String,
    description: String,
    icon: ImageVector,
    selected: T,
    options: List<T>,
    label: (T) -> String,
    position: GroupPosition,
    enabled: Boolean = true,
    supportingFor: (T) -> String? = { null },
    applyAfterClose: Boolean = false,
    onSelect: (T) -> Unit,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    SettingsListItem(
        title = title,
        supporting = description,
        icon = icon,
        position = position,
        enabled = enabled,
        onClick = { open = true },
        trailing = {
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    label(selected),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (enabled) Icon(AppIcons.OpenChoice, null, Modifier.size(18.dp))
            }
        },
    )
    if (open && enabled) {
        val sheet = rememberBottomSheetState(initialValue = SheetValue.Hidden)
        val scope = rememberCoroutineScope()
        // The options stay tappable while the sheet hides; only the first choice applies.
        var chosen by remember { mutableStateOf(false) }
        // Reduced motion: the sheet opens and closes at once; its rows keep the reduced press feedback.
        InstantMaterialMotionWhenReduced {
            ModalBottomSheet(sheetState = sheet, onDismissRequest = { open = false }) {
                ReducedMaterialMotionInside {
                    Column(
                        Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).selectableGroup(),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            title,
                            Modifier.padding(start = 4.dp, bottom = 8.dp).semantics { heading() },
                            style = MaterialTheme.typography.titleLarge,
                        )
                        options.forEachIndexed { index, option ->
                            ExpressiveRadioListItem(
                                label = label(option),
                                selected = selected == option,
                                index = index,
                                count = options.size,
                                supporting = supportingFor(option),
                                onSelect = select@{
                                    if (chosen) return@select
                                    chosen = true
                                    // ExpressiveRadioListItem plays Selection only when the value changes.
                                    val changed = option != selected
                                    if (changed && !applyAfterClose) onSelect(option)
                                    // Close with the sheet's own exit motion before removing it. Choices that
                                    // recreate the activity apply afterwards, so the sheet is not restored open.
                                    scope.launch { sheet.hide() }.invokeOnCompletion {
                                        open = false
                                        if (changed && applyAfterClose) onSelect(option)
                                    }
                                },
                            )
                        }
                        Spacer(Modifier.height(16.dp))
                    }
                }
            }
        }
    }
}
