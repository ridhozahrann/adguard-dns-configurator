package dev.ridho.agdnsc

import kotlinx.serialization.json.Json

object TestJson {
    val instance: Json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        coerceInputValues = true
        encodeDefaults = true
    }

    fun fixture(name: String): String =
        requireNotNull(TestJson::class.java.classLoader?.getResource("fixtures/$name")) {
            "Fixture tidak ditemukan: $name"
        }.readText()
}
