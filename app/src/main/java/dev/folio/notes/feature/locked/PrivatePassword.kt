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
import androidx.compose.ui.unit.dp
import dev.folio.notes.R
import dev.folio.notes.design.AppIcons

@Composable
internal fun GateHeading(text: String) {
    Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.secondaryContainer) {
        Icon(AppIcons.Lock, null, Modifier.padding(18.dp).size(32.dp))
    }
    Spacer(Modifier.height(16.dp))
    Text(text, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
}

@Composable
internal fun GateIntro(setup: Boolean, onAction: () -> Unit) {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        GateHeading(stringResource(if (setup) R.string.private_protect else R.string.private_locked))
        Spacer(Modifier.height(8.dp))
        Text(stringResource(R.string.private_intro))
        Spacer(Modifier.height(16.dp))
        Button(onClick = onAction) { Text(stringResource(R.string.private_setup)) }
    }
}

@Composable
internal fun PasswordForm(
    setup: Boolean,
    changing: Boolean,
    busy: Boolean,
    scroll: Boolean = true,
    submit: (CharArray, CharArray) -> Unit,
) {
    var old by remember { mutableStateOf("") }
    var value by remember { mutableStateOf("") }
    var repeat by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    val configuring = setup || changing
    val transform = if (visible) VisualTransformation.None else PasswordVisualTransformation()
    val keyboard = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false)
    val modifier = if (scroll) Modifier.verticalScroll(rememberScrollState()).padding(20.dp) else Modifier
    Column(modifier.fillMaxWidth().imePadding(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (changing) OutlinedTextField(old, { old = it }, Modifier.fillMaxWidth(), singleLine = true, keyboardOptions = keyboard,
            visualTransformation = transform, label = { Text(stringResource(R.string.private_old)) })
        OutlinedTextField(value, { value = it }, Modifier.fillMaxWidth(), singleLine = true, keyboardOptions = keyboard,
            visualTransformation = transform, label = { Text(stringResource(if (changing) R.string.private_new else R.string.private_password)) })
        if (configuring) {
            Text(stringResource(R.string.private_password_hint), style = MaterialTheme.typography.bodySmall)
            OutlinedTextField(repeat, { repeat = it }, Modifier.fillMaxWidth(), singleLine = true, keyboardOptions = keyboard,
                visualTransformation = transform, label = { Text(stringResource(R.string.private_confirm)) },
                isError = repeat.isNotEmpty() && repeat != value)
            if (repeat.isNotEmpty() && value != repeat) Text(stringResource(R.string.private_mismatch), color = MaterialTheme.colorScheme.error)
        }
        TextButton(onClick = { visible = !visible }) { Text(stringResource(if (visible) R.string.private_hide else R.string.private_reveal)) }
        if (setup) Text(stringResource(R.string.private_recovery), style = MaterialTheme.typography.bodyMedium)
        Button(
            enabled = !busy && value.isNotEmpty() && (!configuring || (value.codePointCount(0, value.length) >= 12 && value == repeat)) && (!changing || old.isNotEmpty()),
            onClick = {
                val password = value.toCharArray()
                val current = old.toCharArray()
                value = ""
                repeat = ""
                old = ""
                visible = false
                submit(current, password)
            },
        ) {
            Text(stringResource(if (changing) R.string.private_change else if (setup) R.string.private_setup else R.string.private_unlock))
        }
    }
}
