package dev.ridho.agdnsc.data.mapper

import dev.ridho.agdnsc.domain.model.FilterItem
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject

/**
 * Membangun body PUT parsial.
 *
 * - Field top-level hanya dikirim jika berubah.
 * - Untuk object nested, hanya subfield yang berubah yang dikirim. Verifikasi API
 *   (TECHSPEC §18) menunjukkan update nested bersifat merge, bukan replace, sehingga
 *   field lain di dalam object yang sama tetap aman.
 */
class DnsSettingsPatch {

    private val fields = linkedMapOf<String, JsonElement>()

    fun isEmpty(): Boolean = fields.isEmpty()

    fun build(): JsonObject = JsonObject(fields)

    fun fieldNames(): Set<String> = fields.keys

    fun boolean(apiField: String, value: Boolean): DnsSettingsPatch = apply {
        fields[apiField] = JsonPrimitive(value)
    }

    fun int(apiField: String, value: Int): DnsSettingsPatch = apply {
        fields[apiField] = JsonPrimitive(value)
    }

    fun protectionEnabled(value: Boolean) = boolean("protection_enabled", value)
    fun blockTtlSeconds(value: Int) = int("block_ttl_seconds", value)
    fun ipLogEnabled(value: Boolean) = boolean("ip_log_enabled", value)
    fun blockChromePrefetch(value: Boolean) = boolean("block_chrome_prefetch", value)
    fun blockFirefoxCanary(value: Boolean) = boolean("block_firefox_canary", value)
    fun blockPrivateRelay(value: Boolean) = boolean("block_private_relay", value)
    fun autoConnectDevices(value: Boolean) = boolean("auto_connect_devices_enabled", value)

    /**
     * Menambahkan satu field ke object nested. Beberapa pemanggilan untuk object yang
     * sama akan digabung, sehingga PUT tetap minimal.
     */
    fun nestedBoolean(apiField: String, key: String, value: Boolean): DnsSettingsPatch = apply {
        mergeNested(apiField, key, JsonPrimitive(value))
    }

    fun nestedInt(apiField: String, key: String, value: Int): DnsSettingsPatch = apply {
        mergeNested(apiField, key, JsonPrimitive(value))
    }

    fun nestedString(apiField: String, key: String, value: String): DnsSettingsPatch = apply {
        mergeNested(apiField, key, JsonPrimitive(value))
    }

    /**
     * Mengganti seluruh array `filter_lists_settings.filter_list`. API memakai replace
     * untuk array, jadi semua item yang ingin tetap aktif harus ikut dikirim.
     */
    fun filterList(items: List<FilterItem>): DnsSettingsPatch = apply {
        val array = JsonArray(
            items.map { item ->
                buildJsonObject {
                    put("filter_id", JsonPrimitive(item.filterId))
                    put("enabled", JsonPrimitive(item.enabled))
                }
            }
        )
        mergeNested("filter_lists_settings", "filter_list", array)
    }

    /** Mengganti array string, mis. `user_rules_settings.rules`. */
    fun nestedStrings(apiField: String, key: String, values: List<String>): DnsSettingsPatch = apply {
        mergeNested(apiField, key, JsonArray(values.map { JsonPrimitive(it) }))
    }

    private fun mergeNested(apiField: String, key: String, value: JsonElement) {
        val existing = fields[apiField] as? JsonObject ?: JsonObject(emptyMap())
        fields[apiField] = JsonObject(existing + (key to value))
    }
}
