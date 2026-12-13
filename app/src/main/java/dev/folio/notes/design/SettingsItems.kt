package dev.folio.notes.design

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Position of a row inside a connected settings group. */
enum class GroupPosition { Single, First, Middle, Last }

/**
 * Geometry shared by grouped settings rows.
 *
 * Content padding is equal on both axes. The leading icon container is concentric with the outer
 * group corner: [OuterRadius] = [IconRadius] + [ContentPadding].
 */
object SettingsGeometry {
    val ContentPadding: Dp = 12.dp
    val IconContainer: Dp = 36.dp
    val IconRadius: Dp = 12.dp
    val OuterRadius: Dp = IconRadius + ContentPadding
    val InnerRadius: Dp = 4.dp
    val RowGap: Dp = 2.dp
    val IconToText: Dp = 12.dp

    fun shape(position: GroupPosition): RoundedCornerShape {
        val top = if (position == GroupPosition.First || position == GroupPosition.Single) OuterRadius else InnerRadius
        val bottom = if (position == GroupPosition.Last || position == GroupPosition.Single) OuterRadius else InnerRadius
        return RoundedCornerShape(top, top, bottom, bottom)
    }

    fun position(index: Int, count: Int): GroupPosition = when {
        count == 1 -> GroupPosition.Single
        index == 0 -> GroupPosition.First
        index == count - 1 -> GroupPosition.Last
        else -> GroupPosition.Middle
    }
}

/** Tonal leading icon used by settings rows and sheet choices. */
@Composable
fun SettingsIcon(icon: ImageVector, destructive: Boolean = false, enabled: Boolean = true) {
    val colors = MaterialTheme.colorScheme
    val container = if (destructive) colors.errorContainer else colors.secondaryContainer
    val content = if (destructive) colors.onErrorContainer else colors.onSecondaryContainer
    Box(
        Modifier.size(SettingsGeometry.IconContainer)
            .background(if (enabled) container else container.copy(alpha = 0.38f), RoundedCornerShape(SettingsGeometry.IconRadius)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, Modifier.size(20.dp), tint = if (enabled) content else content.copy(alpha = 0.38f))
    }
}

/**
 * Connected settings row. With [checked] it becomes a switch row whose whole surface toggles.
 * The ripple is clipped to the row's group shape.
 */
@Composable
fun SettingsListItem(
    title: String,
    supporting: String?,
    icon: ImageVector,
    position: GroupPosition,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    checked: Boolean? = null,
    destructive: Boolean = false,
    toggleHaptics: Boolean = true,
    clickHaptic: AppHaptic? = AppHaptic.Tap,
    trailing: (@Composable () -> Unit)? = null,
) {
    val shape = SettingsGeometry.shape(position)
    val haptics = LocalFolioHaptics.current
    val action = if (checked == null) {
        Modifier.shapedClickable(shape, enabled = enabled) {
            clickHaptic?.let(haptics::perform)
            onClick()
        }
    } else {
        Modifier.clip(shape).toggleable(checked, enabled = enabled, role = Role.Switch) {
            if (toggleHaptics) haptics.toggle(!checked)
            onClick()
        }
    }
    val largeText = LocalDensity.current.fontScale >= 1.5f
    val colors = MaterialTheme.colorScheme
    val titleColor = when {
        !enabled -> colors.onSurface.copy(alpha = 0.38f)
        destructive -> colors.error
        else -> colors.onSurface
    }
    val trailingContent: (@Composable () -> Unit)? = when {
        checked != null -> ({ Switch(checked = checked, onCheckedChange = null, enabled = enabled) })
        else -> trailing
    }
    Surface(modifier = modifier.fillMaxWidth().then(action), shape = shape, color = colors.surfaceContainer) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(SettingsGeometry.ContentPadding),
            horizontalArrangement = Arrangement.spacedBy(SettingsGeometry.IconToText),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SettingsIcon(icon, destructive, enabled)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = titleColor)
                if (supporting != null) {
                    Text(
                        supporting,
                        style = MaterialTheme.typography.bodySmall,
                        // Supporting text keeps full onSurfaceVariant contrast, also when disabled.
                        color = colors.onSurfaceVariant,
                    )
                }
                if (largeText && trailingContent != null) trailingContent()
            }
            if (!largeText && trailingContent != null) trailingContent()
        }
    }
}

/** Section heading. The gap above a heading is twice the heading-to-content gap. */
@Composable
fun SettingsSectionHeader(title: String, first: Boolean = false) {
    val spacing = LocalFolioSpacing.current
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .padding(start = 4.dp, top = if (first) 0.dp else spacing.sectionToNextHeader - spacing.sectionHeaderToContent)
            .semantics { heading() },
    )
}

/** Column for one connected group of settings rows. */
@Composable
fun SettingsGroup(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(SettingsGeometry.RowGap)) { content() }
}
