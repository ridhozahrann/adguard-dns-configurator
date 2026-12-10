package dev.ridho.agdnsc.data.mapper

import dev.ridho.agdnsc.domain.model.FilterItem
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DnsSettingsPatchTest {

    @Test
    fun `filter list patch sends every item`() {
        val patch = DnsSettingsPatch().filterList(
            listOf(FilterItem("adguard_dns_filter", true), FilterItem("custom_list", false))
        )

        val array = patch.build()["filter_lists_settings"]!!
            .jsonObject["filter_list"]!!
            .jsonArray

        assertEquals(2, array.size)
        assertEquals("adguard_dns_filter", array[0].jsonObject["filter_id"]!!.jsonPrimitive.content)
        assertTrue(array[0].jsonObject["enabled"]!!.jsonPrimitive.boolean)
        assertFalse(array[1].jsonObject["enabled"]!!.jsonPrimitive.boolean)
    }

    @Test
    fun `filter list patch keeps other nested fields`() {
        val patch = DnsSettingsPatch()
            .nestedBoolean("filter_lists_settings", "enabled", true)
            .filterList(listOf(FilterItem("adguard_dns_filter", true)))

        val settings = patch.build()["filter_lists_settings"]!!.jsonObject

        assertTrue(settings["enabled"]!!.jsonPrimitive.boolean)
        assertEquals(1, settings["filter_list"]!!.jsonArray.size)
    }

    @Test
    fun `user rules patch replaces the array`() {
        val patch = DnsSettingsPatch()
            .nestedStrings("user_rules_settings", "rules", listOf("||a.example^", "@@||b.example^"))

        val rules = patch.build()["user_rules_settings"]!!
            .jsonObject["rules"]!!
            .jsonArray

        assertEquals(2, rules.size)
        assertEquals("||a.example^", rules[0].jsonPrimitive.content)
    }
}
