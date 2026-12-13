package dev.ridho.agdnsc.feature.rules

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RuleCodecTest {

    @Test
    fun `parse block and allow rules`() {
        val block = RuleCodec.parse("||example.org^")
        val allow = RuleCodec.parse("@@||example.org^")
        assertEquals(DomainRule("example.org", false), block)
        assertEquals(DomainRule("example.org", true), allow)
    }

    @Test
    fun `parse rejects invalid input`() {
        assertNull(RuleCodec.parse("example.org"))
        assertNull(RuleCodec.parse("||example.org"))
        assertNull(RuleCodec.parse("||example org^"))
    }

    @Test
    fun `normalize domain`() {
        assertEquals("example.org", RuleCodec.normalizeDomain("Example.Org"))
        assertEquals("example.org", RuleCodec.normalizeDomain("https://example.org/path"))
        assertNull(RuleCodec.normalizeDomain("not a domain"))
    }

    @Test
    fun `conflicts detects both allow and block`() {
        val rules = listOf("||example.org^", "@@||example.org^", "||other.org^")
        assertEquals(setOf("example.org"), RuleCodec.conflicts(rules))
    }

    @Test
    fun `withRule replaces domain rule`() {
        val rules = listOf("||example.org^")
        val next = RuleCodec.withRule(rules, "example.org", true)
        assertEquals(listOf("@@||example.org^"), next)
    }

    @Test
    fun `withoutDomain removes rules`() {
        val rules = listOf("||example.org^", "@@||example.org^", "||other.org^")
        assertEquals(listOf("||other.org^"), RuleCodec.withoutDomain(rules, "example.org"))
    }

    @Test
    fun `isImportant marks known domains`() {
        assertTrue(RuleCodec.isImportant("whatsapp.com"))
        assertTrue(RuleCodec.isImportant("sub.google.com"))
        assertTrue(RuleCodec.isImportant("mybank.com"))
        assertFalse(RuleCodec.isImportant("example.org"))
    }

    @Test
    fun `rootDomain extracts parent domain and handles two-part suffixes`() {
        assertEquals("example.com", RuleCodec.rootDomain("sub.ads.example.com"))
        assertEquals("example.co.id", RuleCodec.rootDomain("cdn.app.example.co.id"))
        assertEquals(null, RuleCodec.rootDomain("example.com"))
        assertEquals(null, RuleCodec.rootDomain("example.co.id"))
    }

    @Test
    fun `isSharedAdDomain flags known ad network domains`() {
        assertTrue(RuleCodec.isSharedAdDomain("pubads.g.doubleclick.net"))
        assertTrue(RuleCodec.isSharedAdDomain("app-measurement.com"))
        assertFalse(RuleCodec.isSharedAdDomain("example.org"))
    }
}
