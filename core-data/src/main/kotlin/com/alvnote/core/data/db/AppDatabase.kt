package com.alvnote.core.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [NoteEntity::class, AttachmentBlobEntity::class],
    version = 2,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun noteDao(): NoteDao
    abstract fun attachmentBlobDao(): AttachmentBlobDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `attachment_blobs` (
                        `blob_id` TEXT NOT NULL,
                        `note_id` TEXT NOT NULL,
                        `path` TEXT NOT NULL,
                        `nonce` BLOB NOT NULL,
                        `size_bytes` INTEGER NOT NULL,
                        `uploaded` INTEGER NOT NULL,
                        `created_at` INTEGER NOT NULL,
                        PRIMARY KEY(`blob_id`)
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_attachment_blobs_note_id` ON `attachment_blobs` (`note_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_attachment_blobs_uploaded` ON `attachment_blobs` (`uploaded`)")
            }
        }
    }
}
