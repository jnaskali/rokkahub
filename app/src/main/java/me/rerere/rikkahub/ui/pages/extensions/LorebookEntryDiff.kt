package me.rerere.rikkahub.ui.pages.extensions

enum class LorebookDiffKind {
    UNCHANGED,
    ADDED,
    REMOVED,
}

/** 一段文字在差异里的身份：没变、新增的还是删掉的 */
data class LorebookDiffPart(val text: String, val kind: LorebookDiffKind)

private val TOKEN_REGEX = Regex("\\S+\\s*")
private const val MAX_DIFF_CELLS = 4_000_000

// 夹在两处改动之间的这么短的未改动片段并进改动里，差异读起来更连贯
private const val ABSORBED_RUN_LIMIT = 2

/**
 * 按词比较条目的新旧内容，给出逐段的差异，用来把新增的文字标绿、删掉的文字划掉。
 *
 * 空白跟着前面的词走；文字太长时不去找公共部分，整段旧内容算删除、整段新内容算新增。
 */
fun diffLorebookEntry(old: String, new: String): List<LorebookDiffPart> {
    if (old == new) return listOf(LorebookDiffPart(old, LorebookDiffKind.UNCHANGED))
    val a = TOKEN_REGEX.findAll(old).map { it.value }.toList()
    val b = TOKEN_REGEX.findAll(new).map { it.value }.toList()
    val parts = mutableListOf<LorebookDiffPart>()
    if (a.isEmpty() || b.isEmpty() || a.size.toLong() * b.size > MAX_DIFF_CELLS) {
        if (old.isNotBlank()) parts += LorebookDiffPart(old, LorebookDiffKind.REMOVED)
        if (new.isNotBlank()) parts += LorebookDiffPart(new, LorebookDiffKind.ADDED)
        return parts
    }

    // 最长公共子序列；只比去掉尾部空白的词
    val n = a.size
    val m = b.size
    val common = IntArray((n + 1) * (m + 1))
    for (i in n - 1 downTo 0) {
        for (j in m - 1 downTo 0) {
            common[i * (m + 1) + j] = if (a[i].trimEnd() == b[j].trimEnd()) {
                common[(i + 1) * (m + 1) + j + 1] + 1
            } else {
                maxOf(common[(i + 1) * (m + 1) + j], common[i * (m + 1) + j + 1])
            }
        }
    }

    val raw = mutableListOf<LorebookDiffPart>()
    var i = 0
    var j = 0
    while (i < n && j < m) {
        when {
            a[i].trimEnd() == b[j].trimEnd() -> {
                raw += LorebookDiffPart(a[i], LorebookDiffKind.UNCHANGED)
                i++
                j++
            }
            common[(i + 1) * (m + 1) + j] >= common[i * (m + 1) + j + 1] -> {
                raw += LorebookDiffPart(a[i], LorebookDiffKind.REMOVED)
                i++
            }
            else -> {
                raw += LorebookDiffPart(b[j], LorebookDiffKind.ADDED)
                j++
            }
        }
    }
    while (i < n) raw += LorebookDiffPart(a[i++], LorebookDiffKind.REMOVED)
    while (j < m) raw += LorebookDiffPart(b[j++], LorebookDiffKind.ADDED)

    // 先删后加：同一段文字的删除排在新增前面
    val ordered = mutableListOf<LorebookDiffPart>()
    var index = 0
    while (index < raw.size) {
        var end = index
        while (end < raw.size && raw[end].kind == raw[index].kind) end++
        if (raw[index].kind == LorebookDiffKind.ADDED) {
            var removedEnd = end
            while (removedEnd < raw.size && raw[removedEnd].kind == LorebookDiffKind.REMOVED) removedEnd++
            if (removedEnd > end) {
                raw.subList(index, removedEnd).let { run ->
                    ordered += run.filter { it.kind == LorebookDiffKind.REMOVED }
                    ordered += run.filter { it.kind == LorebookDiffKind.ADDED }
                }
                index = removedEnd
                continue
            }
        }
        ordered += raw.subList(index, end)
        index = end
    }

    // 吸收夹在改动之间的短小未改动片段
    val absorbed = mutableListOf<LorebookDiffPart>()
    index = 0
    while (index < ordered.size) {
        val part = ordered[index]
        if (part.kind == LorebookDiffKind.UNCHANGED &&
            index > 0 &&
            index + 1 < ordered.size &&
            ordered[index - 1].kind != LorebookDiffKind.UNCHANGED &&
            ordered[index + 1].kind != LorebookDiffKind.UNCHANGED &&
            TOKEN_REGEX.findAll(part.text).count() <= ABSORBED_RUN_LIMIT
        ) {
            absorbed += LorebookDiffPart(part.text, LorebookDiffKind.REMOVED)
            absorbed += LorebookDiffPart(part.text, LorebookDiffKind.ADDED)
            index++
            continue
        }
        absorbed += part
        index++
    }
    return absorbed.mergeAdjacent()
}

private fun List<LorebookDiffPart>.mergeAdjacent(): List<LorebookDiffPart> {
    val merged = mutableListOf<LorebookDiffPart>()
    forEach { part ->
        val last = merged.lastOrNull()
        if (last != null && last.kind == part.kind) {
            merged[merged.lastIndex] = last.copy(text = last.text + part.text)
        } else {
            merged += part
        }
    }
    return merged
}
