package dev.folio.notes.app

import android.content.Context
import dev.folio.notes.core.contracts.AppearanceStore
import dev.folio.notes.core.contracts.FoldersRepository
import dev.folio.notes.core.contracts.MarkdownEngine
import dev.folio.notes.core.contracts.NotesRepository
import dev.folio.notes.core.contracts.ReminderService
import dev.folio.notes.core.model.FolioClock
import dev.folio.notes.core.model.SystemFolioClock
import dev.folio.notes.feature.settings.data.DataStoreAppearanceStore
import dev.folio.notes.feature.folders.data.RoomFoldersRepository
import dev.folio.notes.feature.library.data.RoomNotesRepository
import dev.folio.notes.data.db.FolioDatabase
import dev.folio.notes.feature.editor.domain.DefaultMarkdownEngine
import dev.folio.notes.feature.reminders.data.RoomReminderStore
import dev.folio.notes.feature.reminders.domain.AlarmScheduler
import dev.folio.notes.feature.reminders.data.AndroidAlarmScheduler
import dev.folio.notes.feature.reminders.data.AndroidNotificationController
import dev.folio.notes.feature.reminders.domain.DefaultReminderService
import dev.folio.notes.feature.reminders.domain.NotificationController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class AppContainer(
    context: Context,
    val clock: FolioClock = SystemFolioClock,
) {
    private val appContext = context.applicationContext

    val applicationScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val database: FolioDatabase = FolioDatabase.create(appContext)
    val markdownEngine: MarkdownEngine = DefaultMarkdownEngine()
    val alarmScheduler: AlarmScheduler = AndroidAlarmScheduler(appContext)
    val notificationController: NotificationController = AndroidNotificationController(appContext)

    val vault = dev.folio.notes.feature.locked.data.VaultRepository(
        database, markdownEngine, clock, onHideNotification = notificationController::cancelNotification,
    )
    val privateWrites = dev.folio.notes.feature.locked.PrivateWrites(vault, applicationScope)

    val appearanceStore: AppearanceStore = DataStoreAppearanceStore(
        context = appContext,
        scope = applicationScope,
    )

    val notesRepository: NotesRepository = RoomNotesRepository(
        database = database,
        markdownEngine = markdownEngine,
        clock = clock,
        onCancelReminderArtifacts = { noteId, version ->
            alarmScheduler.cancel(noteId, version)
            notificationController.cancelNotification(noteId)
        },
    )

    val foldersRepository: FoldersRepository = RoomFoldersRepository(
        database = database,
        clock = clock,
    )

    val reminderService: ReminderService = DefaultReminderService(
        store = RoomReminderStore(database),
        alarmScheduler = alarmScheduler,
        notificationController = notificationController,
        clock = clock,
    )
}
