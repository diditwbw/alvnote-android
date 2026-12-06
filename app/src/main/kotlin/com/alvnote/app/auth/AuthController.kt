package com.alvnote.app.auth

import android.util.Base64
import com.alvnote.app.vault.VaultController
import com.alvnote.core.crypto.Kdf
import com.alvnote.core.crypto.KdfParams
import com.alvnote.core.crypto.KeyWrap
import com.alvnote.core.data.network.ApiService
import com.alvnote.core.data.network.RegisterPendingResponse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.IOException
import java.security.SecureRandom
import javax.crypto.AEADBadTagException

class AuthController(
    private val api: ApiService,
    private val sessionStore: AuthSessionStore,
    private val vaultController: VaultController,
    private val onAccountSwitch: suspend () -> Unit = {},
) {
    private val rng = SecureRandom()

    private val _session = MutableStateFlow(sessionStore.load())
    val session: StateFlow<SavedAuthSession?> = _session.asStateFlow()

    private val _pendingEmail = MutableStateFlow<String?>(null)
    val pendingEmail: StateFlow<String?> = _pendingEmail.asStateFlow()

    private var pendingDek: ByteArray? = null
    private var pendingSaltB64: String? = null
    private var pendingWrappedB64: String? = null
    private var pendingNonceB64: String? = null

    suspend fun login(email: String, password: String): LoginOutcome {
        val normalizedEmail = email.trim().lowercase()
        require(normalizedEmail.isNotBlank()) { "Email wajib diisi" }
        require(password.isNotEmpty()) { "Master password wajib diisi" }

        val saved = _session.value
        var offlineFallback = false
        val preLogin = try {
            api.preLogin(normalizedEmail)
        } catch (io: IOException) {
            if (saved != null && saved.email.equals(normalizedEmail, ignoreCase = true)) {
                offlineFallback = true
                null
            } else {
                throw IOException("Tidak dapat terhubung ke server (${io.message ?: "jaringan error"})", io)
            }
        }

        val saltB64: String
        val kdfParams: KdfParams
        if (preLogin != null) {
            require(preLogin.kdfType.equals("argon2id", ignoreCase = true)) {
                "Tipe KDF server '${preLogin.kdfType}' belum didukung di Android (wajib argon2id)"
            }
            saltB64 = preLogin.salt
            kdfParams = KdfParams(
                memoryKiB = preLogin.kdfMemory ?: KdfParams.V2.memoryKiB,
                iterations = preLogin.kdfIterations.coerceAtLeast(KdfParams.MIN_ITERATIONS),
                parallelism = preLogin.kdfParallel ?: KdfParams.V2.parallelism,
            ).also { it.requireWithinBounds() }
        } else {
            saltB64 = saved!!.saltBase64
            kdfParams = saved.kdfParams.also { it.requireWithinBounds() }
        }

        val saltBytes = Base64.decode(saltB64, Base64.NO_WRAP)
        val keys = withContext(Dispatchers.Default) {
            Kdf.deriveKeys(password, saltBytes, kdfParams, hkdfSalt = saltBytes)
        }

        try {
            if (offlineFallback) {
                val activeSaved = saved!!
                val dek = unwrapOrCopyKek(
                    kek = keys.kek,
                    wrappedB64 = activeSaved.vaultWrappedKeyBase64,
                    nonceB64 = activeSaved.vaultNonceBase64,
                )
                vaultController.unlockWithDek(dek)
                return LoginOutcome(isOffline = true)
            }

            val authKeyHex = keys.authKey.toLowerHex()
            val authResp = api.login(normalizedEmail, authKeyHex)
            val dek = unwrapOrCopyKek(
                kek = keys.kek,
                wrappedB64 = authResp.vaultWrappedKey,
                nonceB64 = authResp.vaultNonce,
            )

            val updatedSession = SavedAuthSession(
                userId = authResp.user.id,
                email = authResp.user.email,
                tier = authResp.user.tier,
                accessToken = authResp.token,
                refreshToken = authResp.refreshToken,
                saltBase64 = saltB64,
                kdfParams = kdfParams,
                vaultWrappedKeyBase64 = authResp.vaultWrappedKey,
                vaultNonceBase64 = authResp.vaultNonce,
            )
            if (saved == null || saved.userId != authResp.user.id) {
                onAccountSwitch()
            }
            sessionStore.save(updatedSession)
            _session.value = updatedSession
            vaultController.unlockWithDek(dek)
            return LoginOutcome(isOffline = false)
        } finally {
            keys.wipe()
        }
    }

    suspend fun register(email: String, password: String): RegisterPendingResponse {
        val normalizedEmail = email.trim().lowercase()
        require(normalizedEmail.isNotBlank()) { "Email wajib diisi" }
        require(password.length >= 8) { "Master password minimal 8 karakter" }

        clearPendingRegistration()

        val salt = ByteArray(32).also { rng.nextBytes(it) }
        val dek = ByteArray(32).also { rng.nextBytes(it) }
        val params = KdfParams.V2

        val keys = withContext(Dispatchers.Default) {
            Kdf.deriveKeys(password, salt, params, hkdfSalt = salt)
        }

        return try {
            val wrapped = KeyWrap.wrapDek(keys.kek, dek)
            val saltB64 = Base64.encodeToString(salt, Base64.NO_WRAP)
            val wrappedB64 = Base64.encodeToString(wrapped.ciphertextWithTag, Base64.NO_WRAP)
            val nonceB64 = Base64.encodeToString(wrapped.nonce, Base64.NO_WRAP)

            val resp = api.register(
                email = normalizedEmail,
                authKeyHex = keys.authKey.toLowerHex(),
                saltBase64 = saltB64,
                vaultWrappedKey = wrappedB64,
                vaultNonce = nonceB64,
            )

            pendingDek = dek
            pendingSaltB64 = saltB64
            pendingWrappedB64 = wrappedB64
            pendingNonceB64 = nonceB64
            _pendingEmail.value = normalizedEmail
            resp
        } catch (t: Throwable) {
            dek.fill(0)
            throw t
        } finally {
            keys.wipe()
        }
    }

    suspend fun verifyRegisterOtp(otp: String) {
        val email = _pendingEmail.value ?: error("Tidak ada pendaftaran yang menunggu OTP")
        val dek = pendingDek ?: error("Sesi pendaftaran tidak lengkap, silakan daftar ulang")
        val saltB64 = pendingSaltB64 ?: error("Salt pendaftaran hilang")

        val authResp = api.verifyRegisterOtp(email, otp)
        val saved = SavedAuthSession(
            userId = authResp.user.id,
            email = authResp.user.email,
            tier = authResp.user.tier,
            accessToken = authResp.token,
            refreshToken = authResp.refreshToken,
            saltBase64 = saltB64,
            kdfParams = KdfParams.V2,
            vaultWrappedKeyBase64 = authResp.vaultWrappedKey ?: pendingWrappedB64,
            vaultNonceBase64 = authResp.vaultNonce ?: pendingNonceB64,
        )
        onAccountSwitch()
        sessionStore.save(saved)
        _session.value = saved

        // Pindahkan kepemilikan dek ke VaultSession (tanpa meng-zero array yang diserahkan).
        pendingDek = null
        pendingSaltB64 = null
        pendingWrappedB64 = null
        pendingNonceB64 = null
        _pendingEmail.value = null

        vaultController.unlockWithDek(dek)
    }

    suspend fun resendRegisterOtp(): RegisterPendingResponse {
        val email = _pendingEmail.value ?: error("Tidak ada pendaftaran yang menunggu OTP")
        return api.resendRegisterOtp(email)
    }

    fun cancelPendingRegistration() {
        clearPendingRegistration()
    }

    fun logout() {
        clearPendingRegistration()
        sessionStore.clear()
        _session.value = null
        vaultController.lock()
    }

    private fun clearPendingRegistration() {
        pendingDek?.fill(0)
        pendingDek = null
        pendingSaltB64 = null
        pendingWrappedB64 = null
        pendingNonceB64 = null
        _pendingEmail.value = null
    }

    private fun unwrapOrCopyKek(
        kek: ByteArray,
        wrappedB64: String?,
        nonceB64: String?,
    ): ByteArray {
        if (!wrappedB64.isNullOrBlank() && !nonceB64.isNullOrBlank()) {
            return try {
                val wrapped = Base64.decode(wrappedB64, Base64.NO_WRAP)
                val nonce = Base64.decode(nonceB64, Base64.NO_WRAP)
                KeyWrap.unwrapDek(kek, nonce, wrapped)
            } catch (e: AEADBadTagException) {
                throw IllegalArgumentException("Master password salah atau kunci brankas tidak cocok", e)
            }
        }
        return kek.copyOf()
    }

    private fun ByteArray.toLowerHex(): String =
        joinToString("") { "%02x".format(it) }
}

data class LoginOutcome(val isOffline: Boolean)

