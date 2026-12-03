package me.rerere.rikkahub.ui.pages.assistant.detail

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import me.rerere.rikkahub.utils.jsonPrimitiveOrNull

/**
 * Reads a card field that holds an array of strings, such as `alternate_greetings`.
 * Blank entries are dropped; a missing field or one that is not an array gives an empty list.
 */
internal fun JsonObject.stringList(key: String): List<String> {
    val array = this[key] as? JsonArray ?: return emptyList()
    return array.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.filter { it.isNotBlank() }
}

/**
 * Appends the card sections that the upstream importer leaves out: the example dialogue (`mes_example`)
 * and the instructions meant to sit at the end of the prompt (`post_history_instructions` and the
 * `depth_prompt` extension). Blank sections are skipped.
 */
internal fun String.appendCardSections(data: JsonObject): String {
    val exampleDialogue = data.cardText("mes_example")
    val extensions = data["extensions"] as? JsonObject
    val depthPrompt = (extensions?.get("depth_prompt") as? JsonObject)?.cardText("prompt")
    val instructions = listOfNotNull(
        data.cardText("post_history_instructions"),
        depthPrompt,
    )

    return buildString {
        append(this@appendCardSections.trimEnd())
        if (exampleDialogue != null) {
            appendSection("Example dialogue", exampleDialogue)
        }
        if (instructions.isNotEmpty()) {
            appendSection("Additional instructions", instructions.joinToString("\n\n"))
        }
    }
}

private fun StringBuilder.appendSection(title: String, text: String) {
    // Same layout as the upstream sections: a blank line, the header, then the text
    appendLine()
    appendLine()
    appendLine("## $title")
    append(text)
}

private fun JsonObject.cardText(key: String): String? =
    this[key]?.jsonPrimitiveOrNull?.contentOrNull?.takeIf { it.isNotBlank() }
