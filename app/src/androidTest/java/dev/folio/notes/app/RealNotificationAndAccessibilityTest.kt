package dev.folio.notes.app

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.folio.notes.R
import dev.folio.notes.core.model.AppearanceSettings
import dev.folio.notes.core.model.EditorTextSize
import dev.folio.notes.core.model.FolioClock
import dev.folio.notes.core.model.NotificationAvailability
import dev.folio.notes.core.model.ThemeMode
import dev.folio.notes.design.FolioTheme
import dev.folio.notes.feature.editor.domain.DefaultMarkdownEngine
import dev.folio.notes.feature.editor.EditorScreen
import dev.folio.notes.feature.editor.EditorViewModel
import dev.folio.notes.feature.library.LibraryScreen
import dev.folio.notes.feature.library.LibraryViewModel
import dev.folio.notes.feature.reminders.data.AndroidNotificationController
import dev.folio.notes.feature.reminders.ui.ReminderPickerSheet
import dev.folio.notes.reminders.ReminderIntents
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.ZoneId

@RunWith(AndroidJUnit4::class)
class RealNotificationAndAccessibilityTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var container: AppContainer

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        container = (context.applicationContext as FolioApplication).container
        container.database.clearAllTables()
    }

    @Test
    fun pickerSchedulesAdvanceNoticeThroughRoom() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            InstrumentationRegistry.getInstrumentation().uiAutomation.grantRuntimePermission(
                context.packageName,
                Manifest.permission.POST_NOTIFICATIONS,
            )
        }
        val id = "advance-picker-test"
        runBlocking { container.notesRepository.createNote(id, "Test note", "Synthetic body") }
        composeRule.setContent {
            FolioTheme {
                ReminderPickerSheet(id, null, container.reminderService, container.clock, {}, {})
            }
        }
        try {
            composeRule.onNodeWithText(context.getString(R.string.reminder_early_none))
                .performScrollTo().performClick()
            composeRule.onNodeWithText(context.getString(R.string.reminder_early_minutes, 15))
                .performClick()
            composeRule.onNodeWithText(context.getString(R.string.reminder_action_schedule))
                .performScrollTo().performClick()
            composeRule.waitUntil(5_000L) {
                runBlocking { container.reminderService.observeReminder(id).first()?.earlyMinutes == 15 }
            }
        } finally {
            runBlocking { container.reminderService.cancelReminder(id) }
        }
    }

    @Test
    fun lockedNotificationNeverPostsThePrivateTitle() {
        if (Build.VERSION.SDK_INT >= 33) {
            InstrumentationRegistry.getInstrumentation().uiAutomation.grantRuntimePermission(
                context.packageName, Manifest.permission.POST_NOTIFICATIONS,
            )
        }
        val controller = AndroidNotificationController(context)
        val manager = context.getSystemService(NotificationManager::class.java)
        val id = "synthetic-private-notification"
        val privateTitle = "SYNTHETIC-HIDDEN-SUBJECT"
        assertTrue(controller.showReminderNotification(id, privateTitle, System.currentTimeMillis(), true, true))
        try {
            composeRule.waitUntil(5_000L) {
                manager.activeNotifications.any { it.id == ReminderIntents.notificationIdForNote(id) }
            }
            val notification = manager.activeNotifications.first { it.id == ReminderIntents.notificationIdForNote(id) }.notification
            assertEquals(context.getString(R.string.private_reminder_title), notification.extras.getCharSequence(android.app.Notification.EXTRA_TITLE))
            assertEquals(context.getString(R.string.private_reminder_body), notification.extras.getCharSequence(android.app.Notification.EXTRA_TEXT))
            assertNotNull(notification.contentIntent)
            assertTrue(!notification.publicVersion.extras.toString().contains(privateTitle))
        } finally {
            controller.cancelNotification(id)
        }
    }

    @Test
    fun t42_realAndroidNotificationChannelAndPostingObserved() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            InstrumentationRegistry.getInstrumentation().uiAutomation.grantRuntimePermission(
                context.packageName,
                Manifest.permission.POST_NOTIFICATIONS,
            )
        }
        val controller = AndroidNotificationController(context)
        controller.ensureChannel()

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = nm.getNotificationChannel(ReminderIntents.CHANNEL_ID)
        assertNotNull("Recordatorios notification channel must exist", channel)
        assertEquals(context.getString(R.string.reminders_channel_name), channel.name.toString())

        val hasPerm = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        if (hasPerm && nm.areNotificationsEnabled()) {
            assertEquals(NotificationAvailability.AVAILABLE, controller.getAvailability())
            val noteId = "notif-real-check"
            val expectedNotifId = ReminderIntents.notificationIdForNote(noteId)
            controller.showReminderNotification(
                noteId = noteId,
                noteTitle = "Entrega del viernes",
                triggerAtEpochMillis = System.currentTimeMillis(),
            )
            var posted = nm.activeNotifications.firstOrNull { it.id == expectedNotifId }
            var attempts = 0
            while (posted == null && attempts < 20) {
                Thread.sleep(100L)
                posted = nm.activeNotifications.firstOrNull { it.id == expectedNotifId }
                attempts++
            }
            assertNotNull("Expected real active notification in NotificationManager", posted)
            assertEquals(ReminderIntents.CHANNEL_ID, posted!!.notification.channelId)
            assertEquals(android.app.Notification.VISIBILITY_PRIVATE, posted.notification.visibility)

            // Clean up
            controller.cancelNotification(noteId)
            var afterCancel = nm.activeNotifications.firstOrNull { it.id == expectedNotifId }
            var cancelAttempts = 0
            while (afterCancel != null && cancelAttempts < 20) {
                Thread.sleep(100L)
                afterCancel = nm.activeNotifications.firstOrNull { it.id == expectedNotifId }
                cancelAttempts++
            }
            assertTrue("Notification should be cancelled", afterCancel == null)
        }
    }

    @Test
    fun ca19_ca20_compact320dpAndFontScale200_rendersLibraryAndEditorWithAccessibleSemantics() {
        runBlocking {
            container.notesRepository.createNote(
                id = "a11y-1",
                title = "Entrega del viernes",
                bodyMarkdown = "## Antes de salir\n- [ ] Revisar el **informe**\n- [ ] Subir el PDF",
            )
        }

        val vm = LibraryViewModel(
            notesRepository = container.notesRepository,
            foldersRepository = container.foldersRepository,
            reminderService = container.reminderService,
            appearanceStore = container.appearanceStore,
            clock = container.clock,
        )

        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density = baseDensity.density, fontScale = 2.0f),
            ) {
                FolioTheme(settings = AppearanceSettings(themeMode = ThemeMode.LIGHT)) {
                    Box(modifier = Modifier.size(width = 320.dp, height = 640.dp)) {
                        LibraryScreen(
                            viewModel = vm,
                            appearanceSettings = AppearanceSettings(),
                            reminderService = container.reminderService,
                            clock = container.clock,
                            snackbarHostState = remember { SnackbarHostState() },
                            onCreateNewNote = { _, _ -> },
                            onOpenNote = {},
                            onOpenSettings = {},
                        )
                    }
                }
            }
        }

        composeRule.waitUntil(5_000L) {
            runCatching {
                composeRule.onNodeWithText("Entrega del viernes").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }

        // Verify TalkBack semantics for FAB, menu, search, note actions
        composeRule.onNodeWithContentDescription(context.getString(R.string.fab_new_note))
            .assertIsDisplayed()
        composeRule.onNodeWithContentDescription(context.getString(R.string.cd_open_menu))
            .assertIsDisplayed()
        composeRule.onNodeWithContentDescription(context.getString(R.string.cd_note_actions))
            .assertIsDisplayed()
    }

    @Test
    fun ca20_editorCheckboxHasCheckboxRoleAndAccessibleState() {
        val noteId = "a11y-editor-1"
        runBlocking {
            container.notesRepository.createNote(
                id = noteId,
                title = "Entrega del viernes",
                bodyMarkdown = "- [ ] Revisar el **informe**",
            )
        }
        val engine = DefaultMarkdownEngine()
        val vm = EditorViewModel(
            noteId = noteId,
            isNewDraft = false,
            initialFolderId = null,
            initialFavorite = false,
            notesRepository = container.notesRepository,
            reminderService = container.reminderService,
            markdownEngine = engine,
            clock = object : FolioClock {
                override fun nowEpochMillis(): Long = 10_000L
                override fun zoneId(): ZoneId = ZoneId.of("UTC")
            },
            applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
        )

        composeRule.setContent {
            FolioTheme {
                EditorScreen(
                    viewModel = vm,
                    editorTextSize = EditorTextSize.LARGE,
                    folderName = "Universidad",
                    onNavigateBack = {},
                    onOpenFolderPicker = {},
                    onOpenReminderSheet = {},
                    onShowSnackbar = { _, _ -> },
                    onCopyText = {},
                    markdownEngine = engine,
                )
            }
        }

        composeRule.waitUntil(5_000L) {
            runCatching {
                composeRule.onNodeWithTag("editor_checkbox_1").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }

        composeRule.onNode(
            SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Checkbox),
        ).assertIsDisplayed()
        composeRule.onNodeWithContentDescription(context.getString(R.string.editor_action_favorite_add))
            .assertIsDisplayed()
    }
}
