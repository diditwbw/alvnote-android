package com.alvnote.core.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Hanya ciphertext + metadata minimal. Judul, tag, dan isi berada DI DALAM
 * encrypted_payload. Jangan menambah kolom plaintext (termasuk indeks pencarian).
 */
@Entity(tableName = "notes")
data class NoteEntity(
    @PrimaryKey val id: String,
    val nonce: ByteArray,
    @ColumnInfo(name = "encrypted_payload") val encryptedPayload: ByteArray,
    val version: Long,
    @ColumnInfo(name = "sync_state") val syncState: Int, // 0 = tersinkron, 1 = perlu push
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "is_deleted") val isDeleted: Boolean = false,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is NoteEntity) return false
        return id == other.id &&
            nonce.contentEquals(other.nonce) &&
            encryptedPayload.contentEquals(other.encryptedPayload) &&
            version == other.version &&
            syncState == other.syncState &&
            updatedAt == other.updatedAt &&
            isDeleted == other.isDeleted
    }

    override fun hashCode(): Int {
        var result = id.hashCode()
        result = 31 * result + nonce.contentHashCode()
        result = 31 * result + encryptedPayload.contentHashCode()
        result = 31 * result + version.hashCode()
        result = 31 * result + syncState
        result = 31 * result + updatedAt.hashCode()
        result = 31 * result + isDeleted.hashCode()
        return result
    }
}
