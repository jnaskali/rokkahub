package me.rerere.rikkahub.service.workflow

import androidx.work.WorkInfo
import me.rerere.rikkahub.data.model.WorkflowTrigger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

class WorkflowSchedulerTest {
    private val daily = WorkflowTrigger.Scheduled("08:00")
    private val later = WorkflowTrigger.Scheduled("09:00")

    private fun job(state: WorkInfo.State, vararg tags: String) =
        WorkInfo(UUID.randomUUID(), state, tags.toSet())

    private val name = "workflow-time:assistant:workflow"

    @Test
    fun `a pending job for the same trigger is kept even once it is due`() {
        val infos = listOf(
            job(WorkInfo.State.SUCCEEDED, name),
            job(WorkInfo.State.ENQUEUED, name, WorkflowScheduler.triggerTag(daily)),
        )

        assertTrue(WorkflowScheduler.isScheduled(infos, daily))
    }

    @Test
    fun `a pending job for another trigger, or without one, is replaced`() {
        assertFalse(
            WorkflowScheduler.isScheduled(
                listOf(job(WorkInfo.State.ENQUEUED, name, WorkflowScheduler.triggerTag(later))),
                daily
            )
        )
        assertFalse(WorkflowScheduler.isScheduled(listOf(job(WorkInfo.State.ENQUEUED, name)), daily))
    }

    @Test
    fun `finished jobs are no schedule`() {
        assertFalse(
            WorkflowScheduler.isScheduled(
                listOf(job(WorkInfo.State.SUCCEEDED, name, WorkflowScheduler.triggerTag(daily))),
                daily
            )
        )
    }

    @Test
    fun `a running job is left alone`() {
        assertTrue(WorkflowScheduler.isScheduled(listOf(job(WorkInfo.State.RUNNING, name)), daily))
    }

    @Test
    fun `waiting and blocked jobs are pending, running and finished ones are not`() {
        assertTrue(WorkflowScheduler.isPending(WorkInfo.State.ENQUEUED))
        assertTrue(WorkflowScheduler.isPending(WorkInfo.State.BLOCKED))
        listOf(WorkInfo.State.RUNNING, WorkInfo.State.SUCCEEDED, WorkInfo.State.FAILED, WorkInfo.State.CANCELLED)
            .forEach { assertFalse(it.name, WorkflowScheduler.isPending(it)) }
    }

    @Test
    fun `the trigger tag tells triggers of the same type apart`() {
        val tags = listOf(daily, later, WorkflowTrigger.Interval(30), WorkflowTrigger.Interval(60))
            .map { WorkflowScheduler.triggerTag(it) }

        assertEquals(tags.size, tags.toSet().size)
    }
}
