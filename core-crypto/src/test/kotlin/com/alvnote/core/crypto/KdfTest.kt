package com.alvnote.core.crypto

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class KdfTest {
    private fun hex(b: ByteArray) = b.joinToString("") { "%02x".format(it) }

    private fun unhex(s: String) =
        ByteArray(s.length / 2) { s.substring(it * 2, it * 2 + 2).toInt(16).toByte() }

    @Test
    fun kdfParams_menolak_parameter_di_luar_batas() {
        assertThrows(IllegalArgumentException::class.java) {
            KdfParams(memoryKiB = 1024, iterations = 3, parallelism = 1).requireWithinBounds()
        }
        assertThrows(IllegalArgumentException::class.java) {
            KdfParams(memoryKiB = 65_536, iterations = 1, parallelism = 1).requireWithinBounds()
        }
        assertThrows(IllegalArgumentException::class.java) {
            KdfParams(memoryKiB = 65_536, iterations = 3, parallelism = 8).requireWithinBounds()
        }
        KdfParams.V2.requireWithinBounds()
    }

    @Test
    fun nfkc_dan_hkdf_cocok_dengan_golden_vectors() {
        data class Vector(
            val name: String,
            val codepoints: IntArray,
            val nfkcHex: String,
            val masterHex: String,
            val authHex: String,
            val kekHex: String,
        )

        val vectors = listOf(
            Vector(
                name = "ascii-basic",
                codepoints = intArrayOf(
                    0x63, 0x6f, 0x72, 0x72, 0x65, 0x63, 0x74, 0x20,
                    0x68, 0x6f, 0x72, 0x73, 0x65, 0x20,
                    0x62, 0x61, 0x74, 0x74, 0x65, 0x72, 0x79, 0x20,
                    0x73, 0x74, 0x61, 0x70, 0x6c, 0x65,
                ),
                nfkcHex = "636f727265637420686f727365206261747465727920737461706c65",
                masterHex = "f583c66eb0c983f6be0f1801d34580dba6ce391a35def61fed043c365dc37c52f1c2815097615f218797ed574c7084ed21fd2609b8d0b3706bffd4dec7e6aeb8",
                authHex = "338388753ff4728ad2cd4b5e069c83632591ca23714bed733c765a775d92a624",
                kekHex = "31a7aa0807a60109fe9a9ab31f969dfeeb9f619acb0ae00c0d21fa4e70baab3f",
            ),
            Vector(
                name = "unicode-nfc",
                codepoints = intArrayOf(0x70, 0xe4, 0x73, 0x73, 0x77, 0xf6, 0x72, 0x64, 0x2d, 0x65e5, 0x672c, 0x8a9e, 0x2d, 0x1f510),
                nfkcHex = "70c3a4737377c3b672642de697a5e69cace8aa9e2df09f9490",
                masterHex = "20347bbfff4c3e67309e84d0e1323fa2ca62af757c2e10c1e0f16f5e774074cf9ace8d8769f5f694b042c7eb62dd984f8847034a723d3153153ff2c99dedc980",
                authHex = "d9ea2d50d90882063370b0ef7d2160731d1fd87ac46f59f80a24a4696e594d1e",
                kekHex = "0605b4ce3df0e21055c66a52a1759a60c41f4b2fb9eb34ebaec6382f914b6077",
            ),
            Vector(
                name = "unicode-nfd-same-as-nfc",
                codepoints = intArrayOf(0x70, 0x61, 0x308, 0x73, 0x73, 0x77, 0x6f, 0x308, 0x72, 0x64, 0x2d, 0x65e5, 0x672c, 0x8a9e, 0x2d, 0x1f510),
                nfkcHex = "70c3a4737377c3b672642de697a5e69cace8aa9e2df09f9490",
                masterHex = "20347bbfff4c3e67309e84d0e1323fa2ca62af757c2e10c1e0f16f5e774074cf9ace8d8769f5f694b042c7eb62dd984f8847034a723d3153153ff2c99dedc980",
                authHex = "d9ea2d50d90882063370b0ef7d2160731d1fd87ac46f59f80a24a4696e594d1e",
                kekHex = "0605b4ce3df0e21055c66a52a1759a60c41f4b2fb9eb34ebaec6382f914b6077",
            ),
            Vector(
                name = "fullwidth-compat",
                codepoints = intArrayOf(0xff30, 0xff41, 0xff53, 0xff53, 0xff11, 0xff12, 0xff13),
                nfkcHex = "50617373313233",
                masterHex = "acf90becb7398e4271657a2f7ff999d994f00689675ae62dc039674c4c31cdeb437a0344b2ff9ba2584def1da33ca2f920d24ed98012302f42327024858902b9",
                authHex = "0aef3fcfaf124e6291f308dd8ceb6a1ba3fbef594d1267eed33b5998b8a17374",
                kekHex = "b87c565200d0cf0078c5cf1604486fba7d8f447043e991f380a2f547974b1e75",
            ),
        )

        for (v in vectors) {
            val sb = StringBuilder()
            for (cp in v.codepoints) sb.appendCodePoint(cp)
            val normalized = Kdf.normalizePassword(sb.toString())
            assertEquals("NFKC ${v.name}", v.nfkcHex, hex(normalized))

            val keys = Kdf.deriveKeysFromMaster(unhex(v.masterHex))
            assertEquals("authKey ${v.name}", v.authHex, hex(keys.authKey))
            assertEquals("kek ${v.name}", v.kekHex, hex(keys.kek))
            keys.wipe()
        }
    }
}

