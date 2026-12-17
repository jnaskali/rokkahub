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

/**
 * The card fields that [appendCardSections] folds into the system prompt.
 */
internal data class TavernCardPrompt(
    val systemPrompt: String,
    val description: String,
    val personality: String,
    val scenario: String,
    val exampleDialogue: String,
    val postHistoryInstructions: String,
)

private val CARD_PROMPT_LAYOUT = Regex(
    """^You are roleplaying as (?<name>[^\n]*)\n\n(?:(?<system>.*?)\n\n)?## Description of the character\n(?<description>.*?)\n\n## Personality of the character\n(?<personality>.*?)\n\n## Scenario\n(?<rest>.*)$""",
    setOf(RegexOption.DOT_MATCHES_ALL),
)

private const val EXAMPLE_DIALOGUE_HEADER = "\n\n## Example dialogue\n"
private const val ADDITIONAL_INSTRUCTIONS_HEADER = "\n\n## Additional instructions\n"
private const val EMPTY_PLACEHOLDER = "Empty"

/**
 * Splits a system prompt written by the card importer back into the card fields it was made of. The
 * "You are roleplaying as" line is left out, as SillyTavern writes its own. A prompt of any other
 * shape goes entirely into [TavernCardPrompt.description].
 */
internal fun String.splitCardPrompt(): TavernCardPrompt {
    val match = CARD_PROMPT_LAYOUT.matchEntire(this)
        ?: return TavernCardPrompt(
            systemPrompt = "",
            description = this,
            personality = "",
            scenario = "",
            exampleDialogue = "",
            postHistoryInstructions = "",
        )
    val (rawScenario, exampleDialogue) = match.groups["rest"]!!.value.cut(EXAMPLE_DIALOGUE_HEADER)
    val example: String?
    val postHistoryInstructions: String?
    val scenario: String
    if (exampleDialogue != null) {
        scenario = rawScenario
        val (rawExample, instructions) = exampleDialogue.cut(ADDITIONAL_INSTRUCTIONS_HEADER)
        example = rawExample
        postHistoryInstructions = instructions
    } else {
        // The instructions can also follow the scenario directly, when the card had no example dialogue
        val (rawScenarioBeforeInstructions, instructions) = rawScenario.cut(ADDITIONAL_INSTRUCTIONS_HEADER)
        scenario = rawScenarioBeforeInstructions
        example = null
        postHistoryInstructions = instructions
    }
    return TavernCardPrompt(
        systemPrompt = match.groups["system"]?.value ?: "",
        description = match.groups["description"]!!.value.unplaceholder(),
        personality = match.groups["personality"]!!.value.unplaceholder(),
        scenario = scenario.unplaceholder(),
        exampleDialogue = example ?: "",
        postHistoryInstructions = postHistoryInstructions ?: "",
    )
}

/** Splits the text at [header]: the part before it, and the part after, or null without the header */
private fun String.cut(header: String): Pair<String, String?> {
    val index = indexOf(header)
    if (index < 0) return this to null
    return substring(0, index) to substring(index + header.length)
}

// The importer writes "Empty" for a blank field; on the way back that reads as blank again
private fun String.unplaceholder() = if (this.trim() == EMPTY_PLACEHOLDER) "" else this

private fun StringBuilder.appendSection(title: String, text: String) {
    // Same layout as the upstream sections: a blank line, the header, then the text
    appendLine()
    appendLine()
    appendLine("## $title")
    append(text)
}

private fun JsonObject.cardText(key: String): String? =
    this[key]?.jsonPrimitiveOrNull?.contentOrNull?.takeIf { it.isNotBlank() }
