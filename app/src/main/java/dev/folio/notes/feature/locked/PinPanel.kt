package dev.folio.notes.feature.locked

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.folio.notes.R
import dev.folio.notes.design.AppHaptic
import dev.folio.notes.design.AppIcons
import dev.folio.notes.design.FolioPinIndicators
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
    onUsePin: () -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    val motion = rememberFolioMotion(MotionPreset.Snappy)
    val haptics = LocalFolioHaptics.current
    val biometricView = state.biometric && state.step == PinStep.Unlock
    val error = when {
        waitSeconds > 0 -> stringResource(R.string.pin_wait, waitSeconds)
        state.mismatch -> stringResource(R.string.pin_mismatch)
        feedback != 0 -> stringResource(feedback)
        else -> null
    }
    val enabled = !busy && waitSeconds == 0L
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val compact = maxHeight < 570.dp
        val largeText = LocalDensity.current.fontScale >= 1.5f
        val shortHeader = maxHeight < 440.dp || (maxHeight < 620.dp && largeText)
        val sideBySide = maxWidth >= 440.dp && maxWidth > maxHeight * 1.3f
        val header: @Composable () -> Unit = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (!shortHeader) {
                    SecurityShape(biometricView, if (compact) 72.dp else 96.dp)
                    Spacer(Modifier.height(16.dp))
                }
                val title = when {
                    biometricView -> R.string.lock_bio_title
                    state.step == PinStep.Create -> R.string.pin_create_title
                    state.step == PinStep.Confirm -> R.string.pin_repeat
                    else -> R.string.pin_unlock
                }
                val description = when {
                    biometricView -> R.string.lock_bio_detail
                    state.step == PinStep.Create -> R.string.pin_create_detail
                    state.step == PinStep.Confirm -> R.string.pin_confirm_detail
                    else -> R.string.pin_unlock_detail
                }
                Text(stringResource(title), Modifier.widthIn(max = 360.dp).semantics { heading() },
                    style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
                Spacer(Modifier.height(8.dp))
                Text(stringResource(description), Modifier.widthIn(max = 360.dp),
                    style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, color = colors.onSurfaceVariant)
            }
        }
        val indicators: @Composable () -> Unit = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                FolioPinIndicators(state.digits, state.length,
                    stringResource(R.string.pin_count, state.digits, state.length), error = error != null)
                // Reserved so that an error line never pushes the keypad.
                Box(Modifier.padding(top = 8.dp).heightIn(min = 24.dp), contentAlignment = Alignment.Center) {
                    if (error != null) Text(error, Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, color = colors.error)
                }
            }
        }
        val keypad: @Composable () -> Unit = {
            PinKeypad(enabled, onDigit, onDelete,
                if (state.digits >= 4 && state.step == PinStep.Create) onContinue else null,
                onBiometric, compact, canDelete = state.digits > 0)
        }
        val next: @Composable () -> Unit = {
            if (state.step == PinStep.Create) {
                Button(onClick = haptics.withFeedback(AppHaptic.Tap, onContinue), enabled = enabled && state.digits >= 4) { Text(stringResource(R.string.pin_continue)) }
            }
        }
        val usePin: @Composable () -> Unit = {
            // Stays enabled while the prompt is open: it cancels the prompt.
            TextButton(onClick = haptics.withFeedback(AppHaptic.Tap, onUsePin), modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.lock_use_pin))
            }
        }
        // Biometric view → keypad: the keypad settles in softly; reduced motion swaps at once.
        val entry: @Composable (@Composable (Boolean) -> Unit) -> Unit = { body ->
            AnimatedContent(biometricView, transitionSpec = {
                motion.content {
                    (fadeIn(motion.effects()) + slideInVertically(motion.spatial()) { it / 16 })
                        .togetherWith(fadeOut(motion.effects()))
                }
            }, contentAlignment = Alignment.Center, label = "Unlock method") { body(it) }
        }
        if (sideBySide) {
            Row(Modifier.fillMaxSize().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
                    header()
                    if (!biometricView) {
                        Spacer(Modifier.height(24.dp))
                        indicators()
                        next()
                    }
                }
                Box(Modifier.weight(1f).verticalScroll(rememberScrollState()), contentAlignment = Alignment.Center) {
                    entry { bio -> if (bio) usePin() else keypad() }
                }
            }
        } else {
            Column(Modifier.fillMaxSize().padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                    val innerHeight = maxHeight
                    // One continuous group centred as a block; free space goes only above and below it.
                    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = innerHeight)
                        .padding(vertical = if (shortHeader) 4.dp else 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center) {
                        header()
                        entry { bio ->
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                if (bio) {
                                    Spacer(Modifier.height(24.dp))
                                    usePin()
                                } else {
                                    Spacer(Modifier.height(gap(shortHeader, compact, 32.dp)))
                                    indicators()
                                    // The reserved error line already supplies most of this gap.
                                    Spacer(Modifier.height(if (compact) 0.dp else 8.dp))
                                    keypad()
                                }
                            }
                        }
                    }
                }
                // Keep the explicit 4/5-digit choice reachable when text is enlarged.
                if (state.step == PinStep.Create) Box(Modifier.padding(vertical = if (shortHeader) 0.dp else 6.dp)) { next() }
            }
        }
    }
}

/** Full rhythm when there is room; tighter on short or large-text layouts. */
private fun gap(short: Boolean, compact: Boolean, full: Dp): Dp = when {
    short -> full / 3
    compact -> full * 2 / 3
    else -> full
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SecurityShape(biometric: Boolean, size: Dp) {
    val motion = rememberFolioMotion(MotionPreset.Snappy)
    Surface(Modifier.size(size), shape = MaterialShapes.Cookie9Sided.toShape(), color = MaterialTheme.colorScheme.secondaryContainer) {
        AnimatedContent(biometric, transitionSpec = {
            motion.content {
                (fadeIn(motion.effects()) + scaleIn(motion.spatial(), initialScale = 0.8f)).togetherWith(fadeOut(motion.effects()))
            }
        }, contentAlignment = Alignment.Center, label = "Security icon") { bio ->
            Box(contentAlignment = Alignment.Center) {
                Icon(if (bio) AppIcons.Fingerprint else AppIcons.Lock, null, Modifier.size(size * 44 / 96),
                    tint = MaterialTheme.colorScheme.onSecondaryContainer)
            }
        }
    }
}
