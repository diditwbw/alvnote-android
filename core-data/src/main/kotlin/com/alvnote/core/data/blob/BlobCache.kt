package com.alvnote.core.data.blob

import android.content.Context
import com.alvnote.core.crypto.BlobCrypto
import com.alvnote.core.data.db.AttachmentBlobDao
import com.alvnote.core.data.db.AttachmentBlobEntity
import com.alvnote.core.data.network.ApiService
import com.alvnote.core.data.repo.AttachmentRef
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Base64
import java.util.UUID

/**
 * Penyimpanan lokal ciphertext lampiran di `filesDir/attachments` (dengan fallback baca
 * ke `cacheDir/blobs` untuk cache unduhan lama). Enkripsi & dekripsi dilakukan lewat
 * `BlobCrypto` (AES-256-GCM, AAD = utf8(lowercase(blobId)), IV 12 byte acak).
 */
class BlobCache(
    private val storageDir: File,
    private val legacyCacheDir: File? = null,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    constructor(context: Context) : this(
        storageDir = File(context.filesDir, "attachments").apply { mkdirs() },
        legacyCacheDir = File(context.cacheDir, "blobs"),
    )

    init {
        storageDir.mkdirs()
    }

    private fun safeFileName(blobId: String): String =
        "${blobId.trim().lowercase().replace(Regex("[^a-z0-9-]"), "_")}.enc"

    private fun primaryFile(blobId: String): File = File(storageDir, safeFileName(blobId))

    private fun legacyFile(blobId: String): File? = legacyCacheDir?.let { File(it, safeFileName(blobId)) }

    suspend fun saveLocalAttachment(
        noteId: String,
        bytes: ByteArray,
        mime: String,
        name: String,
        blobDao: AttachmentBlobDao? = null,
    ): AttachmentRef {
        val blobId = UUID.randomUUID().toString().lowercase()
        val encrypted = BlobCrypto.encrypt(plaintext = bytes, blobId = blobId)
        val targetFile = primaryFile(blobId)
        withContext(Dispatchers.IO) {
            targetFile.parentFile?.mkdirs()
            targetFile.writeBytes(encrypted.ciphertextWithTag)
        }
        blobDao?.upsert(
            AttachmentBlobEntity(
                blobId = blobId,
                noteId = noteId.trim(),
                path = targetFile.absolutePath,
                nonce = encrypted.nonceBytes,
                sizeBytes = bytes.size.toLong(),
                uploaded = false,
                createdAt = clock(),
            ),
        )
        val normalizedMime = mime.ifBlank { "application/octet-stream" }
        val isImage = normalizedMime.lowercase().startsWith("image/")
        return AttachmentRef(
            id = blobId,
            name = name.ifBlank { if (isImage) "image.jpg" else "lampiran" },
            mime = normalizedMime,
            size = bytes.size.toLong(),
            kind = if (isImage) "image" else "file",
            data = null,
            blobId = blobId,
            key = encrypted.keyBase64,
            nonce = encrypted.nonceBase64,
        )
    }

    suspend fun readCiphertext(blobId: String, explicitPath: String? = null): ByteArray? =
        withContext(Dispatchers.IO) {
            val candidates = buildList {
                if (!explicitPath.isNullOrBlank()) add(File(explicitPath))
                add(primaryFile(blobId))
                legacyFile(blobId)?.let(::add)
            }
            candidates.firstOrNull { it.exists() && it.length() > 0L }?.readBytes()
        }

    suspend fun deleteCachedBlob(blobId: String, explicitPath: String? = null) {
        withContext(Dispatchers.IO) {
            if (!explicitPath.isNullOrBlank()) {
                File(explicitPath).takeIf { it.exists() }?.delete()
            }
            primaryFile(blobId).takeIf { it.exists() }?.delete()
            legacyFile(blobId)?.takeIf { it.exists() }?.delete()
        }
    }

    suspend fun clearAll() {
        withContext(Dispatchers.IO) {
            storageDir.listFiles()?.forEach { it.delete() }
            legacyCacheDir?.listFiles()?.forEach { it.delete() }
        }
    }

    suspend fun openAttachment(
        ref: AttachmentRef,
        accessToken: String?,
        api: ApiService,
        blobDao: AttachmentBlobDao? = null,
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

        val explicitPath = blobDao?.getByBlobId(blobId)?.path
        val localCiphertext = readCiphertext(blobId, explicitPath)
        val ciphertext = if (localCiphertext != null) {
            localCiphertext
        } else {
            require(!accessToken.isNullOrBlank()) { "Login akun server diperlukan untuk mengunduh lampiran" }
            val downloaded = api.downloadAttachment(accessToken, blobId)
            val targetFile = primaryFile(blobId)
            withContext(Dispatchers.IO) {
                targetFile.parentFile?.mkdirs()
                targetFile.writeBytes(downloaded)
            }
            downloaded
        }

        return BlobCrypto.decrypt(
            ciphertextWithTag = ciphertext,
            blobId = blobId,
            keyBase64 = keyB64,
            nonceBase64 = nonceB64,
        )
    }
}
