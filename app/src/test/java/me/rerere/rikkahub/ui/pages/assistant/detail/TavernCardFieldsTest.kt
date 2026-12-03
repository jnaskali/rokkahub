package me.rerere.rikkahub.ui.pages.assistant.detail

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test

class TavernCardFieldsTest {
    @Test
    fun `reads an array of strings and drops blank entries`() {
        val data = card(
            "alternate_greetings" to JsonArray(
                listOf(
                    JsonPrimitive("first"),
                    JsonPrimitive("  "),
                    JsonPrimitive("second"),
                )
            )
        )

        assertEquals(listOf("first", "second"), data.stringList("alternate_greetings"))
    }

    @Test
    fun `a missing field or one that is not an array gives an empty list`() {
        assertEquals(emptyList<String>(), card().stringList("alternate_greetings"))
        assertEquals(
            emptyList<String>(),
            card("alternate_greetings" to JsonPrimitive("greeting")).stringList("alternate_greetings")
        )
    }

    @Test
    fun `the prompt stays as it is when the card has no extra sections`() {
        val prompt = "You are roleplaying as Alice.\n\n## Scenario\nA library."

        assertEquals(prompt, prompt.appendCardSections(card("description" to JsonPrimitive("A librarian."))))
    }

    @Test
    fun `appends the example dialogue and the extra instructions after the prompt`() {
        val data = card(
            "mes_example" to JsonPrimitive("<START>\n{{user}}: Hi\n{{char}}: Hello."),
            "post_history_instructions" to JsonPrimitive("Write in third person."),
            "extensions" to JsonObject(
                mapOf(
                    "depth_prompt" to JsonObject(
                        mapOf(
                            "prompt" to JsonPrimitive("Keep replies short."),
                            "depth" to JsonPrimitive(4),
                        )
                    )
                )
            ),
        )

        val prompt = "You are roleplaying as Alice.\n\n## Scenario\nEmpty".appendCardSections(data)

        assertEquals(
            """
            You are roleplaying as Alice.
            
            ## Scenario
            Empty
            
            ## Example dialogue
            <START>
            {{user}}: Hi
            {{char}}: Hello.
            
            ## Additional instructions
            Write in third person.
            
            Keep replies short.
            """.trimIndent(),
            prompt,
        )
    }

    @Test
    fun `blank sections are skipped`() {
        val data = card(
            "mes_example" to JsonPrimitive(" \n"),
            "post_history_instructions" to JsonPrimitive(""),
            "extensions" to JsonObject(mapOf("depth_prompt" to JsonObject(mapOf("prompt" to JsonPrimitive(""))))),
        )

        val prompt = "You are roleplaying as Alice.".appendCardSections(data)

        assertEquals("You are roleplaying as Alice.", prompt)
    }

    @Test
    fun `trailing whitespace of the prompt is trimmed before the first section`() {
        val data = card("mes_example" to JsonPrimitive("Example."))

        val prompt = "You are roleplaying as Alice.\n\n## Scenario\nA library.\n\n".appendCardSections(data)

        assertEquals(
            "You are roleplaying as Alice.\n\n## Scenario\nA library.\n\n## Example dialogue\nExample.",
            prompt
        )
    }

    @Test
    fun `parses a real card`() {
        val data = Json.parseToJsonElement(
            """
            {
              "name": "Alice",
              "first_mes": "Hello.",
              "alternate_greetings": ["Hi.", "Hey."],
              "mes_example": "<START>\n{{user}}: Hi\n{{char}}: Hello."
            }
            """.trimIndent()
        ) as JsonObject

        assertEquals(listOf("Hi.", "Hey."), data.stringList("alternate_greetings"))
        assertEquals(
            "Hi.\n\n## Example dialogue\n<START>\n{{user}}: Hi\n{{char}}: Hello.",
            "Hi.".appendCardSections(data)
        )
    }

    private fun card(vararg fields: Pair<String, kotlinx.serialization.json.JsonElement>) = JsonObject(mapOf(*fields))
}
