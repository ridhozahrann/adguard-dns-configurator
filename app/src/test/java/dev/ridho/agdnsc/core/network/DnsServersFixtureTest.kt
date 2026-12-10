package dev.ridho.agdnsc.core.network

import dev.ridho.agdnsc.TestJson
import dev.ridho.agdnsc.data.dto.DnsServerDto
import dev.ridho.agdnsc.data.dto.PagedDto
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class DnsServersFixtureTest {

    private val json = TestJson.instance

    @Test
    fun `halaman server digabung urut memakai cursor`() = runTest {
        val page1 = json.decodeFromString(
            PagedDto.serializer(DnsServerDto.serializer()),
            TestJson.fixture("dns_servers_v2_page1.json")
        )
        val page2 = json.decodeFromString(
            PagedDto.serializer(DnsServerDto.serializer()),
            TestJson.fixture("dns_servers_v2_page2.json")
        )

        assertEquals("cursor-page-2", page1.navigation?.next?.pageCursor)
        assertEquals(null, page2.navigation?.next)

        val result = collectAllPages { cursor ->
            when (cursor) {
                null -> ApiResult.Success(
                    page1.items to page1.navigation?.next?.pageCursor
                )
                "cursor-page-2" -> ApiResult.Success(
                    page2.items to page2.navigation?.next?.pageCursor
                )
                else -> error("cursor salah: $cursor")
            }
        }

        val servers = (result as ApiResult.Success).data
        assertEquals(listOf("srv-1", "srv-2", "srv-3"), servers.map { it.id })
        assertEquals(listOf("Home", "Office", "Travel"), servers.map { it.name })
    }
}
