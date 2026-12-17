package com.alvnote.core.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "attachment_blobs",
    indices = [
        Index(value = ["note_id"]),
        Index(value = ["uploaded"]),
    ],
)
data class AttachmentBlobEntity(
    @PrimaryKey
    @ColumnInfo(name = "blob_id")
    val blobId: String,
    @ColumnInfo(name = "note_id")
    val noteId: String,
    @ColumnInfo(name = "path")
    val path: String,
    @ColumnInfo(name = "nonce")
    val nonce: ByteArray,
    @ColumnInfo(name = "size_bytes")
    val sizeBytes: Long,
    @ColumnInfo(name = "uploaded")
    val uploaded: Boolean = false,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is AttachmentBlobEntity) return false
        return blobId == other.blobId &&
            noteId == other.noteId &&
            path == other.path &&
            nonce.contentEquals(other.nonce) &&
            sizeBytes == other.sizeBytes &&
            uploaded == other.uploaded &&
            createdAt == other.createdAt
    }

    override fun hashCode(): Int {
        var result = blobId.hashCode()
        result = 31 * result + noteId.hashCode()
        result = 31 * result + path.hashCode()
        result = 31 * result + nonce.contentHashCode()
        result = 31 * result + sizeBytes.hashCode()
        result = 31 * result + uploaded.hashCode()
        result = 31 * result + createdAt.hashCode()
        return result
    }
}

