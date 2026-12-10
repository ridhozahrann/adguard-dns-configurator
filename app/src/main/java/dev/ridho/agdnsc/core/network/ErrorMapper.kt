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
        ApiError.Unauthorized -> "The API key is invalid or revoked. Please sign in again."
        is ApiError.Network -> "Cannot reach AdGuard DNS. Check your network."
        is ApiError.Parse -> "The API response cannot be read. Try again later."
        is ApiError.Http -> when (error.code) {
            "INSUFFICIENT_LICENSE_TYPE" -> "This feature needs a paid plan."
            "RESOURCE_REACHED_LIMIT" -> "Your account quota is full. Remove a resource first."
            "FIELD_REACHED_LIMIT" -> "The limit for this field is reached."
            "TOO_MANY_REQUESTS" -> "Too many requests. Try again in a moment."
            "ACCESS_FORBIDDEN" -> "This account is read-only."
            "FIELD_REQUIRED" -> error.fields.firstOrNull()?.message ?: "A required field is empty."
            "FIELD_WRONG_VALUE" -> error.fields.firstOrNull()?.message ?: "The value is not valid."
            else -> error.message ?: "Request failed (HTTP ${error.status})."
        }
    }
}
