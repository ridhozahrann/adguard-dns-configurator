package dev.ridho.agdnsc.feature.presets

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class PresetSnapshot(
    val id: String,
    val serverId: String,
    val presetName: String,
    val timestampMillis: Long,
    val settingsJson: String
)

/**
 * Menyimpan riwayat snapshot pengaturan sebelum preset diterapkan ke SharedPreferences lokal
 * (dikecualikan dari backup cloud via `allowBackup=false` dan `data_extraction_rules.xml`).
 */
class PresetSnapshotStore(
    context: Context,
    private val json: Json = Json { ignoreUnknownKeys = true }
) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun list(serverId: String): List<PresetSnapshot> =
        readAll()
            .filter { it.serverId == serverId }
            .sortedByDescending { it.timestampMillis }

    fun save(serverId: String, presetName: String, settingsJson: String) {
        val now = System.currentTimeMillis()
        val entry = PresetSnapshot(
            id = "${serverId}_${now}",
            serverId = serverId,
            presetName = presetName,
            timestampMillis = now,
            settingsJson = settingsJson
        )
        val others = readAll().filterNot { it.serverId == serverId }
        val forServer = (listOf(entry) + list(serverId)).take(MAX_PER_SERVER)
        writeAll(others + forServer)
    }

    fun remove(serverId: String, snapshotId: String) {
        val remaining = readAll().filterNot { it.serverId == serverId && it.id == snapshotId }
        writeAll(remaining)
    }

    private fun readAll(): List<PresetSnapshot> {
        val raw = prefs.getString(KEY_SNAPSHOTS, null) ?: return emptyList()
        return runCatching { json.decodeFromString<List<PresetSnapshot>>(raw) }.getOrElse { emptyList() }
    }

    private fun writeAll(list: List<PresetSnapshot>) {
        prefs.edit().putString(KEY_SNAPSHOTS, json.encodeToString(list)).apply()
    }

    private companion object {
        const val PREFS_NAME = "agdnsc_preset_snapshots"
        const val KEY_SNAPSHOTS = "snapshots"
        const val MAX_PER_SERVER = 5
    }
}
