package dev.ridho.agdnsc.core.network

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PagingTest {

    @Test
    fun `dua halaman digabung urut dan cursor dipakai benar`() = runTest {
        val seenCursors = mutableListOf<String?>()

        val result = collectAllPages { cursor ->
            seenCursors += cursor
            when (cursor) {
                null -> ApiResult.Success(listOf("a", "b") to "cursor-2")
                "cursor-2" -> ApiResult.Success(listOf("c") to null)
                else -> error("Cursor tidak dikenal: $cursor")
            }
        }

        assertEquals(listOf("a", "b", "c"), (result as ApiResult.Success).data)
        assertEquals(listOf(null, "cursor-2"), seenCursors)
    }

    @Test
    fun `cursor kosong menghentikan loop`() = runTest {
        var calls = 0
        val result = collectAllPages { _ ->
            calls++
            ApiResult.Success(listOf("only") to "")
        }

        assertEquals(1, calls)
        assertEquals(listOf("only"), (result as ApiResult.Success).data)
    }

    @Test
    fun `kegagalan halaman diteruskan tanpa partial result`() = runTest {
        val result = collectAllPages<String> { cursor ->
            if (cursor == null) {
                ApiResult.Success(listOf("a") to "next")
            } else {
                ApiResult.Failure(ApiError.Network(java.io.IOException("offline")))
            }
        }

        assertTrue(result is ApiResult.Failure)
    }

    @Test
    fun `cursor berulang tidak membuat loop tak berujung`() = runTest {
        var calls = 0
        val result = collectAllPages { _ ->
            calls++
            ApiResult.Success(listOf("x") to "same-cursor")
        }

        assertEquals(2, calls) // halaman pertama + satu kali cursor sama, lalu berhenti
        assertEquals(listOf("x", "x"), (result as ApiResult.Success).data)
    }
}
