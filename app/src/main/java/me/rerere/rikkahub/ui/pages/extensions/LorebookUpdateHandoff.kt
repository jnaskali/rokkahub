package me.rerere.rikkahub.ui.pages.extensions

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import me.rerere.rikkahub.data.ai.LorebookEntryDraft
import me.rerere.rikkahub.data.ai.applyLorebookEntryDrafts
import me.rerere.rikkahub.data.model.Lorebook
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
        var drafts = emptyList<LorebookEntryDraft>()
        _pending.update { current ->
            drafts = current[lorebookId].orEmpty()
            current - lorebookId
        }
        return drafts
    }
}

/**
 * 等提示词页面真正回到前台并落定（[Lifecycle.State.RESUMED]）后再接手 AutoSuggest 的导入草稿。
 *
 * NavDisplay 在预测性返回手势开始时会以 STARTED 状态预组合上一页；如果在 STARTED 时就打开
 * ModalBottomSheet，新 Dialog 窗口会抢走焦点并取消返回手势，导致仍停留在建议页且草稿丢失。
 */
@Composable
fun CollectLorebookUpdateHandoff(
    handoff: LorebookUpdateHandoff,
    lorebooks: List<Lorebook>,
    onApply: (Lorebook) -> Unit,
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentLorebooks = rememberUpdatedState(lorebooks)
    val currentOnApply = rememberUpdatedState(onApply)
    LaunchedEffect(handoff, lifecycleOwner) {
        collectLorebookUpdateHandoff(
            lifecycle = lifecycleOwner.lifecycle,
            handoff = handoff,
            lorebooks = snapshotFlow { currentLorebooks.value },
            onApply = { currentOnApply.value(it) },
        )
    }
}

internal suspend fun collectLorebookUpdateHandoff(
    lifecycle: Lifecycle,
    handoff: LorebookUpdateHandoff,
    lorebooks: Flow<List<Lorebook>>,
    onApply: (Lorebook) -> Unit,
) {
    lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
        combine(handoff.pending, lorebooks) { pending, books -> pending to books }
            .collect { (pending, books) ->
                val (bookId, book) = pending.keys.firstNotNullOfOrNull { id ->
                    books.find { it.id == id }?.let { id to it }
                } ?: return@collect
                val drafts = handoff.take(bookId)
                if (drafts.isEmpty()) return@collect
                onApply(book.copy(entries = applyLorebookEntryDrafts(book.entries, drafts)))
            }
    }
}
