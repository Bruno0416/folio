package dev.folio.notes.app

import android.app.Application
import dev.folio.notes.core.contracts.ReminderService
import dev.folio.notes.core.model.ReconcileTrigger
import dev.folio.notes.reminders.ReminderServiceEntryPoint
import kotlinx.coroutines.launch

class FolioApplication : Application(), ReminderServiceEntryPoint {

    lateinit var container: AppContainer
        private set

    override val reminderService: ReminderService
        get() = container.reminderService

    override fun attachBaseContext(base: android.content.Context) {
        super.attachBaseContext(AppLocales.wrap(base))
    }

    override fun onCreate() {
        super.onCreate()
        AppLocales.migrateLegacyChoice(this)
        container = AppContainer(this)
        container.notificationController.ensureChannel()
        container.applicationScope.launch {
            container.reminderService.reconcileReminders(ReconcileTrigger.APP_START)
        }
    }
}
