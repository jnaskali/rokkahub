package me.rerere.rikkahub.ui.pages.extensions

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import me.rerere.rikkahub.data.ai.LorebookEntryDraft
import me.rerere.rikkahub.data.model.Lorebook
import me.rerere.rikkahub.data.model.PromptInjection
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import kotlin.uuid.Uuid

class LorebookUpdateHandoffTest {
    private val mainDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(mainDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun testOwner(): Pair<LifecycleOwner, LifecycleRegistry> {
        lateinit var registry: LifecycleRegistry
        val owner = object : LifecycleOwner {
            override val lifecycle: Lifecycle get() = registry
        }
        registry = LifecycleRegistry.createUnsafe(owner)
        return owner to registry
    }

    @Test
    fun `does not consume handoff while lifecycle is only STARTED`() = runTest(mainDispatcher) {
        val (_, lifecycle) = testOwner()
        val handoff = LorebookUpdateHandoff()
        val book = Lorebook(
            id = Uuid.random(),
            entries = listOf(PromptInjection.RegexInjection(name = "Sally", content = "Old")),
        )
        val draft = LorebookEntryDraft(title = "Sally", keywords = listOf("Sally"), content = "New")
        handoff.add(book.id, listOf(draft))

        val applied = mutableListOf<Lorebook>()
        lifecycle.currentState = Lifecycle.State.STARTED
        val job = launch {
            collectLorebookUpdateHandoff(
                lifecycle = lifecycle,
                handoff = handoff,
                lorebooks = MutableStateFlow(listOf(book)),
                onApply = applied::add,
            )
        }

        // Predictive back composes the previous destination at STARTED before it settles.
        assertTrue(applied.isEmpty())
        assertEquals(listOf(draft), handoff.pending.value[book.id])

        // Cancelling the gesture disposes the previewed screen without losing the pending drafts.
        job.cancel()
        assertEquals(listOf(draft), handoff.pending.value[book.id])
    }

    @Test
    fun `consumes handoff and applies drafts once lifecycle reaches RESUMED`() = runTest(mainDispatcher) {
        val (_, lifecycle) = testOwner()
        val handoff = LorebookUpdateHandoff()
        val book = Lorebook(
            id = Uuid.random(),
            entries = listOf(PromptInjection.RegexInjection(name = "Sally", content = "Old")),
        )
        handoff.add(book.id, listOf(LorebookEntryDraft("Sally", listOf("Sal"), "Updated")))
        handoff.add(book.id, listOf(LorebookEntryDraft("Mayor", listOf("Mayor"), "New character")))

        val applied = mutableListOf<Lorebook>()
        lifecycle.currentState = Lifecycle.State.STARTED
        val job = launch {
            collectLorebookUpdateHandoff(
                lifecycle = lifecycle,
                handoff = handoff,
                lorebooks = MutableStateFlow(listOf(book)),
                onApply = applied::add,
            )
        }

        assertTrue(applied.isEmpty())

        lifecycle.currentState = Lifecycle.State.RESUMED

        assertEquals(1, applied.size)
        assertEquals(listOf("Sally", "Mayor"), applied.single().entries.map { it.name })
        assertEquals("Updated", applied.single().entries[0].content)
        assertEquals("New character", applied.single().entries[1].content)
        assertTrue(handoff.pending.value.isEmpty())

        // Subsequent RESUMED cycles do not re-trigger after the handoff has been consumed.
        lifecycle.currentState = Lifecycle.State.STARTED
        lifecycle.currentState = Lifecycle.State.RESUMED
        assertEquals(1, applied.size)

        job.cancel()
    }

    @Test
    fun `waits for matching lorebook to load while RESUMED before taking drafts`() = runTest(mainDispatcher) {
        val (_, lifecycle) = testOwner()
        val handoff = LorebookUpdateHandoff()
        val book = Lorebook(id = Uuid.random())
        val draft = LorebookEntryDraft("Town", listOf("town"), "A quiet town.")
        handoff.add(book.id, listOf(draft))

        val lorebooks = MutableStateFlow<List<Lorebook>>(emptyList())
        val applied = mutableListOf<Lorebook>()
        lifecycle.currentState = Lifecycle.State.RESUMED
        val job = launch {
            collectLorebookUpdateHandoff(
                lifecycle = lifecycle,
                handoff = handoff,
                lorebooks = lorebooks,
                onApply = applied::add,
            )
        }

        assertTrue(applied.isEmpty())
        assertEquals(listOf(draft), handoff.pending.value[book.id])

        lorebooks.value = listOf(book)

        assertEquals(1, applied.size)
        assertEquals(listOf("Town"), applied.single().entries.map { it.name })
        assertTrue(handoff.pending.value.isEmpty())

        job.cancel()
    }
}
