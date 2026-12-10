package dev.ridho.agdnsc.feature.backup

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

data class BackupServer(val name: String, val isDefault: Boolean, val settings: JsonObject)

data class BackupDevice(
    val name: String,
    val type: String?,
    val serverName: String?,
    val protectionEnabled: Boolean
)

data class BackupFile(val servers: List<BackupServer>, val devices: List<BackupDevice>)

/** Format backup sesuai PRD §6.12. Tidak berisi API key atau ID internal. */
object BackupCodec {

    const val APP = "adguard-dns-configurator"
    const val SCHEMA_VERSION = 1

    fun build(
        licenseType: String,
        exportedAt: String,
        servers: List<BackupServer>,
        devices: List<BackupDevice>
    ): JsonObject = buildJsonObject {
        put("app", JsonPrimitive(APP))
        put("schema_version", JsonPrimitive(SCHEMA_VERSION))
        put("exported_at", JsonPrimitive(exportedAt))
        put("license_type", JsonPrimitive(licenseType))
        put(
            "servers",
            buildJsonArray {
                servers.forEach { server ->
                    add(
                        buildJsonObject {
                            put("name", JsonPrimitive(server.name))
                            put("is_source_default", JsonPrimitive(server.isDefault))
                            put("settings", server.settings)
                        }
                    )
                }
            }
        )
        put(
            "devices",
            buildJsonArray {
                devices.forEach { device ->
                    add(
                        buildJsonObject {
                            put("name", JsonPrimitive(device.name))
                            put("device_type", JsonPrimitive(device.type))
                            device.serverName?.let { put("server_name", JsonPrimitive(it)) }
                            put(
                                "settings",
                                buildJsonObject {
                                    put("protection_enabled", JsonPrimitive(device.protectionEnabled))
                                }
                            )
                        }
                    )
                }
            }
        )
    }

    /** Null jika file bukan backup aplikasi ini atau versi skema tidak dikenal. */
    fun parse(json: Json, text: String): BackupFile? = runCatching {
        val root = json.parseToJsonElement(text).jsonObject
        if (root["app"]?.jsonPrimitive?.content != APP) return null
        if (root["schema_version"]?.jsonPrimitive?.int != SCHEMA_VERSION) return null

        val servers = (root["servers"] as? JsonArray).orEmpty().mapNotNull { element ->
            val item = element.jsonObject
            val settings = item["settings"] as? JsonObject ?: return@mapNotNull null
            BackupServer(
                name = item["name"]?.jsonPrimitive?.content.orEmpty(),
                isDefault = item["is_source_default"]?.jsonPrimitive?.boolean ?: false,
                settings = settings
            )
        }

        val devices = (root["devices"] as? JsonArray).orEmpty().mapNotNull { element ->
            val item = element.jsonObject
            val settings = item["settings"] as? JsonObject ?: JsonObject(emptyMap())
            BackupDevice(
                name = item["name"]?.jsonPrimitive?.content.orEmpty(),
                type = item["device_type"]?.jsonPrimitive?.content,
                serverName = item["server_name"]?.jsonPrimitive?.content,
                protectionEnabled = settings["protection_enabled"]?.jsonPrimitive?.boolean ?: false
            )
        }

        BackupFile(servers = servers, devices = devices)
    }.getOrNull()
}
