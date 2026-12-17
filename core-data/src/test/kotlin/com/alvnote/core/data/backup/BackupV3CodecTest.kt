package com.alvnote.core.data.backup

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class BackupV3CodecTest {

    @Test
    fun rawDeflateAndInflateRoundTrip() {
        val original = """[{"id":"n1","title":"Catatan Tes","content":"<p>Halo dunia</p>"}]"""
            .toByteArray(Charsets.UTF_8)
        val compressed = BackupV3Codec.rawDeflate(original)
        val restored = BackupV3Codec.rawInflate(compressed)
        assertArrayEquals(original, restored)
    }

    @Test
    fun sealAndUnsealWithAadRoundTripAndRejectsWrongAad() {
        val key = ByteArray(32) { (it + 1).toByte() }
        val plaintext = "rahasia-cadangan-alvnote".toByteArray(Charsets.UTF_8)
        val sealed = BackupV3Codec.sealWithPrefixIv(key, plaintext, "notes:0")
        val opened = BackupV3Codec.unsealWithPrefixIv(key, sealed, "notes:0")
        assertEquals("rahasia-cadangan-alvnote", String(opened, Charsets.UTF_8))

        assertThrows(IllegalArgumentException::class.java) {
            BackupV3Codec.unsealWithPrefixIv(key, sealed, "notes:1")
        }
    }
}

