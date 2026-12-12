package dev.folio.notes.design

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.folio.notes.R
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FolioSnackbarHostTest {
    @get:Rule val compose = createComposeRule()
    private val closeLabel get() = InstrumentationRegistry.getInstrumentation().targetContext.getString(R.string.dismiss_message)
    private val state = SnackbarHostState()
    private val results = mutableListOf<SnackbarResult>()

    private fun showMessages(duration: SnackbarDuration = SnackbarDuration.Indefinite) {
        compose.setContent {
            MaterialTheme {
                FolioSnackbarHost(state)
                LaunchedEffect(Unit) {
                    results += state.showSnackbar("Message", "Deshacer", duration = duration)
                    results += state.showSnackbar("Next", duration = SnackbarDuration.Indefinite)
                }
            }
        }
        compose.onNodeWithText("Message").assertIsDisplayed()
    }

    private fun assertFirstResult(expected: SnackbarResult) {
        compose.onNodeWithText("Next").assertIsDisplayed()
        compose.runOnIdle { assertEquals(listOf(expected), results) }
    }

    @Test fun shortTimeoutAdvancesQueue() {
        showMessages(SnackbarDuration.Short)
        compose.mainClock.advanceTimeBy(12_000)
        compose.waitUntil(15_000) { results.isNotEmpty() }
        assertFirstResult(SnackbarResult.Dismissed)
    }

    @Test fun cancelledSwipeKeepsMessageAndActionAvailable() {
        showMessages()
        compose.onNodeWithText("Message").performTouchInput {
            down(center)
            moveBy(Offset(4f, 0f))
            cancel()
        }
        compose.onNodeWithText("Message").assertIsDisplayed()
        compose.onNodeWithText("Deshacer").performClick()
        assertFirstResult(SnackbarResult.ActionPerformed)
    }

    @Test fun longMessageSurvivesThemeChangeAndCanBeClosed() {
        val dark = mutableStateOf(false)
        val message = "A reminder for tomorrow morning. ".repeat(4).trim()
        compose.setContent {
            MaterialTheme(colorScheme = if (dark.value) darkColorScheme() else lightColorScheme()) {
                FolioSnackbarHost(state)
                LaunchedEffect(Unit) {
                    results += state.showSnackbar(message, duration = SnackbarDuration.Indefinite)
                }
            }
        }
        compose.onNodeWithText(message).assertIsDisplayed()
        compose.runOnIdle { dark.value = true }
        compose.onNodeWithText(message).assertIsDisplayed()
        compose.onNodeWithContentDescription(closeLabel).performClick()
        compose.runOnIdle { assertEquals(listOf(SnackbarResult.Dismissed), results) }
    }

    @Test fun closeAdvancesQueueWithoutUndo() {
        showMessages()
        compose.onNodeWithContentDescription(closeLabel).performClick()
        assertFirstResult(SnackbarResult.Dismissed)
    }

    @Test fun undoCallsActionExactlyOnce() {
        showMessages()
        compose.onNodeWithText("Deshacer").performClick()
        assertFirstResult(SnackbarResult.ActionPerformed)
    }

    @Test fun swipeLeftDismissesWithoutUndo() {
        showMessages()
        compose.onNodeWithText("Message").performTouchInput { swipeLeft(endX = -800f) }
        assertFirstResult(SnackbarResult.Dismissed)
    }

    @Test fun swipeRightDismissesWithoutUndo() {
        showMessages()
        compose.onNodeWithText("Message").performTouchInput { swipeRight(endX = 800f) }
        assertFirstResult(SnackbarResult.Dismissed)
    }
}
