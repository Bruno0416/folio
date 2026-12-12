package dev.folio.notes.feature.locked

import android.security.keystore.KeyPermanentlyInvalidatedException
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.folio.notes.R
import dev.folio.notes.app.FolioApplication
import dev.folio.notes.app.MainActivity
import dev.folio.notes.core.contracts.MarkdownEngine
import dev.folio.notes.core.model.AppearanceSettings
import dev.folio.notes.design.AppIcons
import dev.folio.notes.feature.locked.data.VaultAuthException
import dev.folio.notes.feature.locked.data.VaultRepository
import dev.folio.notes.feature.locked.data.VaultRetryException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LockedScreen(
    vault: VaultRepository,
    markdownEngine: MarkdownEngine,
    appearance: AppearanceSettings,
    onExit: () -> Unit,
    movePublicNoteId: String? = null,
    openPrivateNoteId: String? = null,
    startInSecuritySettings: Boolean = false,
) {
    val activity = LocalActivity.current as MainActivity
    val writes = (activity.application as FolioApplication).container.privateWrites
    // Only opaque navigation IDs and UI mode survive Android configuration recreation.
    var pendingMove by rememberSaveable(movePublicNoteId) { mutableStateOf(movePublicNoteId) }
    var requestedNote by rememberSaveable(openPrivateNoteId) { mutableStateOf(openPrivateNoteId) }
    var editorId by rememberSaveable { mutableStateOf<String?>(null) }
    var security by rememberSaveable { mutableStateOf(startInSecuritySettings) }
    val generation by activity.privateSurfaceGeneration.collectAsState()
    PrivateSurface(activity, onLeave = { vault.lock(); writes.flushForStop() }) {
        key(generation) {
        val configured by vault.configured.collectAsStateWithLifecycle(initialValue = null)
        val open by vault.unlocked.collectAsStateWithLifecycle()
        val bio by vault.biometricEnabled.collectAsStateWithLifecycle(initialValue = false)
        val saveFailed by writes.saveFailed.collectAsStateWithLifecycle()
        val scope = rememberCoroutineScope()
        var busy by remember { mutableStateOf(false) }
        var feedback by remember { mutableIntStateOf(0) }
        var settingPassword by remember { mutableStateOf(false) }
        var showRecovery by remember { mutableStateOf(false) }
        var refresh by remember { mutableIntStateOf(0) }
        var showTrash by remember { mutableStateOf(false) }
        val act: (suspend () -> Unit) -> Unit = { action ->
            if (!busy) {
                busy = true
                feedback = 0
                scope.launch {
                    try {
                        action()
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (failure: Exception) {
                        feedback = errorMessage(failure)
                    } finally {
                        busy = false
                    }
                }
            }
        }
        fun leave() {
            vault.lock()
            writes.flushForStop()
            onExit()
        }
        fun back() {
            when {
                open && editorId != null -> act { writes.flush(); editorId = null; refresh++ }
                settingPassword -> settingPassword = false
                open && security && !startInSecuritySettings -> security = false
                open && showTrash -> showTrash = false
                else -> leave()
            }
        }
        BackHandler { back() }
        LaunchedEffect(open) {
            if (!open) {
                settingPassword = false
                showTrash = false
            } else {
                try {
                    pendingMove?.let { id -> vault.moveIn(id); pendingMove = null; refresh++; feedback = R.string.private_moved }
                    requestedNote?.let { id -> editorId = id; requestedNote = null }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    feedback = R.string.private_error
                }
            }
        }
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(stringResource(if (security && open) R.string.private_security else if (showTrash && open) R.string.private_trash else R.string.private_section)) },
                    navigationIcon = {
                        IconButton(onClick = { back() }) { Icon(AppIcons.ArrowBack, stringResource(R.string.private_back)) }
                    },
                    actions = {
                        if (open) {
                            if (editorId == null && !security) {
                                IconButton(onClick = { showTrash = !showTrash }) { Icon(if (showTrash) AppIcons.Description else AppIcons.Delete, stringResource(if (showTrash) R.string.private_section else R.string.private_trash)) }
                                IconButton(onClick = { security = true }) { Icon(AppIcons.Settings, stringResource(R.string.private_security)) }
                            }
                            IconButton(onClick = { vault.lock(); writes.flushForStop() }) { Icon(AppIcons.Lock, stringResource(R.string.private_lock_now)) }
                        }
                    },
                )
            },
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(padding)) {
                if (feedback != 0) Text(stringResource(feedback), Modifier.padding(horizontal = 16.dp).semantics { liveRegion = LiveRegionMode.Polite })
                if (saveFailed) {
                    Text(stringResource(R.string.private_save_issue), Modifier.padding(horizontal = 16.dp))
                    TextButton(onClick = { writes.retry() }) { Text(stringResource(R.string.private_retry)) }
                }
                when {
                    configured == null -> Unit
                    configured == false && !settingPassword -> GateIntro(true) { settingPassword = true }
                    configured == false -> PasswordForm(setup = true, changing = false, busy = busy) { _, password ->
                        act {
                            try {
                                vault.setup(password)
                                settingPassword = false
                                security = true
                                showRecovery = true
                            } finally { password.fill('\u0000') }
                        }
                    }
                    !open -> Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp)) {
                        GateHeading(stringResource(R.string.private_locked))
                        PasswordForm(false, false, busy, scroll = false) { _, password ->
                            act { try { vault.unlock(password) } finally { password.fill('\u0000') } }
                        }
                        if (bio) TextButton(enabled = !busy, onClick = {
                            act {
                                val promptGeneration = activity.privateSurfaceGeneration.value
                                val iv = vault.biometricIv() ?: throw java.security.InvalidKeyException()
                                val cipher = withContext(Dispatchers.IO) { VaultBiometrics.prepare(iv) }
                                val authorized = VaultBiometrics.authenticate(activity, cipher)
                                if (activity.privateSurfaceGeneration.value == promptGeneration) vault.unlockBiometric(authorized)
                            }
                        }) { Text(stringResource(R.string.private_biometric)) }
                    }
                    security && settingPassword -> PasswordForm(false, true, busy) { old, password ->
                        act {
                            try {
                                vault.changePassword(old, password)
                                settingPassword = false
                                feedback = R.string.private_updated
                            } finally { old.fill('\u0000'); password.fill('\u0000') }
                        }
                    }
                    security -> {
                        val biometricStatus = VaultBiometrics.availability(activity)
                        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (showRecovery) {
                                Text(stringResource(R.string.private_recovery))
                                TextButton(onClick = { showRecovery = false; security = false }) { Text(stringResource(R.string.private_section)) }
                            }
                            FilledTonalButton(enabled = !busy, onClick = { settingPassword = true }) { Text(stringResource(R.string.private_change)) }
                            Button(enabled = !busy && (bio || biometricStatus == BiometricManager.BIOMETRIC_SUCCESS), onClick = {
                                act {
                                    if (bio) {
                                        vault.disableBiometric()
                                        withContext(Dispatchers.IO) { VaultBiometrics.deleteKey() }
                                        feedback = R.string.private_bio_disabled
                                    } else {
                                        val promptGeneration = activity.privateSurfaceGeneration.value
                                        val cipher = withContext(Dispatchers.IO) { VaultBiometrics.prepare(null) }
                                        val authorized = VaultBiometrics.authenticate(activity, cipher)
                                        if (activity.privateSurfaceGeneration.value != promptGeneration) throw CancellationException()
                                        vault.enableBiometric(authorized)
                                        feedback = R.string.private_bio_enabled
                                    }
                                }
                            }) { Text(stringResource(if (bio) R.string.private_bio_off else R.string.private_biometric)) }
                            if (!bio && biometricStatus != BiometricManager.BIOMETRIC_SUCCESS) {
                                Text(stringResource(when (biometricStatus) {
                                    BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> R.string.private_bio_missing
                                    BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE -> R.string.private_bio_busy
                                    else -> R.string.private_bio_unavailable
                                }))
                            }
                        }
                    }
                    editorId != null -> key(editorId) {
                        PrivateEditor(vault, writes, editorId!!, markdownEngine, appearance, onClose = { editorId = null; refresh++ })
                    }
                    else -> PrivateLibrary(
                        vault, writes, refresh, showTrash, appearance, markdownEngine,
                        onOpen = { editorId = it },
                        onNew = { act { editorId = vault.createNote().id } },
                        onRefresh = { refresh++ },
                        act = act,
                    )
                }
            }
        }
        }
    }
}

private fun errorMessage(failure: Exception): Int = when (failure) {
    is VaultAuthException -> R.string.private_wrong
    is VaultRetryException -> R.string.private_retry_later
    is KeyPermanentlyInvalidatedException, is java.security.InvalidKeyException -> R.string.private_bio_invalid
    is BiometricFailure -> when (failure.code) {
        BiometricPrompt.ERROR_USER_CANCELED, BiometricPrompt.ERROR_NEGATIVE_BUTTON, BiometricPrompt.ERROR_CANCELED -> 0
        BiometricPrompt.ERROR_LOCKOUT, BiometricPrompt.ERROR_LOCKOUT_PERMANENT, BiometricPrompt.ERROR_HW_UNAVAILABLE -> R.string.private_bio_busy
        BiometricPrompt.ERROR_NO_BIOMETRICS -> R.string.private_bio_missing
        else -> R.string.private_bio_unavailable
    }
    else -> R.string.private_error
}
