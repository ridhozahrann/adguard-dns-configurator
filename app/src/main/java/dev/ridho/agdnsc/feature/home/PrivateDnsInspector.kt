package dev.ridho.agdnsc.feature.home

import android.content.Context
import android.net.ConnectivityManager
import android.os.Build

enum class PrivateDnsMode { OFF, AUTOMATIC, STRICT, UNAVAILABLE }

enum class PrivateDnsMatch { EXACT, REVERSED, MISMATCH, NONE }

data class PrivateDnsState(
    val mode: PrivateDnsMode = PrivateDnsMode.UNAVAILABLE,
    val hostname: String? = null
)

object PrivateDnsInspector {

    fun inspect(context: Context): PrivateDnsState {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            return PrivateDnsState(PrivateDnsMode.UNAVAILABLE)
        }
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return PrivateDnsState(PrivateDnsMode.UNAVAILABLE)
        val link = cm.getLinkProperties(cm.activeNetwork)
            ?: return PrivateDnsState(PrivateDnsMode.UNAVAILABLE)
        val host = link.privateDnsServerName?.takeIf { it.isNotBlank() }
        return when {
            host != null -> PrivateDnsState(PrivateDnsMode.STRICT, host)
            link.isPrivateDnsActive -> PrivateDnsState(PrivateDnsMode.AUTOMATIC)
            else -> PrivateDnsState(PrivateDnsMode.OFF)
        }
    }

    /**
     * Membandingkan hostname Private DNS aktif dengan alamat DoT perangkat.
     * Mengenali kecocokan langsung maupun hostname DoT dengan label terbalik.
     */
    fun matchDeviceDot(activeHostname: String?, deviceDot: String?): PrivateDnsMatch {
        val active = normalizeHost(activeHostname) ?: return PrivateDnsMatch.NONE
        val dot = normalizeHost(deviceDot) ?: return PrivateDnsMatch.NONE
        if (active == dot) return PrivateDnsMatch.EXACT
        val reversedDot = dot.split('.').reversed().joinToString(".")
        if (active == reversedDot) return PrivateDnsMatch.REVERSED
        return PrivateDnsMatch.MISMATCH
    }

    private fun normalizeHost(raw: String?): String? {
        val clean = raw?.trim()?.lowercase()
            ?.removePrefix("tls://")
            ?.removePrefix("https://")
            ?.substringBefore('/')
            ?.trimEnd('.')
        return clean?.takeIf { it.isNotEmpty() }
    }
}
