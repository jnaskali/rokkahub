package me.rerere.rikkahub.service.workflow

import me.rerere.rikkahub.data.model.GeofenceTransition
import me.rerere.rikkahub.data.model.WorkflowTrigger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime

class WorkflowScheduleTest {
    private val zone = ZoneId.of("Europe/Helsinki")
    private fun at(
        year: Int,
        month: Int,
        day: Int,
        hour: Int = 0,
        minute: Int = 0,
        second: Int = 0,
    ): ZonedDateTime = LocalDateTime.of(year, month, day, hour, minute, second).atZone(zone)

    private fun millis(dateTime: ZonedDateTime) = dateTime.toInstant().toEpochMilli()

    @Test
    fun `daily schedule runs today while the time is ahead`() {
        val now = at(2026, 12, 7, 7, 30) // a Monday

        assertEquals(
            millis(at(2026, 12, 7, 8)),
            WorkflowSchedule.nextRunAt(WorkflowTrigger.Scheduled("08:00"), now, null)
        )
    }

    @Test
    fun `daily schedule rolls to tomorrow once the time has passed`() {
        val now = at(2026, 12, 7, 9)

        assertEquals(
            millis(at(2026, 12, 8, 8)),
            WorkflowSchedule.nextRunAt(WorkflowTrigger.Scheduled("08:00"), now, null)
        )
    }

    @Test
    fun `weekly schedule skips days that aren't selected`() {
        val now = at(2026, 12, 7, 9) // Monday; Friday is the 11th
        val mondaysAndFridays = WorkflowTrigger.Scheduled("08:00", days = setOf(1, 5))

        assertEquals(millis(at(2026, 12, 11, 8)), WorkflowSchedule.nextRunAt(mondaysAndFridays, now, null))
    }

    @Test
    fun `monthly schedule clamps to the last day of short months`() {
        val now = at(2026, 12, 10)
        val trigger = WorkflowTrigger.Monthly("09:00", dayOfMonth = 31)

        assertEquals(millis(at(2026, 12, 31, 9)), WorkflowSchedule.nextRunAt(trigger, now, null))
        assertEquals(millis(at(2027, 1, 31, 9)), WorkflowSchedule.nextRunAt(trigger, at(2027, 1, 1), null))
        assertEquals(millis(at(2027, 2, 28, 9)), WorkflowSchedule.nextRunAt(trigger, at(2027, 2, 1), null))
    }

    @Test
    fun `interval counts from the last run and is never in the past`() {
        val now = at(2026, 12, 7, 12)
        val trigger = WorkflowTrigger.Interval(minutes = 120)

        assertEquals(
            millis(at(2026, 12, 7, 14)),
            WorkflowSchedule.nextRunAt(trigger, now, lastRunAt = millis(at(2026, 12, 7, 12)))
        )
        // A run that happened long ago (device was off) schedules shortly ahead instead of looping immediately
        val next = WorkflowSchedule.nextRunAt(trigger, now, lastRunAt = millis(at(2026, 12, 6, 12)))!!
        assertEquals(true, next > millis(now))
        // Intervals below the minimum are raised
        assertEquals(
            millis(at(2026, 12, 7, 12, 15)),
            WorkflowSchedule.nextRunAt(WorkflowTrigger.Interval(minutes = 1), now, null)
        )
    }

    @Test
    fun `the slot after a fired alarm counts from the slot that fired`() {
        // A daily schedule that fired at 08:00:20 is set for tomorrow
        val firedAt = millis(at(2026, 12, 7, 8))
        val now = at(2026, 12, 7, 8, 0, 20)
        assertEquals(
            millis(at(2026, 12, 8, 8)),
            WorkflowSchedule.nextRunAt(WorkflowTrigger.Scheduled("08:00"), now, lastRunAt = firedAt)
        )

        // An hourly interval whose run is still going on isn't due again a minute later, however long ago the last
        // recorded run was
        val interval = WorkflowTrigger.Interval(minutes = 60)
        assertEquals(
            millis(at(2026, 12, 7, 9)),
            WorkflowSchedule.nextRunAt(interval, now, lastRunAt = firedAt)
        )
        // Long after its slot (the device was off) it runs shortly ahead instead of looping to catch up
        assertEquals(true, WorkflowSchedule.nextRunAt(interval, at(2026, 12, 8), firedAt)!! > millis(at(2026, 12, 8)))
    }

    @Test
    fun `a one-shot has no slot after it fired`() {
        val trigger = WorkflowTrigger.Once(at = millis(at(2026, 12, 24, 17)))
        assertNull(WorkflowSchedule.nextRunAt(trigger, at(2026, 12, 24, 17, 0, 5), lastRunAt = trigger.at))
    }

    @Test
    fun `a one-shot runs at its time once`() {
        val trigger = WorkflowTrigger.Once(at = millis(at(2026, 12, 24, 17)))

        assertEquals(trigger.at, WorkflowSchedule.nextRunAt(trigger, at(2026, 12, 1), lastRunAt = null))
        assertNull(WorkflowSchedule.nextRunAt(trigger, at(2026, 12, 1), lastRunAt = trigger.at))
    }

    @Test
    fun `geofences and unparseable times don't schedule anything`() {
        val now = at(2026, 12, 7, 7)
        val geofence = WorkflowTrigger.Geofence(
            placeId = kotlin.uuid.Uuid.random(),
            transition = GeofenceTransition.ENTER
        )

        assertNull(WorkflowSchedule.nextRunAt(geofence, now, null))
        assertNull(WorkflowSchedule.nextRunAt(WorkflowTrigger.Scheduled("whenever"), now, null))
    }

    @Test
    fun `time-based and geofence triggers are told apart`() {
        assertEquals(true, WorkflowSchedule.isTimeBased(WorkflowTrigger.Monthly()))
        assertEquals(false, WorkflowSchedule.isTimeBased(WorkflowTrigger.Geofence()))
    }
}
