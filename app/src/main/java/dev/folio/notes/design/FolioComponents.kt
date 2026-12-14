package dev.folio.notes.design

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.Surface
import androidx.compose.material3.toShape
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Box
import io.github.bruno0416.motion.popOnChange
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalToggleButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

data class SegmentedOption<T>(
    val value: T,
    val label: String,
    val icon: ImageVector? = null,
    val contentDescription: String = label,
)

/**
 * Material 3 Expressive connected toggle button group built on `TonalToggleButton`
 * and `ButtonGroupDefaults.connected*ButtonShapes`.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun <T> ExpressiveSegmentedGroup(
    options: List<SegmentedOption<T>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    iconOnly: Boolean = false,
) {
    val haptics = LocalFolioHaptics.current
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        options.forEachIndexed { index, option ->
            val isChecked = option.value == selected
            val shapes = when {
                options.size == 1 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                index == 0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                index == options.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
            }
            FilledTonalToggleButton(
                checked = isChecked,
                onCheckedChange = { checked ->
                    if (checked && option.value != selected) {
                        haptics.perform(AppHaptic.Selection)
                        onSelect(option.value)
                    }
                },
                shapes = shapes,
                contentPadding = if (iconOnly) PaddingValues(0.dp) else PaddingValues(horizontal = 16.dp),
                modifier = Modifier
                    .then(if (iconOnly) Modifier.width(48.dp) else Modifier.weight(1f))
                    .heightIn(min = 48.dp)
                    .semantics {
                        role = Role.RadioButton
                        contentDescription = option.contentDescription
                    },
            ) {
                if (option.icon != null) {
                    Icon(
                        imageVector = option.icon,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp).popOnChange(isChecked),
                    )
                }
                if (!iconOnly) {
                    if (option.icon != null) {
                        Spacer(modifier = Modifier.size(6.dp))
                    }
                    Text(
                        text = option.label,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun FolioLoadingState(
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        LoadingIndicator()
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun FolioEmptyState(
    icon: ImageVector,
    title: String,
    subtitle: String?,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    // Scrolls when large text, landscape or the keyboard leave less room than the group needs, so the
    // action stays reachable; otherwise the group is centred in the available height.
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val minHeight = if (constraints.hasBoundedHeight) maxHeight else 0.dp
        Column(
            // Bottom padding exceeds top padding to centre the group optically above the FAB area.
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .heightIn(min = minHeight)
                .padding(start = 32.dp, end = 32.dp, top = 32.dp, bottom = 88.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            FolioStateIcon(icon)
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() },
            )
            if (subtitle != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.widthIn(max = 360.dp),
                )
            }
            if (actionLabel != null && onAction != null) {
                Spacer(modifier = Modifier.height(20.dp))
                val haptics = LocalFolioHaptics.current
                Button(
                    onClick = haptics.withFeedback(AppHaptic.Tap, onAction),
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(text = actionLabel)
                }
            }
        }
    }
}

object FolioDateTimeFormatter {
    fun formatReminderInstant(
        epochMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): String {
        val zoned = Instant.ofEpochMilli(epochMillis).atZone(zoneId)
        val formatter = DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", Locale.getDefault(Locale.Category.FORMAT))
        return formatter.format(zoned)
    }

    fun formatShortReminder(
        epochMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): String {
        val zoned = Instant.ofEpochMilli(epochMillis).atZone(zoneId)
        val formatter = DateTimeFormatter.ofPattern("d MMM, HH:mm", Locale.getDefault(Locale.Category.FORMAT))
        return formatter.format(zoned)
    }
}

/**
 * Expressive cookie-shaped glyph used by empty and first-run states. Defaults to the 104dp shape
 * with a 44dp icon; dialogs pass smaller sizes and their own tonal roles.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun FolioStateIcon(
    icon: ImageVector,
    modifier: Modifier = Modifier,
    containerColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.secondaryContainer,
    contentColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSecondaryContainer,
    shapeSize: androidx.compose.ui.unit.Dp = 104.dp,
    iconSize: androidx.compose.ui.unit.Dp = 44.dp,
) {
    Surface(modifier = modifier, shape = MaterialShapes.Cookie9Sided.toShape(), color = containerColor) {
        Box(Modifier.size(shapeSize), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(iconSize), tint = contentColor)
        }
    }
}
