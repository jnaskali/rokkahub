package me.rerere.rikkahub.data.model

import me.rerere.ai.core.MessageRole
import me.rerere.ai.ui.UIMessage
import me.rerere.ai.ui.UIMessagePart

/**
 * The preset messages of [Assistant] as the nodes of a new conversation.
 *
 * The alternative greetings become branches of the opening message (the first preset message), so they
 * can be switched in the chat exactly like regenerated replies. Without preset messages the greetings
 * open the conversation on their own.
 */
fun Assistant.presetMessageNodes(): List<MessageNode> {
    val greetings = alternateGreetings.filter { it.isNotBlank() }
    if (greetings.isEmpty()) return presetMessages.map { it.toMessageNode() }

    val opening = presetMessages.firstOrNull()
    val alternatives = greetings.map { greeting ->
        UIMessage(
            role = opening?.role ?: MessageRole.ASSISTANT,
            parts = listOf(UIMessagePart.Text(greeting))
        )
    }
    return listOf(
        MessageNode(messages = listOfNotNull(opening) + alternatives)
    ) + presetMessages.drop(1).map { it.toMessageNode() }
}
