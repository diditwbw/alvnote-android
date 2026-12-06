package com.alvnote.core.data.repo

internal data class NotePayload(
    val title: String,
    val content: String,
    val tags: List<String>,
    val attachments: List<AttachmentRef> = emptyList(),
    val color: String? = null,
    val notebook: String = "",
    val isArchived: Boolean = false,
    val isFavorite: Boolean = false,
    val isPinned: Boolean = false,
    val isReadOnly: Boolean = false,
    val isLocked: Boolean = false,
    val syncOff: Boolean = false,
    val expiresAt: Long? = null,
    val reminderAt: Long? = null,
)

/**
 * Codec JSON ringan tanpa dependensi eksternal agar bisa dijalankan di JVM unit test
 * maupun Android untuk payload terenkripsi catatan:
 * {"title":"...","content":"...","tags":[...],"attachments":[...],"color":"...","notebook":"..."}.
 */
internal object NotePayloadCodec {
    fun encode(
        title: String,
        content: String,
        tags: List<String>,
        attachments: List<AttachmentRef> = emptyList(),
        color: String? = null,
        notebook: String = "",
        isArchived: Boolean = false,
        isFavorite: Boolean = false,
        isPinned: Boolean = false,
        isReadOnly: Boolean = false,
        isLocked: Boolean = false,
        syncOff: Boolean = false,
        expiresAt: Long? = null,
        reminderAt: Long? = null,
    ): ByteArray {
        val sb = StringBuilder(title.length + content.length + 80)
        sb.append('{')
        sb.append("\"schema\":2,")
        sb.append("\"title\":\"").append(escapeJson(title)).append("\",")
        sb.append("\"content\":\"").append(escapeJson(content)).append("\",")
        sb.append("\"tags\":[")
        tags.forEachIndexed { idx, tag ->
            if (idx > 0) sb.append(',')
            sb.append('"').append(escapeJson(tag)).append('"')
        }
        sb.append(']')
        if (!color.isNullOrBlank()) {
            sb.append(",\"color\":\"").append(escapeJson(color)).append('"')
        }
        if (notebook.isNotBlank()) {
            sb.append(",\"notebook\":\"").append(escapeJson(notebook.trim())).append('"')
        }
        if (isArchived) {
            sb.append(",\"isArchived\":true")
        }
        if (isFavorite) {
            sb.append(",\"isFavorite\":true")
        }
        if (isPinned) {
            sb.append(",\"isPinned\":true")
        }
        if (isReadOnly) {
            sb.append(",\"isReadOnly\":true")
        }
        if (isLocked) {
            sb.append(",\"isLocked\":true")
        }
        if (syncOff) {
            sb.append(",\"syncOff\":true")
        }
        if (expiresAt != null) {
            sb.append(",\"expiresAt\":").append(expiresAt)
        }
        if (reminderAt != null) {
            sb.append(",\"reminderAt\":").append(reminderAt)
        }
        if (attachments.isNotEmpty()) {
            sb.append(",\"attachments\":[")
            attachments.forEachIndexed { idx, att ->
                if (idx > 0) sb.append(',')
                sb.append('{')
                sb.append("\"id\":\"").append(escapeJson(att.id)).append("\",")
                sb.append("\"name\":\"").append(escapeJson(att.name)).append("\",")
                sb.append("\"mime\":\"").append(escapeJson(att.mime)).append("\",")
                sb.append("\"size\":").append(att.size).append(',')
                sb.append("\"kind\":\"").append(escapeJson(att.kind)).append('"')
                if (att.data != null) {
                    sb.append(",\"data\":\"").append(escapeJson(att.data)).append('"')
                }
                if (att.blobId != null) {
                    sb.append(",\"blobId\":\"").append(escapeJson(att.blobId)).append('"')
                }
                if (att.key != null) {
                    sb.append(",\"key\":\"").append(escapeJson(att.key)).append('"')
                }
                if (att.nonce != null) {
                    sb.append(",\"nonce\":\"").append(escapeJson(att.nonce)).append('"')
                }
                sb.append('}')
            }
            sb.append(']')
        }
        sb.append('}')
        return sb.toString().toByteArray(Charsets.UTF_8)
    }

    fun decode(bytes: ByteArray): NotePayload {
        val parser = JsonReader(bytes.toString(Charsets.UTF_8))
        var title = ""
        var content = ""
        var tags = emptyList<String>()
        var attachments = emptyList<AttachmentRef>()
        var color: String? = null
        var notebook = ""
        var isArchived = false
        var isFavorite = false
        var isPinned = false
        var isReadOnly = false
        var isLocked = false
        var syncOff = false
        var expiresAt: Long? = null
        var reminderAt: Long? = null

        parser.expect('{')
        parser.skipWs()
        if (parser.peek() != '}') {
            while (true) {
                val key = parser.readString()
                parser.skipWs()
                parser.expect(':')
                parser.skipWs()
                when (key) {
                    "title" -> title = parser.readNullableString().orEmpty()
                    "content" -> content = parser.readNullableString().orEmpty()
                    "tags" -> tags = parser.readStringArray()
                    "attachments" -> attachments = parser.readAttachmentsArray()
                    "color" -> color = parser.readNullableString()?.takeIf { it.isNotBlank() }
                    "notebook" -> notebook = parser.readNullableString().orEmpty().trim()
                    "isArchived" -> isArchived = parser.readBoolean()
                    "isFavorite" -> isFavorite = parser.readBoolean()
                    "isPinned" -> isPinned = parser.readBoolean()
                    "isReadOnly" -> isReadOnly = parser.readBoolean()
                    "isLocked" -> isLocked = parser.readBoolean()
                    "syncOff" -> syncOff = parser.readBoolean()
                    "expiresAt" -> expiresAt = parser.readNullableLong()
                    "reminderAt" -> reminderAt = parser.readNullableLong()
                    else -> parser.skipValue()
                }
                parser.skipWs()
                if (parser.peek() == ',') {
                    parser.next()
                    parser.skipWs()
                } else {
                    break
                }
            }
        }
        parser.expect('}')
        return NotePayload(
            title = title,
            content = content,
            tags = tags,
            attachments = attachments,
            color = color,
            notebook = notebook,
            isArchived = isArchived,
            isFavorite = isFavorite,
            isPinned = isPinned,
            isReadOnly = isReadOnly,
            isLocked = isLocked,
            syncOff = syncOff,
            expiresAt = expiresAt,
            reminderAt = reminderAt,
        )
    }

    private fun escapeJson(value: String): String {
        val sb = StringBuilder(value.length)
        for (ch in value) {
            when (ch) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\b' -> sb.append("\\b")
                '\u000C' -> sb.append("\\f")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> if (ch.code < 0x20) {
                    sb.append("\\u%04x".format(ch.code))
                } else {
                    sb.append(ch)
                }
            }
        }
        return sb.toString()
    }

    private class JsonReader(private val input: String) {
        private var pos = 0

        fun peek(): Char {
            skipWs()
            if (pos >= input.length) error("akhir JSON tak terduga")
            return input[pos]
        }

        fun next(): Char = input[pos++]

        fun skipWs() {
            while (pos < input.length && input[pos].isWhitespace()) pos++
        }

        fun expect(ch: Char) {
            skipWs()
            if (pos >= input.length || input[pos] != ch) {
                error("diharapkan '$ch' pada posisi $pos")
            }
            pos++
        }

        fun readString(): String {
            expect('"')
            val sb = StringBuilder()
            while (pos < input.length) {
                val ch = input[pos++]
                when (ch) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (pos >= input.length) error("escape JSON tidak lengkap")
                        when (val esc = input[pos++]) {
                            '"' -> sb.append('"')
                            '\\' -> sb.append('\\')
                            '/' -> sb.append('/')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                val hex = input.substring(pos, pos + 4)
                                sb.append(hex.toInt(16).toChar())
                                pos += 4
                            }
                            else -> error("escape JSON tidak valid: \\$esc")
                        }
                    }
                    else -> sb.append(ch)
                }
            }
            error("string JSON tidak ditutup")
        }

        fun readNullableString(): String? {
            skipWs()
            if (peek() == 'n') {
                skipValue()
                return null
            }
            return readString()
        }

        fun readLong(): Long {
            skipWs()
            val start = pos
            while (pos < input.length && (input[pos].isDigit() || input[pos] == '-')) pos++
            return input.substring(start, pos).toLongOrNull() ?: 0L
        }

        fun readNullableLong(): Long? {
            skipWs()
            if (peek() == 'n') {
                skipValue()
                return null
            }
            return readLong()
        }

        fun readBoolean(): Boolean {
            skipWs()
            return when {
                input.startsWith("true", pos) -> {
                    pos += 4
                    true
                }
                input.startsWith("false", pos) -> {
                    pos += 5
                    false
                }
                else -> {
                    skipValue()
                    false
                }
            }
        }

        fun readStringArray(): List<String> {
            skipWs()
            if (peek() == 'n') {
                skipValue()
                return emptyList()
            }
            expect('[')
            skipWs()
            val list = mutableListOf<String>()
            if (peek() != ']') {
                while (true) {
                    readNullableString()?.let(list::add)
                    skipWs()
                    if (peek() == ',') {
                        next()
                        skipWs()
                    } else {
                        break
                    }
                }
            }
            expect(']')
            return list
        }

        fun readAttachmentsArray(): List<AttachmentRef> {
            skipWs()
            if (peek() == 'n') {
                skipValue()
                return emptyList()
            }
            expect('[')
            skipWs()
            val list = mutableListOf<AttachmentRef>()
            if (peek() != ']') {
                while (true) {
                    list.add(readAttachmentObject())
                    skipWs()
                    if (peek() == ',') {
                        next()
                        skipWs()
                    } else {
                        break
                    }
                }
            }
            expect(']')
            return list
        }

        private fun readAttachmentObject(): AttachmentRef {
            expect('{')
            skipWs()
            var id = ""
            var name = ""
            var mime = "application/octet-stream"
            var size = 0L
            var kind = "file"
            var data: String? = null
            var blobId: String? = null
            var key: String? = null
            var nonce: String? = null
            if (peek() != '}') {
                while (true) {
                    val prop = readString()
                    skipWs()
                    expect(':')
                    skipWs()
                    when (prop) {
                        "id" -> id = readNullableString().orEmpty()
                        "name" -> name = readNullableString().orEmpty()
                        "mime" -> mime = readNullableString().orEmpty()
                        "size" -> size = readLong()
                        "kind" -> kind = readNullableString().orEmpty()
                        "data" -> data = readNullableString()
                        "blobId" -> blobId = readNullableString()
                        "key" -> key = readNullableString()
                        "nonce" -> nonce = readNullableString()
                        else -> skipValue()
                    }
                    skipWs()
                    if (peek() == ',') {
                        next()
                        skipWs()
                    } else {
                        break
                    }
                }
            }
            expect('}')
            return AttachmentRef(
                id = id,
                name = name,
                mime = mime,
                size = size,
                kind = kind,
                data = data,
                blobId = blobId,
                key = key,
                nonce = nonce,
            )
        }

        fun skipValue() {
            when (peek()) {
                '"' -> readString()
                '[' -> {
                    next()
                    skipWs()
                    if (peek() != ']') {
                        while (true) {
                            skipValue()
                            skipWs()
                            if (peek() == ',') next() else break
                        }
                    }
                    expect(']')
                }
                '{' -> {
                    next()
                    skipWs()
                    if (peek() != '}') {
                        while (true) {
                            readString()
                            expect(':')
                            skipValue()
                            skipWs()
                            if (peek() == ',') next() else break
                        }
                    }
                    expect('}')
                }
                else -> {
                    while (pos < input.length && input[pos] !in charArrayOf(',', '}', ']')) pos++
                }
            }
        }
    }
}

