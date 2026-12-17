package com.alvnote.core.data.blob

import com.alvnote.core.crypto.VaultSession
import com.alvnote.core.data.db.AttachmentBlobDao
import com.alvnote.core.data.db.AttachmentBlobEntity
import com.alvnote.core.data.db.NoteDao
import com.alvnote.core.data.db.NoteEntity
import com.alvnote.core.data.network.ApiException
import com.alvnote.core.data.network.ApiService
import com.alvnote.core.data.network.AuthResponse
import com.alvnote.core.data.network.PlanInfoDto
import com.alvnote.core.data.network.PreLoginResponse
import com.alvnote.core.data.network.RegisterPendingResponse
import com.alvnote.core.data.network.RemoteNoteDto
import com.alvnote.core.data.network.SyncPullResponse
import com.alvnote.core.data.network.SyncPushNoteItem
import com.alvnote.core.data.network.SyncPushResponse
import com.alvnote.core.data.network.SyncPushResult
import com.alvnote.core.data.network.UserProfileDto
import com.alvnote.core.data.repo.LocalNotesRepository
import com.alvnote.core.data.sync.NotesSyncEngine
import com.alvnote.core.data.sync.SyncCursorStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.IOException
import java.nio.file.Files

class OfflineAttachmentQueueTest {
    private class FakeNoteDao : NoteDao {
        private val rows = linkedMapOf<String, NoteEntity>()
        private val flow = MutableStateFlow<List<NoteEntity>>(emptyList())

        private fun emit() {
            flow.value = rows.values.toList()
        }

        override suspend fun allNotes(): List<NoteEntity> = rows.values.toList()
        override fun observeAll(): Flow<List<NoteEntity>> = flow.map { list -> list.filter { !it.isDeleted } }
        override fun observeTrash(): Flow<List<NoteEntity>> = flow.map { list -> list.filter { it.isDeleted } }
        override suspend fun getById(id: String): NoteEntity? = rows[id]
        override suspend fun pendingSync(): List<NoteEntity> = rows.values.filter { it.syncState != 0 }
        override suspend fun syncedIds(): List<String> = rows.values.filter { it.syncState == 0 }.map { it.id }
        override suspend fun upsert(note: NoteEntity) {
            rows[note.id] = note
            emit()
        }
        override suspend fun softDelete(id: String, updatedAt: Long) {
            rows[id]?.let { rows[id] = it.copy(isDeleted = true, syncState = 1, updatedAt = updatedAt) }
            emit()
        }
        override suspend fun restore(id: String, updatedAt: Long) {
            rows[id]?.let { rows[id] = it.copy(isDeleted = false, syncState = 1, updatedAt = updatedAt) }
            emit()
        }
        override suspend fun deleteById(id: String) {
            rows.remove(id)
            emit()
        }
        override suspend fun deleteAll() {
            rows.clear()
            emit()
        }
    }

    private class FakeBlobDao : AttachmentBlobDao {
        private val rows = linkedMapOf<String, AttachmentBlobEntity>()

        override suspend fun upsert(blob: AttachmentBlobEntity) {
            rows[blob.blobId] = blob
        }
        override suspend fun getByBlobId(blobId: String): AttachmentBlobEntity? = rows[blobId]
        override suspend fun getByNoteId(noteId: String): List<AttachmentBlobEntity> =
            rows.values.filter { it.noteId == noteId }
        override suspend fun getPendingForNote(noteId: String): List<AttachmentBlobEntity> =
            rows.values.filter { it.noteId == noteId && !it.uploaded }.sortedBy { it.createdAt }
        override suspend fun getAllPending(): List<AttachmentBlobEntity> =
            rows.values.filter { !it.uploaded }.sortedBy { it.createdAt }
        override suspend fun markUploaded(blobId: String) {
            rows[blobId]?.let { rows[blobId] = it.copy(uploaded = true) }
        }
        override suspend fun deleteByBlobId(blobId: String) {
            rows.remove(blobId)
        }
        override suspend fun deleteByNoteId(noteId: String) {
            val keys = rows.values.filter { it.noteId == noteId }.map { it.blobId }
            keys.forEach { rows.remove(it) }
        }
        override suspend fun deleteAll() {
            rows.clear()
        }
    }

    private class FakeCursorStore : SyncCursorStore {
        private var version = 0L
        override fun getSinceVersion(userId: String): Long = version
        override fun setSinceVersion(userId: String, version: Long) {
            this.version = version
        }
    }

    private class FakeSyncApi(
        var uploadHandler: suspend (noteId: String, blobId: String, ciphertext: ByteArray) -> Unit = { _, _, _ -> },
        var downloadHandler: suspend (blobId: String) -> ByteArray = { error("download tidak semestinya dipanggil") },
        var remotePullNotes: List<RemoteNoteDto> = emptyList(),
    ) : ApiService {
        val events = mutableListOf<String>()
        val pushedItems = mutableListOf<SyncPushNoteItem>()

        override suspend fun preLogin(email: String): PreLoginResponse = error("unused")
        override suspend fun login(email: String, authKeyHex: String): AuthResponse = error("unused")
        override suspend fun register(
            email: String,
            authKeyHex: String,
            saltBase64: String,
            vaultWrappedKey: String?,
            vaultNonce: String?,
        ): RegisterPendingResponse = error("unused")
        override suspend fun verifyRegisterOtp(email: String, otp: String): AuthResponse = error("unused")
        override suspend fun resendRegisterOtp(email: String): RegisterPendingResponse = error("unused")
        override suspend fun me(accessToken: String): UserProfileDto = error("unused")
        override suspend fun refresh(refreshToken: String): AuthResponse = error("unused")
        override suspend fun pullNotes(accessToken: String, sinceVersion: Long): SyncPullResponse =
            SyncPullResponse(notes = remotePullNotes, latestVersion = sinceVersion, hasMore = false)
        override suspend fun pushNotes(accessToken: String, notes: List<SyncPushNoteItem>): SyncPushResponse {
            events.add("pushNotes:${notes.joinToString(",") { it.id }}")
            pushedItems.addAll(notes)
            return SyncPushResponse(
                latestVersion = 10L,
                results = notes.map { SyncPushResult(id = it.id, status = "ok", version = 10L) },
            )
        }
        override suspend fun deleteNotePermanently(accessToken: String, noteId: String) = Unit
        override suspend fun downloadAttachment(accessToken: String, blobId: String): ByteArray {
            events.add("download:$blobId")
            return downloadHandler(blobId)
        }
        override suspend fun uploadAttachment(
            accessToken: String,
            noteId: String,
            blobId: String,
            ciphertext: ByteArray,
        ) {
            events.add("upload:$blobId")
            uploadHandler(noteId, blobId, ciphertext)
        }
        override suspend fun getBillingPlan(accessToken: String): PlanInfoDto = PlanInfoDto(tier = "free")
    }

    private fun newUnlockedVault(): VaultSession = VaultSession().apply {
        unlock(ByteArray(32) { (it + 1).toByte() })
    }

    @Test
    fun addAttachment_offline_menolak_melebihi_batas_dan_menyimpan_lokal_tanpa_jaringan() = runBlocking {
        val tempDir = Files.createTempDirectory("alvnote_att_test").toFile()
        try {
            val noteDao = FakeNoteDao()
            val blobDao = FakeBlobDao()
            val blobCache = BlobCache(File(tempDir, "files"))
            val vault = newUnlockedVault()
            var maxLimitBytes = 2L * 1024L * 1024L
            val repo = LocalNotesRepository(
                noteDao = noteDao,
                vault = vault,
                attachmentBlobDao = blobDao,
                blobCache = blobCache,
                maxAttachmentBytesProvider = { maxLimitBytes },
            )

            val oversized = ByteArray((2 * 1024 * 1024) + 1) { 7 }
            val err = assertThrows(IllegalArgumentException::class.java) {
                runBlocking { repo.addAttachmentBytes("note-1", oversized, "image/png", "big.png") }
            }
            assertTrue(err.message.orEmpty().contains("melebihi batas paket"))

            maxLimitBytes = 10L * 1024L * 1024L
            val sample = byteArrayOf(1, 2, 3, 4, 5, 9, 8, 7)
            val ref = repo.addAttachmentBytes("note-1", sample, "image/png", "photo.png")
            assertNull(ref.data)
            assertNotNull(ref.blobId)
            assertNotNull(ref.key)
            assertNotNull(ref.nonce)

            val row = blobDao.getByBlobId(ref.blobId!!)
            assertNotNull(row)
            assertFalse(row!!.uploaded)
            assertEquals("note-1", row.noteId)
            assertTrue(File(row.path).exists())

            val fakeApi = FakeSyncApi()
            val opened = blobCache.openAttachment(ref, accessToken = null, api = fakeApi, blobDao = blobDao)
            assertArrayEquals(sample, opened)
            assertTrue(fakeApi.events.isEmpty())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun sync_mengunggah_blob_sebelum_push_dan_menangani_retry_serta_409_dan_hapus() = runBlocking {
        val tempDir = Files.createTempDirectory("alvnote_sync_blob_test").toFile()
        try {
            val noteDao = FakeNoteDao()
            val blobDao = FakeBlobDao()
            val blobCache = BlobCache(File(tempDir, "files"))
            val vault = newUnlockedVault()
            val repo = LocalNotesRepository(
                noteDao = noteDao,
                vault = vault,
                attachmentBlobDao = blobDao,
                blobCache = blobCache,
            )

            val ref1 = repo.addAttachmentBytes("note-ok", byteArrayOf(10, 20, 30), "image/jpeg", "a.jpg")
            repo.saveNote(
                id = "note-ok",
                title = "Offline Note",
                content = "<p><img data-att=\"${ref1.blobId}\" alt=\"a.jpg\"></p>",
                attachments = listOf(ref1),
            )

            // 1. Gagal jaringan sementara -> blob tetap uploaded=false, note tidak di-push.
            var failOnce = true
            val api = FakeSyncApi(
                uploadHandler = { _, _, _ ->
                    if (failOnce) {
                        failOnce = false
                        throw IOException("offline")
                    }
                },
            )
            val engine = NotesSyncEngine(
                noteDao = noteDao,
                api = api,
                cursorStore = FakeCursorStore(),
                vault = vault,
                blobCache = blobCache,
                attachmentBlobDao = blobDao,
            )
            assertThrows(IOException::class.java) {
                runBlocking { engine.sync("user-1", "token", reconcileHardDeletes = false) }
            }
            assertFalse(blobDao.getByBlobId(ref1.blobId!!)!!.uploaded)
            assertTrue(api.pushedItems.isEmpty())

            // 2. Retry saat online -> upload blob lebih dulu lalu pushNotes.
            val summary = engine.sync("user-1", "token", reconcileHardDeletes = false)
            assertEquals(1, summary.pushedCount)
            assertTrue(blobDao.getByBlobId(ref1.blobId!!)!!.uploaded)
            assertEquals(listOf("upload:${ref1.blobId}", "pushNotes:note-ok"), api.events.takeLast(2))

            // 3. 409 ErrBlobIDConflict pada note-conflict -> tidak crash note-clean yang lain.
            val refConflict = repo.addAttachmentBytes("note-conflict", byteArrayOf(1, 2), "image/png", "c.png")
            repo.saveNote(id = "note-conflict", title = "Conflict", content = "", attachments = listOf(refConflict))
            val refClean = repo.addAttachmentBytes("note-clean", byteArrayOf(3, 4), "image/png", "d.png")
            repo.saveNote(id = "note-clean", title = "Clean", content = "", attachments = listOf(refClean))

            val apiConflict = FakeSyncApi(
                uploadHandler = { _, blobId, _ ->
                    if (blobId == refConflict.blobId) throw ApiException(409, "ErrBlobIDConflict")
                },
            )
            val engineConflict = NotesSyncEngine(
                noteDao = noteDao,
                api = apiConflict,
                cursorStore = FakeCursorStore(),
                vault = vault,
                blobCache = blobCache,
                attachmentBlobDao = blobDao,
            )
            val conflictSummary = engineConflict.sync("user-1", "token", reconcileHardDeletes = false)
            assertEquals(1, conflictSummary.blobUploadErrorCount)
            assertEquals("ErrBlobIDConflict", conflictSummary.lastBlobUploadError)
            assertFalse(blobDao.getByBlobId(refConflict.blobId!!)!!.uploaded)
            assertTrue(blobDao.getByBlobId(refClean.blobId!!)!!.uploaded)
            assertEquals(listOf("note-clean"), apiConflict.pushedItems.map { it.id })

            // 4. Pembersihan saat purgeNote -> file lokal dan baris Room terhapus.
            val rowBeforePurge = blobDao.getByBlobId(ref1.blobId!!)!!
            assertTrue(File(rowBeforePurge.path).exists())
            repo.purgeNote("note-ok")
            assertNull(blobDao.getByBlobId(ref1.blobId!!))
            assertFalse(File(rowBeforePurge.path).exists())

            // 5. Pembersihan saat menerima is_deleted dari remote:
            //    blob uploaded=true terhapus, blob uploaded=false tetap dipertahankan untuk pemulihan sampah.
            val refLocalOnly = repo.addAttachmentBytes("note-clean", byteArrayOf(5, 6), "image/png", "pending.png")
            val rowClean = blobDao.getByBlobId(refClean.blobId!!)!!
            val rowLocalOnly = blobDao.getByBlobId(refLocalOnly.blobId!!)!!
            assertTrue(File(rowClean.path).exists())
            assertTrue(File(rowLocalOnly.path).exists())
            val apiRemoteDelete = FakeSyncApi(
                remotePullNotes = listOf(
                    RemoteNoteDto(
                        id = "note-clean",
                        version = 11L,
                        clientUpdatedAt = 5000L,
                        serverUpdatedAt = "2026-12-08T00:00:00Z",
                        isDeleted = true,
                        isPurged = false,
                        encryptedPayload = "",
                        nonce = "",
                    ),
                ),
            )
            val engineDelete = NotesSyncEngine(
                noteDao = noteDao,
                api = apiRemoteDelete,
                cursorStore = FakeCursorStore(),
                vault = vault,
                blobCache = blobCache,
                attachmentBlobDao = blobDao,
            )
            engineDelete.sync("user-1", "token", reconcileHardDeletes = false)
            assertNull(blobDao.getByBlobId(refClean.blobId!!))
            assertFalse(File(rowClean.path).exists())
            assertNotNull(blobDao.getByBlobId(refLocalOnly.blobId!!))
            assertTrue(File(rowLocalOnly.path).exists())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun simpan_tutup_buka_ulang_lalu_dekripsi_lampiran_tetap_berhasil() = runBlocking {
        val tempDir = Files.createTempDirectory("alvnote_reopen_test").toFile()
        try {
            val dek = ByteArray(32) { (it + 9).toByte() }
            val noteDao = FakeNoteDao()
            val blobDao = FakeBlobDao()
            val blobCache = BlobCache(File(tempDir, "files"))
            val vault1 = VaultSession().apply { unlock(dek.copyOf()) }
            val repo1 = LocalNotesRepository(
                noteDao = noteDao,
                vault = vault1,
                attachmentBlobDao = blobDao,
                blobCache = blobCache,
            )

            val imageBytes = byteArrayOf(11, 22, 33, 44, 55, 66, 77, 88)
            val ref = repo1.addAttachmentBytes("note-reopen", imageBytes, "image/png", "persist.png")
            repo1.saveNote(
                id = "note-reopen",
                title = "Persist",
                content = "<p><img data-att=\"${ref.blobId}\"></p>",
                attachments = listOf(ref),
            )

            // Simulasikan tutup aplikasi: kunci vault (hapus DEK dari memori).
            vault1.lock()

            // Simulasikan buka ulang aplikasi dengan sesi baru + unlock vault.
            val vault2 = VaultSession().apply { unlock(dek.copyOf()) }
            val repo2 = LocalNotesRepository(
                noteDao = noteDao,
                vault = vault2,
                attachmentBlobDao = blobDao,
                blobCache = BlobCache(File(tempDir, "files")),
            )
            val loadedNote = repo2.getNote("note-reopen")!!
            assertEquals(1, loadedNote.attachments.size)
            val decrypted = blobCache.openAttachment(
                ref = loadedNote.attachments[0],
                accessToken = null,
                api = FakeSyncApi(),
                blobDao = blobDao,
            )
            assertArrayEquals(imageBytes, decrypted)
        } finally {
            tempDir.deleteRecursively()
        }
    }
}

