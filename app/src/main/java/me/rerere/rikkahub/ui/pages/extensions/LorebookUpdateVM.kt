package me.rerere.rikkahub.ui.pages.extensions

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import me.rerere.ai.provider.Model
import me.rerere.rikkahub.R
import me.rerere.rikkahub.data.ai.LorebookEntryDraft
import me.rerere.rikkahub.data.ai.LorebookSuggestion
import me.rerere.rikkahub.data.ai.LorebookUpdater
import me.rerere.rikkahub.data.ai.matchLorebookSuggestions
import me.rerere.rikkahub.data.datastore.Settings
import me.rerere.rikkahub.data.datastore.SettingsStore
import me.rerere.rikkahub.data.datastore.findModelById
import me.rerere.rikkahub.data.model.Conversation
import me.rerere.rikkahub.data.model.Lorebook
import me.rerere.rikkahub.data.model.getChatModelOf
import kotlin.uuid.Uuid

data class LorebookUpdateUiState(
    val conversations: List<Conversation> = emptyList(),
    val conversationId: Uuid? = null,
    val modelId: Uuid? = null,
    val generating: Boolean = false,
    val progress: String = "",
    val error: String? = null,
    val suggestions: List<LorebookSuggestion> = emptyList(),
    // 请求成功结束过：没有建议时据此显示"没有可建议的条目"，而不是初始的引导文字
    val finished: Boolean = false,
    // 这次请求里已经导入的条目数
    val imported: Int = 0,
)

class LorebookUpdateVM(
    private val lorebookId: Uuid,
    private val context: Context,
    private val settingsStore: SettingsStore,
    private val updater: LorebookUpdater,
    private val handoff: LorebookUpdateHandoff,
) : ViewModel() {
    private val _state = MutableStateFlow(LorebookUpdateUiState())
    val state: StateFlow<LorebookUpdateUiState> = _state.asStateFlow()

    val settings: StateFlow<Settings> = settingsStore.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Lazily, Settings.dummy())

    // 全部导入后关闭页面
    private val _close = Channel<Unit>(capacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val close = _close.receiveAsFlow()

    private var job: Job? = null

    init {
        viewModelScope.launch {
            settingsStore.awaitLoaded()
            val settings = settingsStore.settingsFlow.value
            _state.update { it.copy(modelId = settings.findModelById(settings.lorebookUpdateModelId)?.id) }
            runCatching { updater.recentConversations(settings) }
                .onSuccess { conversations -> _state.update { it.copy(conversations = conversations) } }
        }
    }

    fun selectConversation(conversation: Conversation) {
        _state.update { current ->
            val modelId = current.modelId
                ?: settings.value.getChatModelOf(conversation)?.id
            current.copy(conversationId = conversation.id, modelId = modelId, finished = false, error = null)
        }
    }

    fun selectModel(model: Model) {
        _state.update { it.copy(modelId = model.id.takeIf { id -> id.toString().isNotBlank() }) }
        updateSettings { it.copy(lorebookUpdateModelId = model.id) }
    }

    fun updatePrompt(value: String) = updateSettings { it.copy(lorebookUpdatePrompt = value) }

    private fun updateSettings(transform: (Settings) -> Settings) {
        viewModelScope.launch { settingsStore.update(transform) }
    }

    fun generate() {
        val current = _state.value
        val conversation = current.conversations.find { it.id == current.conversationId }
        if (conversation == null) {
            _state.update { it.copy(error = context.getString(R.string.lorebook_update_page_error_no_conversation)) }
            return
        }
        job = viewModelScope.launch {
            _state.update { it.copy(generating = true, error = null, suggestions = emptyList(), finished = false) }
            try {
                val settings = settingsStore.settingsFlow.value
                val model = settings.findModelById(current.modelId)
                    ?: throw IllegalStateException(context.getString(R.string.lorebook_update_page_error_no_model))
                // 入口会先保存编辑页，这里找不到时（比如刚被别处删了）按空世界书处理
                val lorebook = settings.lorebooks.find { it.id == lorebookId } ?: Lorebook(id = lorebookId)
                val drafts = updater.suggest(
                    settings,
                    lorebook,
                    conversation,
                    model,
                    settings.lorebookUpdatePrompt
                ) { progress ->
                    _state.update { it.copy(progress = progress) }
                }
                _state.update {
                    it.copy(
                        // 更新的排在前面：它们对应已有的条目，先看
                        suggestions = matchLorebookSuggestions(
                            lorebook.entries,
                            drafts
                        ).sortedByDescending { it.isUpdate },
                        finished = true,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update {
                    it.copy(error =
                        e.message ?: context.getString(R.string.lorebook_update_page_error_failed, e.toString()))
                }
            } finally {
                _state.update { it.copy(generating = false) }
            }
        }
    }

    fun cancel() {
        job?.cancel()
    }

    /** 导入一条：立刻交给编辑页面，并从列表里移除 */
    fun importSuggestion(suggestion: LorebookSuggestion) {
        handoff.add(lorebookId, listOf(suggestion.draft))
        _state.update { it.copy(suggestions = it.suggestions - suggestion, imported = it.imported + 1) }
    }

    /** 导入全部并关闭页面 */
    fun importAll() {
        val suggestions = _state.value.suggestions
        if (suggestions.isEmpty()) return
        handoff.add(lorebookId, suggestions.map { it.draft })
        _state.update { it.copy(suggestions = emptyList()) }
        _close.trySend(Unit)
    }

    fun updateSuggestion(suggestion: LorebookSuggestion, draft: LorebookEntryDraft) {
        _state.update { current ->
            current.copy(
                suggestions = current.suggestions.map { if (it.id == suggestion.id) it.copy(draft = draft) else it }
            )
        }
    }

    fun removeSuggestion(suggestion: LorebookSuggestion) {
        _state.update { it.copy(suggestions = it.suggestions - suggestion) }
    }
}
