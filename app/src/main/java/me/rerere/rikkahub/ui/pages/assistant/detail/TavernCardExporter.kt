package me.rerere.rikkahub.ui.pages.assistant.detail

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import me.rerere.ai.core.MessageRole
import me.rerere.rikkahub.data.model.Assistant
import me.rerere.rikkahub.data.model.Avatar

/**
 * Turns an assistant into a SillyTavern character card (V2, `chara_card_v2`), the format the
 * importer in `AssistantImporter.kt` reads.
 */
internal object TavernCardExporter {
    private val json = Json {
        prettyPrint = true
        encodeDefaults = true
    }

    val spec: String = "chara_card_v2"

    fun exportJson(assistant: Assistant): String = json.encodeToString(JsonElement.serializer(), toCard(assistant))

    fun toCard(assistant: Assistant): JsonObject {
        val prompt = assistant.systemPrompt.splitCardPrompt()
        val data = buildJsonObject {
            put("name", assistant.name)
            put("description", prompt.description)
            put("personality", prompt.personality)
            put("scenario", prompt.scenario)
            put("first_mes", firstMessage(assistant))
            put("mes_example", prompt.exampleDialogue)
            put("system_prompt", prompt.systemPrompt)
            put("post_history_instructions", prompt.postHistoryInstructions)
            put("alternate_greetings", JsonArray(assistant.alternateGreetings.map(::JsonPrimitive)))
            put("tags", JsonArray(emptyList()))
            put("creator", "")
            put("character_version", "")
            put("extensions", JsonObject(emptyMap()))
        }
        return buildJsonObject {
            put("spec", spec)
            put("spec_version", "2.0.0")
            // The fields at the top level are what readers of the older V1 layout look at
            for ((key, value) in data) {
                put(key, value)
            }
            put("data", data)
        }
    }

    /** The opening message: the first assistant message of the prompt, as on import */
    fun firstMessage(assistant: Assistant): String = assistant.presetMessages
        .firstOrNull { it.role == MessageRole.ASSISTANT }
        ?.toText()
        ?.trimEnd()
        ?: ""

    /** `<name>.png`, with characters a file name can't hold replaced */
    fun fileName(assistant: Assistant): String {
        val name = assistant.name.trim()
            .replace(Regex("""[\\/:*?"<>|\x00-\x1F]"""), "_")
            .trim('.', ' ')
        return (name.ifBlank { "character" }) + ".png"
    }
}

/** The avatar to print on the card: only a local image is used, everything else gets a placeholder */
internal fun Assistant.cardAvatarUrl(): String? = (avatar as? Avatar.Image)?.url?.takeIf {
    it.startsWith("file:") || it.startsWith("content:")
}
