package dev.folio.notes.feature.locked

import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import dev.folio.notes.R
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine

internal class BiometricFailure(val code: Int) : Exception()

internal object VaultBiometrics {
    private const val alias = "folio.locked.biometric.aes.v1"
    private const val store = "AndroidKeyStore"
    private val strong = BiometricManager.Authenticators.BIOMETRIC_STRONG

    fun availability(activity: FragmentActivity): Int = BiometricManager.from(activity).canAuthenticate(strong)

    fun deleteKey() {
        keyStore().deleteEntry(alias)
    }

    private fun keyStore() = KeyStore.getInstance(store).apply { load(null) }

    @Suppress("DEPRECATION")
    fun prepare(iv: ByteArray?): Cipher {
        val key = if (iv == null) {
            // Replacing an invalidated alias is permissible only after password unlock.
            val builder = KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setKeySize(256)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setUserAuthenticationRequired(true)
                .setInvalidatedByBiometricEnrollment(true)
            if (Build.VERSION.SDK_INT >= 30) {
                builder.setUserAuthenticationParameters(0, KeyProperties.AUTH_BIOMETRIC_STRONG)
            } else {
                builder.setUserAuthenticationValidityDurationSeconds(-1)
            }
            KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, store).apply {
                init(builder.build())
            }.generateKey()
        } else {
            keyStore().getKey(alias, null) as? SecretKey ?: throw java.security.InvalidKeyException()
        }
        return Cipher.getInstance("AES/GCM/NoPadding").apply {
            if (iv == null) init(Cipher.ENCRYPT_MODE, key) else init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
        }
    }

    suspend fun authenticate(activity: FragmentActivity, cipher: Cipher): Cipher =
        suspendCancellableCoroutine { continuation ->
            val prompt = BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    if (!continuation.isActive) return
                    val authenticated = result.cryptoObject?.cipher
                    if (authenticated === cipher) continuation.resume(cipher)
                    else continuation.resumeWithException(java.security.InvalidKeyException())
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    if (continuation.isActive) continuation.resumeWithException(BiometricFailure(errorCode))
                }
            })
            continuation.invokeOnCancellation { activity.runOnUiThread { prompt.cancelAuthentication() } }
            prompt.authenticate(
                BiometricPrompt.PromptInfo.Builder()
                    .setTitle(activity.getString(R.string.private_biometric))
                    .setAllowedAuthenticators(strong)
                    .setNegativeButtonText(activity.getString(R.string.private_cancel))
                    .build(),
                BiometricPrompt.CryptoObject(cipher),
            )
        }
}
