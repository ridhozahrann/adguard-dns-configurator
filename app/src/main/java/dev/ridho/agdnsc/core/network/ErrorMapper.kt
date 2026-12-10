package dev.ridho.agdnsc.core.network

import java.io.IOException

object ErrorMapper {

    fun isUnauthorized(error: ApiError): Boolean =
        error is ApiError.Unauthorized || (error is ApiError.Http && error.status == 401)

    fun isPlanError(error: ApiError): Boolean =
        error is ApiError.Http && error.code == "INSUFFICIENT_LICENSE_TYPE"

    fun isLimitError(error: ApiError): Boolean =
        error is ApiError.Http && (error.code == "RESOURCE_REACHED_LIMIT" || error.code == "FIELD_REACHED_LIMIT")

    fun isRateLimited(error: ApiError): Boolean =
        error is ApiError.Http && (error.status == 429 || error.code == "TOO_MANY_REQUESTS")

    fun isOffline(error: ApiError): Boolean = error is ApiError.Network

    fun userMessage(error: ApiError): String = when (error) {
        ApiError.Unauthorized -> "API key tidak valid atau sudah dicabut. Silakan masuk ulang."
        is ApiError.Network -> "Tidak ada koneksi ke AdGuard DNS. Periksa jaringan kamu."
        is ApiError.Parse -> "Respons API tidak dapat dibaca. Coba lagi nanti."
        is ApiError.Http -> when (error.code) {
            "INSUFFICIENT_LICENSE_TYPE" -> "Fitur ini membutuhkan paket berbayar."
            "RESOURCE_REACHED_LIMIT" -> "Kuota akun sudah penuh. Hapus salah satu resource dulu."
            "FIELD_REACHED_LIMIT" -> "Batas jumlah aturan tercapai."
            "TOO_MANY_REQUESTS" -> "Terlalu banyak permintaan. Coba lagi beberapa saat."
            "ACCESS_FORBIDDEN" -> "Akun ini hanya bisa dilihat (read-only)."
            "FIELD_REQUIRED" -> error.fields.firstOrNull()?.message ?: "Ada kolom yang wajib diisi."
            "FIELD_WRONG_VALUE" -> error.fields.firstOrNull()?.message ?: "Nilai tidak valid."
            else -> error.message ?: "Permintaan gagal (HTTP ${error.status})."
        }
    }
}
