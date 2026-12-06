package com.alvnote.core.crypto

import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import java.text.Normalizer

/**
 * Golden KDF vectors lintas platform. Salin file yang SAMA dengan Go/web/Rust ke:
 *   core-crypto/src/androidTest/assets/kdf-test-vectors.json
 * Jalankan: ./gradlew :core-crypto:connectedAndroidTest
 * (Awalnya merah karena Kdf.deriveKeys masih TODO: kerjakan sampai hijau.)
 */
class KdfGoldenVectorsTest {
    private fun hex(b: ByteArray) = b.joinToString("") { "%02x".format(it) }

    private fun unhex(s: String) =
        ByteArray(s.length / 2) { s.substring(it * 2, it * 2 + 2).toInt(16).toByte() }

    /** Menerima angka, "U+0041", "0x41", "0041" (hex), atau string 1 karakter. */
    private fun codepoint(v: Any?): Int = when (v) {
        is Number -> v.toInt()
        is String -> {
            val t = v.lowercase()
            when {
                t.startsWith("u+") || t.startsWith("0x") -> t.drop(2).toInt(16)
                v.codePointCount(0, v.length) == 1 -> v.codePointAt(0)
                else -> t.toInt(16)
            }
        }
        else -> error("bentuk codepoint tidak dikenali: $v")
    }

    @Test
    fun vektor_cocok_dengan_go_web_dan_rust() {
        val text = InstrumentationRegistry.getInstrumentation().context.assets
            .open("kdf-test-vectors.json").bufferedReader().use { it.readText() }.trim()
        val list = if (text.startsWith("[")) JSONArray(text)
        else JSONObject(text).getJSONArray("vectors")

        for (i in 0 until list.length()) {
            val v = list.getJSONObject(i)
            val name = v.getString("name")

            val cps = v.getJSONArray("password_input_codepoints")
            val sb = StringBuilder()
            for (j in 0 until cps.length()) sb.appendCodePoint(codepoint(cps.get(j)))
            val password = sb.toString()

            // 1. NFKC dicek terpisah dari KDF
            val nfkc = Normalizer.normalize(password, Normalizer.Form.NFKC)
            assertEquals(
                "vektor #$i $name: NFKC berbeda",
                v.getString("password_nfkc_utf8_hex").lowercase(),
                hex(nfkc.toByteArray(Charsets.UTF_8)),
            )

            // 2. Turunan kunci
            val keys = Kdf.deriveKeys(password, unhex(v.getString("salt_hex")), KdfParams.V2)
            assertEquals("vektor #$i $name: auth_key", v.getString("auth_key_hex").lowercase(), hex(keys.authKey))
            assertEquals("vektor #$i $name: kek", v.getString("kek_hex").lowercase(), hex(keys.kek))
            keys.wipe()
        }
    }
}
