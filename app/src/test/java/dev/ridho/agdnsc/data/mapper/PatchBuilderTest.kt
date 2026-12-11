package dev.ridho.agdnsc.data.mapper

import dev.ridho.agdnsc.domain.model.BlockedCategory
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class PatchBuilderTest {

    @Test
    fun `toggle satu boolean hanya menghasilkan satu key`() {
        val patch = DnsSettingsPatch().protectionEnabled(false).build()

        assertEquals(setOf("protection_enabled"), patch.keys)
        assertFalse(patch.getValue("protection_enabled").jsonPrimitive.boolean)
    }

    @Test
    fun `beberapa field top-level tetap terpisah`() {
        val patch = DnsSettingsPatch()
            .protectionEnabled(true)
            .blockTtlSeconds(30)
            .ipLogEnabled(false)
            .build()

        assertEquals(
            setOf("protection_enabled", "block_ttl_seconds", "ip_log_enabled"),
            patch.keys
        )
        assertEquals(JsonPrimitive(30), patch.getValue("block_ttl_seconds"))
    }

    @Test
    fun `nested safebrowsing hanya mengirim field yang berubah`() {
        val patch = DnsSettingsPatch()
            .nestedBoolean("safebrowsing_settings", "enabled", true)
            .build()

        val nested = patch.getValue("safebrowsing_settings").jsonObject
        assertEquals(setOf("enabled"), nested.keys)
        assertEquals(JsonPrimitive(true), nested.getValue("enabled"))
    }

    @Test
    fun `beberapa field nested digabung dalam satu object`() {
        val patch = DnsSettingsPatch()
            .nestedBoolean("safebrowsing_settings", "enabled", true)
            .nestedBoolean("safebrowsing_settings", "block_nrd", false)
            .build()

        val nested = patch.getValue("safebrowsing_settings").jsonObject
        assertEquals(setOf("enabled", "block_nrd"), nested.keys)
    }

    @Test
    fun `kategori parental dikirim sebagai array replace`() {
        val patch = DnsSettingsPatch()
            .blockedCategories(
                listOf(
                    BlockedCategory("adult", true),
                    BlockedCategory("gambling", false)
                )
            )
            .build()

        val nested = patch.getValue("parental_control_settings").jsonObject
        val categories = nested.getValue("blocked_filtering_categories") as JsonArray
        assertEquals(2, categories.size)
        assertEquals(
            JsonPrimitive("adult"),
            categories[0].jsonObject.getValue("id")
        )
        assertEquals(JsonPrimitive(true), categories[0].jsonObject.getValue("enabled"))
    }

    @Test
    fun `blocking mode hanya mengirim string mode`() {
        val patch = DnsSettingsPatch()
            .nestedString("blocking_mode_settings", "blocking_mode", "CUSTOM_IP")
            .build()

        val nested = patch.getValue("blocking_mode_settings").jsonObject
        assertEquals(setOf("blocking_mode"), nested.keys)
        assertEquals(JsonPrimitive("CUSTOM_IP"), nested.getValue("blocking_mode"))
    }
}
