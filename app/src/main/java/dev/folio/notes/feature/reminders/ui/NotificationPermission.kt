package dev.folio.notes.feature.reminders.ui

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import dev.folio.notes.core.model.NotificationAvailability
import dev.folio.notes.reminders.ReminderIntents
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal fun eligibleForFirstPrompt(
    sdk: Int,
    granted: Boolean,
    recorded: Boolean,
    firstInstall: Long,
    lastUpdate: Long,
): Boolean = sdk >= 33 && !granted && !recorded && firstInstall == lastUpdate

@Composable
internal fun FirstNotificationPermission(onResult: () -> Unit) {
    val activity = LocalActivity.current ?: return
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val permission = Manifest.permission.POST_NOTIFICATIONS
    val prefs = activity.getSharedPreferences("notification_permission", Context.MODE_PRIVATE)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        // Android returns false for dismissal as well as denial. Only record a denial
        // when the platform provides evidence; availability is always read from Android.
        val result = when {
            granted -> "granted"
            activity.shouldShowRequestPermissionRationale(permission) -> "denied"
            else -> "dismissed_or_unconfirmed"
        }
        prefs.edit().putString("first_result", result).apply()
        onResult()
    }
    LaunchedEffect(activity, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            withFrameNanos { }
            val claimed = withContext(Dispatchers.IO) {
                @Suppress("DEPRECATION")
                val info = activity.packageManager.getPackageInfo(activity.packageName, 0)
                synchronized(NotificationPromptLock) {
                    if (prefs.contains("first_result")) return@synchronized false
                    val supported = Build.VERSION.SDK_INT >= 33
                    val granted = supported && activity.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
                    val shouldPrompt = eligibleForFirstPrompt(
                        Build.VERSION.SDK_INT, granted, false, info.firstInstallTime, info.lastUpdateTime,
                    ) && !activity.shouldShowRequestPermissionRationale(permission)
                    val state = when {
                        !supported -> "not_applicable"
                        granted -> "already_granted"
                        shouldPrompt -> "requested"
                        else -> "existing_installation"
                    }
                    prefs.edit().putString("first_result", state).commit() && shouldPrompt
                }
            }
            if (claimed) launcher.launch(permission)
        }
    }
}

private object NotificationPromptLock

internal fun openNotificationSettings(context: Context, availability: NotificationAvailability): Boolean {
    val channel = availability == NotificationAvailability.CHANNEL_BLOCKED
    val specific = Intent(if (channel) Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS else Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
    if (channel) specific.putExtra(Settings.EXTRA_CHANNEL_ID, ReminderIntents.CHANNEL_ID)
    for (intent in listOf(specific, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:${context.packageName}".toUri()))) {
        if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
            return true
        } catch (_: ActivityNotFoundException) {
            // Try the package details screen on OEM builds without notification settings.
        } catch (_: SecurityException) {
            // Managed devices can block the specific screen.
        }
    }
    return false
}
