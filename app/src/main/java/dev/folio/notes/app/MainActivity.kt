package dev.folio.notes.app

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.content.BroadcastReceiver
import android.content.Context
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import dev.folio.notes.R
import dev.folio.notes.core.model.ThemeMode
import androidx.compose.runtime.LaunchedEffect
import android.os.Build
import androidx.core.graphics.drawable.toDrawable
import androidx.core.content.edit
import androidx.fragment.app.FragmentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.graphics.toArgb
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.folio.notes.design.FolioTheme
import dev.folio.notes.design.isDarkThemeFor
import dev.folio.notes.reminders.OpenNoteToken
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

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLocales.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Paint the window with the last resolved background before preferences load, so dark and
        // AMOLED launches do not flash the light window background.
        WindowBackgroundHint.read(this)?.let { window.setBackgroundDrawable(it.toDrawable()) }
        ContextCompat.registerReceiver(this, screenOff, IntentFilter(Intent.ACTION_SCREEN_OFF), ContextCompat.RECEIVER_NOT_EXPORTED)
        enableEdgeToEdge()
        handleIntent(intent, restoring = savedInstanceState != null)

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

            val hapticTrace = remember { hapticTraceFor(this@MainActivity) }
            FolioTheme(settings = appearanceSettings, hapticTrace = hapticTrace) {
                val background = MaterialTheme.colorScheme.background.toArgb()
                DisposableEffect(background) {
                    WindowBackgroundHint.write(this@MainActivity, background)
                    window.setBackgroundDrawable(background.toDrawable())
                    onDispose { }
                }
                val themeMode = appearanceSettings.themeMode
                val amoled = appearanceSettings.amoledEnabled
                LaunchedEffect(themeMode, amoled) { StartingWindowTheme.apply(this@MainActivity, themeMode, amoled) }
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
        handleIntent(intent, restoring = false)
    }

    /**
     * MainActivity is exported for the launcher, so its extras come from any caller. A note opens
     * only when the request carries Folio's private token, which only its own reminder
     * notifications hold. Every extra is then dropped before the navigation graph reads the
     * intent, so Navigation's explicit deep-link extras (`android-support-nav:controller:deepLinkIds`
     * and its arguments) cannot select a destination such as the editor or `locked?move=`, and a
     * recreated activity cannot replay the request.
     */
    private fun handleIntent(intent: Intent?, restoring: Boolean) {
        if (intent == null) return
        val (requested, token) = try {
            intent.getStringExtra(ReminderIntents.EXTRA_OPEN_NOTE_ID) to
                intent.getStringExtra(ReminderIntents.EXTRA_OPEN_NOTE_TOKEN)
        } catch (_: RuntimeException) {
            // A caller can send extras that fail to unparcel. They carry no request.
            null to null
        }
        intent.replaceExtras(Bundle())
        if (requested.isNullOrBlank() || token.isNullOrEmpty()) return
        ReminderIntents.trustedOpenNoteId(requested, token, OpenNoteToken.get(this), restoring)
            ?.let { pendingOpenNoteId.value = it }
    }
}

/** Last resolved window background, read synchronously at launch. Holds a color only. */
internal object WindowBackgroundHint {
    private const val PREFS = "folio_window"
    private const val KEY = "background"

    fun read(context: Context): Int? = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        .takeIf { it.contains(KEY) }?.getInt(KEY, 0)

    fun write(context: Context, color: Int) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (read(context) != color) prefs.edit { putInt(KEY, color) }
    }
}

/**
 * Chooses the splash theme for the next cold start on Android 13 and later, so a dark or AMOLED
 * choice in Folio does not start with the system's light splash. Following the system leaves the
 * manifest theme, whose night variant already matches dark mode.
 */
internal object StartingWindowTheme {
    fun apply(activity: android.app.Activity, mode: ThemeMode, amoled: Boolean) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val theme = when (mode) {
            // The night resources cover a dark system; AMOLED's black follows from the window hint.
            ThemeMode.SYSTEM -> 0
            ThemeMode.LIGHT -> R.style.Theme_Folio_Splash_Light
            ThemeMode.DARK -> if (amoled) R.style.Theme_Folio_Splash_Amoled else R.style.Theme_Folio_Splash_Dark
        }
        activity.splashScreen.setSplashScreenTheme(theme)
    }
}
