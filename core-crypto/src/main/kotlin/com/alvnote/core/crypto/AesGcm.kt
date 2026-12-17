package com.alvnote.core.crypto

import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

class Sealed(val nonce: ByteArray, val ciphertextWithTag: ByteArray)

/**
 * AES-256-GCM, nonce acak 12 byte, keluaran ciphertext || tag (sama dengan
 * Rust, Go, dan WebCrypto). Buat Cipher baru di setiap operasi.
 * AAD catatan = note.id; AAD lampiran = UTF-8 dari blobId huruf kecil.
 */
object AesGcm {
    const val NONCE_SIZE = 12
    const val KEY_SIZE = 32
    private const val TAG_BITS = 128
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private val rng = SecureRandom()

    fun seal(key: ByteArray, aad: ByteArray, plaintext: ByteArray): Sealed {
        val nonce = ByteArray(NONCE_SIZE).also { rng.nextBytes(it) }
        return sealWithNonce(key = key, nonce = nonce, aad = aad, plaintext = plaintext)
    }

    internal fun sealWithNonce(
        key: ByteArray,
        nonce: ByteArray,
        aad: ByteArray,
        plaintext: ByteArray,
    ): Sealed {
        require(key.size == KEY_SIZE) { "kunci AES-256 harus 32 byte" }
        require(nonce.size == NONCE_SIZE) { "nonce AES-GCM harus 12 byte" }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BITS, nonce))
        if (aad.isNotEmpty()) cipher.updateAAD(aad)
        val ciphertextWithTag = cipher.doFinal(plaintext)
        return Sealed(nonce = nonce, ciphertextWithTag = ciphertextWithTag)
    }

    fun open(key: ByteArray, nonce: ByteArray, aad: ByteArray, ciphertextWithTag: ByteArray): ByteArray {
        require(key.size == KEY_SIZE) { "kunci AES-256 harus 32 byte" }
        require(nonce.size == NONCE_SIZE) { "nonce AES-GCM harus 12 byte" }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BITS, nonce))
        if (aad.isNotEmpty()) cipher.updateAAD(aad)
        return cipher.doFinal(ciphertextWithTag)
    }
}
