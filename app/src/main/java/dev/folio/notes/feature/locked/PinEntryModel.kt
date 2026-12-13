package dev.folio.notes.feature.locked

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Arrays

internal enum class PinStep { Loading, Welcome, Create, Confirm, Unlock, Legacy, Migration, Biometrics, Working, Finished }
internal enum class CredentialTask { Enter, Change, Migrate, EnableBiometrics, DisableBiometrics }

internal data class PinPresentation(
    val step: PinStep = PinStep.Loading,
    val digits: Int = 0,
    val length: Int = 6,
    val mismatch: Boolean = false,
    /** The unlock gate shows the biometric view instead of the keypad. Only for [PinStep.Unlock]. */
    val biometric: Boolean = false,
)

/** Secrets never enter Compose state, the saved-state registry or a serialized navigation argument. */
internal class PinEntryModel : ViewModel() {
    private val input = CharArray(6)
    private var created = CharArray(0)
    private var current = CharArray(0)
    private val mutable = MutableStateFlow(PinPresentation())
    val state = mutable.asStateFlow()
    var task = CredentialTask.Enter
        private set
    private var autoPromptUsed = false
    fun claimAutomaticPrompt(): Boolean {
        if (autoPromptUsed || task != CredentialTask.Enter || mutable.value.step !in listOf(PinStep.Unlock, PinStep.Legacy)) return false
        autoPromptUsed = true
        return true
    }

    fun suppressAutomaticPrompt() { autoPromptUsed = true }

    /** True while the one automatic prompt of this entry has not been claimed yet. */
    val automaticPromptPending: Boolean get() = !autoPromptUsed

    // Monotonic: every attempt, fallback and clear moves it, so a stale token never matches again.
    private var attempt = 0L
    private var attemptActive = false

    /**
     * Starts a biometric attempt for the unlock gate and returns its token. The PIN gate switches to
     * the biometric view; any earlier attempt is invalidated.
     */
    fun beginBiometricAttempt(): Long {
        attempt++
        attemptActive = true
        val state = mutable.value
        if (state.step == PinStep.Unlock) {
            input.fill('\u0000')
            mutable.value = state.copy(biometric = true, digits = 0, mismatch = false)
        }
        return attempt
    }

    /** A prompt result may act only while its attempt is still the current one. */
    fun isCurrentAttempt(token: Long): Boolean = attemptActive && token == attempt

    /** The prompt for [token] ended without success: show the keypad. Stale tokens are ignored. */
    fun endBiometricAttempt(token: Long) {
        if (token == attempt) fallBackToPin()
    }

    /** Leaves the biometric view for the keypad and invalidates the running attempt, if any. */
    fun fallBackToPin() {
        attempt++
        attemptActive = false
        val state = mutable.value
        if (state.biometric) mutable.value = state.copy(biometric = false)
    }

    val initialized: Boolean get() = mutable.value.step != PinStep.Loading
    var generation: Long? = null
    var ticket: dev.folio.notes.feature.locked.data.VaultActionTicket? = null

    fun begin(step: PinStep, length: Int = 6, purpose: CredentialTask = CredentialTask.Enter, biometricFirst: Boolean = false) {
        clear()
        task = purpose
        mutable.value = PinPresentation(step, length = length,
            biometric = biometricFirst && step == PinStep.Unlock && purpose == CredentialTask.Enter)
    }

    fun step(step: PinStep, length: Int = 6) {
        input.fill('\u0000')
        mutable.value = PinPresentation(step, length = length)
    }

    fun type(digit: Int): Boolean {
        val state = mutable.value
        if (digit !in 0..9 || state.biometric || state.step !in setOf(PinStep.Create, PinStep.Confirm, PinStep.Unlock) || state.digits >= state.length) return false
        input[state.digits] = '0' + digit
        mutable.value = state.copy(digits = state.digits + 1, mismatch = false)
        return state.digits + 1 == state.length
    }

    fun erase() {
        val old = mutable.value
        if (old.digits == 0) return
        input[old.digits - 1] = '\u0000'
        mutable.value = old.copy(digits = old.digits - 1, mismatch = false)
    }

    fun continueCreation() {
        val count = mutable.value.digits
        if (mutable.value.step != PinStep.Create || count !in 4..6) return
        created.fill('\u0000')
        created = input.copyOf(count)
        step(PinStep.Confirm, count)
    }

    fun confirmed(): CharArray? {
        val old = mutable.value
        if (old.step != PinStep.Confirm || old.digits != created.size) return null
        val attempt = takeInput()
        val matches = Arrays.equals(attempt, created)
        attempt.fill('\u0000')
        if (!matches) {
            mutable.value = old.copy(digits = 0, mismatch = true)
            return null
        }
        return created.also { created = CharArray(0); step(PinStep.Working) }
    }

    fun takeInput(): CharArray = input.copyOf(mutable.value.digits).also {
        input.fill('\u0000')
        mutable.value = mutable.value.copy(digits = 0)
    }

    fun retainCurrent(value: CharArray) {
        current.fill('\u0000')
        current = value.copyOf()
    }

    fun takeCurrent(): CharArray = current.also { current = CharArray(0) }

    fun clear() {
        input.fill('\u0000')
        created.fill('\u0000')
        current.fill('\u0000')
        created = CharArray(0)
        current = CharArray(0)
        ticket = null
        attempt++
        attemptActive = false
        mutable.value = PinPresentation()
        task = CredentialTask.Enter
    }

    override fun onCleared() = clear()
}
