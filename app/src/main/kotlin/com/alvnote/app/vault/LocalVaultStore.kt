package com.alvnote.app.vault

import android.content.Context
import android.util.Base64
import com.alvnote.core.crypto.Kdf
import com.alvnote.core.crypto.KdfParams
import com.alvnote.core.crypto.KeyWrap
import com.alvnote.core.crypto.VaultSession
import java.security.SecureRandom

/**
 * Menyimpan metadata brankas lokal (salt, parameter KDF, dan DEK yang sudah dibungkus KEK).
 * Tidak pernah menyimpan DEK plaintext atau password.
 */
class LocalVaultStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val rng = SecureRandom()

    fun isInitialized(): Boolean =
        prefs.contains(KEY_SALT) && prefs.contains(KEY_WRAPPED_DEK) && prefs.contains(KEY_WRAP_NONCE)

    fun createLocalVault(password: String, vault: VaultSession) {
        require(password.length >= MIN_PASSWORD_LENGTH) {
            "Password minimal $MIN_PASSWORD_LENGTH karakter"
        }
        val salt = ByteArray(SALT_BYTES).also { rng.nextBytes(it) }
        val dek = ByteArray(DEK_BYTES).also { rng.nextBytes(it) }
        val params = KdfParams.V2
        val keys = Kdf.deriveKeys(password, salt, params)
        try {
            val wrapped = KeyWrap.wrapDek(keys.kek, dek)
            prefs.edit()
                .putString(KEY_SALT, b64Encode(salt))
                .putString(KEY_WRAPPED_DEK, b64Encode(wrapped.ciphertextWithTag))
                .putString(KEY_WRAP_NONCE, b64Encode(wrapped.nonce))
                .putInt(KEY_KDF_MEM, params.memoryKiB)
                .putInt(KEY_KDF_ITER, params.iterations)
                .putInt(KEY_KDF_PAR, params.parallelism)
                .apply()
            vault.unlock(dek)
        } catch (t: Throwable) {
            dek.fill(0)
            throw t
        } finally {
            keys.wipe()
        }
    }

    fun unlockLocalVault(password: String, vault: VaultSession) {
        check(isInitialized()) { "Brankas lokal belum dibuat" }
        val salt = b64Decode(prefs.getString(KEY_SALT, null)!!)
        val wrappedDek = b64Decode(prefs.getString(KEY_WRAPPED_DEK, null)!!)
        val nonce = b64Decode(prefs.getString(KEY_WRAP_NONCE, null)!!)
        val params = KdfParams(
            memoryKiB = prefs.getInt(KEY_KDF_MEM, KdfParams.V2.memoryKiB),
            iterations = prefs.getInt(KEY_KDF_ITER, KdfParams.V2.iterations),
            parallelism = prefs.getInt(KEY_KDF_PAR, KdfParams.V2.parallelism),
        ).also { it.requireWithinBounds() }

        val keys = Kdf.deriveKeys(password, salt, params)
        try {
            val dek = KeyWrap.unwrapDek(keys.kek, nonce, wrappedDek)
            vault.unlock(dek)
        } finally {
            keys.wipe()
        }
    }

    fun clearLocalVault(vault: VaultSession) {
        vault.lock()
        prefs.edit().clear().apply()
    }

    private fun b64Encode(bytes: ByteArray): String =
        Base64.encodeToString(bytes, Base64.NO_WRAP)

    private fun b64Decode(str: String): ByteArray =
        Base64.decode(str, Base64.NO_WRAP)

    companion object {
        private const val PREFS_NAME = "alvnote_vault"
        private const val KEY_SALT = "salt_b64"
        private const val KEY_WRAPPED_DEK = "wrapped_dek_b64"
        private const val KEY_WRAP_NONCE = "wrap_nonce_b64"
        private const val KEY_KDF_MEM = "kdf_memory_kib"
        private const val KEY_KDF_ITER = "kdf_iterations"
        private const val KEY_KDF_PAR = "kdf_parallelism"
        private const val SALT_BYTES = 32
        private const val DEK_BYTES = 32
        const val MIN_PASSWORD_LENGTH = 8
    }
}

