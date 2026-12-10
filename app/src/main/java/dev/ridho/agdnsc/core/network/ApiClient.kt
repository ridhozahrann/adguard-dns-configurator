package dev.ridho.agdnsc.core.network

import dev.ridho.agdnsc.data.dto.ErrorResponseDto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.serializer
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException

data class RawResponse(val status: Int, val body: String)

class ApiClient(
    private val http: OkHttpClient,
    val json: Json,
    private val baseUrl: String = BASE_URL
) {
    suspend fun get(
        path: String,
        query: Map<String, String> = emptyMap(),
        arrays: Map<String, List<String>> = emptyMap()
    ): ApiResult<RawResponse> = request("GET", path, query, arrays, null, retry = true)

    suspend fun put(path: String, body: JsonElement): ApiResult<RawResponse> =
        request("PUT", path, emptyMap(), emptyMap(), body, retry = false)

    suspend fun post(path: String, body: JsonElement? = null): ApiResult<RawResponse> =
        request("POST", path, emptyMap(), emptyMap(), body, retry = false)

    suspend fun delete(path: String, query: Map<String, String> = emptyMap()): ApiResult<RawResponse> =
        request("DELETE", path, query, emptyMap(), null, retry = false)

    // ---- Typed helpers -------------------------------------------------------

    suspend inline fun <reified T> getJson(
        path: String,
        query: Map<String, String> = emptyMap(),
        arrays: Map<String, List<String>> = emptyMap()
    ): ApiResult<T> = get(path, query, arrays).bodyAs()

    fun <T> decode(body: String, deserializer: DeserializationStrategy<T>): ApiResult<T> =
        try {
            ApiResult.Success(json.decodeFromString(deserializer, body))
        } catch (e: Exception) {
            ApiResult.Failure(ApiError.Parse(e, 200))
        }

    inline fun <reified T> decodeBody(body: String): ApiResult<T> =
        decode(body, serializer<T>())

    inline fun <reified T> ApiResult<RawResponse>.bodyAs(): ApiResult<T> = when (this) {
        is ApiResult.Success -> decodeBody<T>(data.body)
        is ApiResult.Failure -> this
    }

    // ---- Internals -----------------------------------------------------------

    private suspend fun request(
        method: String,
        path: String,
        query: Map<String, String>,
        arrays: Map<String, List<String>>,
        body: JsonElement?,
        retry: Boolean
    ): ApiResult<RawResponse> {
        var attempt = 0
        while (true) {
            val result = executeOnce(method, path, query, arrays, body)
            if (!retry) return result

            val error = (result as? ApiResult.Failure)?.error
            val waitSeconds: Long? = when (error) {
                is ApiError.Network -> 1L shl attempt
                is ApiError.Http -> when {
                    error.status == 429 -> error.retryAfterSeconds ?: (2L shl attempt)
                    error.status >= 500 -> 1L shl attempt
                    else -> null
                }
                else -> null
            }

            if (waitSeconds == null || attempt >= MAX_RETRIES) return result
            delay(waitSeconds.coerceIn(1, 15) * 1000)
            attempt++
        }
    }

    private suspend fun executeOnce(
        method: String,
        path: String,
        query: Map<String, String>,
        arrays: Map<String, List<String>>,
        body: JsonElement?
    ): ApiResult<RawResponse> = withContext(Dispatchers.IO) {
        val url = buildUrl(path, query, arrays)
            ?: return@withContext ApiResult.Failure(
                ApiError.Parse(IllegalArgumentException("URL tidak valid: $path"), 0)
            )

        val requestBody = body?.toString()?.toRequestBody(JSON_MEDIA_TYPE)
        val request = Request.Builder()
            .url(url)
            .method(method, requestBody)
            .apply { if (body != null) header("Content-Type", "application/json") }
            .build()

        try {
            http.newCall(request).execute().use { response ->
                val text = response.body?.string().orEmpty()
                when {
                    response.code == 401 -> ApiResult.Failure(ApiError.Unauthorized)
                    response.code in 200..299 -> ApiResult.Success(RawResponse(response.code, text))
                    else -> ApiResult.Failure(
                        parseError(response.code, text, response.header("Retry-After"))
                    )
                }
            }
        } catch (e: IOException) {
            ApiResult.Failure(ApiError.Network(e))
        }
    }

    private fun buildUrl(
        path: String,
        query: Map<String, String>,
        arrays: Map<String, List<String>>
    ): HttpUrl? {
        val clean = path.trimStart('/')
        return baseUrl.toHttpUrlOrNull()
            ?.newBuilder()
            ?.addPathSegments(clean)
            ?.apply {
                query.forEach { (key, value) -> addQueryParameter(key, value) }
                arrays.forEach { (key, values) ->
                    values.forEach { value -> addQueryParameter(key, value) }
                }
            }
            ?.build()
    }

    private fun parseError(status: Int, body: String, retryAfter: String?): ApiError.Http {
        val dto = runCatching {
            json.decodeFromString(ErrorResponseDto.serializer(), body)
        }.getOrNull()

        val retryAfterSeconds = retryAfter?.trim()?.toLongOrNull()

        return ApiError.Http(
            status = status,
            code = dto?.errorCode,
            message = dto?.message,
            fields = dto?.fields.orEmpty().map { FieldIssue(it.field, it.msg) },
            retryAfterSeconds = retryAfterSeconds
        )
    }

    companion object {
        const val BASE_URL = "https://api.adguard-dns.io/oapi/"
        private const val MAX_RETRIES = 2
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}
