package dev.ridho.agdnsc.feature.home

import dev.ridho.agdnsc.domain.model.ConnectionStatus
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class ConnectionProbeTest {

    private class FakeResolver(
        private val answers: Map<String, ProbeResult>
    ) : DnsResolverProbe {
        override suspend fun resolve(host: String): ProbeResult =
            answers[host] ?: ProbeResult(ResolveStatus.ERROR)
    }

    private val blocked = ProbeResult(ResolveStatus.NXDOMAIN)
    private val blockedIp = ProbeResult(ResolveStatus.ANSWERED, listOf("0.0.0.0"))
    private val open = ProbeResult(ResolveStatus.ANSWERED, listOf("142.250.4.100"))

    @Test
    fun `dua domain diblokir berarti blocked`() = runTest {
        val probe = ConnectionProbe(
            FakeResolver(
                mapOf(
                    "doubleclick.net" to blocked,
                    "ads.google.com" to blockedIp,
                    "pagead2.googlesyndication.com" to open
                )
            )
        )

        assertEquals(ConnectionStatus.BLOCKED, probe.check())
    }

    @Test
    fun `dua domain terbuka berarti not blocked`() = runTest {
        val probe = ConnectionProbe(
            FakeResolver(
                mapOf(
                    "doubleclick.net" to open,
                    "ads.google.com" to open,
                    "pagead2.googlesyndication.com" to blocked
                )
            )
        )

        assertEquals(ConnectionStatus.NOT_BLOCKED, probe.check())
    }

    @Test
    fun `hasil campuran berarti inconclusive`() = runTest {
        val probe = ConnectionProbe(
            FakeResolver(
                mapOf(
                    "doubleclick.net" to blocked,
                    "ads.google.com" to open,
                    "pagead2.googlesyndication.com" to ProbeResult(ResolveStatus.ERROR)
                )
            )
        )

        assertEquals(ConnectionStatus.INCONCLUSIVE, probe.check())
    }

    @Test
    fun `semua error berarti inconclusive`() = runTest {
        val probe = ConnectionProbe(FakeResolver(emptyMap()))

        assertEquals(ConnectionStatus.INCONCLUSIVE, probe.check())
    }
}
