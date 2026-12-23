package me.rerere.rikkahub.data.model

import me.rerere.ai.core.MessageRole
import me.rerere.ai.ui.UIMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.uuid.Uuid

class AssistantPresetMessagesTest {
    @Test
    fun `without alternative greetings every preset message is a node of its own`() {
        val opening = UIMessage.assistant("hi")
        val followUp = UIMessage.user("hello")
        val assistant = Assistant(presetMessages = listOf(opening, followUp))

        val nodes = assistant.presetMessageNodes()

        assertEquals(listOf(opening.id, followUp.id), nodes.map { it.currentMessage.id })
        assertTrue(nodes.all { it.messages.size == 1 && it.selectIndex == 0 })
    }

    @Test
    fun `alternative greetings become branches of the opening message`() {
        val opening = UIMessage.assistant("hi")
        val followUp = UIMessage.user("hello")
        val assistant = Assistant(
            presetMessages = listOf(opening, followUp),
            alternateGreetings = listOf("first alternative", "second alternative"),
        )

        val nodes = assistant.presetMessageNodes()

        assertEquals(2, nodes.size)
        assertEquals(listOf("hi", "first alternative", "second alternative"), nodes[0].messages.map { it.toText() })
        assertEquals(opening.id, nodes[0].currentMessage.id)
        assertEquals(0, nodes[0].selectIndex)
        assertTrue(nodes[0].messages.all { it.role == MessageRole.ASSISTANT })
        assertEquals(listOf(followUp.id), nodes[1].messages.map { it.id })
    }

    @Test
    fun `alternative greetings share the role of the opening message`() {
        val assistant = Assistant(
            presetMessages = listOf(UIMessage.user("hi")),
            alternateGreetings = listOf("hello there"),
        )

        val node = assistant.presetMessageNodes().single()

        assertTrue(node.messages.all { it.role == MessageRole.USER })
    }

    @Test
    fun `blank alternative greetings are ignored`() {
        val assistant = Assistant(
            presetMessages = listOf(UIMessage.assistant("hi")),
            alternateGreetings = listOf("", "   "),
        )

        val nodes = assistant.presetMessageNodes()

        assertEquals(1, nodes.size)
        assertEquals(1, nodes[0].messages.size)
    }

    @Test
    fun `without preset messages the alternative greetings open the conversation`() {
        val assistant = Assistant(alternateGreetings = listOf("first", "second"))

        val node = assistant.presetMessageNodes().single()

        assertEquals(listOf("first", "second"), node.messages.map { it.toText() })
        assertEquals(0, node.selectIndex)
        assertTrue(node.messages.all { it.role == MessageRole.ASSISTANT })
    }

    @Test
    fun `preset messages get the regexes of their role`() {
        val assistant = Assistant(
            presetMessages = listOf(UIMessage.assistant("hi <<user>>"), UIMessage.user("hello <<bot>>")),
            alternateGreetings = listOf("welcome <<user>>"),
            regexes = listOf(
                regex("<<user>>", "you", AssistantAffectScope.ASSISTANT),
                regex("<<bot>>", "me", AssistantAffectScope.USER),
                // only shown by the UI, the message itself keeps the text
                regex("hi", "HEY", AssistantAffectScope.ASSISTANT, visualOnly = true),
            ),
        )

        val nodes = assistant.presetMessageNodes()

        assertEquals(listOf("hi you", "welcome you"), nodes[0].messages.map { it.toText() })
        assertEquals(listOf("hello me"), nodes[1].messages.map { it.toText() })
    }

    @Test
    fun `an assistant without preset messages or greetings starts empty`() {
        assertTrue(Assistant().presetMessageNodes().isEmpty())
    }

    private fun regex(
        find: String,
        replace: String,
        scope: AssistantAffectScope,
        visualOnly: Boolean = false,
    ) = AssistantRegex(
        id = Uuid.random(),
        findRegex = find,
        replaceString = replace,
        affectingScope = setOf(scope),
        visualOnly = visualOnly,
    )
}
