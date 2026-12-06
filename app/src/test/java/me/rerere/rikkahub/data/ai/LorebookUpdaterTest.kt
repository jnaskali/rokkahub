package me.rerere.rikkahub.data.ai

import me.rerere.ai.ui.UIMessage
import me.rerere.rikkahub.data.model.Lorebook
import me.rerere.rikkahub.data.model.PromptInjection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.uuid.Uuid

class LorebookUpdaterTest {
    private val book = Lorebook(
        entries = listOf(
            entry("Sally", listOf("Sally"), "Old description."),
            entry("  The  Inn  ", listOf("inn"), "An inn."),
        ),
    )

    @Test
    fun `input renders existing entries in the reply format`() {
        val input = buildLorebookUpdateInput(book, LorebookTranscript("{{user}}: Hello\n\n{{char}}: Welcome", 0))

        assertTrue(input.startsWith("<lorebook name=\"\">"))
        assertTrue(input.contains("<title>Sally</title>\n<keys>Sally</keys>\n<content>Old description.</content>"))
        assertTrue(input.contains("<story>\n{{user}}: Hello\n\n{{char}}: Welcome\n</story>"))
    }

    @Test
    fun `input notes omitted messages`() {
        val input = buildLorebookUpdateInput(Lorebook(), LorebookTranscript("{{user}}: Hi", 3))

        assertTrue(input.contains("<story>\n(3 earlier messages omitted)\n{{user}}: Hi\n</story>"))
    }

    @Test
    fun `parses entries and ignores surrounding commentary and fences`() {
        val text = """
            Here are my suggestions:
            ```xml
            <entry>
            <title>Sally</title>
            <keys>Sally, Sally Mae
            the innkeeper</keys>
            <content>
            First paragraph.

            Second paragraph.
            </content>
            </entry>
            ```
            <ENTRY>
            <TITLE>The Inn</TITLE>
            <KEYS></KEYS>
            <CONTENT>Cosy and crowded.</CONTENT>
            </ENTRY>
            Hope this helps!
        """.trimIndent()

        val drafts = parseLorebookEntryDrafts(text)

        assertEquals(2, drafts.size)
        assertEquals(
            LorebookEntryDraft(
                "Sally",
                listOf("Sally", "Sally Mae", "the innkeeper"),
                "First paragraph.\n\nSecond paragraph."
            ),
            drafts[0]
        )
        assertEquals(LorebookEntryDraft("The Inn", emptyList(), "Cosy and crowded."), drafts[1])
    }

    @Test
    fun `skips entries without a title or content and keeps the last of a duplicated title`() {
        val text = """
            <entry><title></title><content>No title.</content></entry>
            <entry><title>Empty</title><content>  </content></entry>
            <entry><title>sally</title><content>First take.</content></entry>
            <entry><title> Sally </title><content>Second take.</content></entry>
            <entry><title>Unfinished</title><content>cut off
        """.trimIndent()

        val drafts = parseLorebookEntryDrafts(text)

        assertEquals(1, drafts.size)
        assertEquals("Second take.", drafts.single().content)
    }

    @Test
    fun `plain text reply parses to no suggestions`() {
        assertTrue(parseLorebookEntryDrafts("The entries are up to date.").isEmpty())
        assertTrue(parseLorebookEntryDrafts("").isEmpty())
    }

    @Test
    fun `suggestions match existing entries by normalized title and merge their keywords`() {
        val suggestions = matchLorebookSuggestions(
            book.entries,
            listOf(
                LorebookEntryDraft("sally", listOf("Sally", "Sal"), "New description."),
                LorebookEntryDraft("the INN", emptyList(), "Same."),
                LorebookEntryDraft("Mayor", listOf("Mayor"), "A new entry."),
            ),
        )

        assertEquals(listOf(true, true, false), suggestions.map { it.isUpdate })
        assertEquals(book.entries[0], suggestions[0].existing)
        val drafts = matchLorebookSuggestions(
            book.entries,
            listOf(LorebookEntryDraft("sally", listOf("Sal"), "New description."))
        )
            .map { it.draft }

        assertEquals(listOf("Sally", "Sal"), drafts.single().keywords)
        assertEquals("sally", suggestions[0].draft.title)
    }

    @Test
    fun `applying drafts takes the suggestion keywords as final and appends the rest`() {
        val drafts = listOf(
            LorebookEntryDraft("SALLY", listOf("Sal"), "New description."),
            LorebookEntryDraft("Mayor", listOf("Mayor"), "A new entry."),
        )
        val untouchedId = book.entries[1].id

        val result = applyLorebookEntryDrafts(book.entries, drafts)

        assertEquals(3, result.size)
        assertEquals("Sally", result[0].name)
        assertEquals(listOf("Sal"), result[0].keywords)
        assertEquals("New description.", result[0].content)
        assertEquals(book.entries[0].id, result[0].id)
        assertEquals(untouchedId, result[1].id)
        assertEquals("Mayor", result[2].name)
        assertEquals(listOf("Mayor"), result[2].keywords)
    }

    @Test
    fun `transcript keeps dialogue text only`() {
        val messages = listOf(
            UIMessage.user("Hello"),
            UIMessage.assistant("Hi there"),
            UIMessage.system("not part of the story"),
            UIMessage.user("   "),
            UIMessage.assistant("Summary").copy(isContextCheckpoint = true),
        )

        val transcript = buildLorebookTranscript(messages, maxChars = 10_000)

        assertEquals("{{user}}: Hello\n\n{{char}}: Hi there", transcript.text)
        assertEquals(0, transcript.omittedMessages)
    }

    @Test
    fun `transcript drops the oldest messages once over budget`() {
        val messages = (1..5).map { UIMessage.user("Message $it") }

        val transcript = buildLorebookTranscript(messages, maxChars = 40)

        assertEquals("{{user}}: Message 4\n\n{{user}}: Message 5", transcript.text)
        assertEquals(3, transcript.omittedMessages)
    }

    @Test
    fun `transcript always keeps the last message`() {
        val transcript =
            buildLorebookTranscript(listOf(UIMessage.user("A message far longer than the budget")), maxChars = 1)

        assertEquals("{{user}}: A message far longer than the budget", transcript.text)
        assertEquals(0, transcript.omittedMessages)
    }

    @Test
    fun `transcript budget follows the context length within bounds`() {
        assertEquals(30_000, lorebookUpdateTranscriptBudget(1_000))
        assertEquals(230_400, lorebookUpdateTranscriptBudget(128_000))
        assertEquals(600_000, lorebookUpdateTranscriptBudget(1_000_000))
        assertFalse(lorebookUpdateTranscriptBudget(200_000) > 600_000)
        assertTrue(lorebookUpdateTranscriptBudget(200_000) > lorebookUpdateTranscriptBudget(8_000))
    }

    private fun entry(name: String, keywords: List<String>, content: String) =
        PromptInjection.RegexInjection(id = Uuid.random(), name = name, keywords = keywords, content = content)
}
