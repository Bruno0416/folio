package dev.folio.notes.design

import android.view.KeyEvent
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.folio.notes.R

@Composable
internal fun PinKeypad(
    enabled: Boolean,
    onDigit: (Int) -> Unit,
    onDelete: () -> Unit,
    onContinue: (() -> Unit)?,
    onBiometric: (() -> Unit)?,
    compact: Boolean,
    canDelete: Boolean = true,
) {
    val focus = remember { FocusRequester() }
    val haptics = LocalFolioHaptics.current
    fun digit(number: Int) {
        if (enabled) {
            haptics.perform(AppHaptic.PinInput)
            onDigit(number)
        }
    }
    // Erasing an empty PIN is a silent no-op: no haptic, no callback.
    fun delete() {
        if (enabled && canDelete) {
            haptics.perform(AppHaptic.PinDelete)
            onDelete()
        }
    }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Column(
        Modifier.widthIn(max = 310.dp).focusRequester(focus).onPreviewKeyEvent { event ->
            val key = event.nativeKeyEvent
            val number = when (key.keyCode) {
                in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 -> key.keyCode - KeyEvent.KEYCODE_0
                in KeyEvent.KEYCODE_NUMPAD_0..KeyEvent.KEYCODE_NUMPAD_9 -> key.keyCode - KeyEvent.KEYCODE_NUMPAD_0
                else -> null
            }
            val deletion = key.keyCode == KeyEvent.KEYCODE_DEL
            val submit = key.keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER && onContinue != null
            if (number == null && !deletion && !submit) return@onPreviewKeyEvent false
            if (enabled && key.action == KeyEvent.ACTION_DOWN && key.repeatCount == 0) {
                when {
                    number != null -> digit(number)
                    deletion -> delete()
                    else -> onContinue?.invoke()
                }
            }
            true
        }.focusable(), verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 8.dp),
    ) {
        val lineHeight = MaterialTheme.typography.headlineSmall.lineHeight
        val cell = maxOf(if (compact) 54.dp else 68.dp, with(LocalDensity.current) { lineHeight.toDp() } + 4.dp)
        listOf(listOf(1, 2, 3), listOf(4, 5, 6), listOf(7, 8, 9), listOf(-1, 0, -2)).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                row.forEach { number ->
                    when {
                        number >= 0 -> FilledTonalButton(
                            onClick = { digit(number) }, enabled = enabled,
                            modifier = Modifier.size(cell), shape = CircleShape, contentPadding = PaddingValues(0.dp),
                        ) { Text(number.toString(), style = MaterialTheme.typography.headlineSmall) }
                        // IconButton clips its ripple to its circular shape.
                        number == -2 -> IconButton(onClick = ::delete, enabled = enabled && canDelete, modifier = Modifier.size(cell),
                            colors = IconButtonDefaults.iconButtonColors(contentColor = MaterialTheme.colorScheme.onSurfaceVariant)) {
                            Icon(AppIcons.Backspace, stringResource(R.string.pin_delete_digit), Modifier.size(28.dp))
                        }
                        onBiometric != null -> FilledTonalIconButton(onClick = haptics.withFeedback(AppHaptic.Tap, onBiometric), enabled = enabled, modifier = Modifier.size(cell)) {
                            Icon(AppIcons.Fingerprint, stringResource(R.string.lock_bio_retry), Modifier.size(28.dp))
                        }
                        else -> Spacer(Modifier.size(cell))
                    }
                }
            }
        }
    }
}
