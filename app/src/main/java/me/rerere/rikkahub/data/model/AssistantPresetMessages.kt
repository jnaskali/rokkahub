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
 *
 * The messages never pass through the output transformers or the send path, so the assistant's regexes
 * are applied here by role; visual-only regexes stay in the UI.
 */
fun Assistant.presetMessageNodes(): List<MessageNode> {
    val greetings = alternateGreetings.filter { it.isNotBlank() }
    if (greetings.isEmpty()) return presetMessages.map { it.withRegexes(this).toMessageNode() }

    val opening = presetMessages.firstOrNull()?.withRegexes(this)
    val alternatives = greetings.map { greeting ->
        UIMessage(
            role = opening?.role ?: MessageRole.ASSISTANT,
            parts = listOf(UIMessagePart.Text(greeting)),
        ).withRegexes(this)
    }
    return listOf(
        MessageNode(messages = listOfNotNull(opening) + alternatives)
    ) + presetMessages.drop(1).map { it.withRegexes(this).toMessageNode() }
}

// 对预设消息按角色应用助手的非仅视觉正则，和发送的用户消息、生成的回复一致
private fun UIMessage.withRegexes(assistant: Assistant): UIMessage {
    if (assistant.regexes.isEmpty()) return this
    val scope = when (role) {
        MessageRole.USER -> AssistantAffectScope.USER
        MessageRole.ASSISTANT -> AssistantAffectScope.ASSISTANT
        else -> return this
    }
    return copy(
        parts = parts.map { part ->
            when (part) {
                is UIMessagePart.Text -> {
                    part.copy(text = part.text.replaceRegexes(assistant, scope, visual = false))
                }

                is UIMessagePart.Reasoning -> {
                    part.copy(reasoning = part.reasoning.replaceRegexes(assistant, scope, visual = false))
                }

                else -> part
            }
        }
    )
}
