package com.alvnote.app.vault

import com.alvnote.core.crypto.VaultSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

class VaultController(
    private val vault: VaultSession,
    private val store: LocalVaultStore,
) {
    private val _isUnlocked = MutableStateFlow(vault.isUnlocked())
    val isUnlocked: StateFlow<Boolean> = _isUnlocked.asStateFlow()

    private val _isInitialized = MutableStateFlow(store.isInitialized())
    val isInitialized: StateFlow<Boolean> = _isInitialized.asStateFlow()

    suspend fun createAndUnlock(password: String) {
        withContext(Dispatchers.Default) {
            store.createLocalVault(password, vault)
        }
        _isInitialized.value = true
        _isUnlocked.value = vault.isUnlocked()
    }

    suspend fun unlock(password: String) {
        withContext(Dispatchers.Default) {
            store.unlockLocalVault(password, vault)
        }
        _isUnlocked.value = vault.isUnlocked()
    }

    fun unlockWithDek(dek: ByteArray) {
        vault.unlock(dek)
        _isUnlocked.value = vault.isUnlocked()
    }

    fun lock() {
        vault.lock()
        _isUnlocked.value = false
    }

    fun lockIfIdle() {
        vault.lockIfIdle()
        _isUnlocked.value = vault.isUnlocked()
    }
}

