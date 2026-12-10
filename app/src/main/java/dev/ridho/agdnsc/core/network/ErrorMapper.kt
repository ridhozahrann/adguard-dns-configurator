package dev.ridho.agdnsc.core.network

import android.content.Context
import dev.ridho.agdnsc.R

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

    fun userMessage(context: Context, error: ApiError): String = when (error) {
        ApiError.Unauthorized -> context.getString(R.string.err_unauthorized)
        is ApiError.Network -> context.getString(R.string.err_network)
        is ApiError.Parse -> context.getString(R.string.err_parse)
        is ApiError.Http -> when (error.code) {
            "INSUFFICIENT_LICENSE_TYPE" -> context.getString(R.string.err_license)
            "RESOURCE_REACHED_LIMIT" -> context.getString(R.string.err_resource_limit)
            "FIELD_REACHED_LIMIT" -> context.getString(R.string.err_field_limit)
            "TOO_MANY_REQUESTS" -> context.getString(R.string.err_rate_limited)
            "ACCESS_FORBIDDEN" -> context.getString(R.string.err_forbidden)
            "FIELD_REQUIRED" -> error.fields.firstOrNull()?.message
                ?: context.getString(R.string.err_field_required)
            "FIELD_WRONG_VALUE" -> error.fields.firstOrNull()?.message
                ?: context.getString(R.string.err_field_wrong)
            else -> error.message ?: context.getString(R.string.err_http, error.status)
        }
    }
}
