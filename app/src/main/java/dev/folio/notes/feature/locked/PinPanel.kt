package dev.folio.notes.feature.locked

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.folio.notes.R
import dev.folio.notes.design.AppHaptic
import dev.folio.notes.design.LocalFolioHaptics
import dev.folio.notes.design.PinKeypad
import dev.folio.notes.design.rememberFolioMotion
import dev.folio.notes.design.withFeedback
import io.github.bruno0416.motion.MotionPreset

@Composable
internal fun PinPanel(
    state: PinPresentation,
    busy: Boolean,
    feedback: Int,
    waitSeconds: Long,
    onDigit: (Int) -> Unit,
    onDelete: () -> Unit,
    onContinue: () -> Unit,
    onBiometric: (() -> Unit)?,
) {
    val colors = MaterialTheme.colorScheme
    val motion = rememberFolioMotion(MotionPreset.Snappy)
    val haptics = LocalFolioHaptics.current
    val countLabel = stringResource(R.string.pin_count, state.digits, state.length)
    val error = when {
        waitSeconds > 0 -> stringResource(R.string.pin_wait, waitSeconds)
        state.mismatch -> stringResource(R.string.pin_mismatch)
        feedback != 0 -> stringResource(feedback)
        else -> null
    }
    val enabled = !busy && waitSeconds == 0L
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val compact = maxHeight < 570.dp
        val shortHeader = maxHeight < 440.dp || (maxHeight < 620.dp && LocalDensity.current.fontScale >= 1.5f)
        val sideBySide = maxWidth >= 440.dp && maxWidth > maxHeight * 1.3f
        val header: @Composable () -> Unit = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                GateHeading(stringResource(when (state.step) {
                    PinStep.Create -> R.string.pin_create_title
                    PinStep.Confirm -> R.string.pin_repeat
                    else -> R.string.pin_unlock
                }), compact = shortHeader)
                val description = when (state.step) {
                    PinStep.Create -> R.string.pin_create_detail
                    PinStep.Confirm -> R.string.pin_confirm_detail
                    else -> R.string.pin_unlock_detail
                }
                Text(stringResource(description), Modifier.padding(top = 6.dp),
                    style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, color = colors.onSurfaceVariant)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(vertical = 10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.height(28.dp).clearAndSetSemantics {
                        contentDescription = countLabel
                        liveRegion = LiveRegionMode.Polite
                    }) {
                    repeat(state.length) { index ->
                        val filled = index < state.digits
                        val width by animateDpAsState(if (filled) 19.dp else 13.dp, motion.spatial(), label = "PIN indicator")
                        Box(Modifier.width(20.dp), contentAlignment = Alignment.Center) {
                            val color = if (error != null) colors.error else colors.primary
                            Spacer(Modifier.size(width, 13.dp).border(2.dp, if (filled) color else colors.outline, CircleShape)
                                .background(if (filled) color else colors.surface, CircleShape))
                        }
                    }
                }
                Box(Modifier.heightIn(min = 24.dp), contentAlignment = Alignment.Center) {
                    if (error != null) Text(error, Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, color = colors.error)
                }
            }
        }
        val keypad: @Composable () -> Unit = {
            PinKeypad(enabled, onDigit, onDelete,
                if (state.digits >= 4 && state.step == PinStep.Create) onContinue else null,
                onBiometric, compact)
        }
        val next: @Composable () -> Unit = {
            if (state.step == PinStep.Create) {
                Button(onClick = haptics.withFeedback(AppHaptic.Tap, onContinue), enabled = enabled && state.digits >= 4) { Text(stringResource(R.string.pin_continue)) }
            }
        }
        if (sideBySide) {
            Row(Modifier.fillMaxSize().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
                    header()
                    next()
                }
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
                    keypad()
                }
            }
        } else {
            Column(Modifier.fillMaxSize().padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                    val innerHeight = maxHeight
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).heightIn(min = innerHeight)
                        .padding(vertical = if (shortHeader) 2.dp else if (compact) 8.dp else 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.SpaceEvenly) {
                        header()
                        keypad()
                    }
                }
                // Keep the explicit 4/5-digit choice reachable when text is enlarged.
                if (state.step == PinStep.Create) Box(Modifier.padding(vertical = if (shortHeader) 0.dp else 6.dp)) { next() }
            }
        }
    }
}
