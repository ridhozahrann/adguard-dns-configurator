package dev.ridho.agdnsc.feature.home

import org.junit.Assert.assertEquals
import org.junit.Test

class PrivateDnsInspectorTest {

    @Test
    fun `matchDeviceDot handles exact, reversed, mismatch, and missing`() {
        assertEquals(
            PrivateDnsMatch.EXACT,
            PrivateDnsInspector.matchDeviceDot("abc123.d.adguard-dns.com", "tls://abc123.d.adguard-dns.com")
        )
        assertEquals(
            PrivateDnsMatch.REVERSED,
            PrivateDnsInspector.matchDeviceDot("com.adguard-dns.d.abc123", "abc123.d.adguard-dns.com")
        )
        assertEquals(
            PrivateDnsMatch.MISMATCH,
            PrivateDnsInspector.matchDeviceDot("dns.google", "abc123.d.adguard-dns.com")
        )
        assertEquals(
            PrivateDnsMatch.NONE,
            PrivateDnsInspector.matchDeviceDot(null, "abc123.d.adguard-dns.com")
        )
    }
}
