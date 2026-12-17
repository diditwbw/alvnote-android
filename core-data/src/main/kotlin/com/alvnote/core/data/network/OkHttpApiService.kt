package com.alvnote.core.data.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

class OkHttpApiService internal constructor(
    private val baseUrl: String,
    private val client: OkHttpClient,
) : ApiService {

    constructor(baseUrl: String) : this(baseUrl = baseUrl, client = defaultClient())

    private val normalizedBaseUrl = baseUrl.trimEnd('/')

    private fun apiUrl(path: String): String {
        val rewritten = if (path.startsWith("/api/") && !path.startsWith("/api/v1/")) {
            "$API_PREFIX${path.removePrefix("/api")}"
        } else {
            path
        }
        return "$normalizedBaseUrl$rewritten"
    }

    override suspend fun preLogin(email: String): PreLoginResponse {
        val body = JSONObject().put("email", email.trim().lowercase())
        val json = postJson("/api/auth/pre-login", body)
        return PreLoginResponse(
            salt = json.getString("salt"),
            kdfType = json.optString("kdf_type", "argon2id"),
            kdfIterations = json.optInt("kdf_iterations", 3),
            kdfMemory = json.optInt("kdf_memory").takeIf { json.has("kdf_memory") && it > 0 },
            kdfParallel = json.optInt("kdf_parallel").takeIf { json.has("kdf_parallel") && it > 0 },
        )
    }

    override suspend fun login(email: String, authKeyHex: String): AuthResponse {
        val body = JSONObject()
            .put("email", email.trim().lowercase())
            .put("auth_key", authKeyHex)
        val json = postJson("/api/auth/login", body)
        return parseAuthResponse(json)
    }

    override suspend fun register(
        email: String,
        authKeyHex: String,
        saltBase64: String,
        vaultWrappedKey: String?,
        vaultNonce: String?,
    ): RegisterPendingResponse {
        val body = JSONObject()
            .put("email", email.trim().lowercase())
            .put("auth_key", authKeyHex)
            .put("salt", saltBase64)
        if (!vaultWrappedKey.isNullOrBlank()) body.put("vault_wrapped_key", vaultWrappedKey)
        if (!vaultNonce.isNullOrBlank()) body.put("vault_nonce", vaultNonce)

        val json = postJson("/api/auth/register", body)
        return parseRegisterPending(json)
    }

    override suspend fun verifyRegisterOtp(email: String, otp: String): AuthResponse {
        val body = JSONObject()
            .put("email", email.trim().lowercase())
            .put("otp", otp.trim())
        val json = postJson("/api/auth/register/verify-otp", body)
        return parseAuthResponse(json)
    }

    override suspend fun resendRegisterOtp(email: String): RegisterPendingResponse {
        val body = JSONObject().put("email", email.trim().lowercase())
        val json = postJson("/api/auth/register/resend-otp", body)
        return parseRegisterPending(json)
    }

    override suspend fun refresh(refreshToken: String): AuthResponse {
        val body = JSONObject().put("refresh_token", refreshToken)
        val json = postJson("/api/auth/refresh", body)
        return parseAuthResponse(json)
    }

    override suspend fun me(accessToken: String): UserProfileDto {
        val request = Request.Builder()
            .url(apiUrl("/api/auth/me"))
            .header("Authorization", "Bearer $accessToken")
            .get()
            .build()
        val json = executeForJson(request)
        val userJson = json.optJSONObject("user") ?: json
        return parseUserProfile(userJson)
    }

    override suspend fun pullNotes(accessToken: String, sinceVersion: Long): SyncPullResponse {
        val request = Request.Builder()
            .url(apiUrl("/api/notes/sync?since_version=$sinceVersion"))
            .header("Authorization", "Bearer $accessToken")
            .get()
            .build()
        val json = executeForJson(request)
        val notesArr = json.optJSONArray("notes") ?: JSONArray()
        val notes = buildList(notesArr.length()) {
            for (i in 0 until notesArr.length()) {
                add(parseRemoteNote(notesArr.getJSONObject(i)))
            }
        }
        return SyncPullResponse(
            notes = notes,
            latestVersion = json.optLong("latest_version", sinceVersion),
            hasMore = json.optBoolean("has_more", false),
            tombstoneFloorVersion = json.optLong("tombstone_floor_version", 0L),
        )
    }

    override suspend fun pushNotes(
        accessToken: String,
        notes: List<SyncPushNoteItem>,
    ): SyncPushResponse {
        val items = JSONArray()
        notes.forEach { item ->
            items.put(
                JSONObject()
                    .put("id", item.id)
                    .put("base_version", item.baseVersion)
                    .put("client_updated_at", item.clientUpdatedAt)
                    .put("is_deleted", item.isDeleted)
                    .put("encrypted_payload", item.encryptedPayload)
                    .put("nonce", item.nonce),
            )
        }
        val request = Request.Builder()
            .url(apiUrl("/api/notes/sync"))
            .header("Authorization", "Bearer $accessToken")
            .post(JSONObject().put("notes", items).toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()
        val json = executeForJson(request)
        val resultsArr = json.optJSONArray("results") ?: JSONArray()
        val results = buildList(resultsArr.length()) {
            for (i in 0 until resultsArr.length()) {
                val obj = resultsArr.getJSONObject(i)
                val serverNoteObj = obj.optJSONObject("server_note")
                add(
                    SyncPushResult(
                        id = obj.getString("id"),
                        status = obj.getString("status"),
                        version = obj.getLong("version"),
                        serverNote = serverNoteObj?.let(::parseRemoteNote),
                    ),
                )
            }
        }
        return SyncPushResponse(
            latestVersion = json.optLong("latest_version", 0L),
            results = results,
        )
    }

    override suspend fun downloadAttachment(accessToken: String, blobId: String): ByteArray {
        val encodedId = URLEncoder.encode(blobId.trim(), "UTF-8")
        val request = Request.Builder()
            .url(apiUrl("/api/attachments/$encodedId"))
            .header("Authorization", "Bearer $accessToken")
            .get()
            .build()
        return withContext(Dispatchers.IO) {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    val raw = response.body?.string().orEmpty()
                    val msg = runCatching { JSONObject(raw).optString("error") }.getOrNull()
                        ?.takeIf { it.isNotBlank() }
                        ?: "Gagal mengunduh lampiran (HTTP ${response.code})"
                    throw ApiException(response.code, msg)
                }
                response.body?.bytes() ?: ByteArray(0)
            }
        }
    }

    override suspend fun uploadAttachment(
        accessToken: String,
        noteId: String,
        blobId: String,
        ciphertext: ByteArray,
    ) {
        val encodedNoteId = URLEncoder.encode(noteId.trim(), "UTF-8")
        val encodedBlobId = URLEncoder.encode(blobId.trim(), "UTF-8")
        val request = Request.Builder()
            .url(apiUrl("/api/attachments?note_id=$encodedNoteId&blob_id=$encodedBlobId"))
            .header("Authorization", "Bearer $accessToken")
            .post(ciphertext.toRequestBody(OCTET_STREAM_MEDIA_TYPE))
            .build()
        withContext(Dispatchers.IO) {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    val raw = response.body?.string().orEmpty()
                    val msg = runCatching { JSONObject(raw).optString("error") }.getOrNull()
                        ?.takeIf { it.isNotBlank() }
                        ?: "Gagal mengunggah lampiran (HTTP ${response.code})"
                    throw ApiException(response.code, msg)
                }
            }
        }
    }

    override suspend fun getBillingPlan(accessToken: String): PlanInfoDto {
        val request = Request.Builder()
            .url(apiUrl("/api/billing/plan"))
            .header("Authorization", "Bearer $accessToken")
            .get()
            .build()
        val json = executeForJson(request)
        return PlanInfoDto(
            tier = json.optString("tier", "free"),
            tierExpiresAt = json.optString("tier_expires_at").takeIf { it.isNotBlank() && it != "null" },
            activeNotesCount = json.optInt("active_notes_count", 0),
            maxNotes = json.optInt("max_notes", -1),
            storageUsedBytes = json.optLong("storage_used_bytes", 0L),
            maxStorageBytes = json.optLong("max_storage_bytes", 0L),
            maxAttachmentBytes = json.optLong("max_attachment_bytes", 0L),
            maxNotePayloadBytes = json.optLong("max_note_payload_bytes", 0L),
            maxNotebooks = json.optInt("max_notebooks", 5),
            appLockEnabled = json.optBoolean("app_lock_enabled", true),
            canCreateNote = json.optBoolean("can_create_note", true),
        )
    }

    override suspend fun getBillingGateways(): BillingGatewaysResponse {
        val request = Request.Builder()
            .url(apiUrl("/api/billing/gateways"))
            .get()
            .build()
        val json = executeForJson(request)
        val arr = json.optJSONArray("gateways")
        val list = buildList {
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val cfg = obj.optJSONObject("config")
                    add(
                        PaymentGatewayDto(
                            id = obj.optString("id"),
                            name = obj.optString("name"),
                            enabled = obj.optBoolean("enabled", false),
                            sortOrder = obj.optInt("sort_order", i),
                            statusLabel = obj.optString("status_label"),
                            description = obj.optString("description"),
                            bankName = cfg?.optString("bank_name").orEmpty(),
                            accountNumber = cfg?.optString("account_number").orEmpty(),
                            accountHolder = cfg?.optString("account_holder").orEmpty(),
                            instruction = cfg?.optString("instruction").orEmpty(),
                        )
                    )
                }
            }
        }
        val contacts = json.optJSONObject("contacts")
        return BillingGatewaysResponse(
            gateways = list,
            adminTelegramUrl = contacts?.optString("admin_telegram_url")?.takeIf { it.isNotBlank() }
                ?: "https://t.me/alvnote_admin",
            adminWhatsappNumber = contacts?.optString("admin_whatsapp_number")?.takeIf { it.isNotBlank() }
                ?: "6281234567890",
            ppnEnabled = contacts?.optString("ppn_enabled") == "true",
            ppnRatePercent = contacts?.optString("ppn_rate_percent")?.toDoubleOrNull() ?: 11.0,
        )
    }

    override suspend fun getBillingQrisBytes(): ByteArray? {
        val request = Request.Builder()
            .url(apiUrl("/api/billing/qris"))
            .get()
            .build()
        return withContext(Dispatchers.IO) {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) null else response.body?.bytes()
            }
        }
    }

    override suspend fun upgradeBillingPlan(
        accessToken: String,
        plan: String,
        billingCycle: String,
        paymentMethod: String,
    ): UpgradePlanResponseDto {
        val body = JSONObject().apply {
            put("plan", plan)
            put("billing_cycle", billingCycle)
            put("payment_method", paymentMethod)
        }
        val request = Request.Builder()
            .url(apiUrl("/api/billing/upgrade"))
            .header("Authorization", "Bearer $accessToken")
            .post(body.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()
        val json = executeForJson(request)
        val snapCfg = json.optJSONObject("payment_snapshot")?.optJSONObject("config")
        return UpgradePlanResponseDto(
            message = json.optString("message"),
            transactionId = json.optString("transaction_id"),
            invoiceNumber = json.optString("invoice_number"),
            status = json.optString("status", "pending"),
            amountIdr = json.optLong("amount_idr", 0L),
            uniqueCode = json.optInt("unique_code", 0),
            paymentMethod = json.optString("payment_method", paymentMethod),
            instruction = json.optString("instruction"),
            bankName = snapCfg?.optString("bank_name").orEmpty(),
            accountNumber = snapCfg?.optString("account_number").orEmpty(),
            accountHolder = snapCfg?.optString("account_holder").orEmpty(),
        )
    }

    override suspend fun getBillingTransactions(accessToken: String): List<BillingTransactionDto> {
        val request = Request.Builder()
            .url(apiUrl("/api/billing/transactions"))
            .header("Authorization", "Bearer $accessToken")
            .get()
            .build()
        val json = executeForJson(request)
        val arr = json.optJSONArray("transactions") ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                add(parseBillingTransaction(arr.getJSONObject(i)))
            }
        }
    }

    override suspend fun uploadBillingProof(
        accessToken: String,
        txId: String,
        fileName: String,
        mimeType: String,
        bytes: ByteArray,
    ): BillingTransactionDto {
        val encodedId = URLEncoder.encode(txId.trim(), "UTF-8")
        val multipart = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart(
                "file",
                fileName.ifBlank { "proof.jpg" },
                bytes.toRequestBody(mimeType.toMediaType()),
            )
            .build()
        val request = Request.Builder()
            .url(apiUrl("/api/billing/transactions/$encodedId/proof"))
            .header("Authorization", "Bearer $accessToken")
            .post(multipart)
            .build()
        val json = executeForJson(request)
        val txObj = json.optJSONObject("transaction") ?: json
        return parseBillingTransaction(txObj)
    }

    private fun parseBillingTransaction(obj: JSONObject): BillingTransactionDto {
        val snapCfg = obj.optJSONObject("payment_snapshot")?.optJSONObject("config")
        return BillingTransactionDto(
            id = obj.optString("id"),
            invoiceNumber = obj.optString("invoice_number"),
            planId = obj.optString("plan_id"),
            amountIdr = obj.optLong("amount_idr", 0L),
            billingCycle = obj.optString("billing_cycle"),
            paymentMethod = obj.optString("payment_method"),
            status = obj.optString("status"),
            proofBlobId = obj.optString("proof_blob_id"),
            rejectReason = obj.optString("reject_reason"),
            createdAt = obj.optString("created_at"),
            bankName = snapCfg?.optString("bank_name").orEmpty(),
            accountNumber = snapCfg?.optString("account_number").orEmpty(),
            accountHolder = snapCfg?.optString("account_holder").orEmpty(),
        )
    }

    override suspend fun deleteNotePermanently(accessToken: String, noteId: String) {
        val encodedId = URLEncoder.encode(noteId.trim(), "UTF-8")
        val request = Request.Builder()
            .url(apiUrl("/api/notes/$encodedId"))
            .header("Authorization", "Bearer $accessToken")
            .delete()
            .build()
        withContext(Dispatchers.IO) {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful && response.code != 404) {
                    val raw = response.body?.string().orEmpty()
                    val msg = runCatching { JSONObject(raw).optString("error") }.getOrNull()
                        ?.takeIf { it.isNotBlank() }
                        ?: "Gagal menghapus permanen catatan (HTTP ${response.code})"
                    throw ApiException(response.code, msg)
                }
            }
        }
    }

    private suspend fun postJson(path: String, payload: JSONObject): JSONObject {
        val request = Request.Builder()
            .url(apiUrl(path))
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()
        return executeForJson(request)
    }

    private suspend fun executeForJson(request: Request): JSONObject = withContext(Dispatchers.IO) {
        client.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            val json = runCatching {
                if (raw.isBlank()) JSONObject() else JSONObject(raw)
            }.getOrElse {
                if (!response.isSuccessful) {
                    throw ApiException(response.code, "HTTP ${response.code}: gagal memproses respons server")
                }
                throw IOException("Respons server bukan JSON yang valid")
            }

            if (!response.isSuccessful) {
                val msg = json.optString("error").ifBlank { "Permintaan gagal (HTTP ${response.code})" }
                val retryAfter = if (json.has("retry_after_seconds")) json.optInt("retry_after_seconds") else null
                val remaining = if (json.has("remaining_attempts")) json.optInt("remaining_attempts") else null
                val errorCode = json.optString("code").takeIf { it.isNotBlank() }
                val floorVersion = if (json.has("floor_version")) json.optLong("floor_version") else null
                val latestVersion = if (json.has("latest_version")) json.optLong("latest_version") else null
                throw ApiException(
                    statusCode = response.code,
                    message = msg,
                    retryAfterSeconds = retryAfter,
                    remainingAttempts = remaining,
                    errorCode = errorCode,
                    floorVersion = floorVersion,
                    latestVersion = latestVersion,
                )
            }
            json
        }
    }

    private fun parseAuthResponse(json: JSONObject): AuthResponse = AuthResponse(
        token = json.getString("token"),
        refreshToken = json.optString("refresh_token").takeIf { it.isNotBlank() },
        vaultWrappedKey = json.optString("vault_wrapped_key").takeIf { it.isNotBlank() },
        vaultNonce = json.optString("vault_nonce").takeIf { it.isNotBlank() },
        expiresAt = json.optString("expires_at"),
        user = parseUserProfile(json.getJSONObject("user")),
    )

    private fun parseUserProfile(json: JSONObject): UserProfileDto = UserProfileDto(
        id = json.getString("id"),
        email = json.getString("email"),
        role = json.optString("role", "user"),
        tier = json.optString("tier", "free"),
        createdAt = json.optString("created_at"),
    )

    private fun parseRegisterPending(json: JSONObject): RegisterPendingResponse = RegisterPendingResponse(
        message = json.optString("message"),
        email = json.optString("email"),
        requiresVerification = json.optBoolean("requires_verification", true),
        expiresInSeconds = json.optInt("expires_in_seconds"),
        resendAfterSeconds = json.optInt("resend_after_seconds"),
    )

    private fun parseRemoteNote(json: JSONObject): RemoteNoteDto {
        val purgedAt = json.optString("purged_at").takeIf { it.isNotBlank() }
        val isPurged = json.optBoolean("is_purged", false) || purgedAt != null
        return RemoteNoteDto(
            id = json.getString("id"),
            clientUpdatedAt = json.optLong("client_updated_at", 0L),
            version = json.optLong("version", 0L),
            isDeleted = json.optBoolean("is_deleted", false),
            isPurged = isPurged,
            purgedAt = purgedAt,
            encryptedPayload = json.optString("encrypted_payload"),
            nonce = json.optString("nonce"),
            serverUpdatedAt = json.optString("server_updated_at"),
        )
    }

    companion object {
        const val API_PREFIX = "/api/v1"
        const val CLIENT_VERSION = "android-1.0.0"

        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private val OCTET_STREAM_MEDIA_TYPE = "application/octet-stream".toMediaType()

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request().newBuilder()
                    .header("X-Client-Version", CLIENT_VERSION)
                    .build()
                chain.proceed(req)
            }
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .build()
    }
}

