package dev.folio.notes.design

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.bruno0416.motion.MotionPreset

/** Lets dialog buttons close the dialog with its exit motion. */
@Stable
class FolioDialogScope internal constructor(
    private val haptics: HapticFeedbackController,
    private val close: () -> Unit,
) {
    /**
     * Plays [haptic], when given, and runs [action] immediately, so state and privacy changes are
     * never delayed, then plays the exit motion. The caller's `onDismissRequest` is invoked after the
     * exit finishes. Buttons stay composed during the exit, so only the first dismissal runs its
     * action and its haptic. Pass a haptic only for an explicit button: Back and outside taps are silent.
     */
    fun dismiss(haptic: AppHaptic? = null, action: () -> Unit = {}) {
        if (dismissed) return
        dismissed = true
        haptic?.let(haptics::perform)
        action()
        close()
    }

    private var dismissed = false
}

/**
 * Alert dialog with matching enter and exit motion for every dismissal path: confirm, cancel,
 * tapping outside and Back. The dialog stays composed until its exit completes; callers must
 * remove it only from [onDismissRequest]. Reduced motion shows and removes it at once.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun FolioAlertDialog(
    onDismissRequest: () -> Unit,
    title: String,
    confirmButton: @Composable FolioDialogScope.() -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    iconContainerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    iconContentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    dismissButton: (@Composable FolioDialogScope.() -> Unit)? = null,
    text: (@Composable FolioDialogScope.() -> Unit)? = null,
) {
    val visible = remember { MutableTransitionState(false).apply { targetState = true } }
    var closing by remember { mutableStateOf(false) }
    val currentDismiss by rememberUpdatedState(onDismissRequest)
    val haptics = LocalFolioHaptics.current
    val scope = remember(haptics) { FolioDialogScope(haptics) { closing = true; visible.targetState = false } }
    LaunchedEffect(visible.isIdle, visible.currentState, closing) {
        if (closing && visible.isIdle && !visible.currentState) currentDismiss()
    }
    val motion = rememberFolioMotion(MotionPreset.Expressive)
    BasicAlertDialog(onDismissRequest = { scope.dismiss() }, modifier = modifier) {
        AnimatedVisibility(
            visibleState = visible,
            enter = motion.enter { fadeIn(motion.effects()) + scaleIn(motion.spatial(), initialScale = 0.88f) },
            exit = motion.exit { fadeOut(motion.effects()) + scaleOut(motion.spatial(), targetScale = 0.94f) },
        ) {
            Surface(
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.widthIn(min = 280.dp, max = 560.dp).semantics { paneTitle = title },
            ) {
                Column(Modifier.padding(24.dp)) {
                    if (icon != null) {
                        // Expressive header: same cookie family as empty states, tonal roles per dialog.
                        FolioStateIcon(
                            icon,
                            Modifier.align(Alignment.CenterHorizontally),
                            containerColor = iconContainerColor,
                            contentColor = iconContentColor,
                            shapeSize = 60.dp,
                            iconSize = 28.dp,
                        )
                    }
                    androidx.compose.material3.Text(
                        text = title,
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .padding(top = if (icon != null) 16.dp else 0.dp, bottom = 16.dp)
                            .then(if (icon != null) Modifier.align(Alignment.CenterHorizontally) else Modifier)
                            .semantics { heading() },
                    )
                    if (text != null) {
                        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurfaceVariant) {
                            ProvideTextStyle(MaterialTheme.typography.bodyMedium) {
                                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
                                    scope.text()
                                }
                            }
                        }
                    }
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        dismissButton?.invoke(scope)
                        scope.confirmButton()
                    }
                }
            }
        }
    }
}
