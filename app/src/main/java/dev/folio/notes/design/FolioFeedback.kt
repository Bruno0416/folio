package dev.folio.notes.design

import android.annotation.SuppressLint
import android.os.Build
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalView

/** Semantic haptic events. Features describe intent; the platform controller chooses the effect. */
enum class AppHaptic {
    /** An explicit press that opens, creates or reveals something: a card, the FAB, a menu, a sheet. */
    Tap,

    /** An explicit press that moves to another screen or back: Settings, Locked, the drawer, close. */
    Navigation,

    /** A different value was chosen in a single-choice control. */
    Selection,
    ToggleOn,
    ToggleOff,

    /** A user-initiated operation completed successfully. */
    Confirm,

    /** A complete credential or input was rejected. */
    Reject,
    LongPress,

    /** A gesture crossed a meaningful commit threshold. */
    Threshold,
    PinInput,
    PinDelete,
}

/** Performs semantic haptic feedback. Implementations never block and never throw. */
fun interface HapticFeedbackController {
    fun perform(event: AppHaptic)

    /**
     * Performs [event] even while Folio's preference is off. Used only for the single confirmation
     * when the user turns haptics on. Android's own touch feedback setting is still honoured.
     */
    fun performBypassingPreference(event: AppHaptic) = perform(event)
}

/** Why a haptic request did or did not reach Android. It never describes user content. */
enum class HapticOutcome {
    /** Sent to `View.performHapticFeedback`, which accepted it. */
    Dispatched,

    /** Sent to Android, which refused it: the system setting is off, the view disables haptics or there is no vibrator. */
    RefusedByPlatform,

    /** Folio's Haptic feedback setting is off. Nothing was sent. */
    DisabledInFolio,

    /** An identical event arrived within the deduplication window. Nothing was sent. */
    Deduplicated,

    /** The window's view is not attached. Nothing was sent. */
    ViewDetached,
}

/**
 * Development-only observer of haptic requests: the semantic event, the platform constant chosen
 * for it and the outcome. Release builds install none. Implementations must not log user content.
 */
fun interface HapticTraceSink {
    fun record(event: AppHaptic, constant: Int?, outcome: HapticOutcome)
}

/** Wraps [action] so that [event] plays first and the action runs immediately after. */
fun HapticFeedbackController.withFeedback(event: AppHaptic, action: () -> Unit): () -> Unit = {
    perform(event)
    action()
}

/** Controller for tests, previews and devices without haptic support. */
object NoOpHaptics : HapticFeedbackController {
    override fun perform(event: AppHaptic) = Unit
}

/** Effective haptics: allowed only when both Folio's preference and Android's touch feedback allow them. */
object HapticPolicy {
    fun allows(folioEnabled: Boolean, systemEnabled: Boolean): Boolean = folioEnabled && systemEnabled
}

/**
 * Drops duplicate events that arrive within [windowMillis] of an identical event, which happens
 * when one press propagates through nested controls. Distinct events are never dropped.
 */
class DedupingHaptics(
    private val delegate: HapticFeedbackController,
    private val windowMillis: Long = 60L,
    private val clock: () -> Long = SystemClock::uptimeMillis,
    private val trace: HapticTraceSink? = null,
) : HapticFeedbackController {
    private var lastEvent: AppHaptic? = null
    private var lastTime = Long.MIN_VALUE / 2

    override fun perform(event: AppHaptic) {
        val now = clock()
        if (event == lastEvent && now - lastTime < windowMillis) {
            trace?.record(event, null, HapticOutcome.Deduplicated)
            return
        }
        lastEvent = event
        lastTime = now
        delegate.perform(event)
    }

    override fun performBypassingPreference(event: AppHaptic) = delegate.performBypassingPreference(event)
}

/**
 * Android implementation using semantic [HapticFeedbackConstants] through the window's view.
 * View feedback honours the system touch feedback setting and needs no vibration permission.
 * The view is held only while the composition that remembered this controller is alive.
 */
internal class ViewHapticController(
    private val view: View,
    private val enabled: State<Boolean>,
    private val trace: HapticTraceSink? = null,
) : HapticFeedbackController {
    override fun perform(event: AppHaptic) {
        if (!enabled.value) {
            trace?.record(event, null, HapticOutcome.DisabledInFolio)
            return
        }
        performBypassingPreference(event)
    }

    override fun performBypassingPreference(event: AppHaptic) {
        val constant = constantFor(event, Build.VERSION.SDK_INT)
        if (!view.isAttachedToWindow) {
            trace?.record(event, constant, HapticOutcome.ViewDetached)
            return
        }
        // Without FLAG_IGNORE_GLOBAL_SETTING, Android drops the request when touch feedback is off.
        val accepted = view.performHapticFeedback(constant)
        trace?.record(event, constant, if (accepted) HapticOutcome.Dispatched else HapticOutcome.RefusedByPlatform)
    }

    companion object {
        /**
         * Maps an event to a platform constant that is perceptible on [sdk].
         *
         * Measured on API 37: `CLOCK_TICK` plays TEXTURE_TICK, `TOGGLE_ON` a TICK primitive at 0.5 and
         * `TOGGLE_OFF` a LOW_TICK at 0.2, which many motors cannot render. They are not used. Presses
         * and toggles on use `VIRTUAL_KEY` (CLICK), toggles off and selections a TICK, and outcomes
         * `CONFIRM` (CLICK) or `REJECT` (DOUBLE_CLICK). Newer constants sit behind their own [sdk]
         * check, which Lint cannot follow through the parameter.
         */
        @SuppressLint("InlinedApi")
        fun constantFor(event: AppHaptic, sdk: Int): Int = when (event) {
            AppHaptic.Tap, AppHaptic.Navigation, AppHaptic.ToggleOn -> HapticFeedbackConstants.VIRTUAL_KEY
            AppHaptic.ToggleOff -> HapticFeedbackConstants.CONTEXT_CLICK
            AppHaptic.Selection -> if (sdk >= 34) HapticFeedbackConstants.SEGMENT_TICK else HapticFeedbackConstants.CONTEXT_CLICK
            AppHaptic.Confirm -> if (sdk >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY
            AppHaptic.Reject -> if (sdk >= 30) HapticFeedbackConstants.REJECT else HapticFeedbackConstants.LONG_PRESS
            AppHaptic.LongPress -> HapticFeedbackConstants.LONG_PRESS
            AppHaptic.Threshold -> if (sdk >= 34) HapticFeedbackConstants.GESTURE_THRESHOLD_ACTIVATE else HapticFeedbackConstants.CONTEXT_CLICK
            AppHaptic.PinInput, AppHaptic.PinDelete -> HapticFeedbackConstants.KEYBOARD_TAP
        }
    }
}

/** Compose haptics used by framework components, gated by Folio's preference. */
internal class GatedHapticFeedback(
    private val delegate: HapticFeedback,
    private val enabled: State<Boolean>,
) : HapticFeedback {
    override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
        if (enabled.value) delegate.performHapticFeedback(hapticFeedbackType)
    }
}

val LocalFolioHaptics = staticCompositionLocalOf<HapticFeedbackController> { NoOpHaptics }

/** Remembers one controller per window. Preference changes update it without recreating it. */
@Composable
internal fun rememberFolioHaptics(
    enabled: Boolean,
    trace: HapticTraceSink? = null,
): Pair<HapticFeedbackController, State<Boolean>> {
    val view = LocalView.current
    val enabledState = rememberUpdatedState(enabled)
    val controller = remember(view, trace) {
        DedupingHaptics(ViewHapticController(view, enabledState, trace), trace = trace)
    }
    return controller to enabledState
}

/** Emits [AppHaptic.Selection] only when the value actually changes. */
fun <T> HapticFeedbackController.selection(previous: T, next: T) {
    if (previous != next) perform(AppHaptic.Selection)
}

/** Emits ToggleOn or ToggleOff for the new state. */
fun HapticFeedbackController.toggle(nowOn: Boolean) {
    perform(if (nowOn) AppHaptic.ToggleOn else AppHaptic.ToggleOff)
}
