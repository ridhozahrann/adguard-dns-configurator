package dev.ridho.agdnsc.core.update

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

data class UpdateInfo(
    val version: String,
    val url: String,
    val sha256: String? = null
)

object VersionCompare {

    private fun parts(value: String): List<Int> =
        value.trim()
            .removePrefix("v")
            .removePrefix("V")
            .substringBefore('-')
            .split('.')
            .map { it.toIntOrNull() ?: 0 }

    fun isNewer(candidate: String, current: String): Boolean {
        val a = parts(candidate)
        val b = parts(current)
        val size = maxOf(a.size, b.size)
        for (index in 0 until size) {
            val left = a.getOrElse(index) { 0 }
            val right = b.getOrElse(index) { 0 }
            if (left != right) return left > right
        }
        return false
    }
}

/** Membaca rilis terbaru dan checksum SHA-256 opsional dari GitHub Releases. Tidak mengirim data akun. */
class UpdateChecker(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build(),
    private val json: Json = Json { ignoreUnknownKeys = true }
) {
    suspend fun latest(): UpdateInfo? = runCatching {
        val request = Request.Builder()
            .url(RELEASES_URL)
            .header("Accept", "application/vnd.github+json")
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            val body = response.body?.string() ?: return null
            val root = json.parseToJsonElement(body).jsonObject
            val tag = root["tag_name"]?.jsonPrimitive?.content ?: return null
            val url = root["html_url"]?.jsonPrimitive?.content ?: return null
            val shaUrl = root["assets"]?.jsonArray
                ?.mapNotNull { runCatching { it.jsonObject }.getOrNull() }
                ?.firstOrNull { asset ->
                    asset["name"]?.jsonPrimitive?.content?.endsWith(".sha256", ignoreCase = true) == true
                }
                ?.get("browser_download_url")?.jsonPrimitive?.content
            val sha = shaUrl?.let { fetchSha256(it) }
            UpdateInfo(tag.removePrefix("v"), url, sha)
        }
    }.getOrNull()

    private fun fetchSha256(url: String): String? = runCatching {
        val request = Request.Builder().url(url).build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            val text = response.body?.string()?.trim() ?: return null
            text.split(Regex("\\s+")).firstOrNull()?.takeIf { it.length == 64 }
        }
    }.getOrNull()

    private companion object {
        const val RELEASES_URL =
            "https://api.github.com/repos/ridhozahrann/adguard-dns-configurator/releases/latest"
    }
}
