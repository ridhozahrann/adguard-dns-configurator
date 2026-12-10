package dev.ridho.agdnsc.data.mapper

import dev.ridho.agdnsc.domain.model.BlockedService
import dev.ridho.agdnsc.domain.model.FilterItem
import dev.ridho.agdnsc.domain.model.ScheduleDay
import dev.ridho.agdnsc.domain.model.SchedulePeriod
import dev.ridho.agdnsc.domain.model.ScheduleTime
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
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

    @Test
    fun `blocked services patch keeps all entries`() {
        val patch = DnsSettingsPatch().blockedServices(
            listOf(BlockedService("youtube", true), BlockedService("9gag", false))
        )

        val array = patch.build()["parental_control_settings"]!!
            .jsonObject["blocked_services"]!!
            .jsonArray

        assertEquals(2, array.size)
        assertEquals("youtube", array[0].jsonObject["id"]!!.jsonPrimitive.content)
        assertTrue(array[0].jsonObject["enabled"]!!.jsonPrimitive.boolean)
        assertFalse(array[1].jsonObject["enabled"]!!.jsonPrimitive.boolean)
    }

    @Test
    fun `schedule patch sends every day of the week`() {
        val patch = DnsSettingsPatch().screenTimeSchedule(
            listOf(
                ScheduleDay(
                    "MONDAY",
                    listOf(SchedulePeriod(ScheduleTime(8, 0), ScheduleTime(20, 30)))
                ),
                ScheduleDay("TUESDAY", emptyList())
            )
        )

        val days = patch.build()["parental_control_settings"]!!
            .jsonObject["screen_time_schedule"]!!
            .jsonObject["daily_schedule"]!!
            .jsonArray

        assertEquals(2, days.size)
        assertEquals("MONDAY", days[0].jsonObject["day_of_week"]!!.jsonPrimitive.content)
        val period = days[0].jsonObject["periods"]!!.jsonArray.single().jsonObject
        assertEquals(8, period["start"]!!.jsonObject["hours"]!!.jsonPrimitive.int)
        assertEquals(30, period["end"]!!.jsonObject["minutes"]!!.jsonPrimitive.int)
        assertEquals(0, days[1].jsonObject["periods"]!!.jsonArray.size)
    }
}
