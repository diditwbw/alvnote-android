package com.alvnote.core.data.repo

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.alvnote.core.crypto.AesGcm
import com.alvnote.core.crypto.VaultSession
import com.alvnote.core.data.blob.BlobCache
import com.alvnote.core.data.db.AttachmentBlobDao
import com.alvnote.core.data.db.NoteDao
import com.alvnote.core.data.db.NoteEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.util.UUID
import javax.crypto.AEADBadTagException

data class AttachmentRef(
    val id: String,
    val name: String,
    val mime: String,
    val size: Long,
    val kind: String,
    val data: String? = null,
    val blobId: String? = null,
    val key: String? = null,
    val nonce: String? = null,
)

data class DecryptedNote(
    val id: String,
    val title: String,
    val content: String,
    val tags: List<String> = emptyList(),
    val attachments: List<AttachmentRef> = emptyList(),
    val color: String? = null,
    val notebook: String = "",
    val isArchived: Boolean = false,
    val isFavorite: Boolean = false,
    val isPinned: Boolean = false,
    val isReadOnly: Boolean = false,
    val isLocked: Boolean = false,
    val syncOff: Boolean = false,
    val expiresAt: Long? = null,
    val reminderAt: Long? = null,
    val version: Long = 0L,
    val updatedAt: Long = 0L,
    val syncState: Int = SYNC_PENDING,
) {
    companion object {
        const val SYNC_SYNCED = 0
        const val SYNC_PENDING = 1
    }
}

/**
 * Antarmuka repository (selaras dengan klien lain). Enkripsi/dekripsi memakai
 * VaultSession + AesGcm di sini, bukan di UI.
 */
interface NotesRepository {
    fun observeNotes(): Flow<List<DecryptedNote>>
    fun observeTrash(): Flow<List<DecryptedNote>>
    suspend fun getNote(id: String): DecryptedNote?
    suspend fun saveNote(
        id: String = UUID.randomUUID().toString(),
        title: String,
        content: String,
        tags: List<String> = emptyList(),
        attachments: List<AttachmentRef> = emptyList(),
        color: String? = null,
        notebook: String = "",
    ): DecryptedNote

    suspend fun deleteNote(id: String)
    suspend fun setArchived(id: String, archived: Boolean)
    suspend fun setFavorite(id: String, favorite: Boolean)
    suspend fun setPinned(id: String, pinned: Boolean)
    suspend fun setReadOnly(id: String, readOnly: Boolean)
    suspend fun setLocked(id: String, locked: Boolean)
    suspend fun setSyncOff(id: String, syncOff: Boolean)
    suspend fun setExpiresAt(id: String, expiresAt: Long?)
    suspend fun setReminderAt(id: String, reminderAt: Long?)
    suspend fun restoreNote(id: String)
    suspend fun purgeNote(id: String)
    suspend fun addAttachment(noteId: String, uri: Uri): AttachmentRef =
        error("addAttachment tidak didukung pada implementasi ini")
    suspend fun addAttachmentBytes(
        noteId: String,
        bytes: ByteArray,
        mime: String,
        name: String,
    ): AttachmentRef = error("addAttachmentBytes tidak didukung pada implementasi ini")
}

class LocalNotesRepository(
    private val noteDao: NoteDao,
    private val vault: VaultSession,
    private val attachmentBlobDao: AttachmentBlobDao? = null,
    private val blobCache: BlobCache? = null,
    private val appContext: Context? = null,
    private val maxAttachmentBytesProvider: () -> Long = { DEFAULT_MAX_ATTACHMENT_BYTES },
    private val clock: () -> Long = { System.currentTimeMillis() },
) : NotesRepository {

    override fun observeNotes(): Flow<List<DecryptedNote>> =
        noteDao.observeAll().map { entities ->
            vault.withDek { dek ->
                entities.mapNotNull { tryDecryptEntity(dek, it) }
            }
        }

    override fun observeTrash(): Flow<List<DecryptedNote>> =
        noteDao.observeTrash().map { entities ->
            vault.withDek { dek ->
                entities.mapNotNull { entity ->
                    if (entity.encryptedPayload.isEmpty() || entity.nonce.isEmpty()) {
                        DecryptedNote(
                            id = entity.id,
                            title = "(Catatan di Sampah)",
                            content = "",
                            version = entity.version,
                            updatedAt = entity.updatedAt,
                            syncState = entity.syncState,
                        )
                    } else {
                        tryDecryptEntity(dek, entity)
                    }
                }
            }
        }

    override suspend fun getNote(id: String): DecryptedNote? {
        val entity = noteDao.getById(id) ?: return null
        if (entity.isDeleted) return null
        return vault.withDek { dek -> tryDecryptEntity(dek, entity) }
    }

    override suspend fun saveNote(
        id: String,
        title: String,
        content: String,
        tags: List<String>,
        attachments: List<AttachmentRef>,
        color: String?,
        notebook: String,
    ): DecryptedNote {
        val cleanId = id.trim()
        require(cleanId.isNotEmpty()) { "id catatan tidak boleh kosong" }
        val cleanNotebook = notebook.trim()
        val existing = noteDao.getById(cleanId)
        val existingDecrypted = existing?.let {
            if (it.encryptedPayload.isNotEmpty() && it.nonce.isNotEmpty()) {
                vault.withDek { dek -> tryDecryptEntity(dek, it) }
            } else {
                null
            }
        }
        val preservedArchived = existingDecrypted?.isArchived ?: false
        val preservedFavorite = existingDecrypted?.isFavorite ?: false
        val preservedPinned = existingDecrypted?.isPinned ?: false
        val preservedReadOnly = existingDecrypted?.isReadOnly ?: false
        val preservedLocked = existingDecrypted?.isLocked ?: false
        val preservedSyncOff = existingDecrypted?.syncOff ?: false
        val preservedExpiresAt = existingDecrypted?.expiresAt
        val preservedReminderAt = existingDecrypted?.reminderAt
        val now = clock()
        val payloadBytes = NotePayloadCodec.encode(
            title = title,
            content = content,
            tags = tags,
            attachments = attachments,
            color = color,
            notebook = cleanNotebook,
            isArchived = preservedArchived,
            isFavorite = preservedFavorite,
            isPinned = preservedPinned,
            isReadOnly = preservedReadOnly,
            isLocked = preservedLocked,
            syncOff = preservedSyncOff,
            expiresAt = preservedExpiresAt,
            reminderAt = preservedReminderAt,
        )

        val sealed = vault.withDek { dek ->
            AesGcm.seal(
                key = dek,
                aad = noteAad(cleanId),
                plaintext = payloadBytes,
            )
        }

        val entity = NoteEntity(
            id = cleanId,
            nonce = sealed.nonce,
            encryptedPayload = sealed.ciphertextWithTag,
            version = existing?.version ?: 0L,
            syncState = DecryptedNote.SYNC_PENDING,
            updatedAt = now,
            isDeleted = false,
        )
        noteDao.upsert(entity)
        return DecryptedNote(
            id = cleanId,
            title = title,
            content = content,
            tags = tags,
            attachments = attachments,
            color = color,
            notebook = cleanNotebook,
            isArchived = preservedArchived,
            isFavorite = preservedFavorite,
            isPinned = preservedPinned,
            isReadOnly = preservedReadOnly,
            isLocked = preservedLocked,
            syncOff = preservedSyncOff,
            expiresAt = preservedExpiresAt,
            reminderAt = preservedReminderAt,
            version = entity.version,
            updatedAt = now,
            syncState = DecryptedNote.SYNC_PENDING,
        )
    }

    override suspend fun deleteNote(id: String) {
        noteDao.softDelete(id = id.trim(), updatedAt = clock())
    }

    override suspend fun setArchived(id: String, archived: Boolean) {
        updateNotePayload(id) { it.copy(isArchived = archived) }
    }

    override suspend fun setFavorite(id: String, favorite: Boolean) {
        updateNotePayload(id) { it.copy(isFavorite = favorite) }
    }

    override suspend fun setPinned(id: String, pinned: Boolean) {
        updateNotePayload(id) { it.copy(isPinned = pinned) }
    }

    override suspend fun setReadOnly(id: String, readOnly: Boolean) {
        updateNotePayload(id) { it.copy(isReadOnly = readOnly) }
    }

    override suspend fun setLocked(id: String, locked: Boolean) {
        updateNotePayload(id) { it.copy(isLocked = locked) }
    }

    override suspend fun setSyncOff(id: String, syncOff: Boolean) {
        updateNotePayload(id) { it.copy(syncOff = syncOff) }
    }

    override suspend fun setExpiresAt(id: String, expiresAt: Long?) {
        updateNotePayload(id) { it.copy(expiresAt = expiresAt) }
    }

    override suspend fun setReminderAt(id: String, reminderAt: Long?) {
        updateNotePayload(id) { it.copy(reminderAt = reminderAt) }
    }

    private suspend fun updateNotePayload(id: String, transform: (DecryptedNote) -> DecryptedNote) {
        val cleanId = id.trim()
        val existing = noteDao.getById(cleanId) ?: return
        if (existing.encryptedPayload.isEmpty() || existing.nonce.isEmpty()) return
        val current = vault.withDek { dek -> tryDecryptEntity(dek, existing) } ?: return
        val updated = transform(current)
        val now = clock()
        val payloadBytes = NotePayloadCodec.encode(
            title = updated.title,
            content = updated.content,
            tags = updated.tags,
            attachments = updated.attachments,
            color = updated.color,
            notebook = updated.notebook,
            isArchived = updated.isArchived,
            isFavorite = updated.isFavorite,
            isPinned = updated.isPinned,
            isReadOnly = updated.isReadOnly,
            isLocked = updated.isLocked,
            syncOff = updated.syncOff,
            expiresAt = updated.expiresAt,
            reminderAt = updated.reminderAt,
        )
        val sealed = vault.withDek { dek ->
            AesGcm.seal(
                key = dek,
                aad = noteAad(cleanId),
                plaintext = payloadBytes,
            )
        }
        noteDao.upsert(
            existing.copy(
                nonce = sealed.nonce,
                encryptedPayload = sealed.ciphertextWithTag,
                syncState = DecryptedNote.SYNC_PENDING,
                updatedAt = now,
            ),
        )
    }

    override suspend fun restoreNote(id: String) {
        noteDao.restore(id = id.trim(), updatedAt = clock())
    }

    override suspend fun purgeNote(id: String) {
        val cleanId = id.trim()
        val cache = blobCache
        if (cache != null) {
            attachmentBlobDao?.getByNoteId(cleanId)?.forEach { blob ->
                cache.deleteCachedBlob(blob.blobId, blob.path)
            }
            val existing = noteDao.getById(cleanId)
            if (existing != null && existing.encryptedPayload.isNotEmpty() && existing.nonce.isNotEmpty()) {
                runCatching {
                    vault.withDek { dek -> tryDecryptEntity(dek, existing) }
                }.getOrNull()?.attachments?.forEach { att ->
                    att.blobId?.takeIf { it.isNotBlank() }?.let { cache.deleteCachedBlob(it) }
                }
            }
        }
        attachmentBlobDao?.deleteByNoteId(cleanId)
        noteDao.deleteById(id = cleanId)
    }

    override suspend fun addAttachment(noteId: String, uri: Uri): AttachmentRef {
        val ctx = checkNotNull(appContext) { "Context diperlukan untuk membaca lampiran dari URI" }
        val (bytes, mime, name) = withContext(Dispatchers.IO) {
            val mimeType = ctx.contentResolver.getType(uri) ?: "image/jpeg"
            var fileName = "gambar.jpg"
            ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) fileName = cursor.getString(idx) ?: fileName
                }
            }
            val rawBytes = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: error("Gagal membaca berkas gambar")
            Triple(rawBytes, mimeType, fileName)
        }
        return addAttachmentBytes(noteId = noteId, bytes = bytes, mime = mime, name = name)
    }

    override suspend fun addAttachmentBytes(
        noteId: String,
        bytes: ByteArray,
        mime: String,
        name: String,
    ): AttachmentRef {
        val cache = checkNotNull(blobCache) { "BlobCache diperlukan untuk menyimpan lampiran lokal" }
        require(bytes.isNotEmpty()) { "Berkas gambar kosong" }
        val maxBytes = maxAttachmentBytesProvider()
        if (maxBytes > 0L && bytes.size.toLong() > maxBytes) {
            throw IllegalArgumentException(
                "Ukuran file (${formatBytesHuman(bytes.size.toLong())}) melebihi batas paket Anda (maks. ${formatBytesHuman(maxBytes)})",
            )
        }
        return cache.saveLocalAttachment(
            noteId = noteId,
            bytes = bytes,
            mime = mime,
            name = name,
            blobDao = attachmentBlobDao,
        )
    }

    companion object {
        const val DEFAULT_MAX_ATTACHMENT_BYTES = 2L * 1024L * 1024L

        private fun formatBytesHuman(bytes: Long): String {
            val mb = bytes / (1024.0 * 1024.0)
            return if (mb >= 1.0) {
                if (bytes % (1024L * 1024L) == 0L) "${bytes / (1024L * 1024L)} MB"
                else "%.1f MB".format(mb)
            } else {
                "${(bytes / 1024L).coerceAtLeast(1L)} KB"
            }
        }
    }

    private fun tryDecryptEntity(dek: ByteArray, entity: NoteEntity): DecryptedNote? =
        try {
            decryptEntity(dek, entity)
        } catch (_: AEADBadTagException) {
            null
        }

    private fun decryptEntity(dek: ByteArray, entity: NoteEntity): DecryptedNote {
        val plaintext = AesGcm.open(
            key = dek,
            nonce = entity.nonce,
            aad = noteAad(entity.id),
            ciphertextWithTag = entity.encryptedPayload,
        )
        val payload = NotePayloadCodec.decode(plaintext)
        return DecryptedNote(
            id = entity.id,
            title = payload.title,
            content = payload.content,
            tags = payload.tags,
            attachments = payload.attachments,
            color = payload.color,
            notebook = payload.notebook,
            isArchived = payload.isArchived,
            isFavorite = payload.isFavorite,
            isPinned = payload.isPinned,
            isReadOnly = payload.isReadOnly,
            isLocked = payload.isLocked,
            syncOff = payload.syncOff,
            expiresAt = payload.expiresAt,
            reminderAt = payload.reminderAt,
            version = entity.version,
            updatedAt = entity.updatedAt,
            syncState = entity.syncState,
        )
    }

    private fun noteAad(noteId: String): ByteArray =
        noteId.trim().lowercase().toByteArray(Charsets.UTF_8)
}
