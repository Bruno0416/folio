package dev.folio.notes.design

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
        compose.setContent {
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
        compose.onNodeWithContentDescription(CLEAR).assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals("", current) }
        compose.onNodeWithContentDescription(CLEAR).assertDoesNotExist()
    }

    @Test fun errorExposesLabelAndErrorSemantics() {
        compose.setContent {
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
        compose.setContent {
            FolioTheme {
                FolioTextField(value = "", onValueChange = {}, label = LABEL, enabled = false)
            }
        }
        compose.onNode(field).assertIsNotEnabled()
    }

    @Test fun rendersInRightToLeft() {
        compose.setContent {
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

    private companion object {
        const val LABEL = "Title"
        const val CLEAR = "Clear"
        const val ERROR = "Required"
    }
}
