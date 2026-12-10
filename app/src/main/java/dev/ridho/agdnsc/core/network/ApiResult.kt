package dev.ridho.agdnsc.core.network

sealed interface ApiResult<out T> {
    data class Success<T>(val data: T) : ApiResult<T>
    data class Failure(val error: ApiError) : ApiResult<Nothing>
}

data class FieldIssue(val field: String?, val message: String?)

sealed interface ApiError {
    data class Http(
        val status: Int,
        val code: String?,
        val message: String?,
        val fields: List<FieldIssue> = emptyList(),
        val retryAfterSeconds: Long? = null
    ) : ApiError

    data class Network(val cause: java.io.IOException) : ApiError
    data class Parse(val cause: Throwable, val status: Int) : ApiError
    data object Unauthorized : ApiError
}

inline fun <T, R> ApiResult<T>.map(transform: (T) -> R): ApiResult<R> = when (this) {
    is ApiResult.Success -> ApiResult.Success(transform(data))
    is ApiResult.Failure -> this
}

inline fun <T> ApiResult<T>.onSuccess(block: (T) -> Unit): ApiResult<T> {
    if (this is ApiResult.Success) block(data)
    return this
}

inline fun <T> ApiResult<T>.onFailure(block: (ApiError) -> Unit): ApiResult<T> {
    if (this is ApiResult.Failure) block(error)
    return this
}

fun <T> ApiResult<T>.getOrNull(): T? = (this as? ApiResult.Success)?.data
