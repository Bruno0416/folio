package dev.folio.notes.design

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenuPopup
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.bruno0416.motion.MotionPreset

private val menuRadius = 24.dp
private val menuInset = 4.dp
private val innerRadius = menuRadius - menuInset

@Composable
internal fun FolioMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val motion = rememberFolioMotion(MotionPreset.Snappy)
    // Reduced motion: the menu appears and disappears at once, without Material's alpha fade.
    InstantMaterialMotionWhenReduced {
        DropdownMenuPopup(expanded = expanded, onDismissRequest = onDismissRequest) {
            val corner by animateDpAsState(
                targetValue = if (expanded || motion.reduced) menuRadius else innerRadius,
                animationSpec = motion.spatial(),
                label = "Menu corner",
            )
            Surface(
                shape = RoundedCornerShape(corner),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shadowElevation = 3.dp,
            ) {
                Column(
                    modifier = Modifier.widthIn(min = 164.dp, max = 320.dp)
                        .verticalScroll(rememberScrollState()).padding(menuInset),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    content = content,
                )
            }
        }
    }
}

@Composable
internal fun FolioMenuItem(
    text: @Composable () -> Unit,
    onClick: () -> Unit,
    haptic: AppHaptic? = AppHaptic.Tap,
    first: Boolean = false,
    last: Boolean = false,
    leadingIcon: (@Composable () -> Unit)? = null,
    selected: Boolean? = null,
    enabled: Boolean = true,
    destructive: Boolean = false,
) {
    val top = if (first) innerRadius else 4.dp
    val bottom = if (last) innerRadius else 4.dp
    val colors = MaterialTheme.colorScheme
    val foreground = when {
        destructive -> colors.error
        selected == true -> colors.onSecondaryContainer
        else -> colors.onSurface
    }
    val haptics = LocalFolioHaptics.current
    DropdownMenuItem(
        text = text,
        onClick = { haptic?.let(haptics::perform); onClick() },
        enabled = enabled,
        leadingIcon = leadingIcon,
        trailingIcon = if (selected == true) {
            { Icon(AppIcons.Check, contentDescription = null, modifier = Modifier.size(20.dp)) }
        } else null,
        colors = MenuDefaults.itemColors(
            textColor = foreground, leadingIconColor = foreground, trailingIconColor = foreground,
        ),
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .clip(RoundedCornerShape(top, top, bottom, bottom))
            .background(if (selected == true) colors.secondaryContainer else colors.surfaceContainer)
            .semantics { if (selected != null) this.selected = selected },
    )
}
