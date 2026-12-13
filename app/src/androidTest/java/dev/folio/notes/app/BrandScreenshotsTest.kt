package dev.folio.notes.app

import android.Manifest
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso.pressBack
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.folio.notes.R
import dev.folio.notes.core.contracts.FolderActionResult
import dev.folio.notes.core.model.ThemeMode
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.junit.runners.model.Statement

/**
 * Captures the brand review screens with synthetic notes in the official theme (light, dark, AMOLED)
 * and in Material You. It asserts nothing: the PNGs land in the app's external files directory under
 * brand-screens and are pulled by the reviewer. Run only on a disposable emulator.
 */
@RunWith(AndroidJUnit4::class)
class BrandScreenshotsTest {

    @get:Rule(order = 0)
    val notificationPermission = TestRule { base, _ ->
        object : Statement() {
            override fun evaluate() {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    InstrumentationRegistry.getInstrumentation().uiAutomation.grantRuntimePermission(
                        InstrumentationRegistry.getInstrumentation().targetContext.packageName,
                        Manifest.permission.POST_NOTIFICATIONS,
                    )
                }
                base.evaluate()
            }
        }
    }

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<MainActivity>()

    private lateinit var context: Context
    private lateinit var container: AppContainer
    private lateinit var output: File

    @Before
    fun seedSyntheticLibrary() {
        context = ApplicationProvider.getApplicationContext()
        container = (context.applicationContext as FolioApplication).container
        output = File(context.getExternalFilesDir(null), "brand-screens").apply {
            deleteRecursively()
            mkdirs()
        }
        container.database.clearAllTables()
        runBlocking {
            container.appearanceStore.resetAppearance()
            container.appearanceStore.setUseDynamicColor(false)
            val folders = listOf("University", "Personal", "Travel").associateWith {
                (container.foldersRepository.createFolder(it) as FolderActionResult.Success).folder.id
            }
            val notes = container.notesRepository
            notes.createNote("trip", "Trip to Lisbon", "Flights booked for May 14.\nPack light and bring the good camera.", folders["Travel"])
            notes.createNote("books", "Books to read", "1. *Piranesi*\n2. *The Left Hand of Darkness*\n3. *Braiding Sweetgrass*", folders["Personal"], isFavorite = true)
            notes.createNote(
                "linear-algebra",
                "University notes",
                "## Linear algebra\n**Eigenvalues:** Av = λv\n> Review examples 4.2 to 4.5 before Thursday",
                folders["University"],
            )
            notes.createNote("weekend", "Ideas for the weekend", "Picnic at the botanical garden, then the night market. Maybe try the new ramen place.")
            notes.createNote("grocery", "Grocery list", "- [x] Oat milk\n- [ ] Avocados\n- [ ] Fresh basil\n- [ ] Sourdough bread", isFavorite = true)
            notes.createNote("weekly", "Weekly plans", "- [x] Gym on Monday\n- [ ] Call grandma\n- [ ] Finish the chapter 3 summary\n- [ ] Water the plants")
            notes.setPinned("weekly", true)
            notes.setPinned("grocery", true)
            val zone = ZoneId.systemDefault()
            val trigger = LocalDate.now(zone).plusDays(1).atTime(LocalTime.of(9, 0)).atZone(zone).toInstant().toEpochMilli()
            container.reminderService.scheduleReminder("weekly", trigger, zone, earlyMinutes = 15)
        }
        composeRule.waitForIdle()
    }

    @Test
    fun captureBrandReviewScreens() {
        for ((tag, mode, amoled) in Variants) {
            runBlocking {
                container.appearanceStore.setThemeMode(mode)
                container.appearanceStore.setAmoledEnabled(amoled)
            }
            settle()
            capture("01-library-$tag")

            openDrawer()
            capture("02-drawer-$tag")
            pressBack()
            settle()

            composeRule.onNodeWithText("Weekly plans").performClick()
            settle()
            capture("03-editor-$tag")
            composeRule.onNodeWithContentDescription(string(R.string.editor_action_reminder_active)).performClick()
            settle()
            capture("04-reminder-$tag")
            pressBack()
            settle()
            pressBack()
            settle()

            composeRule.onNodeWithText("Grocery list").performTouchInput { longClick() }
            settle()
            capture("05-note-sheet-$tag")
            pressBack()
            settle()

            openDrawer()
            composeRule.onNodeWithText(string(R.string.drawer_settings)).performClick()
            settle()
            capture("06-settings-$tag")
            composeRule.onNodeWithText(string(R.string.settings_theme_label)).performClick()
            settle()
            capture("07-theme-selector-$tag")
            pressBack()
            settle()
            pressBack()
            settle()

            openDrawer()
            composeRule.onNodeWithText(string(R.string.scope_archive)).performClick()
            settle()
            capture("08-empty-archive-$tag")
            openDrawer()
            composeRule.onAllNodesWithText(string(R.string.scope_all))[0].performClick()
            settle()
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runBlocking { container.appearanceStore.setUseDynamicColor(true) }
            for ((tag, mode, amoled) in Variants) {
                runBlocking {
                    container.appearanceStore.setThemeMode(mode)
                    container.appearanceStore.setAmoledEnabled(amoled)
                }
                settle()
                capture("09-material-you-library-$tag")
                openDrawer()
                composeRule.onNodeWithText(string(R.string.drawer_settings)).performClick()
                settle()
                capture("10-material-you-settings-$tag")
                pressBack()
                settle()
            }
            runBlocking { container.appearanceStore.setUseDynamicColor(false) }
        }
    }

    private companion object {
        val Variants = listOf(
            Triple("light", ThemeMode.LIGHT, false),
            Triple("dark", ThemeMode.DARK, false),
            Triple("amoled", ThemeMode.DARK, true),
        )
    }

    private fun openDrawer() {
        composeRule.onNodeWithContentDescription(string(R.string.cd_open_menu)).performClick()
        settle()
    }

    private fun string(id: Int) = context.getString(id)

    private fun settle() {
        composeRule.waitForIdle()
        Thread.sleep(900)
        composeRule.waitForIdle()
    }

    private fun capture(name: String) {
        val bitmap = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
        File(output, "$name.png").outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
    }
}
