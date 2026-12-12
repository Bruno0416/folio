package dev.folio.notes.design

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.espresso.Espresso.pressBack
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class FolioMenuTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun bottomEndMenuPreservesChoiceAndDismissesWithoutRunningAnAction() {
        var actions = 0
        compose.setContent {
            var open by remember { mutableStateOf(false) }
            FolioTheme {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomEnd) {
                    Box {
                        Button(onClick = { open = true }) { Text("Open") }
                        FolioMenu(open, { open = false }) {
                            FolioMenuItem(text = { Text("Current") }, onClick = { open = false }, first = true, selected = true)
                            FolioMenuItem(text = { Text("Unavailable") }, onClick = { actions++ }, enabled = false)
                            FolioMenuItem(text = { Text("Remove") }, onClick = { actions++; open = false }, last = true, destructive = true)
                        }
                    }
                }
            }
        }
        compose.onNodeWithText("Open").performClick()
        compose.onNodeWithText("Current").assertIsDisplayed().assertIsSelected()
        compose.onNodeWithText("Unavailable").assertIsNotEnabled()
        compose.onNodeWithText("Remove").assertIsDisplayed().assertIsEnabled()
        pressBack()
        compose.onNodeWithText("Remove").assertDoesNotExist()
        compose.runOnIdle { assertEquals(0, actions) }
        compose.onNodeWithText("Open").performClick()
        compose.onNodeWithText("Remove").performClick()
        compose.onNodeWithText("Remove").assertDoesNotExist()
        compose.runOnIdle { assertEquals(1, actions) }
    }
}
