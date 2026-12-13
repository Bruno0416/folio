package dev.folio.notes.design

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.folio.notes.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import androidx.compose.runtime.snapshotFlow
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import io.github.bruno0416.motion.MotionPreset
import kotlin.math.abs

@Composable
internal fun FolioSnackbarHost(hostState: SnackbarHostState, modifier: Modifier = Modifier) {
    val data = hostState.currentSnackbarData ?: return
    key(data) {
        val swipe = rememberSwipeToDismissBoxState()
        var touched by remember { mutableStateOf(false) }
        val haptics = LocalFolioHaptics.current
        // One threshold tick each time the swipe crosses outward past the dismiss point.
        LaunchedEffect(swipe) {
            snapshotFlow { swipe.targetValue != SwipeToDismissBoxValue.Settled }
                .drop(1)
                .collect { past -> if (past) haptics.perform(AppHaptic.Threshold) }
        }
        val motion = rememberFolioMotion(MotionPreset.Snappy)
        val entered = remember { MutableTransitionState(false).apply { targetState = true } }
        val accessibility = LocalAccessibilityManager.current
        LaunchedEffect(touched, data, accessibility) {
            if (touched || data.visuals.duration == SnackbarDuration.Indefinite) return@LaunchedEffect
            val duration = if (data.visuals.duration == SnackbarDuration.Short) 4_000L else 10_000L
            delay(accessibility?.calculateRecommendedTimeoutMillis(duration, true, true, true) ?: duration)
            data.dismiss()
        }
        // The caller's modifier carries the alignment and vertical insets, so it must sit on the
        // outermost node; on an inner node it would be ignored by the parent Box's layout.
        AnimatedVisibility(
            visibleState = entered,
            modifier = modifier,
            enter = motion.enter { fadeIn(motion.effects()) + slideInVertically(motion.spatial()) { it / 2 } },
        ) {
        SwipeToDismissBox(
            // Horizontal safe-drawing only: vertical placement belongs to the host's parent (Scaffold or
            // the editor box), which already applies and consumes the bottom/top insets once.
            modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                .pointerInput(data) {
                awaitPointerEventScope {
                    while (true) touched = awaitPointerEvent(PointerEventPass.Initial).changes.any { it.pressed }
                }
            }.semantics {
                liveRegion = LiveRegionMode.Polite
                dismiss { data.dismiss(); true }
            },
            state = swipe,
            backgroundContent = {},
            onDismiss = { data.dismiss() },
        ) {
            val colors = MaterialTheme.colorScheme
            Snackbar(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp).border(1.dp, colors.outlineVariant, RoundedCornerShape(14.dp)).graphicsLayer {
                    alpha = if (size.width > 0 && swipe.dismissDirection != SwipeToDismissBoxValue.Settled) {
                        (1f - abs(swipe.requireOffset()) / size.width).coerceIn(0f, 1f)
                    } else 1f
                },
                shape = RoundedCornerShape(14.dp),
                containerColor = colors.surfaceContainerHighest,
                contentColor = colors.onSurface,
                action = data.visuals.actionLabel?.let { label ->
                    { TextButton(onClick = haptics.withFeedback(AppHaptic.Confirm, data::performAction)) { Text(label, color = colors.primary) } }
                },
                dismissAction = {
                    IconButton(onClick = haptics.withFeedback(AppHaptic.Tap, data::dismiss)) {
                        Icon(AppIcons.Close, stringResource(R.string.dismiss_message), tint = colors.onSurfaceVariant)
                    }
                },
            ) { Text(data.visuals.message) }
        }
        }
    }
}
