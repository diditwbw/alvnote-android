package com.alvnote.core.data.sync

import android.content.Context
import androidx.room.Room
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.alvnote.core.data.db.AppDatabase
import com.alvnote.core.data.network.ApiException
import com.alvnote.core.data.network.OkHttpApiService
import java.io.IOException

/** Sinkronisasi latar belakang. Outbox hanya berisi ciphertext, jadi tidak butuh DEK. */
class SyncWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val baseUrl = inputData.getString(KEY_BASE_URL) ?: return Result.failure()
        val userId = inputData.getString(KEY_USER_ID) ?: return Result.failure()
        val accessToken = inputData.getString(KEY_ACCESS_TOKEN) ?: return Result.failure()
        val refreshToken = inputData.getString(KEY_REFRESH_TOKEN)

        val db = Room.databaseBuilder(applicationContext, AppDatabase::class.java, "alvnote.db").build()
        val api = OkHttpApiService(baseUrl)
        val engine = NotesSyncEngine(
            noteDao = db.noteDao(),
            api = api,
            cursorStore = SharedPrefsSyncCursorStore(applicationContext),
        )

        return try {
            try {
                engine.sync(userId = userId, accessToken = accessToken)
            } catch (apiErr: ApiException) {
                if (apiErr.statusCode == 401 && !refreshToken.isNullOrBlank()) {
                    val refreshed = api.refresh(refreshToken)
                    engine.sync(userId = userId, accessToken = refreshed.token)
                } else {
                    throw apiErr
                }
            }
            Result.success()
        } catch (_: IOException) {
            Result.retry()
        } catch (_: Throwable) {
            Result.failure()
        }
    }

    companion object {
        const val KEY_BASE_URL = "base_url"
        const val KEY_USER_ID = "user_id"
        const val KEY_ACCESS_TOKEN = "access_token"
        const val KEY_REFRESH_TOKEN = "refresh_token"
    }
}
