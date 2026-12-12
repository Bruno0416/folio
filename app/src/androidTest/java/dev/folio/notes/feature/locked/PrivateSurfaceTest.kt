package dev.folio.notes.feature.locked

import android.content.ClipData
import android.os.Bundle
import android.os.Parcel
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.toClipEntry
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.assertIsDisplayed
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.folio.notes.app.MainActivity
import java.nio.charset.StandardCharsets
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PrivateSurfaceTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun overlappingProtectedRoutesKeepTheWindowSecureUntilBothLeave() {
        val activity = compose.activity
        var earlier by mutableStateOf(true)
        var later by mutableStateOf(true)
        val originalAutofill = activity.window.decorView.importantForAutofill
        compose.runOnUiThread {
            activity.setContent {
                if (earlier) PrivateSurface(activity, onLeave = {}) { Text("First synthetic route") }
                if (later) PrivateSurface(activity, onLeave = {}) { Text("Second synthetic route") }
            }
        }
        compose.onNodeWithText("Second synthetic route").assertIsDisplayed()
        compose.runOnIdle { earlier = false }
        compose.onNodeWithText("First synthetic route").assertDoesNotExist()
        compose.runOnIdle {
            assertTrue(activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0)
            assertEquals(android.view.View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS,
                activity.window.decorView.importantForAutofill)
            later = false
        }
        compose.onNodeWithText("Second synthetic route").assertDoesNotExist()
        compose.runOnIdle {
            assertEquals(0, activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE)
            assertEquals(originalAutofill, activity.window.decorView.importantForAutofill)
        }
    }

    @Test fun secureFlagAndClipboardAreScopedAndPrivateStateCannotEnterSavedState() {
        val fixture = "Synthetic private content 983057"
        var show by mutableStateOf(true)
        val activity = compose.activity
        compose.runOnUiThread {
            activity.setContent {
                if (show) PrivateSurface(activity, onLeave = {}) {
                    check(LocalSaveableStateRegistry.current == null)
                    val secret = rememberSaveable { fixture }
                    Text(secret, Modifier.fillMaxSize())
                } else Text("Public fixture")
            }
        }
        compose.onNodeWithText(fixture).assertIsDisplayed()
        compose.runOnUiThread {
            val flag = WindowManager.LayoutParams.FLAG_SECURE
            assertTrue(activity.window.attributes.flags and flag != 0)
            val clip = ClipData.newPlainText("", fixture).toClipEntry().markPrivate()
            assertTrue(clip.clipData.description.extras.getBoolean("android.content.extra.IS_SENSITIVE"))
            show = false
        }
        compose.onNodeWithText("Public fixture").assertIsDisplayed()
        compose.runOnIdle {
            assertEquals(0, activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE)
            show = true
        }
        compose.onNodeWithText(fixture).assertIsDisplayed()
        compose.runOnUiThread {
            val bundle = Bundle()
            InstrumentationRegistry.getInstrumentation().callActivityOnSaveInstanceState(activity, bundle)
            val parcel = Parcel.obtain()
            try {
                parcel.writeBundle(bundle)
                val bytes = parcel.marshall()
                assertFalse(String(bytes, StandardCharsets.UTF_16LE).contains(fixture))
                assertFalse(String(bytes, StandardCharsets.UTF_8).contains(fixture))
            } finally {
                parcel.recycle()
            }
        }
    }
}
