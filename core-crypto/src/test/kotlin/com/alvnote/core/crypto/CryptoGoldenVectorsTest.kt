package com.alvnote.core.crypto

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Base64

/**
 * Vektor uji lintas-platform (Go, Web, Rust, Android) untuk AES-256-GCM (blob-crypto-vectors.json)
 * dan KeyWrap (AAD + unwrap DEK).
 */
class CryptoGoldenVectorsTest {
    private fun unhex(s: String): ByteArray =
        ByteArray(s.length / 2) { s.substring(it * 2, it * 2 + 2).toInt(16).toByte() }

    private fun hex(b: ByteArray): String =
        b.joinToString("") { "%02x".format(it) }

    @Test
    fun aes_gcm_cocok_dengan_blob_crypto_vectors_lintas_platform() {
        val decoder = Base64.getDecoder()

        // Vektor 1: binary-attachment-v1 (dari notes-backend/.../blob-crypto-vectors.json)
        val key1 = decoder.decode("AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8=")
        val nonce1 = decoder.decode("oKGio6Slpqeoqaqr")
        val aad1 = "550e8400-e29b-41d4-a716-446655440000".toByteArray(Charsets.UTF_8)
        val ct1 = unhex("a7740a632abf679f2757c2962738a9b011de2030d0db2d0ebc5a43f50b8b2560ab1a289ecb02533ca099e9fa38506aa796ed39e85e390d7712")
        val expectedPt1 = unhex("416c764e6f746520453245452042696e61727920426c6f622054657374205061796c6f6164200001ff")
        assertArrayEquals("binary-attachment-v1", expectedPt1, AesGcm.open(key1, nonce1, aad1, ct1))

        // Vektor 2: minimal-1-byte
        val key2 = decoder.decode("/////////////////////wAAAAAAAAAAAAAAAAAAAAA=")
        val nonce2 = decoder.decode("AQIDBAUGBwgJCgsM")
        val aad2 = "11111111-2222-4333-8444-555555555555".toByteArray(Charsets.UTF_8)
        val ct2 = unhex("72af8700a2cf3488e7859a5c197f0a1d37")
        val expectedPt2 = unhex("2a")
        assertArrayEquals("minimal-1-byte", expectedPt2, AesGcm.open(key2, nonce2, aad2, ct2))
    }

    @Test
    fun keywrap_aad_dan_unwrap_dek_konsisten_lintas_platform() {
        val kek = unhex("000102030405060708090a0b0c0d0e0f101112131415161718191a1b1c1d1e1f")
        val dek = unhex("ffeeddccbbaa9988776655443322110000112233445566778899aabbccddeeff")
        val aad = KeyWrap.buildAad(userId = "  User-ABC-123 ", vaultVersion = 2)
        assertEquals("""{"u":"user-abc-123","v":2,"k":"argon2id","i":3}""", aad.toString(Charsets.UTF_8))

        val wrapped = KeyWrap.wrapDek(kek, dek, aad)
        val unwrapped = KeyWrap.unwrapDek(kek, wrapped.nonce, wrapped.ciphertextWithTag, aad)
        assertEquals(hex(dek), hex(unwrapped))
    }
}

