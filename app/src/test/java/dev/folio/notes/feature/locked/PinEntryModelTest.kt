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
}
