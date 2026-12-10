package dev.ridho.agdnsc.data.mapper

import dev.ridho.agdnsc.TestJson
import dev.ridho.agdnsc.data.dto.AccountLimitsDto
import dev.ridho.agdnsc.domain.model.Limit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LimitsLongTest {

    private val json = TestJson.instance

    @Test
    fun `nilai used di atas Int MAX tidak overflow`() {
        val raw = TestJson.fixture("limits_ok.json")
        val dto = json.decodeFromString(AccountLimitsDto.serializer(), raw)
        val limits = Mappers.toDomain(dto)

        assertEquals(3_000_000_000L, limits.requests.used)
        assertEquals(3_000_000_000L, limits.requests.limit)
        assertEquals(1f, limits.requests.fraction, 0.0001f)
    }

    @Test
    fun `limit nol tidak menghasilkan pembagian nol`() {
        val limit = Limit(limit = 0, used = 123)
        assertEquals(0f, limit.fraction, 0f)
        assertTrue(limit.isNearLimit.not())
    }

    @Test
    fun `batas 90 persen terdeteksi`() {
        assertTrue(Limit(limit = 100, used = 90).isNearLimit)
        assertTrue(!Limit(limit = 100, used = 89).isNearLimit)
    }
}
