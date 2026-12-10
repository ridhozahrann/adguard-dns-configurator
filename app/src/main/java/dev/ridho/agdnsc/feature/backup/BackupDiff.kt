package dev.ridho.agdnsc.feature.backup

import kotlinx.serialization.json.JsonObject

/** Membandingkan dua objek pengaturan pada level field teratas. */
object BackupDiff {

    fun compare(before: JsonObject, after: JsonObject): List<String> {
        val keys = (before.keys + after.keys).sorted()
        return keys.filter { key -> before[key] != after[key] }
    }

    fun count(before: JsonObject, after: JsonObject): Int = compare(before, after).size
}

data class BackupPlan(
    val serverChanges: Int = 0,
    val matchedServers: Int = 0,
    val deviceTargets: Int = 0
) {
    val hasChanges: Boolean get() = serverChanges > 0 || deviceTargets > 0
}
