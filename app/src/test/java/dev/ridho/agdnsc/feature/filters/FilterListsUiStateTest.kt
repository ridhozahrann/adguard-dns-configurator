package dev.ridho.agdnsc.feature.filters

import dev.ridho.agdnsc.data.dto.CustomFilterListDto
import dev.ridho.agdnsc.data.dto.CustomFilterListSourceDto
import dev.ridho.agdnsc.data.dto.FilterListV2Dto
import dev.ridho.agdnsc.data.mapper.Mappers
import dev.ridho.agdnsc.domain.model.FilterList
import dev.ridho.agdnsc.domain.model.FilterListType
import dev.ridho.agdnsc.domain.model.LicenseType
import org.junit.Assert.assertEquals
import org.junit.Test

class FilterListsUiStateTest {

    @Test
    fun typeFilterSeparatesCustomAndBuiltinFilters_andSumsActiveRules() {
        val filters = listOf(
            FilterList(id = "1", name = "AdGuard DNS", type = FilterListType.INTERNAL, rulesCount = 50_000),
            FilterList(id = "c1", name = "My Custom List", type = FilterListType.CUSTOM, rulesCount = 80_000)
        )
        val base = FilterListsUiState(
            loading = false,
            allFilters = filters,
            enabledIds = setOf("1", "c1"),
            licenseType = LicenseType.STARTER
        )

        assertEquals(1, base.customCount)
        assertEquals(130_000, base.activeRulesCount)
        assertEquals(100_000, base.tierRuleThreshold)
        assertEquals(listOf("c1"), base.copy(typeFilter = FilterTypeTab.CUSTOM).visibleFilters.map { it.id })
        assertEquals(listOf("1"), base.copy(typeFilter = FilterTypeTab.INTERNAL).visibleFilters.map { it.id })
    }

    @Test
    fun mapperExtractsCustomSourceAndSyncStatus() {
        val dto = FilterListV2Dto(
            filterId = "c1",
            name = "Custom HaGeZi",
            type = "CUSTOM",
            rulesCount = 1234,
            custom = CustomFilterListDto(
                availabilityStatus = "AVAILABLE",
                syncStatus = "SYNCED",
                source = CustomFilterListSourceDto(sourceUrl = "https://example.com/list.txt")
            )
        )
        val domain = Mappers.toDomain(dto)
        assertEquals(FilterListType.CUSTOM, domain.type)
        assertEquals("https://example.com/list.txt", domain.sourceUrl)
        assertEquals("SYNCED", domain.syncStatus)
        assertEquals("AVAILABLE", domain.availabilityStatus)
    }
}
