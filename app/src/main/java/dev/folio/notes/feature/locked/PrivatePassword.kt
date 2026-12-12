package dev.folio.notes.feature.locked

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.folio.notes.R
import dev.folio.notes.design.AppIcons

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun GateHeading(text: String) {
    Surface(shape = MaterialShapes.Cookie9Sided.toShape(), color = MaterialTheme.colorScheme.secondaryContainer) {
        Icon(AppIcons.Lock, null, Modifier.padding(16.dp).size(28.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer)
    }
    Spacer(Modifier.height(14.dp))
    Text(text, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center,
        modifier = Modifier.semantics { heading() })
}

@Composable
internal fun GateIntro(onAction: () -> Unit) {
    GateChoice(R.string.pin_intro_title, R.string.pin_intro_detail, R.string.pin_create,
        enabled = true, accept = onAction, skip = null)
}

@Composable
internal fun GateChoice(title: Int, detail: Int, action: Int, enabled: Boolean, accept: () -> Unit, skip: (() -> Unit)?) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val height = maxHeight
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = height).padding(24.dp),
            verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            GateHeading(stringResource(title))
            Text(stringResource(detail), Modifier.widthIn(max = 340.dp).padding(vertical = 12.dp),
                textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Button(onClick = accept, enabled = enabled) { Text(stringResource(action)) }
            if (skip != null) TextButton(onClick = skip, enabled = enabled) { Text(stringResource(R.string.pin_not_now)) }
        }
    }
}

@Composable
internal fun LegacyPasswordForm(busy: Boolean, submit: (CharArray) -> Unit) {
    var value by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().imePadding(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(value, { value = it }, Modifier.fillMaxWidth(), singleLine = true,
            visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
            label = { Text(stringResource(R.string.private_password)) })
        TextButton(onClick = { visible = !visible }) { Text(stringResource(if (visible) R.string.private_hide else R.string.private_reveal)) }
        Button(enabled = !busy && value.isNotEmpty(), onClick = {
            val password = value.toCharArray()
            value = ""
            visible = false
            submit(password)
        }) { Text(stringResource(R.string.private_unlock)) }
    }
}

@Composable
internal fun PrivateSecurity(legacy: Boolean, bio: Boolean, available: Boolean, onAction: (CredentialTask) -> Unit) {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(stringResource(R.string.pin_access), Modifier.padding(bottom = 8.dp), style = MaterialTheme.typography.titleSmall)
        Surface(onClick = { onAction(if (legacy) CredentialTask.Migrate else CredentialTask.Change) },
            shape = androidx.compose.foundation.shape.RoundedCornerShape(24.dp, 24.dp, 4.dp, 4.dp),
            color = MaterialTheme.colorScheme.surfaceContainer) {
            ListItem(headlineContent = { Text(stringResource(if (legacy) R.string.pin_switch else R.string.pin_change)) },
                leadingContent = { Icon(AppIcons.Lock, null) }, trailingContent = { Icon(AppIcons.OpenChoice, null) },
                colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer))
        }
        Surface(onClick = { onAction(if (bio) CredentialTask.DisableBiometrics else CredentialTask.EnableBiometrics) },
            enabled = available || bio, shape = androidx.compose.foundation.shape.RoundedCornerShape(4.dp, 4.dp, 24.dp, 24.dp),
            color = MaterialTheme.colorScheme.surfaceContainer) {
            ListItem(headlineContent = { Text(stringResource(if (bio) R.string.private_bio_off else R.string.private_biometric)) },
                supportingContent = if (!available) { { Text(stringResource(R.string.pin_bio_unavailable)) } } else null,
                leadingContent = { Icon(AppIcons.LockRegular, null) }, trailingContent = { Icon(AppIcons.OpenChoice, null) },
                colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer))
        }
    }
}
