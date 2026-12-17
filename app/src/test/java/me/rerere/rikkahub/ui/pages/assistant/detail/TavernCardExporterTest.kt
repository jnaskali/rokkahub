package me.rerere.rikkahub.ui.pages.assistant.detail

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import me.rerere.ai.core.MessageRole
import me.rerere.ai.ui.UIMessage
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.data.model.Assistant
import me.rerere.rikkahub.data.model.Avatar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TavernCardExporterTest {
    @Test
    fun `a prompt of the importer's layout is split back into the card fields`() {
        val prompt = importerPrompt(
            description = "A librarian.",
            personality = "Quiet.",
            scenario = "A library.",
            system = "Stay in character.",
            exampleDialogue = "<START>\n{{user}}: Hi\n{{char}}: Hello.",
            instructions = "Write in third person.",
        )

        val card = assistant(prompt).toTavernCard()
        val data = card["data"]!!.jsonObject

        assertEquals("chara_card_v2", card["spec"]!!.jsonPrimitive.content)
        assertEquals("2.0.0", card["spec_version"]!!.jsonPrimitive.content)
        assertEquals("Stay in character.", data.text("system_prompt"))
        assertEquals("A librarian.", data.text("description"))
        assertEquals("Quiet.", data.text("personality"))
        assertEquals("A library.", data.text("scenario"))
        assertEquals("<START>\n{{user}}: Hi\n{{char}}: Hello.", data.text("mes_example"))
        assertEquals("Write in third person.", data.text("post_history_instructions"))
        // The fields readers of the older layout look at are at the top level too
        assertEquals("A librarian.", card.text("description"))
        assertEquals(data.text("first_mes"), card.text("first_mes"))
    }

    @Test
    fun `an imported card exported and imported again gives the same prompt`() {
        val variants = listOf(
            importerPrompt(description = "", personality = "", scenario = "", system = null),
            importerPrompt(
                description = "A librarian.",
                personality = "Quiet.",
                scenario = "A library.",
                system = null
            ),
            importerPrompt(
                description = "A librarian.",
                personality = "",
                scenario = "Empty",
                system = "Stay in character."
            ),
            importerPrompt(
                description = "A librarian.",
                personality = "Quiet.",
                scenario = "A library.",
                system = "Stay in character.",
                exampleDialogue = "<START>\n{{user}}: Hi\n{{char}}: Hello.",
                instructions = "Write in third person.",
            ),
        )

        for (imported in variants) {
            val data = assistant(imported).toTavernCard()["data"]!!.jsonObject
            val rebuilt = importerPrompt(
                description = data.text("description"),
                personality = data.text("personality"),
                scenario = data.text("scenario"),
                system = data.text("system_prompt").ifBlank { null },
                exampleDialogue = data.text("mes_example"),
                instructions = data.text("post_history_instructions"),
            )
            assertEquals(imported, rebuilt)
        }
    }

    @Test
    fun `a prompt of any other shape goes entirely into the description`() {
        val prompt = "You are a helpful assistant.\n\n## Description of the character\nOdd, but not the layout"

        val data = assistant(prompt).toTavernCard()["data"]!!.jsonObject

        assertEquals(prompt, data.text("description"))
        for (field in listOf("system_prompt", "personality", "scenario", "mes_example", "post_history_instructions")) {
            assertEquals(field, "", data.text(field))
        }
    }

    @Test
    fun `the first assistant preset message is the greeting and the others are alternate greetings`() {
        val assistant = Assistant(
            name = "Alice",
            presetMessages = listOf(
                UIMessage(role = MessageRole.USER, parts = listOf(UIMessagePart.Text("Hello there"))),
                UIMessage.assistant("Hi.\n"),
                UIMessage.assistant("How can I help?"),
            ),
            alternateGreetings = listOf("Hey.", "Yo."),
        )

        val data = assistant.toTavernCard()["data"]!!.jsonObject

        assertEquals("Hi.", data.text("first_mes"))
        assertEquals(listOf("Hey.", "Yo."), data.strings("alternate_greetings"))
    }

    @Test
    fun `an assistant without a preset message gets an empty greeting`() {
        val data = assistant("").toTavernCard()["data"]!!.jsonObject

        assertEquals("", data.text("first_mes"))
        assertTrue(data["alternate_greetings"]!!.jsonArray.isEmpty())
    }

    @Test
    fun `the exported json parses and carries the card`() {
        val json = Json.parseToJsonElement(
            assistant("Just be nice.").copy(alternateGreetings = listOf("Hey.")).let(TavernCardExporter::exportJson)
        ).jsonObject

        assertEquals("chara_card_v2", json["spec"]!!.jsonPrimitive.content)
        assertEquals(listOf("Hey."), json["data"]!!.jsonObject.strings("alternate_greetings"))
        assertEquals("Just be nice.", json.text("description"))
        assertEquals("Alice", json.text("name"))
    }

    @Test
    fun `a card has empty tags and creator and no lorebook`() {
        val data = assistant("").toTavernCard()["data"]!!.jsonObject

        assertTrue(data["tags"]!!.jsonArray.isEmpty())
        assertEquals("", data.text("creator"))
        assertEquals("", data.text("character_version"))
        assertFalse(data.containsKey("character_book"))
    }

    @Test
    fun `the file name is the assistant name with unsafe characters replaced`() {
        assertEquals("Alice.png", TavernCardExporter.fileName(assistant("Alice")))
        assertEquals("A_B_C_.png", TavernCardExporter.fileName(assistant("").copy(name = "A/B:C?")))
        assertEquals("character.png", TavernCardExporter.fileName(assistant("").copy(name = "  ")))
    }

    @Test
    fun `only a local image avatar is printed on the card`() {
        assertNull(assistant("").copy(avatar = Avatar.Dummy).cardAvatarUrl())
        assertNull(assistant("").copy(avatar = Avatar.Emoji("🙂")).cardAvatarUrl())
        assertNull(assistant("").copy(avatar = Avatar.Image("https://example.com/a.png")).cardAvatarUrl())
        assertNull(assistant("").copy(avatar = Avatar.Image("/sdcard/a.png")).cardAvatarUrl())
        assertEquals("content://x/1", assistant("").copy(avatar = Avatar.Image("content://x/1")).cardAvatarUrl())
        assertEquals("file:///x/1", assistant("").copy(avatar = Avatar.Image("file:///x/1")).cardAvatarUrl())
    }

    private fun assistant(prompt: String) = Assistant(name = "Alice", systemPrompt = prompt)

    /**
     * The prompt the V2 importer writes for a card, section by section as `CharaCardV2Parser` and
     * `appendCardSections` do.
     */
    private fun importerPrompt(
        description: String,
        personality: String,
        scenario: String,
        system: String?,
        exampleDialogue: String = "",
        instructions: String = "",
    ): String = buildString {
        appendLine("You are roleplaying as Alice.")
        appendLine()
        if (system != null) {
            appendLine(system)
            appendLine()
        }
        appendLine("## Description of the character")
        appendLine(description.ifBlank { "Empty" })
        appendLine()
        appendLine("## Personality of the character")
        appendLine(personality.ifBlank { "Empty" })
        appendLine()
        appendLine("## Scenario")
        append(scenario.ifBlank { "Empty" })
    }.appendCardSections(
        JsonObject(
            mapOf(
                "mes_example" to JsonPrimitive(exampleDialogue),
                "post_history_instructions" to JsonPrimitive(instructions),
            )
        )
    )

    private fun JsonObject.text(key: String) = this[key]!!.jsonPrimitive.content

    private fun JsonObject.strings(key: String) = this[key]!!.jsonArray.map { it.jsonPrimitive.content }

    private fun Assistant.toTavernCard() = TavernCardExporter.toCard(this)
}
