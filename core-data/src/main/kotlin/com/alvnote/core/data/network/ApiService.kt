package com.alvnote.core.data.network

data class PreLoginResponse(
    val salt: String,
    val kdfType: String,
    val kdfIterations: Int,
    val kdfMemory: Int? = null,
    val kdfParallel: Int? = null,
)

data class UserProfileDto(
    val id: String,
    val email: String,
    val role: String,
    val tier: String,
    val createdAt: String,
)

data class AuthResponse(
    val token: String,
    val refreshToken: String? = null,
    val vaultWrappedKey: String? = null,
    val vaultNonce: String? = null,
    val expiresAt: String,
    val user: UserProfileDto,
)

data class RegisterPendingResponse(
    val message: String,
    val email: String,
    val requiresVerification: Boolean,
    val expiresInSeconds: Int,
    val resendAfterSeconds: Int,
)

data class RemoteNoteDto(
    val id: String,
    val clientUpdatedAt: Long,
    val version: Long,
    val isDeleted: Boolean,
    val isPurged: Boolean = false,
    val purgedAt: String? = null,
    val encryptedPayload: String,
    val nonce: String,
    val serverUpdatedAt: String,
)

data class SyncPullResponse(
    val notes: List<RemoteNoteDto>,
    val latestVersion: Long,
    val hasMore: Boolean,
    val tombstoneFloorVersion: Long = 0L,
)

data class SyncPushNoteItem(
    val id: String,
    val baseVersion: Long,
    val clientUpdatedAt: Long,
    val isDeleted: Boolean,
    val encryptedPayload: String,
    val nonce: String,
)

data class SyncPushResult(
    val id: String,
    val status: String,
    val version: Long,
    val serverNote: RemoteNoteDto? = null,
)

data class SyncPushResponse(
    val latestVersion: Long,
    val results: List<SyncPushResult>,
)

data class PlanInfoDto(
    val tier: String,
    val tierExpiresAt: String? = null,
    val activeNotesCount: Int = 0,
    val maxNotes: Int = -1,
    val storageUsedBytes: Long = 0L,
    val maxStorageBytes: Long = 0L,
    val maxAttachmentBytes: Long = 0L,
    val maxNotePayloadBytes: Long = 0L,
    val maxNotebooks: Int = 5,
    val appLockEnabled: Boolean = true,
    val canCreateNote: Boolean = true,
)

class ApiException(
    val statusCode: Int,
    override val message: String,
    val retryAfterSeconds: Int? = null,
    val remainingAttempts: Int? = null,
    val errorCode: String? = null,
    val floorVersion: Long? = null,
    val latestVersion: Long? = null,
) : Exception(message)

data class PaymentGatewayDto(
    val id: String,
    val name: String,
    val enabled: Boolean,
    val sortOrder: Int = 0,
    val statusLabel: String = "",
    val description: String = "",
    val bankName: String = "",
    val accountNumber: String = "",
    val accountHolder: String = "",
    val instruction: String = "",
)

data class BillingGatewaysResponse(
    val gateways: List<PaymentGatewayDto> = emptyList(),
    val adminTelegramUrl: String = "https://t.me/alvnote_admin",
    val adminWhatsappNumber: String = "6281234567890",
    val ppnEnabled: Boolean = false,
    val ppnRatePercent: Double = 11.0,
)

data class UpgradePlanResponseDto(
    val message: String,
    val transactionId: String,
    val invoiceNumber: String = "",
    val status: String = "pending",
    val amountIdr: Long = 0L,
    val uniqueCode: Int = 0,
    val paymentMethod: String = "qris_static",
    val instruction: String = "",
    val bankName: String = "",
    val accountNumber: String = "",
    val accountHolder: String = "",
)

data class BillingTransactionDto(
    val id: String,
    val invoiceNumber: String = "",
    val planId: String,
    val amountIdr: Long,
    val billingCycle: String,
    val paymentMethod: String,
    val status: String,
    val proofBlobId: String = "",
    val rejectReason: String = "",
    val createdAt: String = "",
    val bankName: String = "",
    val accountNumber: String = "",
    val accountHolder: String = "",
)

/** Klien REST ke server Go (pre-login, register/OTP, login, refresh, me). */
interface ApiService {
    suspend fun preLogin(email: String): PreLoginResponse

    suspend fun login(email: String, authKeyHex: String): AuthResponse

    suspend fun register(
        email: String,
        authKeyHex: String,
        saltBase64: String,
        vaultWrappedKey: String? = null,
        vaultNonce: String? = null,
    ): RegisterPendingResponse

    suspend fun verifyRegisterOtp(email: String, otp: String): AuthResponse

    suspend fun resendRegisterOtp(email: String): RegisterPendingResponse

    suspend fun refresh(refreshToken: String): AuthResponse

    suspend fun me(accessToken: String): UserProfileDto

    suspend fun pullNotes(accessToken: String, sinceVersion: Long): SyncPullResponse

    suspend fun pushNotes(accessToken: String, notes: List<SyncPushNoteItem>): SyncPushResponse

    suspend fun downloadAttachment(accessToken: String, blobId: String): ByteArray

    suspend fun uploadAttachment(
        accessToken: String,
        noteId: String,
        blobId: String,
        ciphertext: ByteArray,
    )

    suspend fun getBillingPlan(accessToken: String): PlanInfoDto

    suspend fun getBillingGateways(): BillingGatewaysResponse =
        throw UnsupportedOperationException("getBillingGateways not implemented")

    suspend fun getBillingQrisBytes(): ByteArray? = null

    suspend fun upgradeBillingPlan(
        accessToken: String,
        plan: String,
        billingCycle: String,
        paymentMethod: String,
    ): UpgradePlanResponseDto = throw UnsupportedOperationException("upgradeBillingPlan not implemented")

    suspend fun getBillingTransactions(accessToken: String): List<BillingTransactionDto> = emptyList()

    suspend fun uploadBillingProof(
        accessToken: String,
        txId: String,
        fileName: String,
        mimeType: String,
        bytes: ByteArray,
    ): BillingTransactionDto = throw UnsupportedOperationException("uploadBillingProof not implemented")

    suspend fun deleteNotePermanently(accessToken: String, noteId: String)
}
