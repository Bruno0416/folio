package dev.folio.notes.feature.locked.data

import dev.folio.notes.core.model.Note
import javax.crypto.AEADBadTagException
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test

class VaultCipherTest {
    @Test
    fun authenticatedCiphertextsUseDistinctNoncesAndRejectChangesOrForeignContexts() {
        val key = VaultCipher.bytes(32)
        val data = "synthetic-secret".toByteArray()
        val aad = VaultCipher.context("content", "one", "epoch", "1")
        val a = VaultCipher.seal(key, data, aad)
        val b = VaultCipher.seal(key, data, aad)
        assertFalse(a.copyOfRange(0, 12).contentEquals(b.copyOfRange(0, 12)))
        assertArrayEquals(data, VaultCipher.open(key, a, aad))
        assertThrows(AEADBadTagException::class.java) {
            VaultCipher.open(key, a, VaultCipher.context("content", "two", "epoch", "1"))
        }
        a[a.lastIndex] = (a.last().toInt() xor 1).toByte()
        assertThrows(AEADBadTagException::class.java) { VaultCipher.open(key, a, aad) }
        assertThrows(AEADBadTagException::class.java) { VaultCipher.open(VaultCipher.bytes(32), b, aad) }
    }

    @Test
    fun passwordEnvelopeRejectsWrongPasswordAndUnknownParameters() {
        val salt = VaultCipher.bytes(16)
        val key = VaultCipher.bytes(32)
        val correct = "correct synthetic passphrase".toCharArray()
        val derived = VaultCipher.derive(correct, salt, VaultCipher.ITERATIONS)
        val envelope = VaultCipher.seal(derived, key, VaultCipher.passwordContext)
        val wrong = VaultCipher.derive("incorrect test passphrase".toCharArray(), salt, VaultCipher.ITERATIONS)
        assertThrows(AEADBadTagException::class.java) { VaultCipher.open(wrong, envelope, VaultCipher.passwordContext) }
        assertArrayEquals(key, VaultCipher.open(derived, envelope, VaultCipher.passwordContext))
        assertThrows(IllegalArgumentException::class.java) { VaultCipher.derive(correct, salt, 1) }
    }

    @Test
    fun noteRoundTripIncludesLongUnicodeBodyAndAllOrganizationFlags() {
        val note = Note("one", "Locked 🌻", "e\u0301 🌻\n".repeat(25_000), "folder", 123, 456, true, true, true, true, 789, true)
        assertEquals(note, VaultPayload.decode(note.id, VaultPayload.content(note.title, note.bodyMarkdown, 456), VaultPayload.organization(note)))
    }
}
