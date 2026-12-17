package com.alvnote.core.crypto

import com.lambdapioneer.argon2kt.Argon2Kt
import com.lambdapioneer.argon2kt.Argon2Mode
import com.lambdapioneer.argon2kt.Argon2Version
import java.text.Normalizer
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

class DerivedKeys(val authKey: ByteArray, val kek: ByteArray) {
    fun wipe() {
        authKey.fill(0)
        kek.fill(0)
    }
}

object Kdf {
    const val LABEL_AUTH = "notes-e2ee-auth-key-v1"
    const val LABEL_ENC = "notes-e2ee-encryption-key-v1"
    private const val ARGON2_OUTPUT_LEN = 64
    private const val KEY_LEN = 32
    private const val HMAC_SHA256 = "HmacSHA256"
    private val argonLock = Any()

    /**
     * NFKC -> UTF-8 -> Argon2id (output 64 byte) -> HKDF-SHA256 (label auth / enc).
     * Default hkdfSalt = 32 byte nol (golden vectors), atau teruskan salt KDF untuk
     * kompatibilitas dengan klien web (notes-frontend).
     */
    fun deriveKeys(
        password: String,
        salt: ByteArray,
        params: KdfParams,
        hkdfSalt: ByteArray = ByteArray(KEY_LEN),
    ): DerivedKeys {
        params.requireWithinBounds()
        require(salt.size >= 16) { "salt KDF minimal 16 byte" }

        val passwordBytes = normalizePassword(password)
        var master: ByteArray? = null
        return try {
            val result = synchronized(argonLock) {
                Argon2Kt().hash(
                    mode = Argon2Mode.ARGON2_ID,
                    password = passwordBytes,
                    salt = salt,
                    tCostInIterations = params.iterations,
                    mCostInKibibyte = params.memoryKiB,
                    parallelism = params.parallelism,
                    hashLengthInBytes = ARGON2_OUTPUT_LEN,
                    version = Argon2Version.V13,
                )
            }
            val masterBytes = result.rawHashAsByteArray()
            master = masterBytes
            deriveKeysFromMaster(masterBytes, hkdfSalt)
        } finally {
            passwordBytes.fill(0)
            master?.fill(0)
        }
    }

    /**
     * Menurunkan kunci mentah langsung dari Argon2id (tanpa HKDF) untuk format cadangan .alvbackup V3.
     */
    fun deriveRawKey(
        password: String,
        salt: ByteArray,
        params: KdfParams = KdfParams(memoryKiB = 65536, iterations = 3, parallelism = 1),
        hashLength: Int = KEY_LEN,
    ): ByteArray {
        params.requireWithinBounds()
        require(salt.size >= 16) { "salt KDF minimal 16 byte" }
        require(hashLength in 16..64) { "panjang kunci tidak valid" }

        val passwordBytes = normalizePassword(password)
        return try {
            val result = synchronized(argonLock) {
                Argon2Kt().hash(
                    mode = Argon2Mode.ARGON2_ID,
                    password = passwordBytes,
                    salt = salt,
                    tCostInIterations = params.iterations,
                    mCostInKibibyte = params.memoryKiB,
                    parallelism = params.parallelism,
                    hashLengthInBytes = hashLength,
                    version = Argon2Version.V13,
                )
            }
            result.rawHashAsByteArray()
        } finally {
            passwordBytes.fill(0)
        }
    }

    internal fun normalizePassword(password: String): ByteArray =
        Normalizer.normalize(password, Normalizer.Form.NFKC).toByteArray(Charsets.UTF_8)

    internal fun deriveKeysFromMaster(
        master: ByteArray,
        hkdfSalt: ByteArray = ByteArray(KEY_LEN),
    ): DerivedKeys {
        val prk = hkdfExtract(salt = hkdfSalt, ikm = master)
        return try {
            val authKey = hkdfExpand(prk, LABEL_AUTH.toByteArray(Charsets.UTF_8), KEY_LEN)
            val kek = hkdfExpand(prk, LABEL_ENC.toByteArray(Charsets.UTF_8), KEY_LEN)
            DerivedKeys(authKey = authKey, kek = kek)
        } finally {
            prk.fill(0)
        }
    }

    private fun hkdfExtract(salt: ByteArray, ikm: ByteArray): ByteArray {
        val effectiveSalt = if (salt.isEmpty()) ByteArray(KEY_LEN) else salt
        val mac = Mac.getInstance(HMAC_SHA256)
        mac.init(SecretKeySpec(effectiveSalt, HMAC_SHA256))
        return mac.doFinal(ikm)
    }

    private fun hkdfExpand(prk: ByteArray, info: ByteArray, length: Int): ByteArray {
        val mac = Mac.getInstance(HMAC_SHA256)
        mac.init(SecretKeySpec(prk, HMAC_SHA256))
        val out = ByteArray(length)
        var prev = ByteArray(0)
        var offset = 0
        var counter = 1
        while (offset < length) {
            mac.reset()
            mac.update(prev)
            mac.update(info)
            mac.update(counter.toByte())
            prev = mac.doFinal()
            val copyLen = minOf(prev.size, length - offset)
            System.arraycopy(prev, 0, out, offset, copyLen)
            offset += copyLen
            counter++
        }
        return out
    }
}
