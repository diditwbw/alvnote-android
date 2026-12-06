package com.alvnote.app.auth

import android.content.Context
import com.alvnote.core.crypto.KdfParams

data class SavedAuthSession(
    val userId: String,
    val email: String,
    val tier: String,
    val accessToken: String,
    val refreshToken: String?,
    val saltBase64: String,
    val kdfParams: KdfParams,
    val vaultWrappedKeyBase64: String?,
    val vaultNonceBase64: String?,
)

/**
 * Menyimpan metadata sesi akun (JWT & parameter KDF/wrapped key terenkripsi).
 * Tidak pernah menyimpan master password atau DEK plaintext.
 */
class AuthSessionStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(): SavedAuthSession? {
        val userId = prefs.getString(KEY_USER_ID, null) ?: return null
        val email = prefs.getString(KEY_EMAIL, null) ?: return null
        val token = prefs.getString(KEY_ACCESS_TOKEN, null) ?: return null
        val salt = prefs.getString(KEY_SALT, null) ?: return null
        val params = KdfParams(
            memoryKiB = prefs.getInt(KEY_KDF_MEM, KdfParams.V2.memoryKiB),
            iterations = prefs.getInt(KEY_KDF_ITER, KdfParams.V2.iterations),
            parallelism = prefs.getInt(KEY_KDF_PAR, KdfParams.V2.parallelism),
        )
        return SavedAuthSession(
            userId = userId,
            email = email,
            tier = prefs.getString(KEY_TIER, "free") ?: "free",
            accessToken = token,
            refreshToken = prefs.getString(KEY_REFRESH_TOKEN, null),
            saltBase64 = salt,
            kdfParams = params,
            vaultWrappedKeyBase64 = prefs.getString(KEY_VAULT_WRAPPED, null),
            vaultNonceBase64 = prefs.getString(KEY_VAULT_NONCE, null),
        )
    }

    fun save(session: SavedAuthSession) {
        prefs.edit()
            .putString(KEY_USER_ID, session.userId)
            .putString(KEY_EMAIL, session.email)
            .putString(KEY_TIER, session.tier)
            .putString(KEY_ACCESS_TOKEN, session.accessToken)
            .putString(KEY_REFRESH_TOKEN, session.refreshToken)
            .putString(KEY_SALT, session.saltBase64)
            .putInt(KEY_KDF_MEM, session.kdfParams.memoryKiB)
            .putInt(KEY_KDF_ITER, session.kdfParams.iterations)
            .putInt(KEY_KDF_PAR, session.kdfParams.parallelism)
            .putString(KEY_VAULT_WRAPPED, session.vaultWrappedKeyBase64)
            .putString(KEY_VAULT_NONCE, session.vaultNonceBase64)
            .apply()
    }

    fun clear() {
        prefs.edit().clear().apply()
    }

    companion object {
        private const val PREFS_NAME = "alvnote_auth_session"
        private const val KEY_USER_ID = "user_id"
        private const val KEY_EMAIL = "email"
        private const val KEY_TIER = "tier"
        private const val KEY_ACCESS_TOKEN = "access_token"
        private const val KEY_REFRESH_TOKEN = "refresh_token"
        private const val KEY_SALT = "salt_b64"
        private const val KEY_KDF_MEM = "kdf_mem"
        private const val KEY_KDF_ITER = "kdf_iter"
        private const val KEY_KDF_PAR = "kdf_par"
        private const val KEY_VAULT_WRAPPED = "vault_wrapped_key"
        private const val KEY_VAULT_NONCE = "vault_nonce"
    }
}

