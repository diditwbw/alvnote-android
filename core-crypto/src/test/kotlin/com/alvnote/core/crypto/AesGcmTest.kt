package com.alvnote.core.crypto

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test
import javax.crypto.AEADBadTagException

class AesGcmTest {
    private fun key(seed: Int = 1) = ByteArray(AesGcm.KEY_SIZE) { (it + seed).toByte() }

    @Test
    fun seal_dan_open_roundtrip_berhasil() {
        val k = key()
        val aad = "note-123".toByteArray()
        val plaintext = "catatan rahasia".toByteArray()

        val sealed = AesGcm.seal(k, aad, plaintext)
        assertEquals(AesGcm.NONCE_SIZE, sealed.nonce.size)
        assertEquals(plaintext.size + 16, sealed.ciphertextWithTag.size)

        val opened = AesGcm.open(k, sealed.nonce, aad, sealed.ciphertextWithTag)
        assertArrayEquals(plaintext, opened)
    }

    @Test
    fun seal_menghasilkan_nonce_acak_berbeda() {
        val k = key()
        val a = AesGcm.seal(k, ByteArray(0), "x".toByteArray())
        val b = AesGcm.seal(k, ByteArray(0), "x".toByteArray())
        assertFalse(a.nonce.contentEquals(b.nonce))
    }

    @Test
    fun open_dengan_kunci_salah_gagal() {
        val sealed = AesGcm.seal(key(1), "aad".toByteArray(), "rahasia".toByteArray())
        assertThrows(AEADBadTagException::class.java) {
            AesGcm.open(key(2), sealed.nonce, "aad".toByteArray(), sealed.ciphertextWithTag)
        }
    }

    @Test
    fun open_dengan_aad_berbeda_gagal() {
        val k = key()
        val sealed = AesGcm.seal(k, "note-a".toByteArray(), "rahasia".toByteArray())
        assertThrows(AEADBadTagException::class.java) {
            AesGcm.open(k, sealed.nonce, "note-b".toByteArray(), sealed.ciphertextWithTag)
        }
    }

    @Test
    fun open_dengan_ciphertext_rusak_gagal() {
        val k = key()
        val sealed = AesGcm.seal(k, ByteArray(0), "rahasia".toByteArray())
        val tampered = sealed.ciphertextWithTag.copyOf()
        tampered[0] = (tampered[0].toInt() xor 0xFF).toByte()
        assertThrows(AEADBadTagException::class.java) {
            AesGcm.open(k, sealed.nonce, ByteArray(0), tampered)
        }
    }
}

