package com.alvnote.core.crypto

class VaultLockedException : IllegalStateException("vault terkunci")

/**
 * Pemegang DEK di memori. DEK hanya dipinjamkan lewat [withDek] dan tidak
 * dikembalikan ke pemanggil. Array yang diberikan ke [unlock] menjadi milik
 * vault dan ditimpa nol saat [lock].
 */
class VaultSession(
    private val idleTimeoutMs: Long = 5 * 60 * 1000L,
    private val clock: () -> Long = { System.currentTimeMillis() },
) {
    private var dek: ByteArray? = null
    private var lastActivity = 0L

    @Synchronized
    fun unlock(dek: ByteArray) {
        this.dek?.fill(0)
        this.dek = dek
        lastActivity = clock()
    }

    @Synchronized
    fun lock() {
        dek?.fill(0)
        dek = null
    }

    @Synchronized
    fun isUnlocked(): Boolean = dek != null

    @Synchronized
    fun <R> withDek(block: (ByteArray) -> R): R {
        val k = dek ?: throw VaultLockedException()
        lastActivity = clock()
        return block(k)
    }

    /** Panggil berkala (mis. dari Handler/lifecycle). */
    @Synchronized
    fun lockIfIdle() {
        if (dek != null && clock() - lastActivity >= idleTimeoutMs) lock()
    }
}
