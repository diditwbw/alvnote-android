package com.alvnote.core.crypto

/** Bungkus/buka DEK dengan Master KEK atau Recovery KEK. Samakan AAD dengan spesifikasi v2.x. */
object KeyWrap {
    fun buildAad(
        userId: String,
        vaultVersion: Int = 1,
        kdfType: String = "argon2id",
        iterations: Int = KdfParams.V2.iterations,
    ): ByteArray {
        val cleanId = userId.trim().lowercase().replace("\"", "\\\"")
        val cleanKdf = kdfType.replace("\"", "\\\"")
        return """{"u":"$cleanId","v":$vaultVersion,"k":"$cleanKdf","i":$iterations}"""
            .toByteArray(Charsets.UTF_8)
    }

    fun wrapDek(kek: ByteArray, dek: ByteArray, aad: ByteArray = ByteArray(0)): Sealed {
        require(kek.size == AesGcm.KEY_SIZE) { "KEK harus 32 byte" }
        require(dek.size == AesGcm.KEY_SIZE) { "DEK harus 32 byte" }
        return AesGcm.seal(key = kek, aad = aad, plaintext = dek)
    }

    /** Gagal otentikasi = password salah atau data rusak. */
    fun unwrapDek(
        kek: ByteArray,
        nonce: ByteArray,
        wrapped: ByteArray,
        aad: ByteArray = ByteArray(0),
    ): ByteArray {
        require(kek.size == AesGcm.KEY_SIZE) { "KEK harus 32 byte" }
        val dek = AesGcm.open(key = kek, nonce = nonce, aad = aad, ciphertextWithTag = wrapped)
        require(dek.size == AesGcm.KEY_SIZE) { "DEK hasil unwrap tidak valid" }
        return dek
    }
}
