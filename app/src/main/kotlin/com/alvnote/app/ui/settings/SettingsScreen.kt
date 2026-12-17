package com.alvnote.app.ui.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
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
import com.alvnote.core.data.backup.BackupInspectionResult
import com.alvnote.core.data.backup.BackupV3Codec
import com.alvnote.core.data.backup.ConflictResolutionMode
import com.alvnote.core.data.blob.BlobCache
import com.alvnote.core.data.db.AttachmentBlobDao
import com.alvnote.core.data.network.ApiService
import com.alvnote.core.data.repo.NotesRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    preferences: AppPreferences,
    entitlements: PlanEntitlements,
    biometricVaultStore: BiometricVaultStore,
    vaultSession: VaultSession,
    session: SavedAuthSession?,
    apiService: ApiService,
    notesRepository: NotesRepository,
    blobCache: BlobCache,
    attachmentBlobDao: AttachmentBlobDao,
    onPlanUpdated: () -> Unit,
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
    var showBillingScreen by remember { mutableStateOf(false) }

    val scope = rememberCoroutineScope()
    var backupPassword by remember { mutableStateOf("") }
    var backupPasswordConfirm by remember { mutableStateOf("") }
    var exportBusy by remember { mutableStateOf(false) }
    var exportError by remember { mutableStateOf<String?>(null) }
    var exportSuccess by remember { mutableStateOf<String?>(null) }

    var restoreFileBytes by remember { mutableStateOf<ByteArray?>(null) }
    var restoreFileName by remember { mutableStateOf<String?>(null) }
    var restoreInspection by remember { mutableStateOf<BackupInspectionResult?>(null) }
    var restorePassword by remember { mutableStateOf("") }
    var conflictMode by remember { mutableStateOf(ConflictResolutionMode.OVERWRITE_NEWER) }
    var restoreBusy by remember { mutableStateOf(false) }
    var restoreError by remember { mutableStateOf<String?>(null) }
    var restoreSuccess by remember { mutableStateOf<String?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            exportBusy = true
            exportError = null
            exportSuccess = null
            try {
                val activeNotes = notesRepository.observeNotes().first()
                val zipBytes = BackupV3Codec.exportBackupV3(
                    notes = activeNotes,
                    password = backupPassword,
                    attachmentLoader = { ref ->
                        blobCache.openAttachment(
                            ref = ref,
                            accessToken = session?.accessToken,
                            api = apiService,
                            blobDao = attachmentBlobDao,
                        )
                    },
                )
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { it.write(zipBytes) }
                        ?: error("Gagal membuka file tujuan.")
                }
                val totalAtts = activeNotes.sumOf { it.attachments.size }
                exportSuccess = "Berhasil mengunduh cadangan terenkripsi (${activeNotes.size} catatan, $totalAtts lampiran)."
                backupPassword = ""
                backupPasswordConfirm = ""
            } catch (t: Throwable) {
                exportError = t.message ?: "Gagal mengekspor cadangan."
            } finally {
                exportBusy = false
            }
        }
    }

    val restorePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            restoreError = null
            restoreSuccess = null
            restoreInspection = null
            restoreFileBytes = null
            try {
                val bytes = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: error("Gagal membaca berkas cadangan.")
                }
                val inspected = BackupV3Codec.inspectBackupFile(bytes)
                restoreFileBytes = bytes
                restoreFileName = uri.lastPathSegment ?: "cadangan.alvbackup"
                restoreInspection = inspected
            } catch (t: Throwable) {
                restoreError = t.message ?: "Berkas cadangan tidak valid."
            }
        }
    }

    if (showBillingScreen && session != null) {
        BillingScreen(
            apiService = apiService,
            accessToken = session.accessToken,
            currentTier = entitlements.tier,
            onPlanUpdated = onPlanUpdated,
            onBack = { showBillingScreen = false },
        )
        return
    }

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
                    if (session != null) {
                        Button(
                            onClick = { showBillingScreen = true },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Kelola Paket & Pembayaran")
                        }
                    }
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
                                ThemePalette.VIOLET, ThemePalette.SAGE -> if (allowed) "" else " (Essential)"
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

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "Cadangan & Pemulihan (.alvbackup)",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = "Unduh cadangan terenkripsi penuh (Argon2id + AES-256-GCM) yang kompatibel dengan Alvnote Web & Desktop, atau pulihkan catatan dari berkas .alvbackup.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    OutlinedTextField(
                        value = backupPassword,
                        onValueChange = { backupPassword = it },
                        label = { Text("Kata sandi cadangan (min. 6 karakter)") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = backupPasswordConfirm,
                        onValueChange = { backupPasswordConfirm = it },
                        label = { Text("Konfirmasi kata sandi cadangan") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Button(
                        onClick = {
                            exportError = null
                            exportSuccess = null
                            if (backupPassword.trim().length < 6) {
                                exportError = "Kata sandi pengamanan cadangan minimal 6 karakter."
                                return@Button
                            }
                            if (backupPasswordConfirm.isNotEmpty() && backupPassword != backupPasswordConfirm) {
                                exportError = "Konfirmasi kata sandi cadangan tidak cocok."
                                return@Button
                            }
                            val dateStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                            exportLauncher.launch("alvnote-$dateStr.alvbackup")
                        },
                        enabled = !exportBusy,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(if (exportBusy) "Menyiapkan cadangan..." else "Unduh Cadangan (.alvbackup)")
                    }
                    if (exportError != null) {
                        Text(exportError!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                    if (exportSuccess != null) {
                        Text(exportSuccess!!, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                    Text(
                        text = "Pulihkan dari Cadangan",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    OutlinedButton(
                        onClick = { restorePickerLauncher.launch(arrayOf("*/*")) },
                        enabled = !restoreBusy,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(restoreFileName ?: "Pilih Berkas (.alvbackup)")
                    }

                    restoreInspection?.let { info ->
                        val dateLabel = if (info.createdAt > 0) {
                            SimpleDateFormat("dd MMM yyyy HH:mm", Locale.getDefault()).format(Date(info.createdAt))
                        } else {
                            "-"
                        }
                        Text(
                            text = "Format v${info.formatVersion} • Dibuat: $dateLabel • Lampiran: ${info.blobsCount}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            FilterChip(
                                selected = conflictMode == ConflictResolutionMode.OVERWRITE_NEWER,
                                onClick = { conflictMode = ConflictResolutionMode.OVERWRITE_NEWER },
                                label = { Text("Timpa jika lebih baru") },
                            )
                            FilterChip(
                                selected = conflictMode == ConflictResolutionMode.DUPLICATE,
                                onClick = { conflictMode = ConflictResolutionMode.DUPLICATE },
                                label = { Text("Duplikasi catatan") },
                            )
                            FilterChip(
                                selected = conflictMode == ConflictResolutionMode.OVERWRITE_ALL,
                                onClick = { conflictMode = ConflictResolutionMode.OVERWRITE_ALL },
                                label = { Text("Timpa semua") },
                            )
                        }
                        OutlinedTextField(
                            value = restorePassword,
                            onValueChange = { restorePassword = it },
                            label = { Text("Kata sandi berkas cadangan") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Button(
                            onClick = {
                                val bytes = restoreFileBytes ?: return@Button
                                scope.launch {
                                    restoreBusy = true
                                    restoreError = null
                                    restoreSuccess = null
                                    try {
                                        val parsed = BackupV3Codec.readBackupNotes(bytes, restorePassword)
                                        val report = BackupV3Codec.restoreNotesToRepository(
                                            parsedNotes = parsed,
                                            repository = notesRepository,
                                            conflictMode = conflictMode,
                                        )
                                        restoreSuccess = "Pulihkan selesai: ${report.imported} baru, ${report.updated} diperbarui, ${report.duplicated} duplikat, ${report.skipped} dilewati."
                                        restorePassword = ""
                                    } catch (t: Throwable) {
                                        restoreError = t.message ?: "Gagal memulihkan cadangan."
                                    } finally {
                                        restoreBusy = false
                                    }
                                }
                            },
                            enabled = !restoreBusy && restorePassword.isNotBlank(),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(if (restoreBusy) "Memulihkan..." else "Mulai Pulihkan")
                        }
                    }

                    if (restoreError != null) {
                        Text(restoreError!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                    if (restoreSuccess != null) {
                        Text(restoreSuccess!!, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

