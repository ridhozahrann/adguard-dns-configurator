package dev.ridho.agdnsc.feature.parental

import dev.ridho.agdnsc.domain.model.SchedulePeriod
import dev.ridho.agdnsc.domain.model.ScheduleTime

/**
 * Aturan jadwal AdGuard DNS (API v1.17):
 * maksimal 5 periode per hari, batas inklusif, tidak boleh tumpang tindih atau bersentuhan,
 * dan tidak boleh melewati tengah malam.
 */
object ScheduleRules {

    const val MAX_PERIODS = 5

    val ALL_DAY = SchedulePeriod(ScheduleTime(0, 0), ScheduleTime(23, 59))

    /** Rentang malam (mulai > selesai) dipecah menjadi dua periode di hari yang sama. */
    fun splitNight(period: SchedulePeriod): List<SchedulePeriod> {
        if (period.start.minutesOfDay <= period.end.minutesOfDay) return listOf(period)
        return listOf(
            SchedulePeriod(period.start, ScheduleTime(23, 59)),
            SchedulePeriod(ScheduleTime(0, 0), period.end)
        )
    }

    fun sorted(periods: List<SchedulePeriod>): List<SchedulePeriod> =
        periods.sortedBy { it.start.minutesOfDay }

    fun hasOverlap(periods: List<SchedulePeriod>): Boolean {
        val ordered = sorted(periods)
        for (index in 1 until ordered.size) {
            if (ordered[index].start.minutesOfDay <= ordered[index - 1].end.minutesOfDay) return true
        }
        return false
    }

    fun isValid(periods: List<SchedulePeriod>): Boolean =
        periods.size <= MAX_PERIODS &&
            periods.all { it.start.minutesOfDay < it.end.minutesOfDay } &&
            !hasOverlap(periods)

    /** Null jika hasil tidak valid (terlalu banyak atau bertabrakan). */
    fun add(periods: List<SchedulePeriod>, period: SchedulePeriod): List<SchedulePeriod>? {
        val next = sorted(periods + splitNight(period))
        return next.takeIf { isValid(it) }
    }

    fun removeAt(periods: List<SchedulePeriod>, index: Int): List<SchedulePeriod> =
        periods.filterIndexed { position, _ -> position != index }

    fun describe(period: SchedulePeriod): String = "${period.start} – ${period.end}"

    fun describeAll(periods: List<SchedulePeriod>): String =
        sorted(periods).joinToString(", ") { describe(it) }

    /** Chip bantu: rentang malam umum, misalnya 20:00–06:00. */
    fun nightRange(): SchedulePeriod = SchedulePeriod(ScheduleTime(20, 0), ScheduleTime(6, 0))
}
