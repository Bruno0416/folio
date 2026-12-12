package dev.folio.notes.feature.locked

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import dev.folio.notes.R
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class PinKeypadTest {
    @get:Rule val compose = createComposeRule()

    @Test fun fullRowOfDigitsIsAccessibleAndConfirmationCanBeRetriedWithoutAnIme() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val model = PinEntryModel().apply { begin(PinStep.Create) }
        var submitted = false
        compose.setContent {
            val state by model.state.collectAsState()
            PinPanel(state, false, 0, 0, onDigit = {
                if (model.type(it) && model.state.value.step == PinStep.Confirm) {
                    model.confirmed()?.let { pin -> submitted = true; pin.fill('\u0000') }
                }
            }, onDelete = model::erase, onContinue = model::continueCreation, onBiometric = null)
        }
        val next = compose.onNodeWithText(context.getString(R.string.pin_continue))
        next.assertIsNotEnabled()
        repeat(4) { compose.onNodeWithText("0").performClick() }
        compose.onNodeWithContentDescription(context.getString(R.string.pin_count, 4, 6)).assertExists()
        next.assertIsEnabled().performClick()
        compose.onNodeWithText(context.getString(R.string.pin_repeat)).assertExists()
        repeat(4) { compose.onNodeWithText("1").performClick() }
        compose.onNodeWithText(context.getString(R.string.pin_mismatch)).assertExists()
        repeat(4) { compose.onNodeWithText("0").performClick() }
        compose.runOnIdle { assertTrue(submitted) }
        compose.onAllNodes(hasSetTextAction()).assertCountEquals(0)
    }
}
