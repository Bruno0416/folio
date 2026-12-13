package dev.folio.notes.design

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.Modifier
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.folio.notes.R
import dev.folio.notes.core.model.AppearanceSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Semantic haptic coverage of the shared pressable components: one event per explicit action,
 * none for recomposition, typing, re-selecting the current value or nested presses. Platform
 * dispatch is checked separately on the device through the debug `FolioHaptics` trace.
 */
@RunWith(AndroidJUnit4::class)
class HapticCoverageTest {
    @get:Rule val compose = createComposeRule()

    private class Recorder(var enabled: Boolean = true) : HapticFeedbackController {
        val events = mutableListOf<AppHaptic>()
        override fun perform(event: AppHaptic) {
            if (enabled) events += event
        }
    }

    private val recorder = Recorder()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private fun stage(reduceMotion: Boolean = false, content: @Composable () -> Unit) {
        compose.setContent {
            FolioTheme(settings = AppearanceSettings(reduceMotion = reduceMotion)) {
                CompositionLocalProvider(LocalFolioHaptics provides recorder) { content() }
            }
        }
        compose.waitForIdle()
    }

    private fun assertEvents(vararg expected: AppHaptic) {
        compose.runOnIdle { assertEquals(expected.toList(), recorder.events) }
        recorder.events.clear()
    }

    @Test fun cardTapOverflowAndLongPressEachEmitOnce() {
        var opened = 0
        var actions = 0
        stage {
            NoteCard(
                content = NoteCardContent("Title", "Preview", pinned = false, favorite = false),
                list = true,
                onClick = { opened++ },
                onOpenActions = { actions++ },
                modifier = Modifier.testTag("card"),
            )
        }
        compose.onNodeWithText("Preview").performClick()
        assertEvents(AppHaptic.Tap)
        // The overflow consumes its press: the card's own Tap must not play as well.
        compose.onNodeWithContentDescription(context.getString(R.string.cd_note_actions)).performClick()
        assertEvents(AppHaptic.Tap)
        // Long press uses Compose's gated long-press haptic, not a Folio event.
        compose.onNodeWithText("Preview").performTouchInput { longClick() }
        assertEvents()
        compose.runOnIdle { assertEquals(1, opened); assertEquals(2, actions) }
    }

    @Test fun radioRowIsSilentForTheActiveValueAndEmitsOnChange() {
        var selected by mutableStateOf("A")
        stage {
            Column {
                listOf("A", "B").forEachIndexed { i, v ->
                    ExpressiveRadioListItem(label = v, selected = selected == v, index = i, count = 2, onSelect = { selected = v })
                }
            }
        }
        compose.onNodeWithText("A").performClick()
        assertEvents()
        compose.onNodeWithText("B").performClick()
        assertEvents(AppHaptic.Selection)
    }

    @Test fun switchRowTogglesOnAndOffOncePerPress() {
        var checked by mutableStateOf(false)
        stage {
            SettingsListItem("Switch", null, AppIcons.Check, GroupPosition.Single, onClick = { checked = !checked }, checked = checked)
        }
        compose.onNodeWithText("Switch").performClick()
        compose.onNodeWithText("Switch").performClick()
        assertEvents(AppHaptic.ToggleOn, AppHaptic.ToggleOff)
    }

    @Test fun selectorRowAndSheetActionEmitTheirEvent() {
        stage {
            Column {
                SettingsListItem("Theme", null, AppIcons.Check, GroupPosition.First, onClick = {})
                ExpressiveSheetAction("Archive", AppIcons.Check, 0, 2, onClick = {}, haptic = AppHaptic.Confirm)
                ExpressiveSheetAction("Pick", AppIcons.Check, 1, 2, onClick = {})
            }
        }
        compose.onNodeWithText("Theme").performClick()
        compose.onNodeWithText("Archive").performClick()
        compose.onNodeWithText("Pick").performClick()
        assertEvents(AppHaptic.Tap, AppHaptic.Confirm, AppHaptic.Tap)
    }

    @Test fun segmentedGroupIsSilentForTheActiveOption() {
        var selected by mutableStateOf(0)
        stage {
            ExpressiveSegmentedGroup(
                options = listOf(SegmentedOption(0, "Grid"), SegmentedOption(1, "List")),
                selected = selected,
                onSelect = { selected = it },
            )
        }
        compose.onNodeWithText("Grid").performClick()
        assertEvents()
        compose.onNodeWithText("List").performClick()
        assertEvents(AppHaptic.Selection)
    }

    @Test fun typingAndRecompositionNeverEmit() {
        var text by mutableStateOf("")
        var ticks by mutableIntStateOf(0)
        stage {
            Column {
                Text("Recomposed $ticks")
                FolioTextField(
                    value = text,
                    onValueChange = { text = it },
                    variant = FolioTextFieldVariant.Outlined,
                    label = "Name",
                    modifier = Modifier.testTag("field"),
                )
            }
        }
        compose.onNodeWithTag("field").performTextInput("hello world")
        repeat(5) { compose.runOnIdle { ticks++ } }
        assertEvents()
    }

    @Test fun dialogButtonsEmitOnlyForExplicitButtons() {
        var showing by mutableStateOf(true)
        stage {
            if (showing) {
                FolioAlertDialog(
                    onDismissRequest = { showing = false },
                    title = "Delete?",
                    confirmButton = { TextButton(onClick = { dismiss(AppHaptic.Confirm) }) { Text("Delete") } },
                    dismissButton = { TextButton(onClick = { dismiss(AppHaptic.Tap) }) { Text("Cancel") } },
                )
            }
        }
        // Pause the clock so the second press lands while the exit motion still shows the button.
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText("Delete").performClick()
        // A second press during the exit motion is ignored together with its haptic.
        compose.onNodeWithText("Delete").performClick()
        compose.mainClock.autoAdvance = true
        assertEvents(AppHaptic.Confirm)
    }

    @Test fun disabledPreferenceStopsTheAndroidControllerAndStaysLive() {
        // The real controller with a real attached view: the preference state gates every event,
        // and flipping it applies to the next press without recreating the controller.
        val outcomes = mutableListOf<HapticOutcome>()
        val enabled = mutableStateOf(false)
        lateinit var controller: HapticFeedbackController
        compose.setContent {
            val view = androidx.compose.ui.platform.LocalView.current
            controller = androidx.compose.runtime.remember(view) {
                ViewHapticController(view, enabled) { _, _, outcome -> outcomes += outcome }
            }
        }
        compose.runOnIdle {
            AppHaptic.entries.forEach(controller::perform)
            assertEquals(List(AppHaptic.entries.size) { HapticOutcome.DisabledInFolio }, outcomes)
            outcomes.clear()
            // Turning the preference on plays one confirmation that bypasses only Folio's setting.
            controller.performBypassingPreference(AppHaptic.ToggleOn)
            enabled.value = true
            controller.perform(AppHaptic.Tap)
            assertEquals(2, outcomes.size)
            assertTrue(outcomes.none { it == HapticOutcome.DisabledInFolio || it == HapticOutcome.ViewDetached })
        }
    }

    @Test fun reducedMotionKeepsHaptics() {
        stage(reduceMotion = true) {
            SettingsListItem("Theme", null, AppIcons.Check, GroupPosition.Single, onClick = {})
        }
        compose.onNodeWithText("Theme").performClick()
        assertEvents(AppHaptic.Tap)
    }
}
