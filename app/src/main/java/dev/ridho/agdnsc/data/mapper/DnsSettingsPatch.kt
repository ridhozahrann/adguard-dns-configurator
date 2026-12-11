package dev.ridho.agdnsc.data.mapper

import dev.ridho.agdnsc.domain.model.BlockedCategory
import dev.ridho.agdnsc.domain.model.BlockedService
import dev.ridho.agdnsc.domain.model.FilterItem
import dev.ridho.agdnsc.domain.model.ScheduleDay
import dev.ridho.agdnsc.domain.model.ScheduleTime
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

    /**
     * Mengganti daftar kategori parental. Array bersifat replace, jadi pemanggil harus
     * mengirim seluruh kategori yang ingin tetap aktif.
     */
    fun blockedCategories(items: List<BlockedCategory>): DnsSettingsPatch = apply {
        val array = JsonArray(
            items.map { item ->
                buildJsonObject {
                    put("id", JsonPrimitive(item.id))
                    put("enabled", JsonPrimitive(item.enabled))
                }
            }
        )
        mergeNested("parental_control_settings", "blocked_filtering_categories", array)
    }

    /** Mengganti daftar layanan yang diblokir parental control. */
    fun blockedServices(items: List<BlockedService>): DnsSettingsPatch = apply {
        val array = JsonArray(
            items.map { item ->
                buildJsonObject {
                    put("id", JsonPrimitive(item.id))
                    put("enabled", JsonPrimitive(item.enabled))
                }
            }
        )
        mergeNested("parental_control_settings", "blocked_services", array)
    }

    /**
     * Mengirim jadwal seminggu penuh. Periode per hari bersifat replace, jadi semua hari
     * harus ikut dikirim agar jadwal hari lain tidak hilang.
     */
    fun screenTimeSchedule(days: List<ScheduleDay>): DnsSettingsPatch = apply {
        val daily = JsonArray(
            days.map { day ->
                buildJsonObject {
                    put("day_of_week", JsonPrimitive(day.dayOfWeek))
                    put(
                        "periods",
                        JsonArray(
                            day.periods.map { period ->
                                buildJsonObject {
                                    put("start", timeJson(period.start))
                                    put("end", timeJson(period.end))
                                }
                            }
                        )
                    )
                }
            }
        )
        mergeNested(
            "parental_control_settings",
            "screen_time_schedule",
            buildJsonObject { put("daily_schedule", daily) }
        )
    }

    /** Menyisipkan object nested, mis. `safebrowsing_settings.blocking_mode_settings`. */
    fun nestedObject(apiField: String, key: String, value: JsonObject): DnsSettingsPatch = apply {
        mergeNested(apiField, key, value)
    }

    private fun timeJson(time: ScheduleTime): JsonObject = buildJsonObject {
        put("hours", JsonPrimitive(time.hours))
        put("minutes", JsonPrimitive(time.minutes))
    }

    private fun mergeNested(apiField: String, key: String, value: JsonElement) {
        val existing = fields[apiField] as? JsonObject ?: JsonObject(emptyMap())
        fields[apiField] = JsonObject(existing + (key to value))
    }
}
