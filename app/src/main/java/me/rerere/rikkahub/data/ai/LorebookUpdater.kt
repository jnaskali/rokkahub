package me.rerere.rikkahub.data.ai

import android.content.Context
import kotlinx.coroutines.flow.first
import me.rerere.ai.agent.withRetry
import me.rerere.ai.core.MessageRole
import me.rerere.ai.provider.Model
import me.rerere.ai.provider.ProviderManager
import me.rerere.ai.ui.StreamChunk
import me.rerere.ai.ui.UIMessage
import me.rerere.rikkahub.R
import me.rerere.rikkahub.data.ai.prompts.LOREBOOK_UPDATE_FORMAT_PROMPT
import me.rerere.rikkahub.data.datastore.Settings
import me.rerere.rikkahub.data.datastore.findProvider
import me.rerere.rikkahub.data.model.Conversation
import me.rerere.rikkahub.data.model.Lorebook
import me.rerere.rikkahub.data.model.PromptInjection
import me.rerere.rikkahub.data.repository.ConversationRepository
import me.rerere.rikkahub.service.ChatService
import java.util.Locale
import kotlin.uuid.Uuid

/** 模型建议的一条世界书条目：只有标题、关键词和内容，其余字段沿用已有条目或默认值 */
data class LorebookEntryDraft(
    val title: String,
    val keywords: List<String> = emptyList(),
    val content: String = "",
)

/**
 * Lorebook AutoSuggest：把一本世界书的现有条目和一个对话的完整历史交给模型，让它给出要新增和更新的条目。
 *
 * 只负责请求模型和解析回复，条目怎么交给编辑页面由调用方处理。
 */
class LorebookUpdater(
    private val context: Context,
    private val providerManager: ProviderManager,
    private val usageRecorder: UsageRecorder,
    private val chatService: ChatService,
    private val conversationRepository: ConversationRepository,
) {
    /** 所有对话按更新时间从新到旧；列表不带消息 */
    suspend fun recentConversations(settings: Settings): List<Conversation> =
        settings.assistants
            .flatMap { conversationRepository.getConversationsOfAssistant(it.id).first() }
            .distinctBy { it.id }
            .sortedByDescending { it.updateAt }

    /**
     * 请求模型给出 [lorebook] 基于对话 [conversation] 的条目建议。
     *
     * [onProgress] 在读对话和收到回复时被调用，参数是给用户看的进度文字。
     * 模型或它的提供商找不到、回复读不出条目时抛出异常，提示用户检查设置。
     */
    suspend fun suggest(
        settings: Settings,
        lorebook: Lorebook,
        conversation: Conversation,
        model: Model,
        prompt: String,
        onProgress: (String) -> Unit = {},
    ): List<LorebookEntryDraft> {
        val provider = model.findProvider(settings.providers)
            ?: throw IllegalStateException(context.getString(R.string.lorebook_update_page_error_no_provider))
        val cleanModel = model.copy(tools = emptySet())

        onProgress(context.getString(R.string.lorebook_update_page_loading_chat))
        val full = chatService.getConversation(conversation.id)
            ?: throw IllegalStateException(context.getString(R.string.lorebook_update_page_error_no_conversation))
        val transcript = buildLorebookTranscript(
            messages = full.currentMessages,
            maxChars =
            lorebookUpdateTranscriptBudget(cleanModel.contextLength) - lorebook.entries.size * ENTRY_OVERHEAD_CHARS,
        )

        val system = prompt.trim() + "\n\n" + LOREBOOK_UPDATE_FORMAT_PROMPT
        val input = buildLorebookUpdateInput(lorebook, transcript)

        val text = StringBuilder()
        onProgress(context.getString(R.string.lorebook_update_page_loading_wait))
        withRetry(policy = settings.retryPolicy()) {
            text.setLength(0)
            val chunks = usageRecorder.wrap(
                providerManager.getProviderByType(provider),
                UsageTag(UsageSource.LOREBOOK, full.assistantId, full.id),
            ).streamText(
                providerSetting = provider,
                messages = listOf(UIMessage.system(system), UIMessage.user(input)),
                params = backgroundTextGenerationParams(cleanModel, full.id),
            )
            chunks.collect { chunk ->
                if (chunk is StreamChunk.TextDelta && chunk.text.isNotEmpty()) {
                    text.append(chunk.text)
                    onProgress(
                        context.getString(R.string.lorebook_update_page_loading_receive, text.length)
                    )
                }
            }
        }

        val drafts = parseLorebookEntryDrafts(text.toString())
        if (drafts.isEmpty() && text.contains("<entry")) {
            throw IllegalStateException(context.getString(R.string.lorebook_update_page_error_unreadable))
        }
        return drafts
    }

    private companion object {
        // 每条已有条目在 <entry> 标签和标题上的开销，从对话的预算里扣掉
        const val ENTRY_OVERHEAD_CHARS = 400
    }
}

/** 一条建议；[isUpdate] 为 true 时 [existing] 是标题对应的那条已有条目 */
data class LorebookSuggestion(
    val id: Uuid = Uuid.random(),
    val draft: LorebookEntryDraft,
    val isUpdate: Boolean,
    val existing: PromptInjection.RegexInjection? = null,
)

/** 对话历史的字符预算：按模型上下文窗口估算，留出世界书、提示词和回复的余量 */
internal fun lorebookUpdateTranscriptBudget(contextLength: Int): Int =
    (contextLength.toLong() * CHARS_PER_TOKEN * TRANSCRIPT_SHARE).toInt().coerceIn(
        MIN_TRANSCRIPT_CHARS,
        MAX_TRANSCRIPT_CHARS
    )

private const val CHARS_PER_TOKEN = 3
private const val TRANSCRIPT_SHARE = 0.6
private const val MIN_TRANSCRIPT_CHARS = 30_000
private const val MAX_TRANSCRIPT_CHARS = 600_000

/** 转成文本的对话历史；[omittedMessages] 是因为超出预算没带上的消息数 */
data class LorebookTranscript(val text: String, val omittedMessages: Int)

/**
 * 把对话转成给模型看的文本，每条消息一行角色加正文。
 *
 * 只保留用户和助手的文字，工具调用、思考过程和压缩摘要都不带；总长超过 [maxChars] 时从最早的消息开始省略，
 * 至少带上最后一条。
 */
internal fun buildLorebookTranscript(messages: List<UIMessage>, maxChars: Int): LorebookTranscript {
    val lines = messages
        .filter { it.role == MessageRole.USER || it.role == MessageRole.ASSISTANT }
        .filterNot { it.isContextCheckpoint }
        .mapNotNull { message ->
            val text = message.toText().trim()
            if (text.isEmpty()) return@mapNotNull null
            val role = if (message.role == MessageRole.USER) "{{user}}" else "{{char}}"
            "$role: $text"
        }
    val kept = ArrayList<String>()
    var length = 0
    for (line in lines.asReversed()) {
        if (kept.isNotEmpty() && length + line.length > maxChars) break
        kept.add(line)
        length += line.length
    }
    val body = kept.asReversed().joinToString("\n\n")
    return LorebookTranscript(body, omittedMessages = lines.size - kept.size)
}

/** 发给模型的输入：现有条目在前，对话历史在后，和要求的回复用同一种格式 */
internal fun buildLorebookUpdateInput(lorebook: Lorebook, transcript: LorebookTranscript): String = buildString {
    appendLine("<lorebook name=\"${xmlAttribute(lorebook.name)}\">")
    if (lorebook.entries.isEmpty()) {
        appendLine("(no entries yet)")
    }
    lorebook.entries.forEach { entry ->
        appendLine(renderEntry(LorebookEntryDraft(entry.name, entry.keywords, entry.content)))
    }
    appendLine("</lorebook>")
    appendLine()
    appendLine("<story>")
    if (transcript.omittedMessages > 0) {
        appendLine("(${transcript.omittedMessages} earlier messages omitted)")
    }
    appendLine(transcript.text.ifBlank { "(the conversation is empty)" })
    appendLine("</story>")
}.trimEnd()

private fun renderEntry(draft: LorebookEntryDraft): String = buildString {
    appendLine("<entry>")
    appendLine("<title>${draft.title}</title>")
    appendLine("<keys>${draft.keywords.joinToString(", ")}</keys>")
    append("<content>")
    append(draft.content.trim())
    appendLine("</content>")
    append("</entry>")
}

private fun xmlAttribute(value: String): String = value
    .replace("&", "&amp;")
    .replace("<", "&lt;")
    .replace(">", "&gt;")
    .replace("\"", "&quot;")
    .replace("\n", " ")

private val ENTRY_REGEX = Regex("<entry>.*?</entry>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
private val TITLE_REGEX = Regex("<title>(.*?)</title>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
private val KEYS_REGEX = Regex("<keys>(.*?)</keys>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
private val CONTENT_REGEX =
    Regex("<content>(.*?)</content>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
private val FENCE_REGEX = Regex("^\\s*```[a-zA-Z]*\\s*|\\s*```\\s*$")

/**
 * 从模型回复里读出条目。允许回复前后带说明文字或代码块围栏，缺标题或内容的块跳过；同一标题出现多次时取最后一个。
 */
internal fun parseLorebookEntryDrafts(text: String): List<LorebookEntryDraft> {
    val cleaned = text.replace(FENCE_REGEX, "")
    val drafts = LinkedHashMap<String, LorebookEntryDraft>()
    ENTRY_REGEX.findAll(cleaned).forEach { match ->
        val block = match.value
        val title = block.find(TITLE_REGEX)?.trim().orEmpty()
        val content = block.find(CONTENT_REGEX)?.trim().orEmpty()
        if (title.isEmpty() || content.isEmpty()) return@forEach
        val keys = KEYS_REGEX.find(block)?.groupValues?.get(1)
            ?.orEmpty()
            ?.split(',', '\n')
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            .orEmpty()
        drafts[normalizeLorebookTitle(title)] = LorebookEntryDraft(title, keys.distinct(), content)
    }
    return drafts.values.toList()
}

private fun String.find(regex: Regex): String? = regex.find(this)?.groupValues?.getOrNull(1)

/** 标题的比对形式：去掉首尾空白、压掉连续空白、不分大小写 */
internal fun normalizeLorebookTitle(
    title: String
): String = title.trim().replace(WhitespaceRegex, " ").lowercase(Locale.ROOT)

private val WhitespaceRegex = Regex("\\s+")

/**
 * 把建议并进条目列表，用于把 AutoSuggest 页面导入的条目交给编辑页面。
 *
 * 标题能对上已有条目的只换内容和关键词（[draft] 上的关键词应当已经和已有条目合并过，见 [matchLorebookSuggestions]），
 * 其余字段（顺序、优先级、注入位置等）保持原样；对不上的作为新条目加在末尾。标题不会写回已有条目。
 */
fun applyLorebookEntryDrafts(
    entries: List<PromptInjection.RegexInjection>,
    drafts: List<LorebookEntryDraft>,
): List<PromptInjection.RegexInjection> {
    val result = entries.toMutableList()
    drafts.forEach { draft ->
        val index = result.indexOfFirst { normalizeLorebookTitle(it.name) == normalizeLorebookTitle(draft.title) }
        if (index >= 0) {
            val existing = result[index]
            // 建议上的关键词已经是和已有条目合并过的（见 matchLorebookSuggestions），用户可能还删过，原样采用
            result[index] = existing.copy(keywords = draft.keywords, content = draft.content)
        } else {
            result += PromptInjection.RegexInjection(
                name = draft.title,
                keywords = draft.keywords,
                content = draft.content,
            )
        }
    }
    return result
}

/** 标题能对上 [entries] 里某条的建议算更新，其余算新增 */
fun matchLorebookSuggestions(
    entries: List<PromptInjection.RegexInjection>,
    drafts: List<LorebookEntryDraft>,
): List<LorebookSuggestion> = drafts.map { draft ->
    val existing = entries.find { normalizeLorebookTitle(it.name) == normalizeLorebookTitle(draft.title) }
    LorebookSuggestion(
        draft = if (existing == null) {
            draft
        } else {
            // 更新时给用户看合并后的关键词，导入前可以再删
            draft.copy(keywords = (existing.keywords + draft.keywords).distinct())
        },
        isUpdate = existing != null,
        existing = existing,
    )
}
