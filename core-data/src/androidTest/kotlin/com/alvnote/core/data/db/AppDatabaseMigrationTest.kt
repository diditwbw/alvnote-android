package com.alvnote.core.data.db

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppDatabaseMigrationTest {
    @Test
    fun migrasi_1_ke_2_mempertahankan_catatan_lama_dan_membuat_tabel_attachment_blobs() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dbName = "migration_test_v1_v2.db"
        context.deleteDatabase(dbName)
        val dbFile = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()

        val legacyNonce = byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12)
        val legacyPayload = byteArrayOf(21, 22, 23, 24)

        val v1 = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
        try {
            v1.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `notes` (
                    `id` TEXT NOT NULL,
                    `nonce` BLOB NOT NULL,
                    `encrypted_payload` BLOB NOT NULL,
                    `version` INTEGER NOT NULL,
                    `sync_state` INTEGER NOT NULL,
                    `updated_at` INTEGER NOT NULL,
                    `is_deleted` INTEGER NOT NULL,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent(),
            )
            v1.insertOrThrow(
                "notes",
                null,
                ContentValues().apply {
                    put("id", "legacy-note-1")
                    put("nonce", legacyNonce)
                    put("encrypted_payload", legacyPayload)
                    put("version", 5L)
                    put("sync_state", 0)
                    put("updated_at", 12345L)
                    put("is_deleted", 0)
                },
            )
            v1.version = 1
        } finally {
            v1.close()
        }

        val db = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(AppDatabase.MIGRATION_1_2)
            .build()
        try {
            val notes = db.noteDao().allNotes()
            assertEquals(1, notes.size)
            assertEquals("legacy-note-1", notes[0].id)
            assertArrayEquals(legacyNonce, notes[0].nonce)
            assertArrayEquals(legacyPayload, notes[0].encryptedPayload)
            assertEquals(5L, notes[0].version)

            val blob = AttachmentBlobEntity(
                blobId = "550e8400-e29b-41d4-a716-446655440000",
                noteId = "legacy-note-1",
                path = "/data/user/0/com.alvnote.app.dev/files/attachments/test.enc",
                nonce = legacyNonce,
                sizeBytes = 42L,
                uploaded = false,
                createdAt = 99999L,
            )
            db.attachmentBlobDao().upsert(blob)
            val pending = db.attachmentBlobDao().getPendingForNote("legacy-note-1")
            assertEquals(1, pending.size)
            assertNotNull(db.attachmentBlobDao().getByBlobId(blob.blobId))
        } finally {
            db.close()
            context.deleteDatabase(dbName)
        }
    }
}

