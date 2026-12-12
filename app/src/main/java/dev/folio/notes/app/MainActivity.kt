package dev.folio.notes.app

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.content.BroadcastReceiver
import android.content.Context
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.folio.notes.design.FolioTheme
import dev.folio.notes.design.isDarkThemeFor
import dev.folio.notes.reminders.ReminderIntents
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : FragmentActivity() {

    internal val privateWindowProtection by lazy { dev.folio.notes.feature.locked.PrivateWindowProtection(window) }

    private val pendingOpenNoteId = MutableStateFlow<String?>(null)

    private val privacyGeneration = MutableStateFlow(0L)
    val privateSurfaceGeneration: kotlinx.coroutines.flow.StateFlow<Long> get() = privacyGeneration

    private val screenOff = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == Intent.ACTION_SCREEN_OFF) lockPrivateNotes()
        }
    }

    private fun lockPrivateNotes() {
        val container = (application as FolioApplication).container
        privacyGeneration.value++
        container.vault.lock()
        container.privateWrites.flushForStop()
    }

    override fun onStop() {
        if (!isChangingConfigurations) lockPrivateNotes()
        super.onStop()
    }

    override fun onDestroy() {
        unregisterReceiver(screenOff)
        super.onDestroy()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ContextCompat.registerReceiver(this, screenOff, IntentFilter(Intent.ACTION_SCREEN_OFF), ContextCompat.RECEIVER_NOT_EXPORTED)
        enableEdgeToEdge()
        handleIntent(intent)

        val container = (application as FolioApplication).container

        setContent {
            val appearanceSettings by container.appearanceStore.settings.collectAsStateWithLifecycle()
            val appearanceLoaded by container.appearanceStore.isLoaded.collectAsStateWithLifecycle()
            val appearanceError by container.appearanceStore.loadError.collectAsStateWithLifecycle()
            if (!appearanceLoaded && appearanceError == null) return@setContent

            val openNoteId by pendingOpenNoteId.collectAsStateWithLifecycle()
            val systemDark = isSystemInDarkTheme()
            val darkTheme = isDarkThemeFor(appearanceSettings.themeMode, systemDark)

            DisposableEffect(darkTheme) {
                enableEdgeToEdge(
                    statusBarStyle = if (darkTheme) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    },
                    navigationBarStyle = if (darkTheme) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    },
                )
                onDispose { }
            }

            FolioTheme(settings = appearanceSettings) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    FolioNavHost(
                        container = container,
                        appearanceSettings = appearanceSettings,
                        pendingOpenNoteId = openNoteId,
                        onPendingOpenNoteConsumed = { pendingOpenNoteId.value = null },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        val noteId = intent?.getStringExtra(ReminderIntents.EXTRA_OPEN_NOTE_ID)
        if (!noteId.isNullOrBlank()) {
            pendingOpenNoteId.value = noteId
        }
    }
}
