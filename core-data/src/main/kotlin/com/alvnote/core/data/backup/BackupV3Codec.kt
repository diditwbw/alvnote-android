package com.alvnote.core.data.backup

import com.alvnote.core.crypto.AesGcm
import com.alvnote.core.crypto.Kdf
import com.alvnote.core.crypto.KdfParams
import com.alvnote.core.data.repo.AttachmentRef
import com.alvnote.core.data.repo.DecryptedNote
import com.alvnote.core.data.repo.NotesRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.UUID
import java.util.zip.Deflater
import java.util.zip.Inflater
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

enum class ConflictResolutionMode {
    OVERWRITE_NEWER,
    DUPLICATE,
    OVERWRITE_ALL,
}

data class BackupInspectionResult(
    val formatVersion: Int,
    val createdAt: Long,
    val chunksCount: Int,
    val blobsCount: Int,
)

data class RestoreReport(
    val total: Int,
    val imported: Int,
    val updated: Int,
    val skipped: Int,
    val duplicated: Int,
    val errors: List<String>,
)

data class ParsedBackupNote(
    val id: String,
    val title: String,
    val content: String,
    val tags: List<String>,
    val notebook: String,
    val color: String?,
    val reminderAt: Long?,
    val isPinned: Boolean,
    val isReadOnly: Boolean,
    val isLocked: Boolean,
    val syncOff: Boolean,
    val expiresAt: Long?,
    val isFavorite: Boolean,
    val isArchived: Boolean,
    val clientUpdatedAt: Long,
    val attachments: List<ParsedBackupAttachment>,
)

data class ParsedBackupAttachment(
    val id: String,
    val name: String,
    val mime: String,
    val size: Long,
    val kind: String,
    val bytes: ByteArray?,
)

/**
 * Codec Backup & Restore V3 (.alvbackup) yang 100% kompatibel dengan notes-frontend (backupV3.ts):
 * - manifest.json (format_version: 3, kdf: argon2id m=65536 t=3 p=1 salt 16-byte)
 * - notes-0.bin: IV(12) + AES-256-GCM(raw-DEFLATE(JSON notes), AAD="notes:0")
 * - blobs/<sha256>.bin: IV(12) + AES-256-GCM(raw bytes, AAD="blob:<sha256>")
 */
object BackupV3Codec {
    const val FORMAT_VERSION = 3
    private const val ARGON2_MEMORY_KIB = 65536
    private const val ARGON2_ITERATIONS = 3
    private const val ARGON2_PARALLELISM = 1
    private val rng = SecureRandom()

    suspend fun exportBackupV3(
        notes: List<DecryptedNote>,
        password: String,
        attachmentLoader: suspend (AttachmentRef) -> ByteArray?,
    ): ByteArray = withContext(Dispatchers.IO) {
        val trimmed = password.trim()
        require(trimmed.length >= 6) { "Kata sandi pengamanan cadangan minimal 6 karakter." }

        val salt = ByteArray(16).also { rng.nextBytes(it) }
        val key = Kdf.deriveRawKey(
            password = password,
            salt = salt,
            params = KdfParams(
                memoryKiB = ARGON2_MEMORY_KIB,
                iterations = ARGON2_ITERATIONS,
                parallelism = ARGON2_PARALLELISM,
            ),
            hashLength = AesGcm.KEY_SIZE,
        )

        try {
            val entries = linkedMapOf<String, ByteArray>()
            val seenBlobs = HashSet<String>()
            val outNotesJson = JSONArray()

            for (note in notes) {
                val outAtts = JSONArray()
                for (att in note.attachments) {
                    val rawBytes = runCatching { attachmentLoader(att) }.getOrNull()
                    val obj = JSONObject()
                        .put("id", att.id)
                        .put("name", att.name)
                        .put("mime", att.mime)
                        .put("size", rawBytes?.size?.toLong() ?: att.size)
                        .put("kind", if (att.kind == "image" || att.mime.startsWith("image/")) "image" else "file")

                    if (rawBytes != null) {
                        val sha = sha256Hex(rawBytes)
                        obj.put("blob", sha)
                        if (seenBlobs.add(sha)) {
                            entries["blobs/$sha.bin"] = sealWithPrefixIv(
                                key = key,
                                plaintext = rawBytes,
                                aad = "blob:$sha",
                            )
                        }
                    }
                    outAtts.put(obj)
                }

                val noteObj = JSONObject()
                    .put("id", note.id)
                    .put("schema", 2)
                    .put("title", note.title)
                    .put("body", note.content)
                    .put("content", note.content)
                    .put("attachments", outAtts)
                    .put("tags", JSONArray(note.tags))
                    .put("notebook", note.notebook)
                    .put("reminderAt", note.reminderAt ?: JSONObject.NULL)
                    .put("reminder", JSONObject.NULL)
                    .put("isPinned", note.isPinned)
                    .put("isReadOnly", note.isReadOnly)
                    .put("isLocked", note.isLocked)
                    .put("color", note.color ?: JSONObject.NULL)
                    .put("syncOff", note.syncOff)
                    .put("expiresAt", note.expiresAt ?: JSONObject.NULL)
                    .put("isPublished", false)
                    .put("isFavorite", note.isFavorite)
                    .put("isArchived", note.isArchived)
                    .put("clientUpdatedAt", note.updatedAt)
                outNotesJson.put(noteObj)
            }

            val compressedNotes = rawDeflate(outNotesJson.toString().toByteArray(Charsets.UTF_8))
            entries["notes-0.bin"] = sealWithPrefixIv(
                key = key,
                plaintext = compressedNotes,
                aad = "notes:0",
            )

            val manifest = JSONObject()
                .put("format_version", FORMAT_VERSION)
                .put("created_at", System.currentTimeMillis())
                .put(
                    "kdf",
                    JSONObject()
                        .put("type", "argon2id")
                        .put("m", ARGON2_MEMORY_KIB)
                        .put("t", ARGON2_ITERATIONS)
                        .put("p", ARGON2_PARALLELISM)
                        .put("salt", Base64.getEncoder().encodeToString(salt)),
                )
                .put(
                    "chunks",
                    JSONObject()
                        .put("notes", JSONArray().put("notes-0.bin"))
                        .put("blobs_count", seenBlobs.size),
                )
            entries["manifest.json"] = manifest.toString(2).toByteArray(Charsets.UTF_8)

            buildZip(entries)
        } finally {
            key.fill(0)
        }
    }

    fun inspectBackupFile(zipBytes: ByteArray): BackupInspectionResult {
        val zipMap = readZip(zipBytes)
        val manifestBytes = zipMap["manifest.json"]
            ?: error("Berkas cadangan tidak valid: manifest.json tidak ditemukan.")
        val manifest = JSONObject(String(manifestBytes, Charsets.UTF_8))
        val version = manifest.optInt("format_version", 0)
        require(version == FORMAT_VERSION) { "Versi cadangan tidak didukung (v$version)." }
        val chunks = manifest.optJSONObject("chunks")
        val notesArr = chunks?.optJSONArray("notes")
        return BackupInspectionResult(
            formatVersion = version,
            createdAt = manifest.optLong("created_at", 0L),
            chunksCount = notesArr?.length() ?: 0,
            blobsCount = chunks?.optInt("blobs_count", 0) ?: 0,
        )
    }

    suspend fun readBackupNotes(zipBytes: ByteArray, password: String): List<ParsedBackupNote> =
        withContext(Dispatchers.IO) {
            require(password.isNotBlank()) { "Kata sandi cadangan diperlukan untuk membuka berkas." }
            val zipMap = readZip(zipBytes)
            val manifestBytes = zipMap["manifest.json"]
                ?: error("Berkas cadangan tidak valid: manifest.json tidak ditemukan.")
            val manifest = JSONObject(String(manifestBytes, Charsets.UTF_8))
            val version = manifest.optInt("format_version", 0)
            require(version == FORMAT_VERSION) { "Versi cadangan tidak didukung (v$version)." }

            val kdfObj = manifest.getJSONObject("kdf")
            val salt = Base64.getDecoder().decode(kdfObj.getString("salt"))
            val params = KdfParams(
                memoryKiB = kdfObj.optInt("m", ARGON2_MEMORY_KIB),
                iterations = kdfObj.optInt("t", ARGON2_ITERATIONS),
                parallelism = kdfObj.optInt("p", ARGON2_PARALLELISM),
            )
            val key = Kdf.deriveRawKey(password, salt, params, AesGcm.KEY_SIZE)

            try {
                val chunksObj = manifest.getJSONObject("chunks")
                val chunkNames = chunksObj.getJSONArray("notes")
                val decryptedBlobs = HashMap<String, ByteArray>()
                val notes = ArrayList<ParsedBackupNote>()

                for (i in 0 until chunkNames.length()) {
                    val chunkName = chunkNames.getString(i)
                    val chunkBytes = zipMap[chunkName]
                        ?: error("Chunk cadangan '$chunkName' hilang.")
                    val aad = "notes:$i"
                    val compressed = unsealWithPrefixIv(key, chunkBytes, aad)
                    val jsonBytes = rawInflate(compressed)
                    val arr = JSONArray(String(jsonBytes, Charsets.UTF_8))

                    for (j in 0 until arr.length()) {
                        val obj = arr.getJSONObject(j)
                        val attsJson = obj.optJSONArray("attachments") ?: JSONArray()
                        val parsedAtts = ArrayList<ParsedBackupAttachment>(attsJson.length())

                        for (k in 0 until attsJson.length()) {
                            val attObj = attsJson.getJSONObject(k)
                            val sha = attObj.optString("blob", "").trim()
                            val rawBlob = if (sha.isNotEmpty()) {
                                decryptedBlobs[sha] ?: run {
                                    val sealedBlob = zipMap["blobs/$sha.bin"]
                                    if (sealedBlob != null) {
                                        unsealWithPrefixIv(key, sealedBlob, "blob:$sha")
                                            .also { decryptedBlobs[sha] = it }
                                    } else {
                                        null
                                    }
                                }
                            } else {
                                null
                            }

                            parsedAtts.add(
                                ParsedBackupAttachment(
                                    id = attObj.optString("id", UUID.randomUUID().toString()),
                                    name = attObj.optString("name", "lampiran"),
                                    mime = attObj.optString("mime", "application/octet-stream"),
                                    size = attObj.optLong("size", rawBlob?.size?.toLong() ?: 0L),
                                    kind = attObj.optString("kind", "file"),
                                    bytes = rawBlob,
                                ),
                            )
                        }

                        val tagsJson = obj.optJSONArray("tags") ?: JSONArray()
                        val tags = List(tagsJson.length()) { idx -> tagsJson.optString(idx) }
                            .filter { it.isNotBlank() }

                        val bodyHtml = obj.optString("content", "").ifBlank { obj.optString("body", "") }
                        val reminderAt = if (obj.isNull("reminderAt")) null else obj.optLong("reminderAt")
                        val expiresAt = if (obj.isNull("expiresAt")) null else obj.optLong("expiresAt")
                        val color = if (obj.isNull("color")) null else obj.optString("color").ifBlank { null }

                        notes.add(
                            ParsedBackupNote(
                                id = obj.optString("id", UUID.randomUUID().toString()),
                                title = obj.optString("title", ""),
                                content = bodyHtml,
                                tags = tags,
                                notebook = obj.optString("notebook", ""),
                                color = color,
                                reminderAt = reminderAt,
                                isPinned = obj.optBoolean("isPinned", false),
                                isReadOnly = obj.optBoolean("isReadOnly", false),
                                isLocked = obj.optBoolean("isLocked", false),
                                syncOff = obj.optBoolean("syncOff", false),
                                expiresAt = expiresAt,
                                isFavorite = obj.optBoolean("isFavorite", false),
                                isArchived = obj.optBoolean("isArchived", false),
                                clientUpdatedAt = obj.optLong("clientUpdatedAt", System.currentTimeMillis()),
                                attachments = parsedAtts,
                            ),
                        )
                    }
                }
                notes
            } finally {
                key.fill(0)
            }
        }

    suspend fun restoreNotesToRepository(
        parsedNotes: List<ParsedBackupNote>,
        repository: NotesRepository,
        conflictMode: ConflictResolutionMode,
    ): RestoreReport {
        val existingById = repository.observeNotes().first().associateBy { it.id }
        var imported = 0
        var updated = 0
        var skipped = 0
        var duplicated = 0
        val errors = mutableListOf<String>()

        for (item in parsedNotes) {
            try {
                val existing = existingById[item.id]
                val targetId = when {
                    existing == null -> {
                        imported++
                        item.id
                    }
                    conflictMode == ConflictResolutionMode.DUPLICATE -> {
                        duplicated++
                        UUID.randomUUID().toString()
                    }
                    conflictMode == ConflictResolutionMode.OVERWRITE_ALL -> {
                        updated++
                        item.id
                    }
                    item.clientUpdatedAt > existing.updatedAt -> {
                        updated++
                        item.id
                    }
                    else -> {
                        skipped++
                        continue
                    }
                }

                val savedRefs = ArrayList<AttachmentRef>()
                for (att in item.attachments) {
                    if (att.bytes != null) {
                        val ref = repository.addAttachmentBytes(
                            noteId = targetId,
                            bytes = att.bytes,
                            mime = att.mime,
                            name = att.name,
                        )
                        savedRefs.add(ref)
                    }
                }

                repository.saveNote(
                    id = targetId,
                    title = item.title,
                    content = item.content,
                    tags = item.tags,
                    attachments = savedRefs,
                    color = item.color,
                    notebook = item.notebook,
                )
                if (item.isArchived) repository.setArchived(targetId, true)
                if (item.isFavorite) repository.setFavorite(targetId, true)
                if (item.isPinned) repository.setPinned(targetId, true)
                if (item.isReadOnly) repository.setReadOnly(targetId, true)
                if (item.isLocked) repository.setLocked(targetId, true)
                if (item.syncOff) repository.setSyncOff(targetId, true)
                if (item.expiresAt != null) repository.setExpiresAt(targetId, item.expiresAt)
                if (item.reminderAt != null) repository.setReminderAt(targetId, item.reminderAt)
            } catch (t: Throwable) {
                errors.add("${item.title.ifBlank { item.id }}: ${t.message ?: "gagal"}")
            }
        }

        return RestoreReport(
            total = parsedNotes.size,
            imported = imported,
            updated = updated,
            skipped = skipped,
            duplicated = duplicated,
            errors = errors,
        )
    }

    internal fun sealWithPrefixIv(key: ByteArray, plaintext: ByteArray, aad: String): ByteArray {
        val sealed = AesGcm.seal(key, aad.toByteArray(Charsets.UTF_8), plaintext)
        val out = ByteArray(sealed.nonce.size + sealed.ciphertextWithTag.size)
        System.arraycopy(sealed.nonce, 0, out, 0, sealed.nonce.size)
        System.arraycopy(sealed.ciphertextWithTag, 0, out, sealed.nonce.size, sealed.ciphertextWithTag.size)
        return out
    }

    internal fun unsealWithPrefixIv(key: ByteArray, sealedBytes: ByteArray, aad: String): ByteArray {
        if (sealedBytes.size < AesGcm.NONCE_SIZE + 16) {
            throw IllegalArgumentException("Data terenkripsi rusak atau terlalu pendek.")
        }
        val iv = sealedBytes.copyOfRange(0, AesGcm.NONCE_SIZE)
        val ciphertext = sealedBytes.copyOfRange(AesGcm.NONCE_SIZE, sealedBytes.size)
        return try {
            AesGcm.open(key, iv, aad.toByteArray(Charsets.UTF_8), ciphertext)
        } catch (t: Throwable) {
            throw IllegalArgumentException(
                "Gagal mendekripsi data cadangan: kata sandi salah atau berkas arsip rusak.",
                t,
            )
        }
    }

    internal fun rawDeflate(input: ByteArray): ByteArray {
        val deflater = Deflater(Deflater.DEFAULT_COMPRESSION, true)
        return try {
            deflater.setInput(input)
            deflater.finish()
            val out = ByteArrayOutputStream(input.size)
            val buf = ByteArray(4096)
            while (!deflater.finished()) {
                val n = deflater.deflate(buf)
                if (n > 0) out.write(buf, 0, n)
            }
            out.toByteArray()
        } finally {
            deflater.end()
        }
    }

    internal fun rawInflate(input: ByteArray): ByteArray {
        val inflater = Inflater(true)
        return try {
            inflater.setInput(input)
            val out = ByteArrayOutputStream()
            val buf = ByteArray(4096)
            while (!inflater.finished()) {
                val n = inflater.inflate(buf)
                if (n > 0) {
                    out.write(buf, 0, n)
                } else if (inflater.needsInput()) {
                    break
                }
            }
            out.toByteArray()
        } finally {
            inflater.end()
        }
    }

    private fun sha256Hex(data: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(data)
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun buildZip(entries: Map<String, ByteArray>): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            for ((name, bytes) in entries) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(bytes)
                zos.closeEntry()
            }
        }
        return baos.toByteArray()
    }

    private fun readZip(zipBytes: ByteArray): Map<String, ByteArray> {
        val result = LinkedHashMap<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(zipBytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    result[entry.name] = zis.readBytes()
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        return result
    }
}

