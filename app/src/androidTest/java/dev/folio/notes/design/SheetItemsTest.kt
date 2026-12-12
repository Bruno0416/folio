package dev.folio.notes.design

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class SheetItemsTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun wholeRowSelectsOnceAndExposesRadioState() {
        var events = 0
        compose.setContent {
            var index by remember { mutableIntStateOf(0) }
            FolioTheme {
                Column(Modifier.selectableGroup()) {
                    listOf("First", "Second", "Unavailable").forEachIndexed { i, label ->
                        ExpressiveRadioListItem(label, index == i, i, 3, { index = i; events++ }, enabled = i != 2)
                    }
                }
            }
        }
        compose.onNodeWithText("First").assertIsSelected()
        compose.onNodeWithText("Second").assert(
            SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton),
        ).performClick().assertIsSelected()
        compose.onNodeWithText("First").assertIsNotSelected()
        compose.onNodeWithText("Unavailable").assertIsNotEnabled()
        compose.runOnIdle { assertEquals(1, events) }
    }
}
