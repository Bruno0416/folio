package dev.folio.notes.feature.locked

import org.junit.Assert.*
import org.junit.Test

class PinEntryModelTest {
    @Test fun leadingZeroesAndAllLengthsRoundTripWithoutPublishingCredentials() {
        for (value in listOf("0004", "00251", "003456")) {
            val model = PinEntryModel()
            model.begin(PinStep.Create)
            value.forEach { model.type(it.digitToInt()) }
            assertFalse(model.state.value.toString().contains(value))
            assertEquals(PinStep.Create, model.state.value.step)
            model.continueCreation()
            assertEquals(PinStep.Confirm, model.state.value.step)
            assertEquals(value.length, model.state.value.length)
            value.forEach { model.type(it.digitToInt()) }
            assertArrayEquals(value.toCharArray(), model.confirmed())
            assertEquals(0, model.state.value.digits)
        }
    }

    @Test fun mismatchReportsOnlyAfterFullConfirmationAndRetryRemainsPossible() {
        val model = PinEntryModel()
        model.begin(PinStep.Create)
        repeat(3) { model.type(3) }
        model.continueCreation()
        assertEquals(PinStep.Create, model.state.value.step)
        model.type(6)
        model.erase()
        model.type(0)
        model.continueCreation()
        repeat(3) { model.type(7) }
        assertNull(model.confirmed())
        assertFalse(model.state.value.mismatch)
        model.type(7)
        assertNull(model.confirmed())
        assertTrue(model.state.value.mismatch)
        listOf(3, 3, 3, 0).forEach { model.type(it) }
        assertArrayEquals(charArrayOf('3', '3', '3', '0'), model.confirmed())
    }

    @Test fun automaticBiometricsAreConsumedOncePerExplicitEntry() {
        val entry = PinEntryModel()
        entry.begin(PinStep.Unlock, 4)
        assertTrue(entry.claimAutomaticPrompt())
        assertFalse(entry.claimAutomaticPrompt())
        entry.clear()
        entry.begin(PinStep.Unlock, 4)
        assertFalse(entry.claimAutomaticPrompt())
        val next = PinEntryModel()
        next.begin(PinStep.Unlock, 4, CredentialTask.EnableBiometrics)
        assertFalse(next.claimAutomaticPrompt())
        next.begin(PinStep.Unlock, 4)
        assertTrue(next.claimAutomaticPrompt())
    }

    @Test fun cancellingClearsPrimaryCredentialAndPartlyEnteredPin() {
        val model = PinEntryModel()
        model.begin(PinStep.Create, purpose = CredentialTask.Migrate)
        model.retainCurrent(charArrayOf('s','y','n'))
        model.type(0)
        model.clear()
        assertEquals(0,model.takeCurrent().size)
        assertEquals(0,model.takeInput().size)
        assertFalse(model.initialized)
    }

    @Test fun biometricFirstEntryFallsBackToPinWhenThePromptEnds() {
        val model = PinEntryModel()
        model.begin(PinStep.Unlock, 4, biometricFirst = true)
        assertTrue(model.state.value.biometric)
        assertFalse(model.type(1))
        assertEquals(0, model.state.value.digits)
        assertTrue(model.claimAutomaticPrompt())
        val token = model.beginBiometricAttempt()
        assertTrue(model.isCurrentAttempt(token))
        model.endBiometricAttempt(token)
        assertFalse(model.state.value.biometric)
        assertFalse(model.isCurrentAttempt(token))
        model.type(1)
        assertEquals(1, model.state.value.digits)
    }

    @Test fun automaticPromptIsNotOfferedAgainAfterFallbackOrRelock() {
        val model = PinEntryModel()
        model.begin(PinStep.Unlock, 4, biometricFirst = true)
        assertTrue(model.automaticPromptPending)
        assertTrue(model.claimAutomaticPrompt())
        model.endBiometricAttempt(model.beginBiometricAttempt())
        assertFalse(model.claimAutomaticPrompt())
        assertFalse(model.automaticPromptPending)
        // A state update or re-entry does not re-arm the automatic prompt.
        model.begin(PinStep.Unlock, 4, biometricFirst = model.automaticPromptPending)
        assertFalse(model.state.value.biometric)
        assertFalse(model.claimAutomaticPrompt())
    }

    @Test fun lateResultAfterUsePinIsIgnoredButCurrentAttemptStillCounts() {
        val model = PinEntryModel()
        model.begin(PinStep.Unlock, 6, biometricFirst = true)
        val first = model.beginBiometricAttempt()
        model.fallBackToPin()
        assertFalse(model.isCurrentAttempt(first))
        assertFalse(model.state.value.biometric)
        // A late error for the abandoned prompt must not disturb a later manual attempt.
        val retry = model.beginBiometricAttempt()
        model.endBiometricAttempt(first)
        assertTrue(model.state.value.biometric)
        assertTrue(model.isCurrentAttempt(retry))
        model.clear()
        assertFalse(model.isCurrentAttempt(retry))
    }

    @Test fun biometricOnlyStartsOnTheUnlockGateForEntry() {
        val model = PinEntryModel()
        model.begin(PinStep.Unlock, 4, CredentialTask.Change, biometricFirst = true)
        assertFalse(model.state.value.biometric)
        model.begin(PinStep.Create, biometricFirst = true)
        assertFalse(model.state.value.biometric)
    }

    @Test fun eraseOnEmptyPinIsANoOpAndErasesOneDigitAtATime() {
        val model = PinEntryModel()
        model.begin(PinStep.Unlock, 4)
        val before = model.state.value
        model.erase()
        assertSame(before, model.state.value)
        model.type(1); model.type(2)
        model.erase()
        assertEquals(1, model.state.value.digits)
        model.erase(); model.erase()
        assertEquals(0, model.state.value.digits)
    }
}
