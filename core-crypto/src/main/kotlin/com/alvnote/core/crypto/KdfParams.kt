package com.alvnote.core.crypto

/**
 * Parameter Argon2id. Dibaca dari server saat pre-login, tetapi WAJIB divalidasi
 * di klien: tanpa batas, server yang disusupi bisa menurunkan parameter (downgrade)
 * atau memaksa memori sangat besar (DoS). Sesuaikan batas dengan spesifikasi.
 */
data class KdfParams(val memoryKiB: Int, val iterations: Int, val parallelism: Int) {

    fun requireWithinBounds() {
        require(memoryKiB in MIN_MEMORY_KIB..MAX_MEMORY_KIB) { "memori KDF di luar batas" }
        require(iterations in MIN_ITERATIONS..MAX_ITERATIONS) { "iterasi KDF di luar batas" }
        require(parallelism in 1..MAX_PARALLELISM) { "paralelisme KDF di luar batas" }
    }

    companion object {
        /** Kontrak v2.x: m=64 MiB, t=3, p=1, output 64 byte. */
        val V2 = KdfParams(memoryKiB = 65_536, iterations = 3, parallelism = 1)

        const val MIN_MEMORY_KIB = 65_536
        const val MAX_MEMORY_KIB = 262_144
        const val MIN_ITERATIONS = 3
        const val MAX_ITERATIONS = 10
        const val MAX_PARALLELISM = 4
    }
}
