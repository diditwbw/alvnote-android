package com.alvnote.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import com.alvnote.app.R
import com.alvnote.app.auth.PlanEntitlements
import com.alvnote.app.auth.SavedAuthSession
import com.alvnote.app.settings.AppPreferences
import com.alvnote.app.settings.BiometricPromptHelper
import com.alvnote.app.settings.ThemeMode
import com.alvnote.app.settings.ThemePalette
import com.alvnote.app.vault.BiometricVaultStore
import com.alvnote.core.crypto.VaultSession

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    preferences: AppPreferences,
    entitlements: PlanEntitlements,
    biometricVaultStore: BiometricVaultStore,
    vaultSession: VaultSession,
    session: SavedAuthSession?,
    onBack: () -> Unit,
    onLockVault: () -> Unit,
    onLogout: () -> Unit,
) {
    val context = LocalContext.current
    val activity = context as? FragmentActivity
    val settings by preferences.state.collectAsState()
    val biometricSupported = remember { BiometricPromptHelper.isAvailable(context) }
    var biometricEnrolled by remember { mutableStateOf(biometricVaultStore.isEnrolled()) }
    var biometricError by remember { mutableStateOf<String?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Pengaturan") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            painter = painterResource(R.drawable.ic_back),
                            contentDescription = "Kembali",
                        )
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Akun & Brankas",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    if (session != null) {
                        Text(
                            text = "Email: ${session.email}",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Text(
                            text = "Paket: ${entitlements.tier.uppercase()} • Warna catatan: ${entitlements.noteColorLimit}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        entitlements.planInfo?.let { info ->
                            val usedMb = info.storageUsedBytes / (1024.0 * 1024.0)
                            val maxMb = info.maxStorageBytes / (1024.0 * 1024.0)
                            Text(
                                text = "Penyimpanan: %.2f MB / %.0f MB • Catatan aktif: %d".format(
                                    usedMb,
                                    maxMb,
                                    info.activeNotesCount,
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    } else {
                        Text(
                            text = "Mode: Brankas Lokal (Offline)",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onLockVault) {
                            Text("Kunci Brankas")
                        }
                        if (session != null) {
                            OutlinedButton(
                                onClick = onLogout,
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = MaterialTheme.colorScheme.error,
                                ),
                            ) {
                                Text("Keluar Akun")
                            }
                        }
                    }
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "Tampilan & Tema",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = "Mode Layar",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = settings.themeMode == mode,
                                onClick = { preferences.setThemeMode(mode) },
                                label = { Text(mode.label) },
                            )
                        }
                    }
                    Text(
                        text = "Palet Warna",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        ThemePalette.entries.forEach { palette ->
                            val allowed = entitlements.isPaletteAllowed(palette)
                            val activePalette = entitlements.resolvePalette(settings.palette)
                            val tierHint = when (palette) {
                                ThemePalette.DEFAULT -> ""
                                ThemePalette.VIOLET -> if (allowed) "" else " (Essential)"
                                else -> if (allowed) "" else " (Pro)"
                            }
                            FilterChip(
                                selected = activePalette == palette,
                                enabled = allowed,
                                onClick = { preferences.setPalette(palette) },
                                label = { Text("${palette.label}$tierHint") },
                            )
                        }
                    }
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Quick-Unlock Biometrik (Opt-in)",
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                text = if (biometricSupported) {
                                    "Membungkus DEK dengan kunci Android Keystore yang mewajibkan sidik jari/biometrik. Lebih nyaman, tetapi lebih lemah dibanding master password."
                                } else {
                                    "Perangkat belum mendaftarkan biometrik kuat (BIOMETRIC_STRONG)."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = settings.biometricLockEnabled && biometricEnrolled && biometricSupported,
                            enabled = biometricSupported && activity != null,
                            onCheckedChange = { enable ->
                                biometricError = null
                                if (enable) {
                                    val hostActivity = activity ?: return@Switch
                                    runCatching {
                                        val cipher = biometricVaultStore.prepareEncryptCipher()
                                        BiometricPromptHelper.authenticateWithCrypto(
                                            activity = hostActivity,
                                            cipher = cipher,
                                            title = "Aktifkan Quick-Unlock Biometrik",
                                            subtitle = "Konfirmasi biometrik untuk membungkus kunci brankas di Keystore",
                                            onSuccess = { unlockedCipher ->
                                                runCatching {
                                                    biometricVaultStore.enrollWithAuthenticatedCipher(
                                                        unlockedCipher,
                                                        vaultSession,
                                                    )
                                                    biometricEnrolled = true
                                                    preferences.setBiometricLockEnabled(true)
                                                }.onFailure { err ->
                                                    biometricError = err.message ?: "Gagal menyimpan kunci biometrik"
                                                }
                                            },
                                            onError = { msg -> biometricError = msg },
                                        )
                                    }.onFailure { err ->
                                        biometricError = err.message ?: "Keystore biometrik tidak tersedia"
                                    }
                                } else {
                                    biometricVaultStore.clear()
                                    biometricEnrolled = false
                                    preferences.setBiometricLockEnabled(false)
                                }
                            },
                        )
                    }
                    if (biometricError != null) {
                        Text(
                            text = biometricError!!,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        }
    }
}

