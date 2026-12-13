package dev.folio.notes.design

import android.annotation.SuppressLint
import android.os.Build
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalView

/** Semantic haptic events. Features describe intent; the platform controller chooses the effect. */
enum class AppHaptic {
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
) : HapticFeedbackController {
    private var lastEvent: AppHaptic? = null
    private var lastTime = Long.MIN_VALUE / 2

    override fun perform(event: AppHaptic) {
        val now = clock()
        if (event == lastEvent && now - lastTime < windowMillis) return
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
) : HapticFeedbackController {
    override fun perform(event: AppHaptic) {
        if (!enabled.value) return
        performBypassingPreference(event)
    }

    override fun performBypassingPreference(event: AppHaptic) {
        view.performHapticFeedback(constantFor(event, Build.VERSION.SDK_INT))
    }

    companion object {
        /**
         * Maps an event to the closest platform constant available on [sdk]. Every newer constant
         * is selected only behind its own [sdk] check, which Lint cannot follow through the parameter.
         */
        @SuppressLint("InlinedApi")
        fun constantFor(event: AppHaptic, sdk: Int): Int = when (event) {
            AppHaptic.Selection -> if (sdk >= 34) HapticFeedbackConstants.SEGMENT_TICK else HapticFeedbackConstants.CLOCK_TICK
            AppHaptic.ToggleOn -> if (sdk >= 34) HapticFeedbackConstants.TOGGLE_ON else HapticFeedbackConstants.CLOCK_TICK
            AppHaptic.ToggleOff -> if (sdk >= 34) HapticFeedbackConstants.TOGGLE_OFF else HapticFeedbackConstants.CLOCK_TICK
            AppHaptic.Confirm -> if (sdk >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.CONTEXT_CLICK
            AppHaptic.Reject -> if (sdk >= 30) HapticFeedbackConstants.REJECT else HapticFeedbackConstants.LONG_PRESS
            AppHaptic.LongPress -> HapticFeedbackConstants.LONG_PRESS
            AppHaptic.Threshold -> if (sdk >= 34) HapticFeedbackConstants.GESTURE_THRESHOLD_ACTIVATE else HapticFeedbackConstants.CLOCK_TICK
            AppHaptic.PinInput -> HapticFeedbackConstants.KEYBOARD_TAP
            AppHaptic.PinDelete -> HapticFeedbackConstants.KEYBOARD_TAP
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
internal fun rememberFolioHaptics(enabled: Boolean): Pair<HapticFeedbackController, State<Boolean>> {
    val view = LocalView.current
    val enabledState = rememberUpdatedState(enabled)
    val controller = remember(view) { DedupingHaptics(ViewHapticController(view, enabledState)) }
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

/** Motion policy resolved from Folio's preference and Android's animator scale. */
@Immutable
enum class MotionMode {
    Expressive,
    Reduced,
    Disabled,
    ;

    val reduced: Boolean get() = this != Expressive

    companion object {
        fun resolve(userReduceMotion: Boolean, animatorDurationScale: Float): MotionMode = when {
            animatorDurationScale == 0f -> Disabled
            userReduceMotion -> Reduced
            else -> Expressive
        }
    }
}

val LocalMotionMode = staticCompositionLocalOf { MotionMode.Expressive }
