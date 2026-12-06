package com.alvnote.app.vault

import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.alvnote.core.crypto.VaultSession
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Quick-unlock biometrik (opt-in): membungkus DEK menggunakan kunci AES-256-GCM
 * di AndroidKeyStore yang mewajibkan autentikasi biometrik perangkat.
 * Tidak pernah menyimpan DEK plaintext.
 */
class BiometricVaultStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isEnrolled(): Boolean =
        prefs.contains(KEY_WRAPPED_DEK) && prefs.contains(KEY_IV) && getKeyStoreKey() != null

    fun prepareEncryptCipher(): Cipher {
        val secretKey = generateOrGetKey()
        return Cipher.getInstance(TRANSFORMATION).apply {
            init(Cipher.ENCRYPT_MODE, secretKey)
        }
    }

    fun prepareDecryptCipher(): Cipher? {
        val ivB64 = prefs.getString(KEY_IV, null) ?: return null
        val secretKey = getKeyStoreKey() ?: return null
        val iv = Base64.decode(ivB64, Base64.NO_WRAP)
        return Cipher.getInstance(TRANSFORMATION).apply {
            init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(TAG_BITS, iv))
        }
    }

    fun enrollWithAuthenticatedCipher(cipher: Cipher, vault: VaultSession) {
        val encrypted = vault.withDek { dek ->
            cipher.doFinal(dek)
        }
        val iv = cipher.iv
        prefs.edit()
            .putString(KEY_WRAPPED_DEK, Base64.encodeToString(encrypted, Base64.NO_WRAP))
            .putString(KEY_IV, Base64.encodeToString(iv, Base64.NO_WRAP))
            .apply()
    }

    fun unwrapDekWithAuthenticatedCipher(cipher: Cipher): ByteArray {
        val wrappedB64 = prefs.getString(KEY_WRAPPED_DEK, null)
            ?: error("Quick-unlock biometrik belum diaktifkan")
        val wrapped = Base64.decode(wrappedB64, Base64.NO_WRAP)
        return cipher.doFinal(wrapped)
    }

    fun clear() {
        prefs.edit().clear().apply()
        runCatching {
            val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            if (ks.containsAlias(KEY_ALIAS)) {
                ks.deleteEntry(KEY_ALIAS)
            }
        }
    }

    private fun getKeyStoreKey(): SecretKey? = runCatching {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        ks.getKey(KEY_ALIAS, null) as? SecretKey
    }.getOrNull()

    private fun generateOrGetKey(): SecretKey {
        getKeyStoreKey()?.let { return it }
        val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val builder = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setUserAuthenticationRequired(true)
            .setInvalidatedByBiometricEnrollment(true)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            builder.setUserAuthenticationParameters(0, KeyProperties.AUTH_BIOMETRIC_STRONG)
        } else {
            @Suppress("DEPRECATION")
            builder.setUserAuthenticationValidityDurationSeconds(-1)
        }

        keyGen.init(builder.build())
        return keyGen.generateKey()
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "alvnote_biometric_dek_v1"
        private const val PREFS_NAME = "alvnote_biometric_vault"
        private const val KEY_WRAPPED_DEK = "wrapped_dek_b64"
        private const val KEY_IV = "iv_b64"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val TAG_BITS = 128
    }
}

