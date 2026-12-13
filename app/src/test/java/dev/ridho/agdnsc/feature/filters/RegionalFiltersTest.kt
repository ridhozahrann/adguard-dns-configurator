package dev.ridho.agdnsc.feature.filters

import dev.ridho.agdnsc.domain.model.FilterList
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RegionalFiltersTest {

    private val catalog = listOf(
        FilterList(id = "1", name = "AdGuard DNS filter", categories = listOf("GENERAL")),
        FilterList(id = "22", name = "IDN: ABPindo", categories = listOf("REGIONAL")),
        FilterList(id = "7", name = "JPN: AdGuard Japanese filter", categories = listOf("REGIONAL"))
    )

    @Test
    fun `suggest returns matching regional filters for country code`() {
        val idn = RegionalFilters.suggest(catalog, "ID")
        assertEquals(listOf("22"), idn.map { it.id })

        val jpn = RegionalFilters.suggest(catalog, "jp")
        assertEquals(listOf("7"), jpn.map { it.id })

        assertTrue(RegionalFilters.suggest(catalog, "ZZ").isEmpty())
    }
}
