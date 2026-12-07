package me.rerere.rikkahub.service.workflow

import me.rerere.rikkahub.data.model.WorkflowTrigger
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime

private const val DEFAULT_SEARCH_DAYS = 7L

// Rokka (downstream feature): Workflows

/** Pure schedule math for [WorkflowTrigger]s. Times are local wall-clock times in the device zone at scheduling time. */
object WorkflowSchedule {
    /** A time-based run that fires later than this after its scheduled time counts as late. */
    const val LATE_THRESHOLD_MS = 60 * 60 * 1000L

    /** Duplicate and flapping geofence transitions inside this window are ignored. */
    const val GEOFENCE_COOLDOWN_MS = 10 * 60 * 1000L

    const val MIN_INTERVAL_MINUTES = 15

    fun parseTime(text: String): LocalTime? = runCatching { LocalTime.parse(text.trim()) }.getOrNull()

    fun isTimeBased(trigger: WorkflowTrigger): Boolean = trigger !is WorkflowTrigger.Geofence

    /** Epoch millis of the next run after [now], or null when the trigger doesn't run on its own (any more). */
    fun nextRunAt(trigger: WorkflowTrigger, now: ZonedDateTime, lastRunAt: Long?): Long? {
        val nowMillis = now.toInstant().toEpochMilli()
        return when (trigger) {
            is WorkflowTrigger.Scheduled -> {
                val days = trigger.days.filter { it in 1..7 }.toSet()
                nextAtTime(now, nowMillis, trigger.time) { days.isEmpty() || it.dayOfWeek.value in days }
            }

            is WorkflowTrigger.Interval -> {
                val minutes = trigger.minutes.coerceAtLeast(MIN_INTERVAL_MINUTES)
                // Never in the past, so a run that ends without doing anything can't immediately trigger the next
                ((lastRunAt ?: nowMillis) + minutes * 60 * 1000L).coerceAtLeast(nowMillis + 60 * 1000L)
            }

            is WorkflowTrigger.Monthly -> nextAtTime(now, nowMillis, trigger.time, searchDays = 400L) {
                it.dayOfMonth == trigger.dayOfMonth.coerceIn(1, it.lengthOfMonth())
            }

            is WorkflowTrigger.Once -> trigger.at.takeIf { lastRunAt == null }
            is WorkflowTrigger.Geofence -> null
        }
    }

    /** The first date within [searchDays] that satisfies [matches] and whose [time] is still ahead of now. */
    private fun nextAtTime(
        now: ZonedDateTime,
        nowMillis: Long,
        time: String,
        searchDays: Long = DEFAULT_SEARCH_DAYS,
        matches: (LocalDate) -> Boolean,
    ): Long? {
        val localTime = parseTime(time) ?: return null
        return (0..searchDays).asSequence()
            .map { now.toLocalDate().plusDays(it) }
            .filter(matches)
            .map { it.atTime(localTime).atZone(now.zone).toInstant().toEpochMilli() }
            .firstOrNull { it > nowMillis }
    }
}
