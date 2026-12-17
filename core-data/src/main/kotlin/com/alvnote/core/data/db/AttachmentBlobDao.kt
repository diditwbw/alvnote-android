package com.alvnote.core.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface AttachmentBlobDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(blob: AttachmentBlobEntity)

    @Query("SELECT * FROM attachment_blobs WHERE blob_id = :blobId")
    suspend fun getByBlobId(blobId: String): AttachmentBlobEntity?

    @Query("SELECT * FROM attachment_blobs WHERE note_id = :noteId")
    suspend fun getByNoteId(noteId: String): List<AttachmentBlobEntity>

    @Query("SELECT * FROM attachment_blobs WHERE note_id = :noteId AND uploaded = 0 ORDER BY created_at ASC")
    suspend fun getPendingForNote(noteId: String): List<AttachmentBlobEntity>

    @Query("SELECT * FROM attachment_blobs WHERE uploaded = 0 ORDER BY created_at ASC")
    suspend fun getAllPending(): List<AttachmentBlobEntity>

    @Query("UPDATE attachment_blobs SET uploaded = 1 WHERE blob_id = :blobId")
    suspend fun markUploaded(blobId: String)

    @Query("DELETE FROM attachment_blobs WHERE blob_id = :blobId")
    suspend fun deleteByBlobId(blobId: String)

    @Query("DELETE FROM attachment_blobs WHERE note_id = :noteId")
    suspend fun deleteByNoteId(noteId: String)

    @Query("DELETE FROM attachment_blobs")
    suspend fun deleteAll()
}

