package com.alvnote.core.data.repo

import com.alvnote.core.crypto.VaultLockedException
import com.alvnote.core.crypto.VaultSession
import com.alvnote.core.data.db.NoteDao
import com.alvnote.core.data.db.NoteEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class NotesRepositoryTest {
    private class FakeNoteDao : NoteDao {
        private val store = LinkedHashMap<String, NoteEntity>()
        private val state = MutableStateFlow<List<NoteEntity>>(emptyList())

        override suspend fun allNotes(): List<NoteEntity> = store.values.toList()

        override fun observeAll(): Flow<List<NoteEntity>> =
            state.map { list ->
                list.filter { !it.isDeleted }.sortedByDescending { it.updatedAt }
            }

        override fun observeTrash(): Flow<List<NoteEntity>> =
            state.map { list ->
                list.filter { it.isDeleted }.sortedByDescending { it.updatedAt }
            }

        override suspend fun getById(id: String): NoteEntity? = store[id]

        override suspend fun pendingSync(): List<NoteEntity> =
            store.values.filter { it.syncState != 0 }

        override suspend fun syncedIds(): List<String> =
            store.values.filter { it.syncState == 0 }.map { it.id }

        override suspend fun upsert(note: NoteEntity) {
            store[note.id] = note
            state.value = store.values.toList()
        }

        override suspend fun softDelete(id: String, updatedAt: Long) {
            val existing = store[id] ?: return
            store[id] = existing.copy(isDeleted = true, syncState = 1, updatedAt = updatedAt)
            state.value = store.values.toList()
        }

        override suspend fun restore(id: String, updatedAt: Long) {
            val existing = store[id] ?: return
            store[id] = existing.copy(isDeleted = false, syncState = 1, updatedAt = updatedAt)
            state.value = store.values.toList()
        }

        override suspend fun deleteById(id: String) {
            store.remove(id)
            state.value = store.values.toList()
        }

        override suspend fun deleteAll() {
            store.clear()
            state.value = emptyList()
        }
    }

    @Test
    fun saveNote_menyimpan_ciphertext_dan_mendekripsi_kembali() = runBlocking {
        val dao = FakeNoteDao()
        val vault = VaultSession()
        vault.unlock(ByteArray(32) { (it + 1).toByte() })
        var now = 1000L
        val repo = LocalNotesRepository(dao, vault) { now }

        val saved = repo.saveNote(
            id = "note-1",
            title = "Judul \"Rahasia\"\nBaris 2",
            content = "Isi catatan E2EE dengan unicode 🔐",
            tags = listOf("pribadi", "kripto"),
        )

        assertEquals("note-1", saved.id)
        assertEquals(1000L, saved.updatedAt)

        // Pastikan yang tersimpan di Room tidak memuat plaintext
        val raw = dao.getById("note-1")!!
        val rawText = raw.encryptedPayload.toString(Charsets.UTF_8)
        assertFalse(rawText.contains("Rahasia"))
        assertFalse(rawText.contains("Isi catatan"))

        val loaded = repo.getNote("note-1")!!
        assertEquals("Judul \"Rahasia\"\nBaris 2", loaded.title)
        assertEquals("Isi catatan E2EE dengan unicode 🔐", loaded.content)
        assertEquals(listOf("pribadi", "kripto"), loaded.tags)

        val observed = repo.observeNotes().first()
        assertEquals(1, observed.size)
        assertEquals("Judul \"Rahasia\"\nBaris 2", observed[0].title)
    }

    @Test
    fun softDelete_menyembunyikan_catatan_dan_menandai_pendingSync() = runBlocking {
        val dao = FakeNoteDao()
        val vault = VaultSession()
        vault.unlock(ByteArray(32) { 5 })
        var now = 100L
        val repo = LocalNotesRepository(dao, vault) { now }

        repo.saveNote(id = "n1", title = "A", content = "B")
        now = 200L
        repo.deleteNote("n1")

        assertNull(repo.getNote("n1"))
        assertTrue(repo.observeNotes().first().isEmpty())
        assertEquals(1, dao.pendingSync().size)
        assertTrue(dao.pendingSync()[0].isDeleted)
    }

    @Test
    fun operasi_saat_vault_terkunci_melempar_VaultLockedException() {
        val dao = FakeNoteDao()
        val vault = VaultSession()
        val repo = LocalNotesRepository(dao, vault)

        assertThrows(VaultLockedException::class.java) {
            runBlocking { repo.saveNote(id = "n1", title = "A", content = "B") }
        }
    }
}

