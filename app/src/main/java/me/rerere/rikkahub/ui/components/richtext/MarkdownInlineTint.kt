package me.rerere.rikkahub.ui.components.richtext

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextDecoration
import me.rerere.bettertext.markdown.MarkdownBlock
import me.rerere.bettertext.markdown.MarkdownDocument
import me.rerere.bettertext.markdown.MarkdownInline
import me.rerere.bettertext.markdown.TableCell
import me.rerere.rikkahub.data.datastore.DisplaySetting

/**
 * 设置页的 "Emphasize Italic Text" / "Red Strikethrough Text"（默认都关闭）。
 *
 * 斜体用固定的颜色，两种主题下都和正文区分开：浅色主题下是更浅的中灰色（正文本身接近黑色，
 * 只能变浅），深色主题下是更深的灰色；删除线在两种主题下都是红色。
 * 两个开关都关闭时返回 null，[MaterialMarkdown] 走原来的渲染路径。
 */
@Composable
fun DisplaySetting.inlineTint(): InlineTint? {
    if (!emphasizeItalicText && !redStrikethroughText) return null
    val darkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f
    return InlineTint(
        italic = if (emphasizeItalicText) {
            if (darkTheme) ITALIC_COLOR_DARK_THEME else ITALIC_COLOR_LIGHT_THEME
        } else {
            null
        },
        strikethrough = if (redStrikethroughText) STRIKETHROUGH_COLOR else null,
    )
}

private val ITALIC_COLOR_LIGHT_THEME = Color(0xFF6F6F74)
private val ITALIC_COLOR_DARK_THEME = Color(0xFF8A8A8E)
private val STRIKETHROUGH_COLOR = Color(0xFFB3261E)

/**
 * 给斜体和删除线着色（设置页的 "Emphasize Italic Text" / "Red Strikethrough Text"）。
 *
 * BetterText 的 [me.rerere.bettertext.markdown.MarkdownTheme] 只能给链接和行内代码配色，
 * 斜体、加粗、删除线由解析器写死成 [MarkdownInline.Styled]，所以解析完后遍历文档，
 * 按解析器给的样式（斜体 `fontStyle`、删除线 `textDecoration`）找到对应节点再合并颜色。
 *
 * @param italicColor 斜体的颜色，为 null 时不改斜体
 * @param strikethroughColor 删除线的颜色，为 null 时不改删除线
 */
fun MarkdownDocument.tintInlineStyles(
    italicColor: Color? = null,
    strikethroughColor: Color? = null,
): MarkdownDocument {
    if (italicColor == null && strikethroughColor == null) return this
    return copy(blocks = blocks.map { it.tintBlock(italicColor, strikethroughColor) })
}

private fun MarkdownBlock.tintBlock(italic: Color?, strike: Color?): MarkdownBlock = when (this) {
    is MarkdownBlock.Paragraph -> copy(content = content.tintInlines(italic, strike))
    is MarkdownBlock.Heading -> copy(content = content.tintInlines(italic, strike))
    is MarkdownBlock.Quote -> copy(children = children.map { it.tintBlock(italic, strike) })
    is MarkdownBlock.ListBlock -> copy(
        items = items.map { it.copy(children = it.children.map { child -> child.tintBlock(italic, strike) }) }
    )
    is MarkdownBlock.Table -> copy(
        header = header.map { it.tintCell(italic, strike) },
        rows = rows.map { row -> row.map { it.tintCell(italic, strike) } },
    )
    is MarkdownBlock.Details -> copy(
        summary = summary.tintInlines(italic, strike),
        children = children.map { it.tintBlock(italic, strike) },
    )
    is MarkdownBlock.Container -> copy(children = children.map { it.tintBlock(italic, strike) })
    is MarkdownBlock.CodeBlock, MarkdownBlock.Divider -> this
}

private fun TableCell.tintCell(italic: Color?, strike: Color?): TableCell = copy(
    content = content.tintInlines(italic, strike)
)

private fun List<MarkdownInline>.tintInlines(italic: Color?, strike: Color?): List<MarkdownInline> =
    map { node ->
        when (node) {
            is MarkdownInline.Styled -> {
                val tint = when {
                    node.style.fontStyle == FontStyle.Italic -> italic
                    node.style.textDecoration == TextDecoration.LineThrough -> strike
                    else -> null
                }
                val children = node.children.tintInlines(italic, strike)
                if (tint == null) {
                    if (children === node.children) node else node.copy(children = children)
                } else {
                    node.copy(style = node.style.copy(color = tint), children = children)
                }
            }
            // 链接有自己的颜色，里面的斜体和删除线仍然着色，内层样式覆盖外层
            is MarkdownInline.Link -> {
                val children = node.children.tintInlines(italic, strike)
                if (children === node.children) node else node.copy(children = children)
            }
            is MarkdownInline.Text, is MarkdownInline.Code, is MarkdownInline.Image, is MarkdownInline.Math -> node
        }
    }
