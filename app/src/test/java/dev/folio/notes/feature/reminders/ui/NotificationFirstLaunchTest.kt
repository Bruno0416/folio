package dev.folio.notes.feature.reminders.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationFirstLaunchTest {
    @Test fun freshEligibleInstallIsPrompted() {
        assertTrue(eligibleForFirstPrompt(33, false, false, 100, 100))
    }

    @Test fun priorRequestGrantUpgradeAndOlderPlatformSkipAutomaticPrompt() {
        assertFalse(eligibleForFirstPrompt(37, false, true, 100, 100))
        assertFalse(eligibleForFirstPrompt(37, true, false, 100, 100))
        assertFalse(eligibleForFirstPrompt(37, false, false, 100, 200))
        assertFalse(eligibleForFirstPrompt(32, false, false, 100, 100))
    }
}
