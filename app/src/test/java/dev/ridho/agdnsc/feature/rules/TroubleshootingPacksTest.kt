package dev.ridho.agdnsc.feature.rules

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TroubleshootingPacksTest {

    @Test
    fun applyPackAddsAllDomainsAndReplacesConflictingBlockRules() {
        val pack = TroubleshootingPacks.all.first { it.id == "messaging_push" }
        val existing = listOf("||mtalk.google.com^", "||ads.example.com^")

        val updated = TroubleshootingPacks.applyPack(existing, pack)

        assertTrue(updated.contains("||ads.example.com^"))
        assertFalse(updated.contains("||mtalk.google.com^"))
        assertEquals(pack.domains.size, TroubleshootingPacks.countAllowed(updated, pack))
    }

    @Test
    fun removePackRemovesOnlyPackDomains() {
        val pack = TroubleshootingPacks.all.first { it.id == "android_connectivity" }
        val initial = TroubleshootingPacks.applyPack(listOf("||keep.example.com^"), pack)

        val removed = TroubleshootingPacks.removePack(initial, pack)

        assertEquals(listOf("||keep.example.com^"), removed)
        assertEquals(0, TroubleshootingPacks.countAllowed(removed, pack))
    }
}
