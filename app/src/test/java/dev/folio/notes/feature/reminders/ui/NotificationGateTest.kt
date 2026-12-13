package dev.folio.notes.feature.reminders.ui

import dev.folio.notes.core.model.NotificationAvailability as A
import org.junit.Assert.assertEquals
import org.junit.Test

class NotificationGateTest {
    private fun gate(a: A, r: PermissionRecord, rationale: Boolean = false, sdk: Int = 34) =
        notificationGate(sdk, a, r, rationale)

    @Test fun availableProceeds() = assertEquals(NotificationGate.Proceed, gate(A.AVAILABLE, PermissionRecord.Denied))

    @Test fun neverAskedRequestsNatively() =
        assertEquals(NotificationGate.RequestPermission, gate(A.PERMISSION_DENIED, PermissionRecord.Unasked))

    @Test fun dismissedRequestsAgain() =
        assertEquals(NotificationGate.RequestPermission, gate(A.PERMISSION_DENIED, PermissionRecord.Dismissed))

    @Test fun deniedWithRationaleRequestsAgain() =
        assertEquals(NotificationGate.RequestPermission, gate(A.PERMISSION_DENIED, PermissionRecord.Denied, rationale = true))

    @Test fun deniedWithoutRationaleIsPermanent() =
        assertEquals(NotificationGate.ExplainAppSettings, gate(A.PERMISSION_DENIED, PermissionRecord.Denied))

    @Test fun revokedLaterRequestsNatively() =
        assertEquals(NotificationGate.RequestPermission, gate(A.PERMISSION_DENIED, PermissionRecord.Revoked))

    @Test fun appNotificationsDisabledExplains() =
        assertEquals(NotificationGate.ExplainAppSettings, gate(A.NOTIFICATIONS_DISABLED, PermissionRecord.Unasked))

    @Test fun channelBlockedExplainsChannel() =
        assertEquals(NotificationGate.ExplainChannelSettings, gate(A.CHANNEL_BLOCKED, PermissionRecord.Unasked))

    @Test fun preTiramisuNeverRequests() =
        assertEquals(NotificationGate.ExplainAppSettings, gate(A.PERMISSION_DENIED, PermissionRecord.Unasked, sdk = 32))

    @Test fun grantedResult() =
        assertEquals(RequestOutcome.Granted, requestOutcome(PermissionRecord.Denied, true, false))

    @Test fun denialWithRationaleCanBeAskedAgain() =
        assertEquals(RequestOutcome.DeniedCanAskAgain, requestOutcome(PermissionRecord.Unasked, false, true))

    @Test fun firstFalseWithoutRationaleIsDismissalNotDenial() =
        assertEquals(RequestOutcome.Dismissed, requestOutcome(PermissionRecord.Unasked, false, false))

    @Test fun falseWithoutRationaleAfterEarlierRequestIsBlocked() {
        for (previous in listOf(PermissionRecord.Denied, PermissionRecord.Dismissed, PermissionRecord.Revoked)) {
            assertEquals(RequestOutcome.Blocked, requestOutcome(previous, false, false))
        }
    }

    @Test fun storedValuesRoundTrip() {
        assertEquals(PermissionRecord.Unasked, recordFromStored(null))
        assertEquals(PermissionRecord.Unasked, recordFromStored("requested"))
        assertEquals(PermissionRecord.Unasked, recordFromStored("existing_installation"))
        assertEquals(PermissionRecord.Denied, recordFromStored(storedValueFor(RequestOutcome.Blocked)))
        assertEquals(PermissionRecord.Dismissed, recordFromStored(storedValueFor(RequestOutcome.Dismissed)))
        assertEquals(PermissionRecord.Revoked, recordFromStored(storedValueFor(RequestOutcome.Granted)))
    }
}
