package com.alvnote.core.crypto

import java.security.SecureRandom
import java.util.Base64

/**
 * Enkripsi dan dekripsi biner blob lampiran memakai AES-256-GCM.
 * Format identik dengan `blobCrypto.ts` di web dan `blobstore` di backend Go:
 * - Kunci: 32 byte acak (AES-256), Base64 standar di AttachmentRef.key
 * - Nonce: 12 byte acak (96-bit IV), Base64 standar di AttachmentRef.nonce
 * - AAD: UTF-8 bytes dari blobId huruf kecil
 * - Output: ciphertext || 16-byte GCM tag
 */
object BlobCrypto {
    const val KEY_BYTES = AesGcm.KEY_SIZE
    const val NONCE_BYTES = AesGcm.NONCE_SIZE
    private val rng = SecureRandom()

    data class EncryptedBlob(
        val ciphertextWithTag: ByteArray,
        val keyBase64: String,
        val nonceBase64: String,
        val nonceBytes: ByteArray,
    )

    fun encodeAad(blobId: String): ByteArray {
        val normalized = blobId.trim().lowercase()
        require(normalized.isNotEmpty()) { "blobId tidak boleh kosong untuk AAD" }
        return normalized.toByteArray(Charsets.UTF_8)
    }

    fun encrypt(
        plaintext: ByteArray,
        blobId: String,
        keyOverride: ByteArray? = null,
        nonceOverride: ByteArray? = null,
    ): EncryptedBlob {
        val key = keyOverride?.copyOf() ?: ByteArray(KEY_BYTES).also { rng.nextBytes(it) }
        val nonce = nonceOverride?.copyOf() ?: ByteArray(NONCE_BYTES).also { rng.nextBytes(it) }
        require(key.size == KEY_BYTES) { "Kunci AES-256-GCM harus $KEY_BYTES byte" }
        require(nonce.size == NONCE_BYTES) { "Nonce AES-256-GCM harus $NONCE_BYTES byte" }
        return try {
            val aad = encodeAad(blobId)
            val sealed = if (nonceOverride != null) {
                AesGcm.sealWithNonce(
                    key = key,
                    nonce = nonce,
                    aad = aad,
                    plaintext = plaintext,
                )
            } else {
                AesGcm.seal(
                    key = key,
                    aad = aad,
                    plaintext = plaintext,
                )
            }
            EncryptedBlob(
                ciphertextWithTag = sealed.ciphertextWithTag,
                keyBase64 = Base64.getEncoder().encodeToString(key),
                nonceBase64 = Base64.getEncoder().encodeToString(sealed.nonce),
                nonceBytes = sealed.nonce,
            )
        } finally {
            key.fill(0)
        }
    }

    fun decrypt(
        ciphertextWithTag: ByteArray,
        blobId: String,
        keyBase64: String,
        nonceBase64: String,
    ): ByteArray {
        val key = Base64.getDecoder().decode(keyBase64.trim())
        val nonce = Base64.getDecoder().decode(nonceBase64.trim())
        require(key.size == KEY_BYTES) { "Kunci AES-256-GCM harus $KEY_BYTES byte" }
        require(nonce.size == NONCE_BYTES) { "Nonce AES-256-GCM harus $NONCE_BYTES byte" }
        return try {
            AesGcm.open(
                key = key,
                nonce = nonce,
                aad = encodeAad(blobId),
                ciphertextWithTag = ciphertextWithTag,
            )
        } finally {
            key.fill(0)
        }
    }
}

