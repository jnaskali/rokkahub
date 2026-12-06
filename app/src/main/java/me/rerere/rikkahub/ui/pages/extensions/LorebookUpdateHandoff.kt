package me.rerere.rikkahub.ui.pages.extensions

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import me.rerere.rikkahub.data.ai.LorebookEntryDraft
import kotlin.uuid.Uuid

/**
 * Lorebook AutoSuggest 页面导入的条目先放在这里，回到提示词页面时再交给世界书编辑页，作为未保存的草稿。
 *
 * 两个页面各有自己的导航条目和 ViewModel，所以用进程内的单例转交。
 */
class LorebookUpdateHandoff {
    private val _pending = MutableStateFlow<Map<Uuid, List<LorebookEntryDraft>>>(emptyMap())

    /** 各个世界书还没被编辑页面接手的条目 */
    val pending: StateFlow<Map<Uuid, List<LorebookEntryDraft>>> = _pending.asStateFlow()

    fun add(lorebookId: Uuid, drafts: List<LorebookEntryDraft>) {
        if (drafts.isEmpty()) return
        _pending.update { it + (lorebookId to (it[lorebookId].orEmpty() + drafts)) }
    }

    /** 取走并清空一本世界书的待接手条目，没有时返回空列表 */
    fun take(lorebookId: Uuid): List<LorebookEntryDraft> {
        val drafts = _pending.value[lorebookId].orEmpty()
        _pending.update { it - lorebookId }
        return drafts
    }
}
