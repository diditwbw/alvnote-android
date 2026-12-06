package com.alvnote.app.di

import android.content.Context
import androidx.room.Room
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.alvnote.app.auth.AuthController
import com.alvnote.app.auth.AuthSessionStore
import com.alvnote.app.auth.PlanEntitlements
import com.alvnote.app.settings.AppPreferences
import com.alvnote.app.vault.BiometricVaultStore
import com.alvnote.app.vault.LocalVaultStore
import com.alvnote.app.vault.VaultController
import com.alvnote.core.crypto.VaultSession
import com.alvnote.core.data.blob.BlobCache
import com.alvnote.core.data.db.AppDatabase
import com.alvnote.core.data.network.ApiException
import com.alvnote.core.data.network.ApiService
import com.alvnote.core.data.network.OkHttpApiService
import com.alvnote.core.data.repo.AttachmentRef
import com.alvnote.core.data.repo.LocalNotesRepository
import com.alvnote.core.data.repo.NotesRepository
import com.alvnote.core.data.sync.NotesSyncEngine
import com.alvnote.core.data.sync.SharedPrefsPendingConflictStore
import com.alvnote.core.data.sync.SharedPrefsSyncCursorStore
import com.alvnote.core.data.sync.SyncSummary
import com.alvnote.core.data.sync.SyncWorker
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** DI manual sederhana. Ganti ke Hilt nanti jika graf dependensi membesar. */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    val baseUrl: String = BackendConfig.BASE_URL
    val preferences = AppPreferences(appContext)

    val apiService: ApiService = OkHttpApiService(baseUrl = baseUrl)

    val vault = VaultSession()

    val database: AppDatabase =
        Room.databaseBuilder(context, AppDatabase::class.java, "alvnote.db").build()

    val notesRepository: NotesRepository = LocalNotesRepository(
        noteDao = database.noteDao(),
        vault = vault,
    )

    val vaultStore = LocalVaultStore(context)
    val biometricVaultStore = BiometricVaultStore(appContext)
    val vaultController = VaultController(vault = vault, store = vaultStore)

    @Volatile
    var isPickingExternalMedia: Boolean = false

    val authSessionStore = AuthSessionStore(context)
    val authController = AuthController(
        api = apiService,
        sessionStore = authSessionStore,
        vaultController = vaultController,
        onAccountSwitch = { database.noteDao().deleteAll() },
    )

    val blobCache = BlobCache(context)

    val syncCursorStore = SharedPrefsSyncCursorStore(context)
    val syncEngine = NotesSyncEngine(
        noteDao = database.noteDao(),
        api = apiService,
        cursorStore = syncCursorStore,
        vault = vault,
        blobCache = blobCache,
        pendingConflictStore = SharedPrefsPendingConflictStore(context),
    )

    private val _planEntitlements = MutableStateFlow(
        PlanEntitlements.fromTier(authController.session.value?.tier),
    )
    val planEntitlements: StateFlow<PlanEntitlements> = _planEntitlements.asStateFlow()

    suspend fun refreshPlanEntitlements() {
        val current = authController.session.value
        if (current == null) {
            _planEntitlements.value = PlanEntitlements.fromTier("free")
            return
        }
        runCatching {
            val plan = try {
                apiService.getBillingPlan(current.accessToken)
            } catch (apiErr: ApiException) {
                if (apiErr.statusCode == 401 && !current.refreshToken.isNullOrBlank()) {
                    val refreshed = apiService.refresh(current.refreshToken)
                    val updated = current.copy(
                        accessToken = refreshed.token,
                        refreshToken = refreshed.refreshToken ?: current.refreshToken,
                    )
                    authSessionStore.save(updated)
                    apiService.getBillingPlan(updated.accessToken)
                } else {
                    throw apiErr
                }
            }
            _planEntitlements.value = PlanEntitlements.fromTier(plan.tier, plan)
        }.onFailure {
            _planEntitlements.value = PlanEntitlements.fromTier(current.tier)
        }
    }

    suspend fun loadAttachmentBytes(ref: AttachmentRef): ByteArray {
        val current = authController.session.value
        return try {
            blobCache.openAttachment(ref = ref, accessToken = current?.accessToken, api = apiService)
        } catch (apiErr: ApiException) {
            if (apiErr.statusCode == 401 && current != null && !current.refreshToken.isNullOrBlank()) {
                val refreshed = apiService.refresh(current.refreshToken)
                val updated = current.copy(
                    accessToken = refreshed.token,
                    refreshToken = refreshed.refreshToken ?: current.refreshToken,
                )
                authSessionStore.save(updated)
                blobCache.openAttachment(ref = ref, accessToken = updated.accessToken, api = apiService)
            } else {
                throw apiErr
            }
        }
    }

    suspend fun uploadImageAttachment(
        noteId: String,
        bytes: ByteArray,
        mime: String,
        name: String,
    ): AttachmentRef {
        val current = authController.session.value
        return try {
            blobCache.encryptAndUploadAttachment(
                noteId = noteId,
                bytes = bytes,
                mime = mime,
                name = name,
                accessToken = current?.accessToken,
                api = apiService,
            )
        } catch (apiErr: ApiException) {
            if (apiErr.statusCode == 401 && current != null && !current.refreshToken.isNullOrBlank()) {
                val refreshed = apiService.refresh(current.refreshToken)
                val updated = current.copy(
                    accessToken = refreshed.token,
                    refreshToken = refreshed.refreshToken ?: current.refreshToken,
                )
                authSessionStore.save(updated)
                blobCache.encryptAndUploadAttachment(
                    noteId = noteId,
                    bytes = bytes,
                    mime = mime,
                    name = name,
                    accessToken = updated.accessToken,
                    api = apiService,
                )
            } else {
                throw apiErr
            }
        }
    }

    fun scheduleBackgroundSync() {
        val current = authController.session.value ?: return
        val request = OneTimeWorkRequestBuilder<SyncWorker>()
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build(),
            )
            .setInputData(
                workDataOf(
                    SyncWorker.KEY_BASE_URL to baseUrl,
                    SyncWorker.KEY_USER_ID to current.userId,
                    SyncWorker.KEY_ACCESS_TOKEN to current.accessToken,
                    SyncWorker.KEY_REFRESH_TOKEN to current.refreshToken,
                ),
            )
            .build()
        WorkManager.getInstance(appContext).enqueueUniqueWork(
            "alvnote_auto_sync",
            ExistingWorkPolicy.REPLACE,
            request,
        )
    }

    private val syncMutex = Mutex()

    suspend fun syncNow(): SyncSummary? = syncMutex.withLock {
        val current = authController.session.value ?: return@withLock null
        return@withLock try {
            syncEngine.sync(userId = current.userId, accessToken = current.accessToken)
        } catch (apiErr: ApiException) {
            if (apiErr.statusCode == 401 && !current.refreshToken.isNullOrBlank()) {
                val refreshed = apiService.refresh(current.refreshToken!!)
                val updated = current.copy(
                    accessToken = refreshed.token,
                    refreshToken = refreshed.refreshToken ?: current.refreshToken,
                )
                authSessionStore.save(updated)
                syncEngine.sync(userId = updated.userId, accessToken = updated.accessToken)
            } else {
                throw apiErr
            }
        }
    }

    suspend fun purgeNoteOnServerAndLocal(noteId: String) {
        val current = authController.session.value
        if (current != null) {
            try {
                apiService.deleteNotePermanently(current.accessToken, noteId)
            } catch (apiErr: ApiException) {
                if (apiErr.statusCode == 401 && !current.refreshToken.isNullOrBlank()) {
                    val refreshed = apiService.refresh(current.refreshToken)
                    val updated = current.copy(
                        accessToken = refreshed.token,
                        refreshToken = refreshed.refreshToken ?: current.refreshToken,
                    )
                    authSessionStore.save(updated)
                    apiService.deleteNotePermanently(updated.accessToken, noteId)
                } else {
                    throw apiErr
                }
            }
        }
        notesRepository.purgeNote(noteId)
    }
}
