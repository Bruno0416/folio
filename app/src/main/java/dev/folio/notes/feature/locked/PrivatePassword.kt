package dev.folio.notes.feature.locked

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.folio.notes.R
import dev.folio.notes.design.AppHaptic
import dev.folio.notes.design.AppIcons
import dev.folio.notes.design.FolioStateIcon
import dev.folio.notes.design.LocalFolioHaptics
import dev.folio.notes.design.withFeedback
import androidx.biometric.BiometricManager
import dev.folio.notes.design.GroupPosition
import dev.folio.notes.design.FolioTextField
import dev.folio.notes.design.FolioTextFieldVariant
import dev.folio.notes.design.LocalFolioSpacing
import dev.folio.notes.design.SettingsGroup
import dev.folio.notes.design.SettingsListItem
import dev.folio.notes.design.SettingsSectionHeader

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun GateHeading(text: String, compact: Boolean = false, stateIcon: Boolean = false) {
    if (!compact && stateIcon) {
        FolioStateIcon(AppIcons.Lock)
        Spacer(Modifier.height(16.dp))
    } else if (!compact) {
        Surface(shape = MaterialShapes.Cookie9Sided.toShape(), color = MaterialTheme.colorScheme.secondaryContainer) {
            Icon(AppIcons.Lock, null, Modifier.padding(16.dp).size(28.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer)
        }
        Spacer(Modifier.height(14.dp))
    }
    Text(text, style = if (stateIcon) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.semantics { heading() })
}

@Composable
internal fun GateIntro(onAction: () -> Unit) {
    GateChoice(R.string.pin_intro_title, R.string.pin_intro_detail, R.string.pin_create,
        enabled = true, accept = onAction, skip = null, stateIcon = true)
}

@Composable
internal fun GateChoice(title: Int, detail: Int, action: Int, enabled: Boolean, accept: () -> Unit, skip: (() -> Unit)?, stateIcon: Boolean = false) {
    val haptics = LocalFolioHaptics.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val height = maxHeight
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = height).padding(24.dp),
            verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            GateHeading(stringResource(title), compact = height < 360.dp || (height < 620.dp && LocalDensity.current.fontScale >= 1.5f), stateIcon = stateIcon)
            Text(stringResource(detail), Modifier.widthIn(max = 340.dp).padding(vertical = 12.dp),
                textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Button(onClick = haptics.withFeedback(AppHaptic.Tap, accept), enabled = enabled) { Text(stringResource(action)) }
            if (skip != null) TextButton(onClick = haptics.withFeedback(AppHaptic.Tap, skip), enabled = enabled) { Text(stringResource(R.string.pin_not_now)) }
        }
    }
}

@Composable
internal fun LegacyPasswordForm(busy: Boolean, submit: (CharArray) -> Unit) {
    var value by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    val haptics = LocalFolioHaptics.current
    Column(Modifier.fillMaxWidth().imePadding(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FolioTextField(value, { value = it }, Modifier.fillMaxWidth(),
            variant = FolioTextFieldVariant.Outlined,
            label = stringResource(R.string.private_password),
            leadingIcon = AppIcons.Key,
            visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false))
        TextButton(onClick = haptics.withFeedback(AppHaptic.Tap) { visible = !visible }) { Text(stringResource(if (visible) R.string.private_hide else R.string.private_reveal)) }
        Button(enabled = !busy && value.isNotEmpty(), onClick = {
            val password = value.toCharArray()
            value = ""
            visible = false
            submit(password)
        }) { Text(stringResource(R.string.private_unlock)) }
    }
}

@Composable
internal fun PrivateSecurity(legacy: Boolean, bio: Boolean, availability: Int, onAction: (CredentialTask) -> Unit) {
    val available = availability == BiometricManager.BIOMETRIC_SUCCESS
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(LocalFolioSpacing.current.sectionHeaderToContent),
    ) {
        SettingsSectionHeader(stringResource(R.string.pin_access), first = true)
        SettingsGroup {
            SettingsListItem(
                title = stringResource(if (legacy) R.string.pin_switch else R.string.pin_change),
                supporting = stringResource(if (legacy) R.string.pin_switch_row_detail else R.string.pin_change_detail),
                icon = AppIcons.Key,
                position = GroupPosition.First,
                onClick = { onAction(if (legacy) CredentialTask.Migrate else CredentialTask.Change) },
                trailing = { Icon(AppIcons.OpenChoice, null) },
            )
            val reason = when {
                available || bio -> if (bio) R.string.private_bio_row_on else R.string.private_bio_row_off
                availability == BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> R.string.private_bio_none_enrolled
                availability == BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE -> R.string.private_bio_no_hardware
                else -> R.string.pin_bio_unavailable
            }
            SettingsListItem(
                title = stringResource(R.string.private_biometric),
                supporting = stringResource(reason),
                icon = AppIcons.Biometrics,
                position = GroupPosition.Last,
                enabled = available || bio,
                checked = bio,
                // The switch changes only after authentication; completion gives the confirmation haptic.
                toggleHaptics = false,
                onClick = { onAction(if (bio) CredentialTask.DisableBiometrics else CredentialTask.EnableBiometrics) },
            )
        }
        Spacer(Modifier.height(24.dp))
    }
}
