package dev.folio.notes.design

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.keyframes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.unit.dp
import io.github.bruno0416.motion.MotionPreset

private val DotSize = 14.dp
private val FilledWidth = 24.dp
private val SlotWidth = 28.dp
private val SlotGap = 6.dp

/**
 * Entered-digit indicators for a PIN of [length] digits (4-6). The row reserves [maxLength] slots, so
 * its width never changes while the length or count does. Filled slots morph from a tonal dot into a
 * short primary capsule with a brief pop; [error] tints every slot and shakes the row once.
 *
 * The row is one semantic node whose label is [countLabel]; digits are never exposed. Haptics stay
 * with the caller, which plays Reject only after a complete attempt.
 */
@Composable
internal fun FolioPinIndicators(
    digits: Int,
    length: Int,
    countLabel: String,
    modifier: Modifier = Modifier,
    error: Boolean = false,
    success: Boolean = false,
    maxLength: Int = 6,
) {
    val motion = rememberFolioMotion(MotionPreset.Snappy)
    val shake = remember { Animatable(0f) }
    LaunchedEffect(error) {
        if (!error || motion.reduced) { shake.snapTo(0f); return@LaunchedEffect }
        shake.animateTo(0f, keyframes {
            durationMillis = 360
            -10f at 50
            9f at 120
            -6f at 190
            4f at 260
            -2f at 310
        })
    }
    Row(
        modifier
            .width(SlotWidth * maxLength + SlotGap * (maxLength - 1))
            .height(28.dp)
            .graphicsLayer { translationX = shake.value * density }
            .clearAndSetSemantics {
                contentDescription = countLabel
                liveRegion = LiveRegionMode.Polite
            },
        horizontalArrangement = Arrangement.spacedBy(SlotGap, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(length.coerceIn(1, maxLength)) { index -> PinSlot(index < digits, error, success, motion) }
    }
}

@Composable
private fun PinSlot(filled: Boolean, error: Boolean, success: Boolean, motion: FolioMotion) {
    val colors = MaterialTheme.colorScheme
    val accent = when {
        error -> colors.error
        success -> colors.tertiary
        else -> colors.primary
    }
    val width by animateDpAsState(if (filled) FilledWidth else DotSize, motion.spatial(), label = "PIN slot width")
    val fill by animateColorAsState(if (filled || error) accent else colors.surfaceContainerHighest, motion.effects(), label = "PIN slot fill")
    val outline by animateColorAsState(if (filled || error) accent else colors.outlineVariant, motion.effects(), label = "PIN slot outline")
    val pop = remember { Animatable(1f) }
    val settled = remember { booleanArrayOf(false) }
    LaunchedEffect(filled, success) {
        // The first composition shows the current state without a pop.
        if (!settled[0]) { settled[0] = true; return@LaunchedEffect }
        if (motion.reduced) { pop.snapTo(1f); return@LaunchedEffect }
        // Fill pops outward; removal contracts slightly before settling. Both are interruptible springs.
        if (filled || success) pop.snapTo(1.22f) else pop.snapTo(0.85f)
        pop.animateTo(1f, motion.spatial())
    }
    Box(Modifier.width(SlotWidth), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .graphicsLayer { scaleX = pop.value; scaleY = pop.value }
                .size(width, DotSize)
                .background(fill, CircleShape)
                .border(1.dp, outline, CircleShape),
        )
    }
}
