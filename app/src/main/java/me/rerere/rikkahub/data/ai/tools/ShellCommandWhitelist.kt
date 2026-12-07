package me.rerere.rikkahub.data.ai.tools

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * 免审批的 Execute Command 白名单 (Rokka)。每条规则是一个字符串:
 * - `git status`: 整条命令完全相同才匹配
 * - `git status*`: 以 `git status` 开头、后面跟空白或直接结束的命令都匹配 (任意参数)
 *
 * 前缀规则只对「单条简单命令」生效: 命令里不含引号外的 `;` `|` `&` 换行 `<` `>` `(` `)`,
 * 也不含反引号或 `$(` 命令替换, 否则照常请求审批。
 */
object ShellCommandWhitelist {
    const val PREFIX_MARKER = '*'

    /** 去掉首尾空白; 空规则或只剩 `*` 的规则返回 null */
    fun normalizeEntry(raw: String): String? {
        val entry = raw.trim()
        if (entry.isEmpty() || entry.all { it == PREFIX_MARKER }) return null
        return entry
    }

    fun isPrefixEntry(entry: String): Boolean = entry.endsWith(PREFIX_MARKER)

    fun matches(command: String, entries: Collection<String>): Boolean {
        val trimmed = command.trim()
        if (trimmed.isEmpty()) return false
        return entries.any { matchesEntry(trimmed, it) }
    }

    private fun matchesEntry(command: String, rawEntry: String): Boolean {
        val entry = normalizeEntry(rawEntry) ?: return false
        if (!isPrefixEntry(entry)) return command == entry
        val prefix = entry.dropLast(1).trimEnd()
        if (prefix.isEmpty()) return false
        if (!isSimpleCommand(command)) return false
        return command.startsWith(prefix) &&
            (command.length == prefix.length || command[prefix.length].isWhitespace())
    }

    /**
     * 单条简单命令: 引号外没有控制运算符、管道、重定向、子 shell 和换行;
     * 命令替换在双引号里也会执行, 所以双引号里同样不接受反引号和 `$(`。
     * 单引号里的内容全是字面量。
     */
    internal fun isSimpleCommand(command: String): Boolean {
        var inSingle = false
        var inDouble = false
        var index = 0
        while (index < command.length) {
            val c = command[index]
            when {
                inSingle -> if (c == '\'') inSingle = false

                // 反斜杠转义下一个字符, 被转义的字符不当运算符
                c == '\\' -> index++

                inDouble -> when (c) {
                    '"' -> inDouble = false
                    '`' -> return false
                    '$' -> if (command.getOrNull(index + 1) == '(') return false
                }

                else -> when (c) {
                    '\'' -> inSingle = true
                    '"' -> inDouble = true
                    '`' -> return false
                    '$' -> if (command.getOrNull(index + 1) == '(') return false
                    ';', '|', '&', '<', '>', '(', ')', '\n', '\r' -> return false
                }
            }
            index++
        }
        return true
    }
}

/** workspace_shell 的参数里有没有白名单命令; 参数读不出来时按不匹配处理 */
fun isShellCommandWhitelisted(arguments: JsonElement, entries: Collection<String>): Boolean =
    runCatching {
        val command = arguments.jsonObject["command"]?.jsonPrimitive?.contentOrNull ?: return false
        ShellCommandWhitelist.matches(command, entries)
    }.getOrDefault(false)
