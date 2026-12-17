package com.alvnote.core.crypto

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.util.Base64
import javax.crypto.AEADBadTagException

/**
 * Uji paritas lintas-platform untuk BlobCrypto (AES-256-GCM) terhadap
 * shared golden test vectors dari Go (`blob-crypto-vectors.json`) dan Web (`blobCrypto.ts`).
 */
class BlobCryptoTest {
    private fun unhex(s: String): ByteArray =
        ByteArray(s.length / 2) { s.substring(it * 2, it * 2 + 2).toInt(16).toByte() }

    private fun hex(b: ByteArray): String =
        b.joinToString("") { "%02x".format(it) }

    @Test
    fun enkripsi_dan_dekripsi_cocok_dengan_shared_vector_web_dan_go() {
        val decoder = Base64.getDecoder()

        // Vector 1: binary-attachment-v1
        val blobId1 = "550e8400-e29b-41d4-a716-446655440000"
        val key1B64 = "AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8="
        val nonce1B64 = "oKGio6Slpqeoqaqr"
        val pt1 = unhex("416c764e6f746520453245452042696e61727920426c6f622054657374205061796c6f6164200001ff")
        val ct1Hex = "a7740a632abf679f2757c2962738a9b011de2030d0db2d0ebc5a43f50b8b2560ab1a289ecb02533ca099e9fa38506aa796ed39e85e390d7712"

        val enc1 = BlobCrypto.encrypt(
            plaintext = pt1,
            blobId = blobId1,
            keyOverride = decoder.decode(key1B64),
            nonceOverride = decoder.decode(nonce1B64),
        )
        assertEquals(ct1Hex, hex(enc1.ciphertextWithTag))
        assertEquals(key1B64, enc1.keyBase64)
        assertEquals(nonce1B64, enc1.nonceBase64)
        assertArrayEquals(pt1, BlobCrypto.decrypt(unhex(ct1Hex), blobId1, key1B64, nonce1B64))

        // Vector 2: minimal-1-byte
        val blobId2 = "11111111-2222-4333-8444-555555555555"
        val key2B64 = "/////////////////////wAAAAAAAAAAAAAAAAAAAAA="
        val nonce2B64 = "AQIDBAUGBwgJCgsM"
        val pt2 = unhex("2a")
        val ct2Hex = "72af8700a2cf3488e7859a5c197f0a1d37"

        val enc2 = BlobCrypto.encrypt(
            plaintext = pt2,
            blobId = blobId2,
            keyOverride = decoder.decode(key2B64),
            nonceOverride = decoder.decode(nonce2B64),
        )
        assertEquals(ct2Hex, hex(enc2.ciphertextWithTag))
        assertArrayEquals(pt2, BlobCrypto.decrypt(unhex(ct2Hex), blobId2, key2B64, nonce2B64))
    }

    @Test
    fun dekripsi_gagal_jika_blob_id_aad_tidak_cocok() {
        val enc = BlobCrypto.encrypt("rahasia".toByteArray(), "550e8400-e29b-41d4-a716-446655440000")
        assertThrows(AEADBadTagException::class.java) {
            BlobCrypto.decrypt(
                ciphertextWithTag = enc.ciphertextWithTag,
                blobId = "550e8400-e29b-41d4-a716-446655440001",
                keyBase64 = enc.keyBase64,
                nonceBase64 = enc.nonceBase64,
            )
        }
    }
}

