package dev.folio.notes.app

import android.content.Context
import android.os.Build
import android.provider.Settings
import android.util.Log
import dev.folio.notes.BuildConfig
import dev.folio.notes.design.AppHaptic
import dev.folio.notes.design.HapticOutcome
import dev.folio.notes.design.HapticTraceSink

/**
 * Development diagnostics for haptics, installed only in debug builds. Each line names the calling
 * Folio class, the semantic event, the platform constant, the outcome and Android's touch feedback
 * setting. It never records text, notes, queries, PIN digits or which key was pressed.
 *
 * Read with `adb logcat -s FolioHaptics`.
 */
internal class LogcatHapticTrace(context: Context) : HapticTraceSink {
    private val resolver = context.applicationContext.contentResolver

    override fun record(event: AppHaptic, constant: Int?, outcome: HapticOutcome) {
        val origin = Throwable().stackTrace.firstOrNull { frame ->
            frame.className.startsWith("dev.folio.notes.") &&
                !frame.className.startsWith("dev.folio.notes.design.FolioFeedback") &&
                !frame.className.startsWith("dev.folio.notes.design.DedupingHaptics") &&
                !frame.className.startsWith("dev.folio.notes.design.ViewHapticController") &&
                !frame.className.startsWith("dev.folio.notes.app.LogcatHapticTrace")
        }?.className?.substringAfterLast('.')
        @Suppress("DEPRECATION")
        val system = Settings.System.getInt(resolver, Settings.System.HAPTIC_FEEDBACK_ENABLED, 1) == 1
        Log.d(
            TAG,
            "origin=$origin event=$event constant=$constant outcome=$outcome " +
                "systemTouchFeedback=$system sdk=${Build.VERSION.SDK_INT}",
        )
    }

    private companion object {
        const val TAG = "FolioHaptics"
    }
}

/** The haptic trace for this build: a Logcat trace in debug builds, none otherwise. */
internal fun hapticTraceFor(context: Context): HapticTraceSink? =
    if (BuildConfig.DEBUG) LogcatHapticTrace(context) else null
