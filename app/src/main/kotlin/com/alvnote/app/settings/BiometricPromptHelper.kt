package com.alvnote.app.settings

import android.content.Context
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import javax.crypto.Cipher

object BiometricPromptHelper {
    private const val STRONG_BIOMETRIC = BiometricManager.Authenticators.BIOMETRIC_STRONG

    fun isAvailable(context: Context): Boolean =
        BiometricManager.from(context).canAuthenticate(STRONG_BIOMETRIC) == BiometricManager.BIOMETRIC_SUCCESS

    fun authenticateWithCrypto(
        activity: FragmentActivity,
        cipher: Cipher,
        title: String = "Buka Cepat Biometrik",
        subtitle: String = "Gunakan sidik jari/biometrik perangkat untuk membuka DEK",
        onSuccess: (Cipher) -> Unit,
        onError: (String) -> Unit,
    ) {
        val executor = ContextCompat.getMainExecutor(activity)
        val prompt = BiometricPrompt(
            activity,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    super.onAuthenticationSucceeded(result)
                    val unlockedCipher = result.cryptoObject?.cipher ?: cipher
                    onSuccess(unlockedCipher)
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    super.onAuthenticationError(errorCode, errString)
                    onError(errString.toString())
                }
            },
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setAllowedAuthenticators(STRONG_BIOMETRIC)
            .setNegativeButtonText("Batal")
            .build()
        prompt.authenticate(info, BiometricPrompt.CryptoObject(cipher))
    }
}
