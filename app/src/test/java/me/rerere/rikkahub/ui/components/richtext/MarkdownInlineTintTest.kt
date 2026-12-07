package me.rerere.rikkahub.ui.components.richtext

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextDecoration
import me.rerere.bettertext.markdown.MarkdownBlock
import me.rerere.bettertext.markdown.MarkdownDocument
import me.rerere.bettertext.markdown.MarkdownInline
import me.rerere.bettertext.markdown.parseMarkdown
import me.rerere.bettertext.markdown.plainText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class MarkdownInlineTintTest {
    private val italic = Color(0xFF111111)
    private val strike = Color(0xFFB3261E)

    /** 文档里所有带样式的行内节点（标题、段落、列表、表格、引用等），按出现顺序 */
    private fun styledNodes(document: MarkdownDocument): List<MarkdownInline.Styled> = buildList {
        fun visit(nodes: List<MarkdownInline>) {
            nodes.forEach { node ->
                when (node) {
                    is MarkdownInline.Styled -> {
                        add(node)
                        visit(node.children)
                    }
                    is MarkdownInline.Link -> visit(node.children)
                    else -> Unit
                }
            }
        }
        fun visitBlock(block: MarkdownBlock) {
            when (block) {
                is MarkdownBlock.Paragraph -> visit(block.content)
                is MarkdownBlock.Heading -> visit(block.content)
                is MarkdownBlock.Quote -> block.children.forEach(::visitBlock)
                is MarkdownBlock.ListBlock -> block.items.forEach { item ->
                    item.children.forEach(::visitBlock)
                }
                is MarkdownBlock.Details -> {
                    visit(block.summary)
                    block.children.forEach(::visitBlock)
                }
                is MarkdownBlock.Table -> {
                    block.header.forEach { visit(it.content) }
                    block.rows.flatten().forEach { visit(it.content) }
                }
                else -> Unit
            }
        }
        document.blocks.forEach(::visitBlock)
    }

    private fun colors(markdown: String, italicColor: Color? = italic, strikethroughColor: Color? = strike) =
        styledNodes(
            parseMarkdown(markdown).tintInlineStyles(italicColor = italicColor, strikethroughColor = strikethroughColor)
        ).map { it.style.color }

    @Test
    fun `tints italic and strikethrough but not bold`() {
        assertEquals(listOf<Color?>(italic, Color.Unspecified, strike), colors("a *i* **b** ~~s~~"))
    }

    @Test
    fun `only changes the requested style`() {
        assertEquals(listOf<Color?>(italic, Color.Unspecified), colors("*i* ~~s~~", strikethroughColor = null))
        assertEquals(listOf<Color?>(Color.Unspecified, strike), colors("*i* ~~s~~", italicColor = null))
    }

    // 解析器不解析 <summary> 里的 Markdown，折叠块只有正文里的样式会着色
    @Test
    fun `tints inside headings lists quotes tables and details`() {
        val colors = colors(
            """
            ## *h*

            - *i*
              - ~~j~~

            > *q*

            | a | b |
            | - | - |
            | *c* | ~~d~~ |

            <details>
            <summary>*s*</summary>

            *t*

            </details>
            """.trimIndent()
        )
        assertEquals(listOf<Color?>(italic, italic, strike, italic, italic, strike, italic), colors)
    }

    @Test
    fun `keeps the parser's style and text`() {
        val nodes =
            styledNodes(parseMarkdown("*i* ~~s~~").tintInlineStyles(italicColor = italic, strikethroughColor = strike))

        assertEquals(2, nodes.size)
        assertEquals(FontStyle.Italic, nodes[0].style.fontStyle)
        assertEquals(TextDecoration.LineThrough, nodes[1].style.textDecoration)
        assertEquals(italic, nodes[0].style.color)
        assertEquals(strike, nodes[1].style.color)
        assertEquals("i", nodes[0].children.plainText())
    }

    @Test
    fun `no colors returns the same document`() {
        val document = parseMarkdown("*i*")

        assertSame(document, document.tintInlineStyles())
    }
}
