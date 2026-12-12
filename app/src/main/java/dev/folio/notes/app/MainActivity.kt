package dev.folio.notes.app

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.view.ViewTreeObserver
import androidx.activity.ComponentActivity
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

class MainActivity : ComponentActivity() {

    private val pendingOpenNoteId = MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIntent(intent)

        val container = (application as FolioApplication).container

        // Hold initial draw briefly until DataStore appearance settings finish loading
        // to avoid a wrong-theme flash on startup (with 500ms safety timeout).
        val contentView: View = findViewById(android.R.id.content)
        val startElapsed = System.nanoTime()
        contentView.viewTreeObserver.addOnPreDrawListener(
            object : ViewTreeObserver.OnPreDrawListener {
                override fun onPreDraw(): Boolean {
                    val elapsedMs = (System.nanoTime() - startElapsed) / 1_000_000L
                    return if (container.appearanceStore.isLoaded.value || elapsedMs >= 500L) {
                        contentView.viewTreeObserver.removeOnPreDrawListener(this)
                        true
                    } else {
                        false
                    }
                }
            },
        )

        setContent {
            val appearanceSettings by container.appearanceStore.settings.collectAsStateWithLifecycle()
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
