package com.alvnote.core.data.sync

import android.content.Context
import com.alvnote.core.crypto.AesGcm
import com.alvnote.core.crypto.VaultSession
import com.alvnote.core.data.blob.BlobCache
import com.alvnote.core.data.db.AttachmentBlobDao
import com.alvnote.core.data.db.NoteDao
import com.alvnote.core.data.db.NoteEntity
import com.alvnote.core.data.network.ApiException
import com.alvnote.core.data.network.ApiService
import com.alvnote.core.data.network.RemoteNoteDto
import com.alvnote.core.data.network.SyncPushNoteItem
import com.alvnote.core.data.repo.DecryptedNote
import com.alvnote.core.data.repo.NotePayloadCodec
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.util.Base64

interface SyncCursorStore {
    fun getSinceVersion(userId: String): Long
    fun setSinceVersion(userId: String, version: Long)
}

class SharedPrefsSyncCursorStore(context: Context) : SyncCursorStore {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override fun getSinceVersion(userId: String): Long =
        prefs.getLong("$KEY_PREFIX$userId", 0L)

    override fun setSinceVersion(userId: String, version: Long) {
        prefs.edit().putLong("$KEY_PREFIX$userId", version).apply()
    }

    companion object {
        private const val PREFS_NAME = "alvnote_sync_cursor"
        private const val KEY_PREFIX = "since_version_"
    }
}

interface PendingConflictStore {
    fun getAll(): List<NoteEntity>
    fun enqueue(entity: NoteEntity)
    fun replaceAll(entities: List<NoteEntity>)
}

class SharedPrefsPendingConflictStore(context: Context) : PendingConflictStore {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override fun getAll(): List<NoteEntity> {
        val raw = prefs.getString(KEY_ITEMS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    add(
                        NoteEntity(
                            id = obj.getString("id"),
                            nonce = Base64.getDecoder().decode(obj.getString("nonce")),
                            encryptedPayload = Base64.getDecoder().decode(obj.getString("payload")),
                            version = obj.optLong("version", 0L),
                            syncState = DecryptedNote.SYNC_PENDING,
                            updatedAt = obj.optLong("updated_at", 0L),
                            isDeleted = obj.optBoolean("is_deleted", false),
                        ),
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    override fun enqueue(entity: NoteEntity) {
        val current = getAll().toMutableList()
        if (current.none { it.id == entity.id && it.updatedAt == entity.updatedAt }) {
            current.add(entity)
            replaceAll(current)
        }
    }

    override fun replaceAll(entities: List<NoteEntity>) {
        val arr = JSONArray()
        for (e in entities) {
            arr.put(
                JSONObject()
                    .put("id", e.id)
                    .put("nonce", Base64.getEncoder().encodeToString(e.nonce))
                    .put("payload", Base64.getEncoder().encodeToString(e.encryptedPayload))
                    .put("version", e.version)
                    .put("updated_at", e.updatedAt)
                    .put("is_deleted", e.isDeleted),
            )
        }
        prefs.edit().putString(KEY_ITEMS, arr.toString()).apply()
    }

    companion object {
        private const val PREFS_NAME = "alvnote_pending_conflicts"
        private const val KEY_ITEMS = "items"
    }
}

data class SyncSummary(
    val pushedCount: Int,
    val pulledCount: Int,
    val conflictCount: Int,
    val latestVersion: Long,
    val fullResetPerformed: Boolean = false,
    val massDeletionBlockedCount: Int = 0,
    val blobUploadErrorCount: Int = 0,
    val lastBlobUploadError: String? = null,
)

/**
 * Mesin sinkronisasi E2EE: hanya menyentuh ciphertext (NoteEntity <-> DTO).
 * VaultSession dan BlobCache opsional digunakan untuk salinan konflik & pembersihan blob.
 */
class NotesSyncEngine(
    private val noteDao: NoteDao,
    private val api: ApiService,
    private val cursorStore: SyncCursorStore,
    private val vault: VaultSession? = null,
    private val blobCache: BlobCache? = null,
    private val pendingConflictStore: PendingConflictStore? = null,
    private val attachmentBlobDao: AttachmentBlobDao? = null,
) {
    suspend fun sync(
        userId: String,
        accessToken: String,
        reconcileHardDeletes: Boolean = true,
        allowMassDeletion: Boolean = false,
    ): SyncSummary {
        flushPendingLockedConflicts()
        var pushedCount = 0
        var conflictCount = 0
        var latestVersion = cursorStore.getSinceVersion(userId)

        // 1. Sebelum push catatan: unggah semua blob lampiran lokal (uploaded = false) milik catatan pending.
        val pending = noteDao.pendingSync()
        val blockedByBlobFailure = HashSet<String>()
        var blobUploadErrorCount = 0
        var lastBlobUploadError: String? = null
        if (pending.isNotEmpty() && attachmentBlobDao != null && blobCache != null) {
            for (entity in pending) {
                if (entity.isDeleted) continue
                val pendingBlobs = attachmentBlobDao.getPendingForNote(entity.id)
                for (blob in pendingBlobs) {
                    val ciphertext = blobCache.readCiphertext(blob.blobId, blob.path)
                    if (ciphertext == null) {
                        blockedByBlobFailure.add(entity.id)
                        blobUploadErrorCount++
                        lastBlobUploadError = "File lampiran lokal tidak ditemukan"
                        break
                    }
                    try {
                        api.uploadAttachment(
                            accessToken = accessToken,
                            noteId = blob.noteId,
                            blobId = blob.blobId,
                            ciphertext = ciphertext,
                        )
                        attachmentBlobDao.markUploaded(blob.blobId)
                    } catch (apiErr: ApiException) {
                        blockedByBlobFailure.add(entity.id)
                        if (apiErr.statusCode == 409 || apiErr.statusCode == 400) {
                            // 409 ErrBlobIDConflict atau 400: jangan tandai uploaded, catat error agar tampil di UI & lewati catatan ini.
                            blobUploadErrorCount++
                            lastBlobUploadError = apiErr.message ?: "HTTP ${apiErr.statusCode}"
                            break
                        }
                        throw apiErr
                    } catch (t: Throwable) {
                        blockedByBlobFailure.add(entity.id)
                        throw t
                    }
                }
            }
        }

        // 2. Push perubahan lokal yang tertunda (maks 500 per batch sesuai kontrak backend).
        val pushable = pending.filter { it.id !in blockedByBlobFailure }
        if (pushable.isNotEmpty()) {
            val byId = pushable.associateBy { it.id }
            for (batch in pushable.chunked(MAX_PUSH_BATCH)) {
                val pushItems = batch.map { entity ->
                    SyncPushNoteItem(
                        id = entity.id,
                        baseVersion = entity.version,
                        clientUpdatedAt = entity.updatedAt,
                        isDeleted = entity.isDeleted,
                        encryptedPayload = Base64.getEncoder().encodeToString(entity.encryptedPayload),
                        nonce = Base64.getEncoder().encodeToString(entity.nonce),
                    )
                }
                val resp = api.pushNotes(accessToken, pushItems)
                if (resp.latestVersion > latestVersion) {
                    latestVersion = resp.latestVersion
                }
                for (result in resp.results) {
                    pushedCount++
                    val original = byId[result.id]
                    when (result.status) {
                        STATUS_CONFLICT_SERVER -> {
                            conflictCount++
                            val serverNote = result.serverNote
                            if (serverNote != null && serverNote.isPurged) {
                                if (original != null && !original.isDeleted) {
                                    val copy = createConflictCopyEntity(original)
                                    if (copy != null) {
                                        if (noteDao.getById(copy.id) == null) noteDao.upsert(copy)
                                    } else if (vault?.isUnlocked() != true) {
                                        pendingConflictStore?.enqueue(original)
                                    }
                                }
                                deleteNoteAndCachedBlobs(result.id)
                            } else if (serverNote != null) {
                                val winning = serverNote.toEntity()
                                if (original != null && !original.isDeleted) {
                                    preserveConflictCopy(losing = original, winning = winning)
                                }
                                noteDao.upsert(winning)
                            } else if (original != null) {
                                noteDao.upsert(
                                    original.copy(
                                        version = result.version,
                                        syncState = DecryptedNote.SYNC_SYNCED,
                                    ),
                                )
                            }
                        }
                        STATUS_CONFLICT_CLIENT -> {
                            conflictCount++
                            val serverNote = result.serverNote
                            if (original != null) {
                                val winning = original.copy(
                                    version = result.version,
                                    syncState = DecryptedNote.SYNC_SYNCED,
                                )
                                if (serverNote != null && !serverNote.isDeleted && !serverNote.isPurged) {
                                    preserveConflictCopy(losing = serverNote.toEntity(), winning = winning)
                                }
                                noteDao.upsert(winning)
                            }
                        }
                        else -> {
                            if (original != null) {
                                noteDao.upsert(
                                    original.copy(
                                        version = result.version,
                                        syncState = DecryptedNote.SYNC_SYNCED,
                                    ),
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2. Pull dari server. Jika server membalas 409 SYNC_RESET_REQUIRED, jalankan reset non-destruktif.
        suspend fun pullPages(
            startCursor: Long,
            seenIds: MutableSet<String>?,
        ): Pair<Int, Long> {
            var c = startCursor
            var count = 0
            while (true) {
                val resp = api.pullNotes(accessToken, c)
                for (remote in resp.notes) {
                    seenIds?.add(remote.id)
                    if (remote.isPurged) {
                        deleteNoteAndCachedBlobs(remote.id)
                        count++
                        continue
                    }
                    val local = noteDao.getById(remote.id)
                    if (local != null && local.syncState != DecryptedNote.SYNC_SYNCED) {
                        continue
                    }
                    val entity = remote.toEntity().let { incoming ->
                        if (incoming.isDeleted && incoming.encryptedPayload.isEmpty() && local != null && local.encryptedPayload.isNotEmpty()) {
                            incoming.copy(
                                nonce = local.nonce,
                                encryptedPayload = local.encryptedPayload,
                            )
                        } else {
                            incoming
                        }
                    }
                    if (entity.isDeleted) {
                        // Catatan masuk sampah: hanya hapus blob yang sudah terunggah (uploaded=true),
                        // pertahankan uploaded=false jika catatan dipulihkan dari sampah.
                        cleanupLocalBlobsForNote(entity.id, onlyUploaded = true)
                    }
                    noteDao.upsert(entity)
                    count++
                }
                if (resp.latestVersion > c) {
                    c = resp.latestVersion
                }
                if (!resp.hasMore || resp.notes.isEmpty()) {
                    break
                }
            }
            return count to c
        }

        var cursor = if (reconcileHardDeletes) 0L else cursorStore.getSinceVersion(userId)
        val seenServerIds = if (reconcileHardDeletes) HashSet<String>() else null
        var pulledCount = 0
        var fullResetPerformed = false
        var massDeletionBlockedCount = 0

        try {
            val (count, nextCursor) = pullPages(cursor, seenServerIds)
            pulledCount = count
            cursor = nextCursor
            if (cursor > latestVersion) {
                latestVersion = cursor
            }
            if (seenServerIds != null) {
                for (localSyncedId in noteDao.syncedIds()) {
                    if (localSyncedId !in seenServerIds) {
                        deleteNoteAndCachedBlobs(localSyncedId)
                    }
                }
            }
            cursorStore.setSinceVersion(userId, cursor)
        } catch (apiErr: ApiException) {
            if (apiErr.statusCode != 409 || apiErr.errorCode != CODE_SYNC_RESET_REQUIRED) {
                throw apiErr
            }
            fullResetPerformed = true
            val serverIds = HashSet<String>()
            val (count, nextCursor) = pullPages(0L, serverIds)
            pulledCount = count
            cursor = nextCursor
            if (cursor > latestVersion) {
                latestVersion = cursor
            }

            val allLocal = noteDao.allNotes()
            val syncedMissing = allLocal.filter {
                it.syncState == DecryptedNote.SYNC_SYNCED && it.version > 0L && it.id !in serverIds
            }
            val localSyncedTotal = allLocal.count {
                it.syncState == DecryptedNote.SYNC_SYNCED && it.version > 0L
            }
            val triggersMassGuard = !allowMassDeletion &&
                localSyncedTotal > 0 &&
                syncedMissing.size > 20 &&
                syncedMissing.size * 2 > localSyncedTotal

            val toDeleteIds = mutableListOf<String>()
            val toUpsert = mutableListOf<NoteEntity>()

            if (triggersMassGuard) {
                massDeletionBlockedCount = syncedMissing.size
            } else {
                for (ghost in syncedMissing) {
                    toDeleteIds.add(ghost.id)
                    cleanupBlobsForEntity(ghost)
                }
            }

            val dirtyMissing = allLocal.filter {
                it.syncState != DecryptedNote.SYNC_SYNCED && it.version > 0L && it.id !in serverIds
            }
            for (dirtyGhost in dirtyMissing) {
                val rekeyed = createConflictCopyEntity(dirtyGhost)
                if (rekeyed != null) {
                    toDeleteIds.add(dirtyGhost.id)
                    toUpsert.add(rekeyed)
                }
            }

            if (toDeleteIds.isNotEmpty() || toUpsert.isNotEmpty()) {
                noteDao.applyResetReconciliation(toDeleteIds, toUpsert)
            }
            cursorStore.setSinceVersion(userId, cursor)
        }

        return SyncSummary(
            pushedCount = pushedCount,
            pulledCount = pulledCount,
            conflictCount = conflictCount,
            latestVersion = latestVersion,
            fullResetPerformed = fullResetPerformed,
            massDeletionBlockedCount = massDeletionBlockedCount,
            blobUploadErrorCount = blobUploadErrorCount,
            lastBlobUploadError = lastBlobUploadError,
        )
    }

    private fun RemoteNoteDto.toEntity(): NoteEntity = NoteEntity(
        id = id,
        nonce = if (nonce.isBlank()) ByteArray(0) else Base64.getDecoder().decode(nonce),
        encryptedPayload = if (encryptedPayload.isBlank()) ByteArray(0) else Base64.getDecoder().decode(encryptedPayload),
        version = version,
        syncState = DecryptedNote.SYNC_SYNCED,
        updatedAt = clientUpdatedAt,
        isDeleted = isDeleted,
    )

    private suspend fun deleteNoteAndCachedBlobs(noteId: String) {
        noteDao.getById(noteId)?.let { cleanupBlobsForEntity(it) }
        cleanupLocalBlobsForNote(noteId, onlyUploaded = false)
        noteDao.deleteById(noteId)
    }

    private suspend fun cleanupLocalBlobsForNote(noteId: String, onlyUploaded: Boolean) {
        val cache = blobCache
        val dao = attachmentBlobDao ?: return
        for (blob in dao.getByNoteId(noteId)) {
            if (onlyUploaded && !blob.uploaded) continue
            cache?.deleteCachedBlob(blob.blobId, blob.path)
            dao.deleteByBlobId(blob.blobId)
        }
    }

    private suspend fun cleanupBlobsForEntity(entity: NoteEntity) {
        val cache = blobCache ?: return
        val activeVault = vault ?: return
        if (!activeVault.isUnlocked() || entity.encryptedPayload.isEmpty() || entity.nonce.isEmpty()) return
        runCatching {
            val decoded = activeVault.withDek { dek ->
                NotePayloadCodec.decode(
                    AesGcm.open(
                        key = dek,
                        nonce = entity.nonce,
                        aad = "note:${entity.id}".toByteArray(Charsets.UTF_8),
                        ciphertextWithTag = entity.encryptedPayload,
                    ),
                )
            }
            for (att in decoded.attachments) {
                att.blobId?.takeIf { it.isNotBlank() }?.let { cache.deleteCachedBlob(it) }
            }
        }
    }

    private fun deterministicConflictId(sourceId: String, updatedAt: Long): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("conflict:$sourceId:$updatedAt".toByteArray(Charsets.UTF_8))
        digest[6] = ((digest[6].toInt() and 0x0f) or 0x40).toByte()
        digest[8] = ((digest[8].toInt() and 0x3f) or 0x80).toByte()
        val hex = digest.take(16).joinToString("") { "%02x".format(it) }
        return "${hex.substring(0, 8)}-${hex.substring(8, 12)}-${hex.substring(12, 16)}-${hex.substring(16, 20)}-${hex.substring(20, 32)}"
    }

    private suspend fun flushPendingLockedConflicts() {
        val store = pendingConflictStore ?: return
        val activeVault = vault ?: return
        if (!activeVault.isUnlocked()) return
        val queued = store.getAll()
        if (queued.isEmpty()) return
        val remaining = mutableListOf<NoteEntity>()
        for (item in queued) {
            val copy = createConflictCopyEntity(item)
            if (copy != null) {
                if (noteDao.getById(copy.id) == null) {
                    noteDao.upsert(copy)
                }
            } else {
                remaining.add(item)
            }
        }
        store.replaceAll(remaining)
    }

    private suspend fun createConflictCopyEntity(source: NoteEntity): NoteEntity? {
        val activeVault = vault ?: return null
        if (!activeVault.isUnlocked()) return null
        return runCatching {
            activeVault.withDek { dek ->
                val plain = AesGcm.open(
                    key = dek,
                    nonce = source.nonce,
                    aad = "note:${source.id}".toByteArray(Charsets.UTF_8),
                    ciphertextWithTag = source.encryptedPayload,
                )
                val decoded = NotePayloadCodec.decode(plain)
                val conflictId = deterministicConflictId(source.id, source.updatedAt)
                val conflictTitle = if (decoded.title.isNotBlank()) {
                    "[Konflik] ${decoded.title}"
                } else {
                    "[Konflik] Tanpa Judul"
                }
                val conflictPayload = NotePayloadCodec.encode(
                    title = conflictTitle,
                    content = decoded.content,
                    tags = decoded.tags,
                    attachments = decoded.attachments,
                    color = decoded.color,
                    notebook = decoded.notebook,
                )
                val sealed = AesGcm.seal(
                    key = dek,
                    aad = "note:$conflictId".toByteArray(Charsets.UTF_8),
                    plaintext = conflictPayload,
                )
                NoteEntity(
                    id = conflictId,
                    nonce = sealed.nonce,
                    encryptedPayload = sealed.ciphertextWithTag,
                    version = 0L,
                    syncState = DecryptedNote.SYNC_PENDING,
                    updatedAt = System.currentTimeMillis(),
                    isDeleted = false,
                )
            }
        }.getOrNull()
    }

    private suspend fun preserveConflictCopy(losing: NoteEntity, winning: NoteEntity) {
        val activeVault = vault
        if (activeVault == null || !activeVault.isUnlocked()) {
            pendingConflictStore?.enqueue(losing)
            return
        }
        val shouldCopy = runCatching {
            activeVault.withDek { dek ->
                val losingDecoded = NotePayloadCodec.decode(
                    AesGcm.open(
                        key = dek,
                        nonce = losing.nonce,
                        aad = "note:${losing.id}".toByteArray(Charsets.UTF_8),
                        ciphertextWithTag = losing.encryptedPayload,
                    ),
                )
                val winningDecoded = NotePayloadCodec.decode(
                    AesGcm.open(
                        key = dek,
                        nonce = winning.nonce,
                        aad = "note:${winning.id}".toByteArray(Charsets.UTF_8),
                        ciphertextWithTag = winning.encryptedPayload,
                    ),
                )
                !(losingDecoded == winningDecoded && losing.isDeleted == winning.isDeleted)
            }
        }.getOrDefault(true)
        if (!shouldCopy) return

        val conflictEntity = createConflictCopyEntity(losing) ?: return
        if (noteDao.getById(conflictEntity.id) == null) {
            noteDao.upsert(conflictEntity)
        }
    }

    companion object {
        private const val MAX_PUSH_BATCH = 500
        private const val STATUS_CONFLICT_CLIENT = "conflict_resolved_client"
        private const val STATUS_CONFLICT_SERVER = "conflict_resolved_server"
        private const val CODE_SYNC_RESET_REQUIRED = "SYNC_RESET_REQUIRED"
    }
}

