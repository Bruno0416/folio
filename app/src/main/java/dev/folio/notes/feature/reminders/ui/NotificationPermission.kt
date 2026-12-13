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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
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

/** What Folio knows about earlier runtime-permission requests, read from preferences. */
internal enum class PermissionRecord { Unasked, Dismissed, Denied, Revoked }

/** The step a reminder save needs before it can promise a notification. */
internal enum class NotificationGate { Proceed, RequestPermission, ExplainAppSettings, ExplainChannelSettings }

internal enum class RequestOutcome { Granted, DeniedCanAskAgain, Dismissed, Blocked }

private const val PermissionPrefs = "notification_permission"
private const val ResultKey = "first_result"

/** Maps the stored result. "requested", "existing_installation" and a missing value never asked the user. */
internal fun recordFromStored(value: String?): PermissionRecord = when (value) {
    "granted" -> PermissionRecord.Revoked // Only consulted while the permission is missing.
    "denied" -> PermissionRecord.Denied
    "dismissed_or_unconfirmed" -> PermissionRecord.Dismissed
    else -> PermissionRecord.Unasked
}

internal fun storedValueFor(outcome: RequestOutcome): String = when (outcome) {
    RequestOutcome.Granted -> "granted"
    RequestOutcome.DeniedCanAskAgain, RequestOutcome.Blocked -> "denied"
    RequestOutcome.Dismissed -> "dismissed_or_unconfirmed"
}

/**
 * Chooses what a save does when notifications are unavailable. The native request is used whenever
 * Android can still show it; the Folio explanation appears only when the request is spent.
 */
internal fun notificationGate(
    sdk: Int,
    availability: NotificationAvailability,
    record: PermissionRecord,
    rationale: Boolean,
): NotificationGate = when (availability) {
    NotificationAvailability.AVAILABLE -> NotificationGate.Proceed
    NotificationAvailability.CHANNEL_BLOCKED -> NotificationGate.ExplainChannelSettings
    NotificationAvailability.NOTIFICATIONS_DISABLED -> NotificationGate.ExplainAppSettings
    NotificationAvailability.PERMISSION_DENIED -> when {
        sdk < 33 -> NotificationGate.ExplainAppSettings
        record == PermissionRecord.Denied && !rationale -> NotificationGate.ExplainAppSettings
        else -> NotificationGate.RequestPermission
    }
}

/**
 * Interprets a launcher result. Android reports false for denial and dismissal alike, so a false
 * result without rationale is a settled block only after an earlier request, otherwise a dismissal.
 */
internal fun requestOutcome(previous: PermissionRecord, granted: Boolean, rationale: Boolean): RequestOutcome = when {
    granted -> RequestOutcome.Granted
    rationale -> RequestOutcome.DeniedCanAskAgain
    previous == PermissionRecord.Unasked -> RequestOutcome.Dismissed
    else -> RequestOutcome.Blocked
}

internal fun readPermissionRecord(context: Context): PermissionRecord =
    recordFromStored(context.getSharedPreferences(PermissionPrefs, Context.MODE_PRIVATE).getString(ResultKey, null))

internal fun canRequestAgain(activity: Activity?): Boolean =
    activity?.shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS) == true

/**
 * Returns a function that opens Android's own permission dialog and reports its [RequestOutcome].
 * The launcher is registered through the Activity Result API, so a result survives recreation.
 */
@Composable
internal fun rememberNotificationPermissionRequest(onOutcome: (RequestOutcome) -> Unit): () -> Unit {
    val activity = LocalActivity.current
    val latest by rememberUpdatedState(onOutcome)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val host = activity ?: return@rememberLauncherForActivityResult
        val prefs = host.getSharedPreferences(PermissionPrefs, Context.MODE_PRIVATE)
        val outcome = requestOutcome(
            recordFromStored(prefs.getString(ResultKey, null)), granted,
            host.shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS),
        )
        prefs.edit().putString(ResultKey, storedValueFor(outcome)).apply()
        latest(outcome)
    }
    return { if (Build.VERSION.SDK_INT >= 33) launcher.launch(Manifest.permission.POST_NOTIFICATIONS) }
}

@Composable
internal fun FirstNotificationPermission(onResult: () -> Unit) {
    val activity = LocalActivity.current ?: return
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val permission = Manifest.permission.POST_NOTIFICATIONS
    val prefs = activity.getSharedPreferences(PermissionPrefs, Context.MODE_PRIVATE)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        // Android returns false for dismissal as well as denial. Only record a denial
        // when the platform provides evidence; availability is always read from Android.
        val outcome = requestOutcome(PermissionRecord.Unasked, granted, activity.shouldShowRequestPermissionRationale(permission))
        prefs.edit().putString(ResultKey, storedValueFor(outcome)).apply()
        onResult()
    }
    LaunchedEffect(activity, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            withFrameNanos { }
            val claimed = withContext(Dispatchers.IO) {
                @Suppress("DEPRECATION")
                val info = activity.packageManager.getPackageInfo(activity.packageName, 0)
                synchronized(NotificationPromptLock) {
                    if (prefs.contains(ResultKey)) return@synchronized false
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
                    prefs.edit().putString(ResultKey, state).commit() && shouldPrompt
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
