package com.alvnote.core.data.sync

import com.alvnote.core.crypto.AesGcm
import com.alvnote.core.crypto.VaultSession
import com.alvnote.core.data.db.NoteDao
import com.alvnote.core.data.db.NoteEntity
import com.alvnote.core.data.network.ApiException
import com.alvnote.core.data.network.ApiService
import com.alvnote.core.data.network.AuthResponse
import com.alvnote.core.data.network.PreLoginResponse
import com.alvnote.core.data.network.RegisterPendingResponse
import com.alvnote.core.data.network.RemoteNoteDto
import com.alvnote.core.data.network.SyncPullResponse
import com.alvnote.core.data.network.SyncPushNoteItem
import com.alvnote.core.data.network.SyncPushResponse
import com.alvnote.core.data.network.SyncPushResult
import com.alvnote.core.data.network.UserProfileDto
import com.alvnote.core.data.repo.DecryptedNote
import com.alvnote.core.data.repo.NotePayloadCodec
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

class NotesSyncEngineTest {

    @Test
    fun sync_pushesPendingNotesAndPullsRemoteDelta() = runBlocking {
        val dao = FakeNoteDao()
        val localNote = NoteEntity(
            id = "11111111-1111-1111-1111-111111111111",
            nonce = byteArrayOf(1, 2, 3),
            encryptedPayload = byteArrayOf(4, 5, 6),
            version = 0L,
            syncState = DecryptedNote.SYNC_PENDING,
            updatedAt = 1000L,
            isDeleted = false,
        )
        dao.upsert(localNote)

        val remotePayload = Base64.getEncoder().encodeToString(byteArrayOf(9, 8, 7))
        val remoteNonce = Base64.getEncoder().encodeToString(byteArrayOf(6, 5, 4))
        val api = FakeSyncApiService(
            pushHandler = { notes ->
                assertEquals(1, notes.size)
                assertEquals(localNote.id, notes.first().id)
                SyncPushResponse(
                    latestVersion = 2L,
                    results = listOf(
                        SyncPushResult(
                            id = localNote.id,
                            status = "applied",
                            version = 1L,
                        ),
                    ),
                )
            },
            pullHandler = { since ->
                assertEquals(0L, since)
                SyncPullResponse(
                    notes = listOf(
                        RemoteNoteDto(
                            id = localNote.id,
                            clientUpdatedAt = 1000L,
                            version = 1L,
                            isDeleted = false,
                            encryptedPayload = Base64.getEncoder().encodeToString(localNote.encryptedPayload),
                            nonce = Base64.getEncoder().encodeToString(localNote.nonce),
                            serverUpdatedAt = "2026-12-05T00:00:00Z",
                        ),
                        RemoteNoteDto(
                            id = "22222222-2222-2222-2222-222222222222",
                            clientUpdatedAt = 2000L,
                            version = 2L,
                            isDeleted = false,
                            encryptedPayload = remotePayload,
                            nonce = remoteNonce,
                            serverUpdatedAt = "2026-12-05T00:00:00Z",
                        ),
                    ),
                    latestVersion = 2L,
                    hasMore = false,
                )
            },
        )
        val cursorStore = InMemoryCursorStore()
        val engine = NotesSyncEngine(dao, api, cursorStore)

        val summary = engine.sync(userId = "user-1", accessToken = "jwt")

        assertEquals(1, summary.pushedCount)
        assertEquals(2, summary.pulledCount)
        assertEquals(0, summary.conflictCount)
        assertEquals(2L, summary.latestVersion)
        assertEquals(2L, cursorStore.getSinceVersion("user-1"))

        val updatedLocal = dao.getById(localNote.id)!!
        assertEquals(1L, updatedLocal.version)
        assertEquals(DecryptedNote.SYNC_SYNCED, updatedLocal.syncState)

        val pulled = dao.getById("22222222-2222-2222-2222-222222222222")!!
        assertEquals(2L, pulled.version)
        assertEquals(DecryptedNote.SYNC_SYNCED, pulled.syncState)
    }

    @Test
    fun sync_removesNotesPurgedOnServer() = runBlocking {
        val dao = FakeNoteDao()
        val trashedId = "33333333-3333-3333-3333-333333333333"
        dao.upsert(
            NoteEntity(
                id = trashedId,
                nonce = byteArrayOf(1, 2, 3),
                encryptedPayload = byteArrayOf(4, 5, 6),
                version = 5L,
                syncState = DecryptedNote.SYNC_SYNCED,
                updatedAt = 5000L,
                isDeleted = true,
            ),
        )

        val api = FakeSyncApiService(
            pushHandler = { error("no pending push") },
            pullHandler = { since ->
                assertEquals(0L, since)
                SyncPullResponse(
                    notes = emptyList(),
                    latestVersion = 5L,
                    hasMore = false,
                )
            },
        )
        val engine = NotesSyncEngine(dao, api, InMemoryCursorStore())
        engine.sync(userId = "user-1", accessToken = "jwt")

        assertEquals(null, dao.getById(trashedId))
    }

    @Test
    fun sync_pullPurgedTombstoneRemovesLocalNote() = runBlocking {
        val dao = FakeNoteDao()
        val noteId = "33333333-3333-3333-3333-333333333333"
        dao.upsert(
            NoteEntity(
                id = noteId,
                nonce = byteArrayOf(1, 2, 3),
                encryptedPayload = byteArrayOf(4, 5, 6),
                version = 3L,
                syncState = DecryptedNote.SYNC_SYNCED,
                updatedAt = 3000L,
                isDeleted = true,
            ),
        )
        val cursorStore = InMemoryCursorStore().apply { setSinceVersion("user-1", 3L) }
        val api = FakeSyncApiService(
            pushHandler = { error("no pending push") },
            pullHandler = { since ->
                assertEquals(3L, since)
                SyncPullResponse(
                    notes = listOf(
                        RemoteNoteDto(
                            id = noteId,
                            clientUpdatedAt = 3000L,
                            version = 4L,
                            isDeleted = true,
                            isPurged = true,
                            purgedAt = "2026-12-06T08:00:00Z",
                            encryptedPayload = "",
                            nonce = "",
                            serverUpdatedAt = "2026-12-06T08:00:00Z",
                        ),
                    ),
                    latestVersion = 4L,
                    hasMore = false,
                )
            },
        )
        val engine = NotesSyncEngine(dao, api, cursorStore)
        engine.sync(userId = "user-1", accessToken = "jwt", reconcileHardDeletes = false)

        assertEquals(null, dao.getById(noteId))
        assertEquals(4L, cursorStore.getSinceVersion("user-1"))
    }

    @Test
    fun sync_conflictResolvedServerPreservesLocalEditAsConflictCopy() = runBlocking {
        val dao = FakeNoteDao()
        val vault = VaultSession().apply { unlock(ByteArray(32) { 0x42 }) }
        val noteId = "44444444-4444-4444-4444-444444444444"
        val aad = "note:$noteId".toByteArray(Charsets.UTF_8)

        val localPlain = NotePayloadCodec.encode(
            title = "Judul Lokal",
            content = "Editan offline Android",
            tags = emptyList(),
            attachments = emptyList(),
            color = null,
            notebook = "",
        )
        val localSealed = vault.withDek { dek -> AesGcm.seal(key = dek, aad = aad, plaintext = localPlain) }
        dao.upsert(
            NoteEntity(
                id = noteId,
                nonce = localSealed.nonce,
                encryptedPayload = localSealed.ciphertextWithTag,
                version = 1L,
                syncState = DecryptedNote.SYNC_PENDING,
                updatedAt = 1500L,
                isDeleted = false,
            ),
        )

        val serverPlain = NotePayloadCodec.encode(
            title = "Judul Server",
            content = "Editan dari Web",
            tags = emptyList(),
            attachments = emptyList(),
            color = null,
            notebook = "",
        )
        val serverSealed = vault.withDek { dek -> AesGcm.seal(key = dek, aad = aad, plaintext = serverPlain) }
        val serverDto = RemoteNoteDto(
            id = noteId,
            clientUpdatedAt = 2000L,
            version = 2L,
            isDeleted = false,
            encryptedPayload = Base64.getEncoder().encodeToString(serverSealed.ciphertextWithTag),
            nonce = Base64.getEncoder().encodeToString(serverSealed.nonce),
            serverUpdatedAt = "2026-12-06T08:00:00Z",
        )

        val api = FakeSyncApiService(
            pushHandler = {
                SyncPushResponse(
                    latestVersion = 2L,
                    results = listOf(
                        SyncPushResult(
                            id = noteId,
                            status = "conflict_resolved_server",
                            version = 2L,
                            serverNote = serverDto,
                        ),
                    ),
                )
            },
            pullHandler = { SyncPullResponse(notes = emptyList(), latestVersion = 2L, hasMore = false) },
        )

        val engine = NotesSyncEngine(dao, api, InMemoryCursorStore(), vault)
        val summary = engine.sync(userId = "user-1", accessToken = "jwt", reconcileHardDeletes = false)

        assertEquals(1, summary.conflictCount)
        val pendingCopies = dao.pendingSync()
        assertEquals(1, pendingCopies.size)
        val conflictEntity = pendingCopies.first()
        val conflictDecoded = vault.withDek { dek ->
            NotePayloadCodec.decode(
                AesGcm.open(
                    key = dek,
                    nonce = conflictEntity.nonce,
                    aad = "note:${conflictEntity.id}".toByteArray(Charsets.UTF_8),
                    ciphertextWithTag = conflictEntity.encryptedPayload,
                ),
            )
        }
        assertEquals("[Konflik] Judul Lokal", conflictDecoded.title)
        assertEquals("Editan offline Android", conflictDecoded.content)
        assertTrue(dao.getById(noteId)?.syncState == DecryptedNote.SYNC_SYNCED)
    }

    @Test
    fun sync_resetRequiredReconcilesGhostsAndRekeysDirtyGhost() = runBlocking {
        val dao = FakeNoteDao()
        val vault = VaultSession().apply { unlock(ByteArray(32) { 0x24 }) }
        val ghostSyncedId = "55555555-5555-5555-5555-555555555555"
        val ghostDirtyId = "66666666-6666-6666-6666-666666666666"
        val aliveId = "77777777-7777-7777-7777-777777777777"

        dao.upsert(
            NoteEntity(
                id = ghostSyncedId,
                nonce = byteArrayOf(1),
                encryptedPayload = byteArrayOf(2),
                version = 3L,
                syncState = DecryptedNote.SYNC_SYNCED,
                updatedAt = 1000L,
            ),
        )
        val dirtyPlain = NotePayloadCodec.encode("Catatan Hantu", "Editan lokal", emptyList(), emptyList(), null, "")
        val dirtySealed = vault.withDek { dek ->
            AesGcm.seal(key = dek, aad = "note:$ghostDirtyId".toByteArray(Charsets.UTF_8), plaintext = dirtyPlain)
        }
        dao.upsert(
            NoteEntity(
                id = ghostDirtyId,
                nonce = dirtySealed.nonce,
                encryptedPayload = dirtySealed.ciphertextWithTag,
                version = 4L,
                syncState = DecryptedNote.SYNC_PENDING,
                updatedAt = 2000L,
            ),
        )

        val cursorStore = InMemoryCursorStore().apply { setSinceVersion("user-1", 5L) }
        val api = FakeSyncApiService(
            pushHandler = { notes ->
                SyncPushResponse(
                    latestVersion = 10L,
                    results = notes.map {
                        SyncPushResult(
                            id = it.id,
                            status = "conflict_resolved_server",
                            version = 0L,
                            serverNote = RemoteNoteDto(
                                id = it.id,
                                clientUpdatedAt = 0L,
                                version = 0L,
                                isDeleted = true,
                                isPurged = true,
                                encryptedPayload = "",
                                nonce = "",
                                serverUpdatedAt = "",
                            ),
                        )
                    },
                )
            },
            pullHandler = { since ->
                if (since == 5L) {
                    throw ApiException(
                        statusCode = 409,
                        message = "sync reset required",
                        errorCode = "SYNC_RESET_REQUIRED",
                        floorVersion = 10L,
                        latestVersion = 12L,
                    )
                }
                assertEquals(0L, since)
                SyncPullResponse(
                    notes = listOf(
                        RemoteNoteDto(
                            id = aliveId,
                            clientUpdatedAt = 3000L,
                            version = 12L,
                            isDeleted = false,
                            encryptedPayload = Base64.getEncoder().encodeToString(byteArrayOf(7)),
                            nonce = Base64.getEncoder().encodeToString(byteArrayOf(8)),
                            serverUpdatedAt = "2026-12-06T08:00:00Z",
                        ),
                    ),
                    latestVersion = 12L,
                    tombstoneFloorVersion = 10L,
                    hasMore = false,
                )
            },
        )

        val engine = NotesSyncEngine(dao, api, cursorStore, vault)
        val summary = engine.sync(userId = "user-1", accessToken = "jwt", reconcileHardDeletes = false)

        assertTrue(summary.fullResetPerformed)
        assertEquals(0, summary.massDeletionBlockedCount)
        assertEquals(12L, cursorStore.getSinceVersion("user-1"))
        assertEquals(null, dao.getById(ghostSyncedId))
        assertEquals(null, dao.getById(ghostDirtyId))
        assertTrue(dao.getById(aliveId) != null)
        val rekeyed = dao.pendingSync()
        assertEquals(1, rekeyed.size)
        assertEquals(0L, rekeyed.first().version)
    }

    @Test
    fun sync_resetMassDeletionGuardBlocksBulkDelete() = runBlocking {
        val dao = FakeNoteDao()
        for (i in 1..25) {
            val id = String.format("00000000-0000-0000-0000-%012d", i)
            dao.upsert(
                NoteEntity(
                    id = id,
                    nonce = byteArrayOf(1),
                    encryptedPayload = byteArrayOf(2),
                    version = i.toLong(),
                    syncState = DecryptedNote.SYNC_SYNCED,
                    updatedAt = 1000L,
                ),
            )
        }
        val cursorStore = InMemoryCursorStore().apply { setSinceVersion("user-1", 5L) }
        val api = FakeSyncApiService(
            pushHandler = { error("no pending push") },
            pullHandler = { since ->
                if (since == 5L) {
                    throw ApiException(409, "sync reset required", errorCode = "SYNC_RESET_REQUIRED", floorVersion = 10L, latestVersion = 10L)
                }
                SyncPullResponse(notes = emptyList(), latestVersion = 10L, hasMore = false)
            },
        )
        val engine = NotesSyncEngine(dao, api, cursorStore)
        val summary = engine.sync(userId = "user-1", accessToken = "jwt", reconcileHardDeletes = false)

        assertTrue(summary.fullResetPerformed)
        assertEquals(25, summary.massDeletionBlockedCount)
        assertEquals(25, dao.allNotes().size)
    }

    @Test
    fun sync_lockedVaultConflictQueuesAndFlushesAfterUnlock() = runBlocking {
        val dao = FakeNoteDao()
        val vault = VaultSession() // Locked initially
        val dekBytes = ByteArray(32) { 0x55 }
        val noteId = "88888888-8888-8888-8888-888888888888"
        val aad = "note:$noteId".toByteArray(Charsets.UTF_8)

        val localPlain = NotePayloadCodec.encode("Judul Sama", "Isi Sama", listOf("tag-lokal"), emptyList(), null, "nb-a")
        val localSealed = AesGcm.seal(key = dekBytes, aad = aad, plaintext = localPlain)
        dao.upsert(
            NoteEntity(
                id = noteId,
                nonce = localSealed.nonce,
                encryptedPayload = localSealed.ciphertextWithTag,
                version = 1L,
                syncState = DecryptedNote.SYNC_PENDING,
                updatedAt = 1500L,
            ),
        )

        val serverPlain = NotePayloadCodec.encode("Judul Sama", "Isi Sama", listOf("tag-server"), emptyList(), null, "nb-a")
        val serverSealed = AesGcm.seal(key = dekBytes, aad = aad, plaintext = serverPlain)
        val serverDto = RemoteNoteDto(
            id = noteId,
            clientUpdatedAt = 2000L,
            version = 2L,
            isDeleted = false,
            encryptedPayload = Base64.getEncoder().encodeToString(serverSealed.ciphertextWithTag),
            nonce = Base64.getEncoder().encodeToString(serverSealed.nonce),
            serverUpdatedAt = "2026-12-06T08:00:00Z",
        )

        val conflictStore = InMemoryPendingConflictStore()
        var phase = 1
        val api = FakeSyncApiService(
            pushHandler = {
                if (phase == 1) {
                    SyncPushResponse(
                        latestVersion = 2L,
                        results = listOf(SyncPushResult(noteId, "conflict_resolved_server", 2L, serverDto)),
                    )
                } else {
                    SyncPushResponse(latestVersion = 3L, results = emptyList())
                }
            },
            pullHandler = { SyncPullResponse(notes = emptyList(), latestVersion = 2L, hasMore = false) },
        )

        val engine = NotesSyncEngine(dao, api, InMemoryCursorStore(), vault, pendingConflictStore = conflictStore)
        // Phase 1: Sync while vault is locked -> queued in PendingConflictStore
        engine.sync(userId = "user-1", accessToken = "jwt", reconcileHardDeletes = false)
        assertEquals(1, conflictStore.getAll().size)

        // Phase 2: Unlock vault and sync again -> flushes [Konflik] copy
        vault.unlock(dekBytes)
        phase = 2
        engine.sync(userId = "user-1", accessToken = "jwt", reconcileHardDeletes = false)
        assertEquals(0, conflictStore.getAll().size)
        val pending = dao.pendingSync()
        assertEquals(1, pending.size)
        val decoded = NotePayloadCodec.decode(
            AesGcm.open(
                key = dekBytes,
                nonce = pending.first().nonce,
                aad = "note:${pending.first().id}".toByteArray(Charsets.UTF_8),
                ciphertextWithTag = pending.first().encryptedPayload,
            ),
        )
        assertEquals("[Konflik] Judul Sama", decoded.title)
        assertEquals(listOf("tag-lokal"), decoded.tags)
    }

    private class InMemoryPendingConflictStore : PendingConflictStore {
        private val items = mutableListOf<NoteEntity>()
        override fun getAll(): List<NoteEntity> = items.toList()
        override fun enqueue(entity: NoteEntity) {
            if (items.none { it.id == entity.id && it.updatedAt == entity.updatedAt }) {
                items.add(entity)
            }
        }
        override fun replaceAll(entities: List<NoteEntity>) {
            items.clear()
            items.addAll(entities)
        }
    }

    private class InMemoryCursorStore : SyncCursorStore {
        private val map = mutableMapOf<String, Long>()
        override fun getSinceVersion(userId: String): Long = map[userId] ?: 0L
        override fun setSinceVersion(userId: String, version: Long) {
            map[userId] = version
        }
    }

    private class FakeNoteDao : NoteDao {
        private val store = linkedMapOf<String, NoteEntity>()
        private val flow = MutableStateFlow<List<NoteEntity>>(emptyList())

        override fun observeAll(): Flow<List<NoteEntity>> = flow
        override suspend fun allNotes(): List<NoteEntity> = store.values.toList()
        override fun observeTrash(): Flow<List<NoteEntity>> = MutableStateFlow(emptyList())
        override suspend fun getById(id: String): NoteEntity? = store[id]
        override suspend fun pendingSync(): List<NoteEntity> =
            store.values.filter { it.syncState != DecryptedNote.SYNC_SYNCED }

        override suspend fun syncedIds(): List<String> =
            store.values.filter { it.syncState == DecryptedNote.SYNC_SYNCED }.map { it.id }

        override suspend fun upsert(note: NoteEntity) {
            store[note.id] = note
            flow.value = store.values.filter { !it.isDeleted }
        }

        override suspend fun softDelete(id: String, updatedAt: Long) {
            val current = store[id] ?: return
            upsert(current.copy(isDeleted = true, syncState = DecryptedNote.SYNC_PENDING, updatedAt = updatedAt))
        }

        override suspend fun restore(id: String, updatedAt: Long) {
            val current = store[id] ?: return
            upsert(current.copy(isDeleted = false, syncState = DecryptedNote.SYNC_PENDING, updatedAt = updatedAt))
        }

        override suspend fun deleteById(id: String) {
            store.remove(id)
            flow.value = store.values.filter { !it.isDeleted }
        }

        override suspend fun deleteAll() {
            store.clear()
            flow.value = emptyList()
        }
    }

    private class FakeSyncApiService(
        private val pushHandler: (List<SyncPushNoteItem>) -> SyncPushResponse,
        private val pullHandler: (Long) -> SyncPullResponse,
    ) : ApiService {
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
        override suspend fun refresh(refreshToken: String): AuthResponse = error("unused")
        override suspend fun me(accessToken: String): UserProfileDto = error("unused")
        override suspend fun pullNotes(accessToken: String, sinceVersion: Long): SyncPullResponse = pullHandler(sinceVersion)
        override suspend fun pushNotes(accessToken: String, notes: List<SyncPushNoteItem>): SyncPushResponse = pushHandler(notes)
        override suspend fun downloadAttachment(accessToken: String, blobId: String): ByteArray = error("unused")
        override suspend fun uploadAttachment(accessToken: String, noteId: String, blobId: String, ciphertext: ByteArray) = error("unused")
        override suspend fun getBillingPlan(accessToken: String) = error("unused")
        override suspend fun deleteNotePermanently(accessToken: String, noteId: String) = error("unused")
    }
}

