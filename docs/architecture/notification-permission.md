# Notification permission flow (0.4.2)

The decision is a pure function, `notificationGate(sdk, availability, record, rationale)` in `feature/reminders/ui/NotificationPermission.kt`. Its inputs are:

- what Android reports: the runtime permission, `areNotificationsEnabled` and the reminder channel;
- Folio's recorded history in the `notification_permission` preferences: unasked, dismissed, denied or revoked;
- `shouldShowRequestPermissionRationale`.

## First launch

On API 33 and later, a real first install (`firstInstallTime == lastUpdateTime`) gets Android's native dialog once:

- The dialog appears after the activity is RESUMED and has drawn a frame.
- The claim is stored before launching, so neither recreation nor recomposition can ask twice.
- Updates and older installations are recorded as `existing_installation` and are never asked at launch.

## Reminders

When a reminder is saved and notifications are unavailable:

| Situation | Behaviour |
|---|---|
| API 33+, Android can still ask (unasked, dismissed, existing installation, or rationale true) | Native dialog through the Activity Result API. The picker keeps its date and time. A grant schedules the reminder, guarded against duplicates. |
| Permission spent (recorded denial and rationale false, or a second false without rationale) | Folio `FolioAlertDialog` with "Not now" and "Open settings". |
| App notifications or the reminder channel turned off | The same dialog, opening app or channel settings. |
| API 32 and earlier | Never requested at runtime. Only the app switch and the channel are checked. |

Settings opens only on an explicit tap:

- It tries `ACTION_APP_NOTIFICATION_SETTINGS` (or `ACTION_CHANNEL_NOTIFICATION_SETTINGS`) first, falling back to `ACTION_APPLICATION_DETAILS_SETTINGS`.
- On return, ON_RESUME re-reads the real state.

Android returns `false` for both denial and dismissal, so a denial is recorded only with rationale evidence. Folio never states that a reminder will be delivered while notifications are blocked.
