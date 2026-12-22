package me.rerere.rikkahub.ui.floating

import me.rerere.rikkahub.data.model.GenerationPhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FloatingPhaseKindTest {
    private val phases = listOf(
        GenerationPhase.RunningTool("shell", "ls"),
        GenerationPhase.Thinking("..."),
        GenerationPhase.Writing("Hello"),
        GenerationPhase.Waiting,
    )

    @Test
    fun `nothing is shown while nothing is generated`() {
        phases.forEach { phase ->
            assertNull(floatingPhaseKind(generating = false, processingStatus = null, phase = phase))
            assertNull(floatingPhaseKind(generating = false, processingStatus = "Retrying", phase = phase))
        }
    }

    @Test
    fun `each phase has its own colour`() {
        assertEquals(FloatingPhaseKind.Tool, floatingPhaseKind(true, null, GenerationPhase.RunningTool("shell", "ls")))
        assertEquals(FloatingPhaseKind.Thinking, floatingPhaseKind(true, null, GenerationPhase.Thinking("...")))
        assertEquals(FloatingPhaseKind.Writing, floatingPhaseKind(true, null, GenerationPhase.Writing("Hello")))
        assertEquals(FloatingPhaseKind.Waiting, floatingPhaseKind(true, null, GenerationPhase.Waiting))
    }

    @Test
    fun `a retry notice wins over the phase`() {
        phases.forEach { phase ->
            assertEquals(FloatingPhaseKind.Retrying, floatingPhaseKind(true, "Retrying", phase))
        }
    }

    @Test
    fun `every kind has a colour for both themes`() {
        FloatingPhaseKind.entries.forEach { kind ->
            assertEquals(255, ((kind.containerLight.alpha * 255) + 0.5f).toInt())
            assertEquals(255, ((kind.containerDark.alpha * 255) + 0.5f).toInt())
        }
    }
}
