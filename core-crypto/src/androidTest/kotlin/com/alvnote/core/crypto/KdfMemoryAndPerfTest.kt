package com.alvnote.core.crypto

import android.os.Debug
import android.util.Log
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.system.measureTimeMillis

/**
 * Uji stres & pengukuran memori Argon2id (64 MiB, 3 iterasi, 1 thread) pada runtime Android.
 * Memverifikasi tidak ada OOM atau kebocoran native heap setelah beberapa kali derivasi berturut-turut.
 */
class KdfMemoryAndPerfTest {
    @Test
    fun argon2id_64mib_berjalan_berulang_tanpa_oom_atau_kebocoran_memori() {
        val salt = ByteArray(32) { (it + 1).toByte() }
        val baseNative = Debug.getNativeHeapAllocatedSize()
        val durationsMs = mutableListOf<Long>()

        repeat(3) { round ->
            lateinit var keys: DerivedKeys
            val elapsed = measureTimeMillis {
                keys = Kdf.deriveKeys("password-uji-low-ram-$round", salt, KdfParams.V2)
            }
            try {
                assertEquals(32, keys.authKey.size)
                assertEquals(32, keys.kek.size)
                durationsMs.add(elapsed)
            } finally {
                keys.wipe()
            }
        }

        val afterNative = Debug.getNativeHeapAllocatedSize()
        val nativeDeltaKiB = (afterNative - baseNative) / 1024L
        Log.i(
            "KdfMemoryAndPerfTest",
            "Argon2id 64MiB durationsMs=$durationsMs nativeDeltaKiB=$nativeDeltaKiB",
        )
        // Setelah 3x alokasi 64 MiB (total 192 MiB), sisa delta native heap harus jauh di bawah 16 MiB.
        assertTrue(
            "Terjadi retensi native heap berlebih: ${nativeDeltaKiB} KiB",
            nativeDeltaKiB < 16_384L,
        )
    }
}

