package com.alvnote.core.crypto

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import javax.crypto.AEADBadTagException

class KeyWrapTest {
    private fun bytes32(seed: Int) = ByteArray(32) { (it * 3 + seed).toByte() }

    @Test
    fun wrap_dan_unwrap_roundtrip_berhasil() {
        val kek = bytes32(1)
        val dek = bytes32(7)
        val aad = KeyWrap.buildAad(userId = "  User-123 ", vaultVersion = 2)

        assertEquals("""{"u":"user-123","v":2,"k":"argon2id","i":3}""", aad.toString(Charsets.UTF_8))

        val wrapped = KeyWrap.wrapDek(kek, dek, aad)
        val unwrapped = KeyWrap.unwrapDek(kek, wrapped.nonce, wrapped.ciphertextWithTag, aad)
        assertArrayEquals(dek, unwrapped)
    }

    @Test
    fun unwrap_dengan_kek_salah_gagal() {
        val wrapped = KeyWrap.wrapDek(bytes32(1), bytes32(2))
        assertThrows(AEADBadTagException::class.java) {
            KeyWrap.unwrapDek(bytes32(9), wrapped.nonce, wrapped.ciphertextWithTag)
        }
    }

    @Test
    fun unwrap_dengan_aad_salah_gagal() {
        val kek = bytes32(1)
        val wrapped = KeyWrap.wrapDek(kek, bytes32(2), KeyWrap.buildAad("user-a"))
        assertThrows(AEADBadTagException::class.java) {
            KeyWrap.unwrapDek(kek, wrapped.nonce, wrapped.ciphertextWithTag, KeyWrap.buildAad("user-b"))
        }
    }
}

