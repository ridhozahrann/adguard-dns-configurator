package dev.ridho.agdnsc.feature.querylog

import dev.ridho.agdnsc.data.dto.FilteringInfoDto
import dev.ridho.agdnsc.data.dto.QueryLogItemDto
import dev.ridho.agdnsc.data.mapper.Mappers
import dev.ridho.agdnsc.domain.model.QueryLogEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class QueryLogInspectorTest {

    @Test
    fun `mapper forwards full filtering info and dns metadata`() {
        val dto = QueryLogItemDto(
            domain = "ads.example.org",
            deviceId = "dev1",
            timeMillis = 2000L,
            categoryType = "ADS",
            companyId = "example_inc",
            responseCountry = "US",
            requestType = "TypeA",
            dnsProtoType = "DOH",
            dnssec = true,
            network = "Telkom",
            asn = 7713,
            filteringInfo = FilteringInfoDto(
                filteringStatus = "REQUEST_BLOCKED",
                filteringType = "FILTERS",
                filterId = "48",
                blockedServiceId = null,
                categoryId = "ads",
                filterRule = "||ads.example.org^"
            )
        )

        val entry = Mappers.toDomain(dto)
        assertTrue(entry.blocked)
        assertEquals("||ads.example.org^", entry.filterRule)
        assertEquals("DOH", entry.dnsProto)
        assertTrue(entry.dnssec)
        assertEquals("Telkom", entry.network)
        assertEquals(7713, entry.asn)
        assertEquals("48", entry.filterId)
    }

    @Test
    fun `summary and recentlyBlocked aggregate loaded entries cleanly`() {
        val entries = listOf(
            entry("a.example.com", blocked = true, time = 100),
            entry("a.example.com", blocked = true, time = 300),
            entry("b.example.com", blocked = true, time = 200),
            entry("ok.example.com", blocked = false, time = 400)
        )
        val state = QueryLogUiState(loading = false, entries = entries)

        assertEquals(4, state.summary.total)
        assertEquals(3, state.summary.blocked)
        assertEquals(1, state.summary.allowed)
        assertEquals(75, state.summary.blockedPercent)
        assertEquals("a.example.com" to 2, state.summary.topBlocked.first())
        assertEquals(listOf("a.example.com", "b.example.com"), state.recentlyBlocked.map { it.domain })
    }

    private fun entry(domain: String, blocked: Boolean, time: Long) = QueryLogEntry(
        domain = domain,
        deviceId = null,
        timeMillis = time,
        blocked = blocked,
        status = if (blocked) "REQUEST_BLOCKED" else "REQUEST_ALLOWED",
        source = "FILTERS",
        filterId = "1",
        category = null,
        company = null,
        country = null,
        requestType = "A"
    )
}
