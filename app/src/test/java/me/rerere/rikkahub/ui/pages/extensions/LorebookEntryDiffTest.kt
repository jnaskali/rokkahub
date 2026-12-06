package me.rerere.rikkahub.ui.pages.extensions

import org.junit.Assert.assertEquals
import org.junit.Test

class LorebookEntryDiffTest {
    private fun kinds(parts: List<LorebookDiffPart>) = parts.map { it.kind }
    private fun text(parts: List<LorebookDiffPart>, kind: LorebookDiffKind) =
        parts.filter { it.kind == kind }.joinToString("") { it.text }

    @Test
    fun `identical text is unchanged`() {
        val parts = diffLorebookEntry("Same text.", "Same text.")

        assertEquals(listOf(LorebookDiffKind.UNCHANGED), kinds(parts))
        assertEquals("Same text.", parts.single().text)
    }

    @Test
    fun `added and removed words are marked and keep paragraphs`() {
        val old = "Sally is tall.\nShe runs the inn."
        val new = "Sally is short and loud.\nShe runs the inn with her sister."

        val parts = diffLorebookEntry(old, new)

        assertEquals(true, text(parts, LorebookDiffKind.REMOVED).contains("tall."))
        assertEquals(true, text(parts, LorebookDiffKind.REMOVED).contains("\n"))
        assertEquals(true, text(parts, LorebookDiffKind.ADDED).contains("short and loud."))
        assertEquals(true, text(parts, LorebookDiffKind.ADDED).contains("with her sister."))
        assertEquals(true, text(parts, LorebookDiffKind.UNCHANGED).contains("She runs the "))
        assertEquals(new, parts.filter { it.kind != LorebookDiffKind.REMOVED }.joinToString("") { it.text })
        assertEquals(old, parts.filter { it.kind != LorebookDiffKind.ADDED }.joinToString("") { it.text })
    }

    @Test
    fun `removal comes before the addition that replaces it`() {
        val parts = diffLorebookEntry("A red cat.", "A blue cat.")

        assertEquals(
            listOf(
                LorebookDiffKind.UNCHANGED,
                LorebookDiffKind.REMOVED,
                LorebookDiffKind.ADDED,
                LorebookDiffKind.UNCHANGED
            ),
            kinds(parts)
        )
    }

    @Test
    fun `empty sides`() {
        assertEquals(listOf(LorebookDiffKind.ADDED), kinds(diffLorebookEntry("", "New entry.")))
        assertEquals(listOf(LorebookDiffKind.REMOVED), kinds(diffLorebookEntry("Old entry.", "")))
    }

    @Test
    fun `short unchanged runs between two changes are absorbed`() {
        val parts = diffLorebookEntry("one two three four five", "one X two Y five")

        // "two" 的两侧都改了，它既算删除也算新增；"one" 和 "five" 保持不变
        assertEquals(listOf("one ", "five"), parts.filter { it.kind == LorebookDiffKind.UNCHANGED }.map { it.text })
        assertEquals(true, text(parts, LorebookDiffKind.REMOVED).contains("two"))
        assertEquals(true, text(parts, LorebookDiffKind.ADDED).contains("two"))
    }

    @Test
    fun `huge texts fall back to whole replacement`() {
        val old = (1..3000).joinToString(" ") { "old$it" }
        val new = (1..3000).joinToString(" ") { "new$it" }

        val parts = diffLorebookEntry(old, new)

        assertEquals(listOf(LorebookDiffKind.REMOVED, LorebookDiffKind.ADDED), kinds(parts))
        assertEquals(old, parts[0].text)
        assertEquals(new, parts[1].text)
    }
}
