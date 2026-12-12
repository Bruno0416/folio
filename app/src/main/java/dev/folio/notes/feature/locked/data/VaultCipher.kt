package dev.folio.notes.feature.locked.data

import java.nio.ByteBuffer
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

internal object VaultCipher {
    const val VERSION = 1
    const val ITERATIONS = 600_000
    const val IV_SIZE = 12
    val passwordContext = context("password")
    val biometricContext = context("biometric")
    private val random = SecureRandom()

    fun bytes(count: Int) = ByteArray(count).also(random::nextBytes)

    fun context(vararg parts: String): ByteArray {
        val fields = (listOf("dev.folio.notes/vault/1") + parts).map { it.toByteArray(Charsets.UTF_8) }
        val out = ByteBuffer.allocate(fields.sumOf { it.size + Int.SIZE_BYTES })
        fields.forEach { out.putInt(it.size).put(it) }
        return out.array()
    }

    fun derive(password: CharArray, salt: ByteArray, iterations: Int): ByteArray {
        require(iterations == ITERATIONS && salt.size == 16)
        val spec = PBEKeySpec(password, salt, iterations, 256)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    fun seal(key: ByteArray, plain: ByteArray, aad: ByteArray): ByteArray {
        val iv = bytes(IV_SIZE)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
        cipher.updateAAD(aad)
        return iv + cipher.doFinal(plain)
    }

    fun open(key: ByteArray, envelope: ByteArray, aad: ByteArray): ByteArray {
        require(envelope.size >= IV_SIZE + 16)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, envelope, 0, IV_SIZE))
        cipher.updateAAD(aad)
        return cipher.doFinal(envelope, IV_SIZE, envelope.size - IV_SIZE)
    }
}
