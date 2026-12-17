package me.rerere.rikkahub.service.workflow

import me.rerere.rikkahub.data.model.WorkflowTrigger
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkflowSchedulerTest {
    private val daily = WorkflowTrigger.Scheduled("08:00")
    private val later = WorkflowTrigger.Scheduled("09:00")

    private val dueAt = 1_000_000L
    private fun registered(
        trigger: WorkflowTrigger = daily,
        precise: Boolean = false,
        at: Long = dueAt,
    ) = WorkflowRegisteredAlarm(WorkflowScheduler.triggerTag(trigger), precise, at)

    private val grace = WorkflowSchedule.LATE_THRESHOLD_MS

    @Test
    fun `an alarm for the same trigger is kept even once it is due`() {
        assertTrue(WorkflowScheduler.isKept(registered(), daily, precise = false, nowMillis = dueAt - 1))
        // Still firing, or batched a little late
        assertTrue(WorkflowScheduler.isKept(registered(), daily, precise = false, nowMillis = dueAt + 10 * 60_000L))
        assertTrue(WorkflowScheduler.isKept(registered(), daily, precise = false, nowMillis = dueAt + grace - 1))
    }

    @Test
    fun `an alarm for another trigger, kind, or nothing at all is replaced`() {
        assertFalse(WorkflowScheduler.isKept(registered(trigger = later), daily, precise = false, nowMillis = 0L))
        assertFalse(WorkflowScheduler.isKept(registered(precise = true), daily, precise = false, nowMillis = 0L))
        assertFalse(WorkflowScheduler.isKept(registered(), daily, precise = true, nowMillis = 0L))
        assertFalse(WorkflowScheduler.isKept(null, daily, precise = false, nowMillis = 0L))
    }

    @Test
    fun `an alarm that never fired is replaced once the wait for it is over`() {
        // The app was force-stopped, which clears alarms
        assertFalse(WorkflowScheduler.isKept(registered(), daily, precise = false, nowMillis = dueAt + grace))
        assertFalse(WorkflowScheduler.isKept(registered(at = 0L), daily, precise = false, nowMillis = grace))
    }

    @Test
    fun `the trigger tag tells triggers of the same type apart`() {
        val tags = listOf(daily, later, WorkflowTrigger.Interval(30), WorkflowTrigger.Interval(60))
            .map { WorkflowScheduler.triggerTag(it) }

        assertTrue(tags.size == tags.toSet().size)
    }
}
