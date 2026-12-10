package dev.ridho.agdnsc.data.mapper

import dev.ridho.agdnsc.TestJson
import dev.ridho.agdnsc.domain.model.BlockingMode
import dev.ridho.agdnsc.domain.model.FilterItem
import dev.ridho.agdnsc.domain.model.FilterListsSettings
import dev.ridho.agdnsc.data.dto.DnsServerSettingsDto
import dev.ridho.agdnsc.data.dto.FilterListsSettingsDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FilterListMergeTest {

    private val json = TestJson.instance

    @Test
    fun `mengubah satu filter tidak menghapus filter lain`() {
        val original = FilterListsSettings(
            enabled = true,
            filters = listOf(
                FilterItem("1", true),
                FilterItem("2", false),
                FilterItem("3", true)
            )
        )

        // Aksi UI: aktifkan filter "2", pertahankan sisanya.
        val toggled = original.copy(
            filters = original.filters.map {
                if (it.filterId == "2") it.copy(enabled = true) else it
            }
        )

        val dto = Mappers.toDto(toggled)
        val back = Mappers.toDomain(
            FilterListsSettingsDto(enabled = dto.enabled, filterList = dto.filterList)
        )

        assertEquals(3, back.filters.size)
        assertEquals(listOf("1", "2", "3"), back.filters.map { it.filterId })
        assertTrue(back.filters.first { it.filterId == "2" }.enabled)
        assertTrue(back.filters.first { it.filterId == "3" }.enabled)
    }

    @Test
    fun `field masa depan dan enum tak dikenal tidak membuat crash`() {
        val raw = TestJson.fixture("server_settings_future.json")
        val dto = json.decodeFromString(DnsServerSettingsDto.serializer(), raw)
        val domain = Mappers.toDomain(dto)

        assertTrue(domain.protectionEnabled)
        assertTrue(domain.filterLists.enabled)
        assertEquals(2, domain.filterLists.filters.size)

        // Enum baru "SOMETHING_NEW" -> UNKNOWN, bukan exception.
        assertEquals(BlockingMode.UNKNOWN, domain.blockingMode.mode)
        assertNull(domain.blockingMode.mode.apiValue)
    }
}
