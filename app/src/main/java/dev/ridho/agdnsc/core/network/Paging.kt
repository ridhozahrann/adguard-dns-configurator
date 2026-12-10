package dev.ridho.agdnsc.core.network

/**
 * Menggabungkan semua halaman list API.
 *
 * `request` menerima cursor (null untuk halaman pertama) dan harus mengembalikan
 * item halaman tersebut beserta cursor berikutnya.
 */
suspend fun <T> collectAllPages(
    request: suspend (cursor: String?) -> ApiResult<Pair<List<T>, String?>>
): ApiResult<List<T>> {
    val all = mutableListOf<T>()
    var cursor: String? = null
    var guard = 0

    while (true) {
        when (val result = request(cursor)) {
            is ApiResult.Success -> {
                val (items, next) = result.data
                all += items
                if (next.isNullOrBlank() || next == cursor) break
                cursor = next
            }
            is ApiResult.Failure -> return ApiResult.Failure(result.error)
        }

        guard++
        if (guard >= MAX_PAGES) break
    }

    return ApiResult.Success(all)
}

private const val MAX_PAGES = 100
