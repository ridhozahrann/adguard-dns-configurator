package dev.ridho.agdnsc.feature.backup

import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Test

class BackupDiffTest {

    @Test
    fun `compare returns changed top level keys`() {
        val before = buildJsonObject {
            put("protection_enabled", true)
            put("block_ttl_seconds", 30)
        }
        val after = buildJsonObject {
            put("protection_enabled", false)
            put("block_ttl_seconds", 30)
        }
        assertEquals(listOf("protection_enabled"), BackupDiff.compare(before, after))
    }

    @Test
    fun `compare handles added keys`() {
        val before = buildJsonObject { put("a", 1) }
        val after = buildJsonObject { put("a", 1); put("b", 2) }
        assertEquals(listOf("b"), BackupDiff.compare(before, after))
    }

    @Test
    fun `count returns size`() {
        val before = buildJsonObject { put("a", 1); put("b", 2) }
        val after = buildJsonObject { put("a", 9); put("b", 2) }
        assertEquals(1, BackupDiff.count(before, after))
    }
}
