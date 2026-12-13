package dev.folio.notes.design

import android.view.HapticFeedbackConstants
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Records events the way the Android controller would perform them, including the preference gate. */
internal class RecordingHaptics(var folioEnabled: Boolean = true, var systemEnabled: Boolean = true) : HapticFeedbackController {
    val events = mutableListOf<AppHaptic>()
    override fun perform(event: AppHaptic) {
        if (HapticPolicy.allows(folioEnabled, systemEnabled)) events += event
    }
    override fun performBypassingPreference(event: AppHaptic) {
        if (systemEnabled) events += event
    }
}

class FolioFeedbackTest {

    @Test
    fun policyMatrixAllowsOnlyWhenBothPreferencesAreOn() {
        assertTrue(HapticPolicy.allows(folioEnabled = true, systemEnabled = true))
        assertFalse(HapticPolicy.allows(folioEnabled = true, systemEnabled = false))
        assertFalse(HapticPolicy.allows(folioEnabled = false, systemEnabled = true))
        assertFalse(HapticPolicy.allows(folioEnabled = false, systemEnabled = false))
    }

    @Test
    fun disabledPreferenceSuppressesEveryEvent() {
        val recorder = RecordingHaptics(folioEnabled = false)
        AppHaptic.entries.forEach(recorder::perform)
        assertTrue(recorder.events.isEmpty())
    }

    @Test
    fun enablingHapticsGivesOneConfirmationButSystemSettingStillWins() {
        val recorder = RecordingHaptics(folioEnabled = false)
        recorder.performBypassingPreference(AppHaptic.ToggleOn)
        assertEquals(listOf(AppHaptic.ToggleOn), recorder.events)
        val silent = RecordingHaptics(folioEnabled = false, systemEnabled = false)
        silent.performBypassingPreference(AppHaptic.ToggleOn)
        assertTrue(silent.events.isEmpty())
    }

    @Test
    fun duplicateEventsFromOnePressAreDropped() {
        var now = 1_000L
        val recorder = RecordingHaptics()
        val haptics = DedupingHaptics(recorder, windowMillis = 60L, clock = { now })
        haptics.perform(AppHaptic.ToggleOn)
        now += 5
        haptics.perform(AppHaptic.ToggleOn)
        now += 5
        haptics.perform(AppHaptic.Confirm)
        now += 100
        haptics.perform(AppHaptic.Confirm)
        assertEquals(listOf(AppHaptic.ToggleOn, AppHaptic.Confirm, AppHaptic.Confirm), recorder.events)
    }

    @Test
    fun repeatedPinDigitsAreEachDeliveredWhenTypedAtHumanSpeed() {
        var now = 0L
        val recorder = RecordingHaptics()
        val haptics = DedupingHaptics(recorder, clock = { now })
        repeat(6) { haptics.perform(AppHaptic.PinInput); now += 120 }
        assertEquals(6, recorder.events.size)
    }

    @Test
    fun selectionOnlyFiresForADifferentValue() {
        val recorder = RecordingHaptics()
        recorder.selection("dark", "dark")
        assertTrue(recorder.events.isEmpty())
        recorder.selection("dark", "amoled")
        assertEquals(listOf(AppHaptic.Selection), recorder.events)
    }

    @Test
    fun toggleMapsToSemanticDirection() {
        val recorder = RecordingHaptics()
        recorder.toggle(true)
        recorder.toggle(false)
        assertEquals(listOf(AppHaptic.ToggleOn, AppHaptic.ToggleOff), recorder.events)
    }

    @Test
    fun platformMappingUsesPerceptibleConstants() {
        // Measured on API 37: TOGGLE_ON plays TICK at 0.5, TOGGLE_OFF LOW_TICK at 0.2 and CLOCK_TICK
        // TEXTURE_TICK, which many motors cannot render. None of them may be selected.
        val weak = setOf(
            HapticFeedbackConstants.TOGGLE_ON,
            HapticFeedbackConstants.TOGGLE_OFF,
            HapticFeedbackConstants.CLOCK_TICK,
            HapticFeedbackConstants.SEGMENT_FREQUENT_TICK,
        )
        for (sdk in 26..37) {
            AppHaptic.entries.forEach { event ->
                assertFalse("$event on $sdk", ViewHapticController.constantFor(event, sdk) in weak)
            }
        }
        assertEquals(HapticFeedbackConstants.VIRTUAL_KEY, ViewHapticController.constantFor(AppHaptic.Tap, 37))
        assertEquals(HapticFeedbackConstants.VIRTUAL_KEY, ViewHapticController.constantFor(AppHaptic.Navigation, 37))
        assertEquals(HapticFeedbackConstants.VIRTUAL_KEY, ViewHapticController.constantFor(AppHaptic.ToggleOn, 34))
        assertEquals(HapticFeedbackConstants.CONTEXT_CLICK, ViewHapticController.constantFor(AppHaptic.ToggleOff, 36))
        assertEquals(HapticFeedbackConstants.SEGMENT_TICK, ViewHapticController.constantFor(AppHaptic.Selection, 34))
        assertEquals(HapticFeedbackConstants.CONTEXT_CLICK, ViewHapticController.constantFor(AppHaptic.Selection, 33))
        assertEquals(HapticFeedbackConstants.CONFIRM, ViewHapticController.constantFor(AppHaptic.Confirm, 30))
        assertEquals(HapticFeedbackConstants.REJECT, ViewHapticController.constantFor(AppHaptic.Reject, 30))
        assertEquals(HapticFeedbackConstants.GESTURE_THRESHOLD_ACTIVATE, ViewHapticController.constantFor(AppHaptic.Threshold, 34))
        assertEquals(
            ViewHapticController.constantFor(AppHaptic.PinInput, 37),
            ViewHapticController.constantFor(AppHaptic.PinDelete, 37),
        )
    }

    @Test
    fun platformMappingFallsBackOnOlderAndroid() {
        AppHaptic.entries.forEach { event ->
            val constant = ViewHapticController.constantFor(event, 26)
            assertTrue(
                "$event uses an API 26 constant",
                constant in setOf(
                    HapticFeedbackConstants.VIRTUAL_KEY,
                    HapticFeedbackConstants.CONTEXT_CLICK,
                    HapticFeedbackConstants.LONG_PRESS,
                    HapticFeedbackConstants.KEYBOARD_TAP,
                ),
            )
        }
    }

    @Test
    fun withFeedbackPlaysOnceBeforeTheAction() {
        val recorder = RecordingHaptics()
        val order = mutableListOf<String>()
        val click = recorder.withFeedback(AppHaptic.Tap) { order += "action:${recorder.events.size}" }
        click()
        assertEquals(listOf(AppHaptic.Tap), recorder.events)
        assertEquals(listOf("action:1"), order)
    }

    @Test
    fun withFeedbackIsSilentWhenFolioHapticsAreOff() {
        val recorder = RecordingHaptics(folioEnabled = false)
        var ran = false
        recorder.withFeedback(AppHaptic.Tap) { ran = true }()
        assertTrue(ran)
        assertEquals(emptyList<AppHaptic>(), recorder.events)
    }

    @Test
    fun dedupingTraceReportsDroppedEvents() {
        var now = 0L
        val outcomes = mutableListOf<HapticOutcome>()
        val haptics = DedupingHaptics(
            delegate = NoOpHaptics,
            clock = { now },
            trace = { _, _, outcome -> outcomes += outcome },
        )
        haptics.perform(AppHaptic.Tap)
        now += 10
        haptics.perform(AppHaptic.Tap)
        assertEquals(listOf(HapticOutcome.Deduplicated), outcomes)
    }

    @Test
    fun reducedMotionSchemeSnapsMovementAndKeepsOnlyTheFeedbackFade() {
        assertTrue(ReducedMotionScheme.defaultSpatialSpec<Float>() is androidx.compose.animation.core.SnapSpec)
        assertTrue(ReducedMotionScheme.fastSpatialSpec<Float>() is androidx.compose.animation.core.SnapSpec)
        assertTrue(ReducedMotionScheme.slowSpatialSpec<Float>() is androidx.compose.animation.core.SnapSpec)
        assertTrue(ReducedMotionScheme.defaultEffectsSpec<Float>() is androidx.compose.animation.core.SnapSpec)
        assertTrue(ReducedMotionScheme.slowEffectsSpec<Float>() is androidx.compose.animation.core.SnapSpec)
        val fade = ReducedMotionScheme.fastEffectsSpec<Float>() as androidx.compose.animation.core.TweenSpec
        assertEquals(ReducedFeedbackFadeMillis, fade.durationMillis)
        assertTrue(materialMotionScheme(MotionMode.Reduced) === ReducedMotionScheme)
        assertTrue(materialMotionScheme(MotionMode.Disabled) === ReducedMotionScheme)
        assertFalse(materialMotionScheme(MotionMode.Expressive) === ReducedMotionScheme)
    }

    @Test
    fun motionModeHonoursSystemThenFolioPreference() {
        assertEquals(MotionMode.Expressive, MotionMode.resolve(userReduceMotion = false, animatorDurationScale = 1f))
        assertEquals(MotionMode.Reduced, MotionMode.resolve(userReduceMotion = true, animatorDurationScale = 1f))
        assertEquals(MotionMode.Disabled, MotionMode.resolve(userReduceMotion = false, animatorDurationScale = 0f))
        assertEquals(MotionMode.Disabled, MotionMode.resolve(userReduceMotion = true, animatorDurationScale = 0f))
        assertFalse(MotionMode.Expressive.reduced)
        assertTrue(MotionMode.Reduced.reduced)
    }

    @Test
    fun amoledKeepsAccentsAndTonalContainersOverTrueBlack() {
        val dark = darkColorScheme(
            primary = Color(0xFFB8C3FF),
            surface = Color(0xFF121318),
            background = Color(0xFF121318),
            surfaceContainerLowest = Color(0xFF0D0E13),
            surfaceContainerLow = Color(0xFF1A1B21),
            surfaceContainer = Color(0xFF1E1F25),
            surfaceContainerHigh = Color(0xFF292A2F),
            surfaceContainerHighest = Color(0xFF34343A),
        )
        val amoled = dark.toAmoled()
        assertEquals(Color.Black.copy(alpha = 1f), amoled.background)
        assertEquals(AmoledBlack, amoled.surface)
        assertEquals(dark.primary, amoled.primary)
        assertEquals(dark.surfaceContainerHighest, amoled.surfaceContainerHighest)
        val steps = listOf(
            amoled.surface, amoled.surfaceContainerLow, amoled.surfaceContainer,
            amoled.surfaceContainerHigh, amoled.surfaceContainerHighest,
        ).map { it.luminance() }
        assertEquals(steps.sorted(), steps)
        assertEquals(steps.size, steps.toSet().size)
        assertNotEquals(amoled.surface, amoled.surfaceContainer)
    }
}
