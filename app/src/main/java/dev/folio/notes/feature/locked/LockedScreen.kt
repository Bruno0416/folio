package dev.folio.notes.feature.locked

import android.security.keystore.KeyPermanentlyInvalidatedException
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.animation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.folio.notes.R
import dev.folio.notes.app.FolioApplication
import dev.folio.notes.app.MainActivity
import dev.folio.notes.core.contracts.MarkdownEngine
import dev.folio.notes.core.model.AppearanceSettings
import dev.folio.notes.design.*
import dev.folio.notes.feature.locked.data.*
import io.github.bruno0416.motion.MotionPreset
import kotlinx.coroutines.*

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
    onMoved: () -> Unit = {},
) {
    val activity = LocalActivity.current as MainActivity
    val writes = (activity.application as FolioApplication).container.privateWrites
    val model: PinEntryModel = viewModel()
    val presented by model.state.collectAsStateWithLifecycle()
    val credential by vault.credential.collectAsStateWithLifecycle(initialValue = null)
    val open by vault.unlocked.collectAsStateWithLifecycle()
    val bio by vault.biometricEnabled.collectAsStateWithLifecycle(initialValue = false)
    val retryAt by vault.retryAt.collectAsStateWithLifecycle(initialValue = 0L)
    var wait by remember { mutableLongStateOf(0L) }
    LaunchedEffect(retryAt) {
        do {
            wait = ((retryAt - System.currentTimeMillis() + 999) / 1000).coerceAtLeast(0)
            if (wait > 0) delay(300)
        } while (wait > 0)
    }
    val generation by activity.privateSurfaceGeneration.collectAsState()
    var pendingMove by rememberSaveable(movePublicNoteId) { mutableStateOf(movePublicNoteId) }
    var requestedNote by rememberSaveable(openPrivateNoteId) { mutableStateOf(openPrivateNoteId) }
    var editorId by rememberSaveable { mutableStateOf<String?>(null) }
    var security by rememberSaveable { mutableStateOf(startInSecuritySettings) }
    var showTrash by remember { mutableStateOf(false) }
    // Private queries live only in memory and are cleared whenever the vault locks.
    var searching by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    val editorActions = remember { PrivateEditorActions() }
    var refresh by remember { mutableIntStateOf(0) }
    val motion = rememberFolioMotion(MotionPreset.Snappy)
    val saveFailed by writes.saveFailed.collectAsStateWithLifecycle()
    PrivateSurface(activity, onLeave = { model.clear(); vault.lock(); writes.flushForStop() }) {
        key(generation) {
            val scope = rememberCoroutineScope()
            val haptics = LocalFolioHaptics.current
            var busy by remember { mutableStateOf(false) }
            var feedback by remember { mutableIntStateOf(0) }
            val availability = VaultBiometrics.availability(activity)
            val available = availability == BiometricManager.BIOMETRIC_SUCCESS
            fun primary(purpose: CredentialTask = CredentialTask.Enter) {
                when (val type = credential) {
                    // Open straight on the biometric view only when the automatic prompt will follow.
                    is VaultCredential.Pin -> model.begin(PinStep.Unlock, type.length, purpose,
                        biometricFirst = purpose == CredentialTask.Enter && bio && available && model.automaticPromptPending)
                    VaultCredential.LegacyPassword -> model.begin(PinStep.Legacy, purpose = purpose)
                    VaultCredential.Unconfigured -> model.begin(PinStep.Welcome)
                    else -> return
                }
            }
            fun gate() {
                primary()
                pendingMove?.let { model.ticket = vault.beginMoveIn(it) }
            }
            DisposableEffect(activity) {
                val observer = LifecycleEventObserver { _, event ->
                    if (event == Lifecycle.Event.ON_STOP && !activity.isChangingConfigurations) model.clear()
                }
                activity.lifecycle.addObserver(observer)
                onDispose { activity.lifecycle.removeObserver(observer) }
            }
            LaunchedEffect(credential, generation) {
                if (model.generation != generation) {
                    model.clear()
                    model.generation = generation
                }
                if (credential != null && !model.initialized) gate()
                // A rotation can cancel an in-flight operation before the screen receives its result.
                if (presented.step == PinStep.Working && !busy) gate()
            }
            fun act(action: suspend () -> Unit): Job? {
                if (busy) return null
                busy = true
                feedback = 0
                return scope.launch {
                    try {
                        action()
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (failure: Exception) {
                        if (model.state.value.step == PinStep.Working) gate()
                        // A complete credential was rejected. Partial input never produces distinct feedback.
                        if (failure is VaultAuthException) haptics.perform(AppHaptic.Reject)
                        feedback = errorMessage(failure, credential is VaultCredential.Pin)
                    } finally {
                        busy = false
                    }
                }
            }
            fun finish() {
                if (model.task != CredentialTask.Enter) haptics.perform(AppHaptic.Confirm)
                model.begin(PinStep.Finished)
                requestedNote?.let { editorId = it; requestedNote = null }
            }
            suspend fun biometric(enable: Boolean, token: Long? = null) {
                val expected = activity.privateSurfaceGeneration.value
                val iv = if (enable) null else vault.biometricIv() ?: throw java.security.InvalidKeyException()
                val cipher = withContext(Dispatchers.IO) { VaultBiometrics.prepare(iv) }
                val authorized = VaultBiometrics.authenticate(activity, cipher)
                if (activity.privateSurfaceGeneration.value != expected) throw CancellationException()
                // A result that arrives after the user switched to the PIN must not unlock.
                if (token != null && !model.isCurrentAttempt(token)) throw CancellationException()
                if (enable) vault.enableBiometric(authorized, checkNotNull(model.ticket)) else vault.unlockBiometric(authorized)
            }
            suspend fun afterAuth(value: CharArray? = null, newSetup: Boolean = false) {
                when (model.task) {
                    CredentialTask.Change, CredentialTask.Migrate -> {
                        model.retainCurrent(checkNotNull(value))
                        model.step(PinStep.Create)
                    }
                    CredentialTask.EnableBiometrics -> model.step(PinStep.Biometrics)
                    CredentialTask.DisableBiometrics -> {
                        vault.disableBiometric(checkNotNull(model.ticket))
                        withContext(Dispatchers.IO) { VaultBiometrics.deleteKey() }
                        finish()
                    }
                    CredentialTask.Enter -> {
                        if (pendingMove != null) {
                            vault.moveIn(checkNotNull(model.ticket))
                            pendingMove = null
                            vault.finishSetupEnrollment()
                            // The move is the confirmed outcome, whichever credential authorized it.
                            haptics.perform(AppHaptic.Confirm)
                            onMoved()
                            return
                        }
                        // One confirmation for a typed credential or a new PIN. BiometricPrompt gives its
                        // own success feedback, so a biometric unlock (no typed value) adds none.
                        if (newSetup || value != null) haptics.perform(AppHaptic.Confirm)
                        when {
                            newSetup && available -> {
                                model.ticket = vault.beginEnrollmentAfterSetup()
                                model.step(PinStep.Biometrics)
                            }
                            credential == VaultCredential.LegacyPassword && value != null -> {
                                model.retainCurrent(value)
                                model.step(PinStep.Migration)
                            }
                            else -> { vault.finishSetupEnrollment(); finish() }
                        }
                    }
                }
            }
            var promptJob by remember { mutableStateOf<Job?>(null) }
            fun bioUnlock() {
                if (busy) return
                val token = model.beginBiometricAttempt()
                promptJob = act {
                    var unlocked = false
                    try {
                        biometric(false, token)
                        unlocked = true
                    } finally {
                        // Error, cancel, lockout or a cancelled coroutine: the keypad takes over.
                        // Retrying is manual from here; nothing prompts again on its own.
                        if (!unlocked) model.endBiometricAttempt(token)
                    }
                    afterAuth()
                } ?: run { model.endBiometricAttempt(token); null }
            }
            fun usePin() {
                model.fallBackToPin()
                promptJob?.cancel()
                promptJob = null
            }
            val gateStep = presented.step == PinStep.Unlock || presented.step == PinStep.Legacy
            LaunchedEffect(bio, available, presented.step, credential) {
                if (gateStep && model.initialized && model.task == CredentialTask.Enter && bio && available && model.claimAutomaticPrompt()) {
                    bioUnlock()
                }
            }
            fun submit(value: CharArray) {
                if (busy) { value.fill('\u0000'); return }
                act {
                    try {
                        if (credential is VaultCredential.Pin) vault.unlockPin(value) else vault.unlock(value)
                        afterAuth(value)
                    } finally { value.fill('\u0000') }
                }
            }
            fun savePin(value: CharArray) = act {
                val previous = model.takeCurrent()
                try {
                    when {
                        credential == VaultCredential.Unconfigured -> { vault.setupPin(value); afterAuth(newSetup = true) }
                        credential == VaultCredential.LegacyPassword -> { vault.migrateToPin(previous, value); finish() }
                        else -> { vault.changePin(previous, value); finish() }
                    }
                } finally { previous.fill('\u0000'); value.fill('\u0000') }
            }
            fun digit(number: Int) {
                if (busy || wait > 0 || !model.type(number)) { if (!busy && wait == 0L) feedback = 0; return }
                when (model.state.value.step) {
                    PinStep.Create -> model.continueCreation()
                    PinStep.Confirm -> {
                        // Only a complete, mismatched confirmation is rejected.
                        model.confirmed()?.let(::savePin)
                        if (model.state.value.mismatch) haptics.perform(AppHaptic.Reject)
                    }
                    PinStep.Unlock -> submit(model.takeInput())
                    else -> Unit
                }
            }
            fun closeSearch() { searching = false; query = "" }
            // The vault locks on stop; drop the private query at the same moment instead of waiting for
            // the next frame, which Compose does not produce while the activity is in the background.
            DisposableEffect(activity) {
                val observer = LifecycleEventObserver { _, event ->
                    if (event == Lifecycle.Event.ON_STOP && !activity.isChangingConfigurations) closeSearch()
                }
                activity.lifecycle.addObserver(observer)
                onDispose {
                    activity.lifecycle.removeObserver(observer)
                    closeSearch()
                }
            }
            fun leave() { closeSearch(); model.clear(); vault.lock(); writes.flushForStop(); onExit() }
            fun lockNow() { closeSearch(); vault.lock(); writes.flushForStop(); gate() }
            fun back() {
                if (busy) { leave(); return }
                if (searching) { closeSearch(); return }
                when {
                    presented.step == PinStep.Confirm -> model.step(PinStep.Create)
                    presented.step == PinStep.Create && credential == VaultCredential.Unconfigured -> model.begin(PinStep.Welcome)
                    presented.step in listOf(PinStep.Create, PinStep.Migration, PinStep.Biometrics) && open -> {
                        model.clear(); model.begin(PinStep.Finished)
                    }
                    presented.step != PinStep.Finished -> leave()
                    editorId != null -> act { writes.flush(); editorId = null; refresh++ }
                    security && !startInSecuritySettings -> security = false
                    showTrash -> showTrash = false
                    else -> leave()
                }
            }
            BackHandler { back() }
            val showPrivate = open && presented.step == PinStep.Finished && generation == model.generation
            LaunchedEffect(showPrivate, editorId, security, showTrash) {
                if (!showPrivate || editorId != null || security) closeSearch()
            }
            Scaffold(topBar = {
                AnimatedContent(
                    targetState = searching && showPrivate,
                    transitionSpec = { motion.fadeThrough() },
                    label = "Private search toolbar",
                ) { searchBar ->
                    if (searchBar) {
                        FolioSearchTopBar(
                            query = query,
                            onQueryChange = { query = it },
                            onClear = { query = "" },
                            onClose = ::closeSearch,
                            placeholder = stringResource(R.string.private_search_placeholder),
                            closeDescription = stringResource(R.string.private_close_search),
                            clearDescription = stringResource(R.string.private_clear_search),
                        )
                    } else TopAppBar(
                        title = { Text(stringResource(if (security && showPrivate) R.string.private_security else if (showTrash && showPrivate) R.string.private_trash else R.string.private_section)) },
                        navigationIcon = { IconButton(onClick = haptics.withFeedback(AppHaptic.Navigation, ::back)) { Icon(AppIcons.ArrowBack, stringResource(R.string.private_back)) } },
                        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
                        actions = {
                            if (showPrivate) {
                                val library = editorId == null && !security
                                if (library) {
                                    IconButton(onClick = haptics.withFeedback(AppHaptic.Tap) { searching = true }) { Icon(AppIcons.Search, stringResource(R.string.private_search)) }
                                }
                                IconButton(onClick = haptics.withFeedback(AppHaptic.Confirm) { model.suppressAutomaticPrompt(); lockNow() }) {
                                    Icon(AppIcons.Lock, stringResource(R.string.private_lock_now))
                                }
                                if (library || editorId != null) {
                                    var menu by remember { mutableStateOf(false) }
                                    Box {
                                        IconButton(onClick = haptics.withFeedback(AppHaptic.Tap) { menu = true }) {
                                            Icon(AppIcons.MoreVert, stringResource(if (editorId != null) R.string.private_actions else R.string.private_more_options))
                                        }
                                        FolioMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                            if (editorId != null) {
                                                FolioMenuItem(
                                                    text = { Text(stringResource(R.string.private_to_public)) }, first = true,
                                                    leadingIcon = { Icon(AppIcons.LockRegular, null) },
                                                    onClick = { menu = false; editorActions.publish?.invoke() },
                                                )
                                                FolioMenuItem(
                                                    text = { Text(stringResource(R.string.private_trash_action)) }, last = true, destructive = true,
                                                    leadingIcon = { Icon(AppIcons.Delete, null) },
                                                    // The editor plays Confirm once the vault has trashed the note.
                                                    haptic = AppHaptic.Tap,
                                                    onClick = { menu = false; editorActions.trash?.invoke() },
                                                )
                                            } else {
                                                FolioMenuItem(
                                                    text = { Text(stringResource(if (showTrash) R.string.private_section else R.string.private_trash)) }, first = true,
                                                    leadingIcon = { Icon(if (showTrash) AppIcons.Description else AppIcons.Delete, null) },
                                                    haptic = AppHaptic.Navigation,
                                                    onClick = { menu = false; showTrash = !showTrash },
                                                )
                                                FolioMenuItem(
                                                    text = { Text(stringResource(R.string.private_security)) }, last = true,
                                                    leadingIcon = { Icon(AppIcons.Settings, null) },
                                                    haptic = AppHaptic.Navigation,
                                                    onClick = { menu = false; security = true },
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        },
                    )
                }
            }) { padding ->
                Column(Modifier.fillMaxSize().padding(padding)) {
                    val pinPanel = presented.step in listOf(PinStep.Unlock, PinStep.Create, PinStep.Confirm)
                    if (feedback != 0 && !pinPanel) Text(stringResource(feedback), Modifier.padding(horizontal = 20.dp).semantics { liveRegion = LiveRegionMode.Polite })
                    if (saveFailed) {
                        Text(stringResource(R.string.private_save_issue), Modifier.padding(horizontal = 16.dp))
                        TextButton(onClick = haptics.withFeedback(AppHaptic.Tap) { writes.retry() }) { Text(stringResource(R.string.private_retry)) }
                    }
                    if (!showPrivate) {
                        if (credential == null || credential == VaultCredential.Unsupported || !model.initialized) {
                            if (credential == VaultCredential.Unsupported) Text(stringResource(R.string.pin_corrupt))
                        } else {
                            AnimatedContent(targetState = presented.step, transitionSpec = {
                                motion.content {
                                    val sign = if (targetState.ordinal >= initialState.ordinal) 1 else -1
                                    (slideInHorizontally(motion.spatial()) { sign * it / 12 } + fadeIn(motion.effects()))
                                        .togetherWith(fadeOut(motion.effects()))
                                }
                            }, label = "Private authentication") { page ->
                                when (page) {
                                    PinStep.Welcome -> GateIntro() { model.step(PinStep.Create) }
                                    PinStep.Create, PinStep.Confirm, PinStep.Unlock -> PinPanel(
                                        presented.copy(step = page), busy || presented.step != page, feedback, wait,
                                        ::digit, model::erase, model::continueCreation,
                                        if (page == PinStep.Unlock && model.task == CredentialTask.Enter && bio && available) ::bioUnlock else null,
                                        onUsePin = ::usePin,
                                    )
                                    PinStep.Legacy -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp)) {
                                        GateHeading(stringResource(R.string.private_locked))
                                        LegacyPasswordForm(busy || wait > 0, ::submit)
                                        if (wait > 0) Text(stringResource(R.string.pin_wait, wait))
                                        if (model.task == CredentialTask.Enter && bio && available) TextButton(onClick = haptics.withFeedback(AppHaptic.Tap) { bioUnlock() }) { Text(stringResource(R.string.private_biometric)) }
                                    }
                                    PinStep.Migration, PinStep.Biometrics -> GateChoice(
                                        if (page == PinStep.Migration) R.string.pin_switch else R.string.pin_quick,
                                        if (page == PinStep.Migration) R.string.pin_switch_detail else R.string.pin_quick_detail,
                                        if (page == PinStep.Migration) R.string.pin_create else R.string.private_biometric,
                                        enabled = !busy,
                                        accept = {
                                            if (page == PinStep.Migration) model.step(PinStep.Create)
                                            else act { biometric(true); finish() }
                                        },
                                        skip = { vault.finishSetupEnrollment(); model.takeCurrent().fill('\u0000'); finish() },
                                    )
                                    PinStep.Loading, PinStep.Working -> FolioLoadingState(Modifier.fillMaxSize())
                                    PinStep.Finished -> Unit
                                }
                            }
                        }
                    } else {
                        // Outgoing decrypted composables are removed immediately when authorization is revoked.
                        key(editorId, security, showTrash) {
                            AnimatedVisibility(visibleState = remember { androidx.compose.animation.core.MutableTransitionState(false).apply { targetState = true } },
                                enter = motion.enter { fadeIn(motion.effects()) + slideInHorizontally(motion.spatial()) { it / 16 } }) {
                                when {
                                    security -> PrivateSecurity(credential == VaultCredential.LegacyPassword, bio, availability) { task ->
                                        primary(task)
                                        if (task == CredentialTask.EnableBiometrics || task == CredentialTask.DisableBiometrics) {
                                            model.ticket = vault.beginBiometricChange(task == CredentialTask.EnableBiometrics)
                                        } else vault.lock()
                                    }
                                    editorId != null -> PrivateEditor(vault, writes, editorId!!, markdownEngine, appearance, editorActions, onClose = { editorId = null; refresh++ })
                                    else -> PrivateLibrary(vault, writes, refresh, showTrash, query, appearance, markdownEngine,
                                        onOpen = { editorId = it }, onNew = { act { editorId = vault.createNote().id } },
                                        onRefresh = { refresh++ }, act = ::act)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun errorMessage(failure: Exception, pin: Boolean): Int = when (failure) {
    is VaultAuthException -> if (pin) R.string.pin_wrong else R.string.private_wrong
    is VaultRetryException -> R.string.private_retry_later
    is VaultDeviceKeyException -> R.string.pin_key_missing
    is VaultCorruptException -> R.string.pin_corrupt
    is KeyPermanentlyInvalidatedException, is java.security.InvalidKeyException -> R.string.pin_bio_changed
    is BiometricFailure -> when (failure.code) {
        BiometricPrompt.ERROR_USER_CANCELED, BiometricPrompt.ERROR_NEGATIVE_BUTTON, BiometricPrompt.ERROR_CANCELED -> 0
        BiometricPrompt.ERROR_LOCKOUT, BiometricPrompt.ERROR_LOCKOUT_PERMANENT, BiometricPrompt.ERROR_HW_UNAVAILABLE -> R.string.pin_bio_busy
        BiometricPrompt.ERROR_NO_BIOMETRICS -> R.string.private_bio_missing
        else -> R.string.pin_bio_unavailable
    }
    else -> R.string.private_error
}
