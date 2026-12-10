package dev.ridho.agdnsc.feature.parental

import dev.ridho.agdnsc.domain.model.SchedulePeriod
import dev.ridho.agdnsc.domain.model.ScheduleTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScheduleRulesTest {

    @Test
    fun `split night range`() {
        val period = SchedulePeriod(ScheduleTime(20, 0), ScheduleTime(6, 0))
        val parts = ScheduleRules.splitNight(period)
        assertEquals(2, parts.size)
        assertEquals(SchedulePeriod(ScheduleTime(20, 0), ScheduleTime(23, 59)), parts[0])
        assertEquals(SchedulePeriod(ScheduleTime(0, 0), ScheduleTime(6, 0)), parts[1])
    }

    @Test
    fun `daytime range stays single`() {
        val period = SchedulePeriod(ScheduleTime(8, 0), ScheduleTime(12, 0))
        assertEquals(listOf(period), ScheduleRules.splitNight(period))
    }

    @Test
    fun `add period merges and validates`() {
        val first = SchedulePeriod(ScheduleTime(8, 0), ScheduleTime(12, 0))
        val second = SchedulePeriod(ScheduleTime(13, 0), ScheduleTime(17, 0))
        val result = ScheduleRules.add(listOf(first), second)
        assertEquals(2, result?.size)
    }

    @Test
    fun `overlap is rejected`() {
        val first = SchedulePeriod(ScheduleTime(8, 0), ScheduleTime(12, 0))
        val overlap = SchedulePeriod(ScheduleTime(11, 0), ScheduleTime(13, 0))
        assertNullSafe(ScheduleRules.add(listOf(first), overlap))
    }

    @Test
    fun `touching is rejected`() {
        val first = SchedulePeriod(ScheduleTime(8, 0), ScheduleTime(12, 0))
        val touching = SchedulePeriod(ScheduleTime(12, 0), ScheduleTime(13, 0))
        assertNullSafe(ScheduleRules.add(listOf(first), touching))
    }

    @Test
    fun `max periods is five`() {
        val list = (0 until 5).map { i ->
            SchedulePeriod(ScheduleTime(i * 2, 0), ScheduleTime(i * 2 + 1, 0))
        }
        val extra = SchedulePeriod(ScheduleTime(10, 0), ScheduleTime(11, 0))
        assertNullSafe(ScheduleRules.add(list, extra))
    }

    @Test
    fun `hasOverlap works`() {
        val a = SchedulePeriod(ScheduleTime(8, 0), ScheduleTime(12, 0))
        val b = SchedulePeriod(ScheduleTime(11, 0), ScheduleTime(13, 0))
        assertTrue(ScheduleRules.hasOverlap(listOf(a, b)))
    }

    @Test
    fun `valid list passes`() {
        val a = SchedulePeriod(ScheduleTime(8, 0), ScheduleTime(12, 0))
        val b = SchedulePeriod(ScheduleTime(13, 0), ScheduleTime(17, 0))
        assertTrue(ScheduleRules.isValid(listOf(a, b)))
    }

    @Test
    fun `remove at index`() {
        val a = SchedulePeriod(ScheduleTime(8, 0), ScheduleTime(12, 0))
        val b = SchedulePeriod(ScheduleTime(13, 0), ScheduleTime(17, 0))
        val result = ScheduleRules.removeAt(listOf(a, b), 0)
        assertEquals(listOf(b), result)
    }

    private fun assertNullSafe(value: List<SchedulePeriod>?) {
        org.junit.Assert.assertNull(value)
    }
}
