package com.alvnote.app

import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import com.alvnote.app.settings.BiometricPromptHelper
import com.alvnote.app.ui.auth.AuthScreen
import com.alvnote.app.ui.lock.LockScreen
import com.alvnote.app.ui.notes.NotesScreen
import com.alvnote.app.ui.settings.SettingsScreen
import com.alvnote.app.ui.theme.AlvnoteTheme
import kotlinx.coroutines.launch

class MainActivity : FragmentActivity() {
    private val container by lazy { (application as AlvnoteApp).container }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Blokir screenshot dan pratinjau Recent Apps.
        window.setFlags(
            WindowManager.LayoutParams.FLAG_SECURE,
            WindowManager.LayoutParams.FLAG_SECURE,
        )
        setContent {
            val isUnlocked by container.vaultController.isUnlocked.collectAsState()
            val isInitialized by container.vaultController.isInitialized.collectAsState()
            val authSession by container.authController.session.collectAsState()
            val settings by container.preferences.state.collectAsState()
            val entitlements by container.planEntitlements.collectAsState()

            LaunchedEffect(authSession?.userId) {
                container.refreshPlanEntitlements()
            }

            var useOfflineVault by remember(isInitialized, authSession) {
                mutableStateOf(isInitialized && authSession == null)
            }
            var showSettings by remember(isUnlocked) { mutableStateOf(false) }

            val canBiometricQuickUnlock = !isUnlocked &&
                settings.biometricLockEnabled &&
                container.biometricVaultStore.isEnrolled() &&
                BiometricPromptHelper.isAvailable(this)

            val biometricUnlockAction: (() -> Unit)? = if (canBiometricQuickUnlock) {
                { triggerBiometricQuickUnlock() }
            } else {
                null
            }

            AlvnoteTheme(
                palette = entitlements.resolvePalette(settings.palette),
                themeMode = settings.themeMode,
                noteColorLimit = entitlements.noteColorLimit,
            ) {
                Surface {
                    when {
                        isUnlocked && showSettings -> {
                            SettingsScreen(
                                preferences = container.preferences,
                                entitlements = entitlements,
                                biometricVaultStore = container.biometricVaultStore,
                                vaultSession = container.vault,
                                session = authSession,
                                apiService = container.apiService,
                                notesRepository = container.notesRepository,
                                blobCache = container.blobCache,
                                attachmentBlobDao = container.database.attachmentBlobDao(),
                                onPlanUpdated = {
                                    lifecycleScope.launch { container.refreshPlanEntitlements() }
                                },
                                onBack = { showSettings = false },
                                onLockVault = {
                                    showSettings = false
                                    container.vaultController.lock()
                                },
                                onLogout = {
                                    showSettings = false
                                    container.biometricVaultStore.clear()
                                    container.preferences.setBiometricLockEnabled(false)
                                    container.authController.logout()
                                },
                            )
                        }
                        isUnlocked -> {
                            NotesScreen(
                                repository = container.notesRepository,
                                vaultController = container.vaultController,
                                accountEmail = authSession?.email,
                                planTier = entitlements.tier,
                                customNotebooks = settings.customNotebooks,
                                onCreateNotebook = { path -> container.preferences.addCustomNotebook(path) },
                                onSync = if (authSession != null) {
                                    {
                                        container.syncNow()?.let {
                                            if (it.blobUploadErrorCount > 0) {
                                                "Gagal unggah ${it.blobUploadErrorCount} lampiran: ${it.lastBlobUploadError ?: "periksa lampiran"}"
                                            } else {
                                                "Tersinkron (push ${it.pushedCount}, pull ${it.pulledCount})"
                                            }
                                        }
                                    }
                                } else {
                                    null
                                },
                                onLoadAttachment = { ref -> container.loadAttachmentBytes(ref) },
                                onAddAttachment = { noteId, uri ->
                                    container.addLocalAttachment(noteId, uri)
                                },
                                onScheduleSync = if (authSession != null) {
                                    { container.scheduleBackgroundSync() }
                                } else {
                                    null
                                },
                                onPickingMediaChanged = { picking ->
                                    container.isPickingExternalMedia = picking
                                },
                                onPurgeNote = { noteId ->
                                    container.purgeNoteOnServerAndLocal(noteId)
                                },
                                onOpenSettings = { showSettings = true },
                            )
                        }
                        useOfflineVault -> {
                            LockScreen(
                                vaultController = container.vaultController,
                                isInitialized = isInitialized,
                                onUseServerAuth = { useOfflineVault = false },
                                onBiometricUnlock = biometricUnlockAction,
                            )
                        }
                        else -> {
                            AuthScreen(
                                authController = container.authController,
                                serverUrl = container.baseUrl,
                                onUseOfflineVault = { useOfflineVault = true },
                                onBiometricUnlock = biometricUnlockAction,
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        if (!container.isPickingExternalMedia) {
            container.vaultController.lock()
        }
    }

    override fun onResume() {
        super.onResume()
        container.vaultController.lockIfIdle()
    }

    private fun triggerBiometricQuickUnlock() {
        val cipher = runCatching { container.biometricVaultStore.prepareDecryptCipher() }.getOrNull()
        if (cipher == null) {
            container.biometricVaultStore.clear()
            container.preferences.setBiometricLockEnabled(false)
            Toast.makeText(this, "Kunci biometrik tidak valid, silakan masukkan master password", Toast.LENGTH_SHORT).show()
            return
        }
        BiometricPromptHelper.authenticateWithCrypto(
            activity = this,
            cipher = cipher,
            onSuccess = { unlockedCipher ->
                runCatching {
                    val dek = container.biometricVaultStore.unwrapDekWithAuthenticatedCipher(unlockedCipher)
                    container.vaultController.unlockWithDek(dek)
                }.onFailure {
                    Toast.makeText(this, "Gagal membuka kunci biometrik, gunakan master password", Toast.LENGTH_SHORT).show()
                }
            },
            onError = { msg ->
                Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
            },
        )
    }
}
