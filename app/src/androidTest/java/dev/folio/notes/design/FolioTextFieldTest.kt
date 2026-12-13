package dev.folio.notes.design

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.LayoutDirection
import io.github.bruno0416.motion.LocalReducedMotion
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class FolioTextFieldTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val field = hasContentDescription(LABEL) and hasSetTextAction()

    @Test fun typingUpdatesValueAndClearRemovesIt() {
        var current = ""
        host {
            var text by remember { mutableStateOf("") }
            FolioTheme {
                CompositionLocalProvider(LocalReducedMotion provides true) {
                    FolioTextField(
                        value = text,
                        onValueChange = { text = it; current = it },
                        label = LABEL,
                        onClear = { text = ""; current = "" },
                        clearContentDescription = CLEAR,
                    )
                }
            }
        }
        compose.onNodeWithContentDescription(CLEAR).assertDoesNotExist()
        compose.onNode(field).performTextInput("Hello")
        compose.runOnIdle { assertEquals("Hello", current) }
        // The clear button fades in; wait for the enter transition instead of sampling its first frame.
        compose.waitUntil(3_000) {
            runCatching { compose.onNodeWithContentDescription(CLEAR).assertIsDisplayed() }.isSuccess
        }
        compose.onNodeWithContentDescription(CLEAR).performClick()
        compose.runOnIdle { assertEquals("", current) }
        compose.onNodeWithContentDescription(CLEAR).assertDoesNotExist()
    }

    @Test fun errorExposesLabelAndErrorSemantics() {
        host {
            FolioTheme {
                FolioTextField(
                    value = "x",
                    onValueChange = {},
                    variant = FolioTextFieldVariant.Filled,
                    label = LABEL,
                    supportingText = ERROR,
                    isError = true,
                )
            }
        }
        compose.onNode(field).assert(SemanticsMatcher.expectValue(SemanticsProperties.Error, ERROR))
    }

    @Test fun disabledFieldIsNotEditable() {
        host {
            FolioTheme {
                FolioTextField(value = "", onValueChange = {}, label = LABEL, enabled = false)
            }
        }
        // A disabled field exposes its label but no editing actions.
        compose.onNode(hasContentDescription(LABEL) and hasSetTextAction()).assertDoesNotExist()
        compose.onNodeWithContentDescription(LABEL).assertIsNotEnabled()
    }

    @Test fun rendersInRightToLeft() {
        host {
            FolioTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    FolioTextField(
                        value = "مرحبا",
                        onValueChange = {},
                        label = LABEL,
                        leadingIcon = AppIcons.Edit,
                        onClear = {},
                        clearContentDescription = CLEAR,
                        supportingText = "Support",
                    )
                }
            }
        }
        compose.onNode(field).assertIsDisplayed()
    }

    /**
     * ComponentActivity hosts content in a wrap-content ComposeView. Filling the screen keeps the
     * visibility check consistent with the window offset that the status bar introduces.
     */
    private fun host(content: @Composable () -> Unit) {
        compose.setContent { Box(Modifier.fillMaxSize()) { content() } }
    }

    private companion object {
        const val LABEL = "Title"
        const val CLEAR = "Clear"
        const val ERROR = "Required"
    }
}
