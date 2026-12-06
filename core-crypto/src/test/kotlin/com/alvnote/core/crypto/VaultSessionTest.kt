package com.alvnote.core.crypto

import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class VaultSessionTest {
    @Test
    fun withDek_saat_terkunci_melempar() {
        val v = VaultSession()
        assertThrows(VaultLockedException::class.java) { v.withDek { it.size } }
    }

    @Test
    fun lock_menimpa_dek_dengan_nol() {
        val k = ByteArray(32) { 1 }
        val v = VaultSession()
        v.unlock(k)
        v.lock()
        assertFalse(v.isUnlocked())
        assertTrue(k.all { it == 0.toByte() })
    }

    @Test
    fun lockIfIdle_mengunci_setelah_timeout() {
        var now = 0L
        val v = VaultSession(1000) { now }
        v.unlock(ByteArray(32) { 1 })
        now = 500
        v.lockIfIdle()
        assertTrue(v.isUnlocked())
        now = 1500
        v.lockIfIdle()
        assertFalse(v.isUnlocked())
    }
}
