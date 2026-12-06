package com.alvnote.core.data.blob

import android.content.Context
import com.alvnote.core.crypto.AesGcm
import com.alvnote.core.data.network.ApiService
import com.alvnote.core.data.repo.AttachmentRef
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.SecureRandom
import java.util.Base64
import java.util.UUID

/**
 * Cache ciphertext lampiran di penyimpanan privat aplikasi. Dekripsi saat dibuka
 * (AAD = UTF-8 dari blobId huruf kecil, nonce dari AttachmentRef).
 */
class BlobCache(context: Context) {
    private val cacheDir = File(context.cacheDir, "blobs").apply { mkdirs() }
    private val rng = SecureRandom()

    suspend fun deleteCachedBlob(blobId: String) {
        val safeName = blobId.replace(Regex("[^a-z0-9-]"), "_")
        val file = File(cacheDir, "$safeName.enc")
        withContext(Dispatchers.IO) {
            if (file.exists()) {
                file.delete()
            }
        }
    }

    suspend fun encryptAndUploadAttachment(
        noteId: String,
        bytes: ByteArray,
        mime: String,
        name: String,
        accessToken: String?,
        api: ApiService,
    ): AttachmentRef {
        val blobId = UUID.randomUUID().toString().lowercase()
        val attId = "att_${blobId.replace("-", "").take(12)}"
        val key = ByteArray(32).also { rng.nextBytes(it) }
        return try {
            val sealed = AesGcm.seal(
                key = key,
                aad = blobId.toByteArray(Charsets.UTF_8),
                plaintext = bytes,
            )
            val cachedFile = File(cacheDir, "${blobId.replace(Regex("[^a-z0-9-]"), "_")}.enc")
            withContext(Dispatchers.IO) {
                cachedFile.writeBytes(sealed.ciphertextWithTag)
            }
            if (!accessToken.isNullOrBlank()) {
                api.uploadAttachment(
                    accessToken = accessToken,
                    noteId = noteId,
                    blobId = blobId,
                    ciphertext = sealed.ciphertextWithTag,
                )
            }
            AttachmentRef(
                id = attId,
                name = name.ifBlank { "image.jpg" },
                mime = mime.ifBlank { "image/jpeg" },
                size = bytes.size.toLong(),
                kind = "image",
                blobId = blobId,
                key = Base64.getEncoder().encodeToString(key),
                nonce = Base64.getEncoder().encodeToString(sealed.nonce),
            )
        } finally {
            key.fill(0)
        }
    }

    suspend fun openAttachment(
        ref: AttachmentRef,
        accessToken: String?,
        api: ApiService,
    ): ByteArray {
        if (!ref.data.isNullOrBlank()) {
            return Base64.getDecoder().decode(ref.data.trim())
        }

        val blobId = ref.blobId?.trim()?.lowercase()
        val keyB64 = ref.key?.trim()
        val nonceB64 = ref.nonce?.trim()
        require(!blobId.isNullOrBlank() && !keyB64.isNullOrBlank() && !nonceB64.isNullOrBlank()) {
            "Metadata kunci lampiran tidak lengkap"
        }

        val cachedFile = File(cacheDir, "${blobId.replace(Regex("[^a-z0-9-]"), "_")}.enc")
        val ciphertext = withContext(Dispatchers.IO) {
            if (cachedFile.exists() && cachedFile.length() > 0L) {
                cachedFile.readBytes()
            } else {
                require(!accessToken.isNullOrBlank()) { "Login akun server diperlukan untuk mengunduh lampiran" }
                val downloaded = api.downloadAttachment(accessToken, blobId)
                cachedFile.writeBytes(downloaded)
                downloaded
            }
        }

        val key = Base64.getDecoder().decode(keyB64)
        val nonce = Base64.getDecoder().decode(nonceB64)
        return try {
            AesGcm.open(
                key = key,
                nonce = nonce,
                aad = blobId.toByteArray(Charsets.UTF_8),
                ciphertextWithTag = ciphertext,
            )
        } finally {
            key.fill(0)
        }
    }
}
