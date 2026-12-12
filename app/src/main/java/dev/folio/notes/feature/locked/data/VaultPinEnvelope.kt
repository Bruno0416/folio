package dev.folio.notes.feature.locked.data

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import dev.folio.notes.data.db.VaultConfigEntity
import java.security.KeyStore
import java.security.UnrecoverableKeyException
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

sealed interface VaultCredential {
    data object Unconfigured : VaultCredential
    data object LegacyPassword : VaultCredential
    data class Pin(val length: Int) : VaultCredential
    data object Unsupported : VaultCredential
}

class VaultDeviceKeyException : Exception()
class VaultCorruptException : Exception()

internal object VaultPinEnvelope {
    const val VERSION = 2
    private const val STORE = "AndroidKeyStore"
    private const val ALIAS = "folio.locked.pin.outer.aes.v2"
    private const val TAG_BYTES = 16
    private const val INNER_BYTES = VaultCipher.IV_SIZE + 32 + TAG_BYTES
    private const val WRAPPED_BYTES = 1 + VaultCipher.IV_SIZE + INNER_BYTES + TAG_BYTES

    fun credential(config: VaultConfigEntity?): VaultCredential = when (config?.version) {
        null -> VaultCredential.Unconfigured
        VaultCipher.VERSION -> VaultCredential.LegacyPassword
        VERSION -> {
            val length = config.wrapped.firstOrNull()?.toInt()
            if (length != null && length in 4..6 && config.wrapped.size == WRAPPED_BYTES) VaultCredential.Pin(length)
            else VaultCredential.Unsupported
        }
        else -> VaultCredential.Unsupported
    }

    private fun deviceKey(create: Boolean): SecretKey {
        val keystore = KeyStore.getInstance(STORE).apply { load(null) }
        val existing = try { keystore.getKey(ALIAS, null) } catch (_: UnrecoverableKeyException) {
            throw VaultDeviceKeyException()
        }
        if (existing is SecretKey) return existing
        if (!create || keystore.containsAlias(ALIAS)) throw VaultDeviceKeyException()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, STORE).apply {
            init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setKeySize(256)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build())
        }.generateKey()
    }

    private fun binding(length: Int, salt: ByteArray) =
        VaultCipher.context("device-bound-pin", VERSION.toString(), VaultCipher.ITERATIONS.toString(), length.toString()) + salt

    fun wrap(pin: CharArray, master: ByteArray, allowCreateKey: Boolean): VaultConfigEntity {
        require(pin.size in 4..6 && pin.all { it in '0'..'9' })
        val salt = VaultCipher.bytes(16)
        val aad = binding(pin.size, salt)
        val derived = VaultCipher.derive(pin, salt, VaultCipher.ITERATIONS)
        val inner = try { VaultCipher.seal(derived, master, aad) } finally { derived.fill(0) }
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, deviceKey(allowCreateKey))
            cipher.updateAAD(aad)
            val envelope = byteArrayOf(pin.size.toByte()) + cipher.iv + cipher.doFinal(inner)
            VaultConfigEntity(version = VERSION, iterations = VaultCipher.ITERATIONS, salt = salt, wrapped = envelope)
        } catch (_: KeyPermanentlyInvalidatedException) {
            throw VaultDeviceKeyException()
        } finally {
            inner.fill(0)
        }
    }

    fun unwrap(pin: CharArray, config: VaultConfigEntity): ByteArray {
        val scheme = credential(config) as? VaultCredential.Pin ?: throw VaultCorruptException()
        if (config.salt.size != 16 || config.iterations != VaultCipher.ITERATIONS) throw VaultCorruptException()
        val aad = binding(scheme.length, config.salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        val offset = 1 + VaultCipher.IV_SIZE
        val inner = try {
            cipher.init(Cipher.DECRYPT_MODE, deviceKey(false), GCMParameterSpec(128, config.wrapped, 1, VaultCipher.IV_SIZE))
            cipher.updateAAD(aad)
            cipher.doFinal(config.wrapped, offset, config.wrapped.size - offset)
        } catch (_: AEADBadTagException) {
            throw VaultCorruptException()
        } catch (_: KeyPermanentlyInvalidatedException) {
            throw VaultDeviceKeyException()
        }
        try {
            if (pin.size != scheme.length || pin.any { it !in '0'..'9' }) throw VaultAuthException()
            val derived = VaultCipher.derive(pin, config.salt, config.iterations)
            return try {
                VaultCipher.open(derived, inner, aad)
            } catch (_: AEADBadTagException) {
                // The outer envelope already authenticated the salt and inner payload.
                throw VaultAuthException()
            } finally { derived.fill(0) }
        } finally { inner.fill(0) }
    }
}
