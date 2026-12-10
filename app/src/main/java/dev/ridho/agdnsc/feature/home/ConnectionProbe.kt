package dev.ridho.agdnsc.feature.home

import dev.ridho.agdnsc.domain.model.ConnectionStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.net.InetAddress
import java.net.UnknownHostException

enum class ResolveStatus { ANSWERED, NXDOMAIN, ERROR }

data class ProbeResult(
    val status: ResolveStatus,
    val addresses: List<String> = emptyList()
)

interface DnsResolverProbe {
    suspend fun resolve(host: String): ProbeResult
}

class SystemDnsProbe : DnsResolverProbe {
    override suspend fun resolve(host: String): ProbeResult = withContext(Dispatchers.IO) {
        try {
            val addresses = InetAddress.getAllByName(host).mapNotNull { it.hostAddress }
            ProbeResult(ResolveStatus.ANSWERED, addresses)
        } catch (_: UnknownHostException) {
            ProbeResult(ResolveStatus.NXDOMAIN)
        } catch (_: Exception) {
            ProbeResult(ResolveStatus.ERROR)
        }
    }
}

class ConnectionProbe(private val probe: DnsResolverProbe = SystemDnsProbe()) {

    suspend fun check(): ConnectionStatus = coroutineScope {
        val results = TEST_DOMAINS.map { domain ->
            async { withTimeoutOrNull(TIMEOUT_MS) { probe.resolve(domain) } }
        }.awaitAll()

        val blocked = results.count { it != null && isBlocked(it) }
        val notBlocked = results.count { it != null && isNotBlocked(it) }

        when {
            blocked >= 2 -> ConnectionStatus.BLOCKED
            notBlocked >= 2 -> ConnectionStatus.NOT_BLOCKED
            else -> ConnectionStatus.INCONCLUSIVE
        }
    }

    private fun isBlocked(result: ProbeResult): Boolean =
        result.status == ResolveStatus.NXDOMAIN ||
            (result.addresses.isNotEmpty() && result.addresses.all { it in BLOCK_ADDRESSES })

    private fun isNotBlocked(result: ProbeResult): Boolean =
        result.status == ResolveStatus.ANSWERED && result.addresses.any { it !in BLOCK_ADDRESSES }

    companion object {
        private val TEST_DOMAINS = listOf(
            "doubleclick.net",
            "ads.google.com",
            "pagead2.googlesyndication.com"
        )
        private val BLOCK_ADDRESSES = setOf("0.0.0.0", "::", "127.0.0.1", "::1")
        private const val TIMEOUT_MS = 4_000L
    }
}
