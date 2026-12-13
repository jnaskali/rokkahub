package me.rerere.rikkahub.ui.pages.extensions

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.rerere.ai.provider.ModelType
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.Add01
import me.rerere.hugeicons.stroke.ArrowRight01
import me.rerere.hugeicons.stroke.Cancel01
import me.rerere.hugeicons.stroke.Delete01
import me.rerere.hugeicons.stroke.Download04
import me.rerere.hugeicons.stroke.Edit03
import me.rerere.hugeicons.stroke.Message02
import me.rerere.hugeicons.stroke.PencilEdit01
import me.rerere.hugeicons.stroke.Sparkles
import me.rerere.rikkahub.R
import me.rerere.rikkahub.data.ai.LorebookEntryDraft
import me.rerere.rikkahub.data.ai.LorebookSuggestion
import me.rerere.rikkahub.data.datastore.Settings
import me.rerere.rikkahub.data.model.Assistant
import me.rerere.rikkahub.data.model.Avatar
import me.rerere.rikkahub.data.model.Conversation
import me.rerere.rikkahub.ui.components.ai.ModelSelector
import me.rerere.rikkahub.ui.components.nav.BackButton
import me.rerere.rikkahub.ui.components.ui.CardGroup
import me.rerere.rikkahub.ui.components.ui.CardGroupIcon
import me.rerere.rikkahub.ui.components.ui.Tag
import me.rerere.rikkahub.ui.components.ui.TagType
import me.rerere.rikkahub.ui.components.ui.UIAvatar
import me.rerere.rikkahub.ui.context.LocalNavController
import me.rerere.rikkahub.ui.pages.home.expressiveShape
import me.rerere.rikkahub.ui.theme.CustomColors
import me.rerere.rikkahub.ui.theme.extendColors
import me.rerere.rikkahub.utils.plus
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject
import org.koin.core.parameter.parametersOf
import java.text.DateFormat
import java.util.Date
import kotlin.uuid.Uuid

/**
 * Lorebook AutoSuggest：把一个对话的历史和世界书的现有条目交给模型，列出它建议新增和更新的条目。
 *
 * 导入的条目交给世界书编辑页面作为草稿，在那里确认后才保存。
 */
@Composable
fun LorebookUpdatePage(lorebookId: String) {
    val vm: LorebookUpdateVM = koinViewModel(parameters = { parametersOf(Uuid.parse(lorebookId)) })
    val state by vm.state.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val navController = LocalNavController.current
    val assistantsById = remember(settings.assistants) { settings.assistants.associateBy { it.id } }
    var showConversationPicker by rememberSaveable { mutableStateOf(false) }
    var showPromptEditor by rememberSaveable { mutableStateOf(false) }
    var editing by remember { mutableStateOf<LorebookSuggestion?>(null) }

    LaunchedEffect(Unit) {
        vm.close.collect { navController.popBackStack() }
    }

    Scaffold(
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text(stringResource(R.string.lorebook_update_page_title)) },
                navigationIcon = { BackButton() },
                colors = CustomColors.topBarColors,
            )
        },
        containerColor = CustomColors.topBarColors.containerColor,
    ) { innerPadding ->
        if (state.generating) {
            GeneratingState(
                progress = state.progress,
                onCancel = vm::cancel,
                modifier = Modifier.padding(innerPadding),
            )
            return@Scaffold
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item(key = "source") {
                CardGroup(title = { Text(stringResource(R.string.lorebook_update_page_source)) }) {
                    val conversation = state.conversations.find { it.id == state.conversationId }
                    val selectedAssistant = conversation?.let { assistantsById[it.assistantId] }
                    item(
                        onClick = { showConversationPicker = true },
                        leadingContent = {
                            if (conversation != null) {
                                AssistantPickerAvatar(
                                    assistant = selectedAssistant,
                                    onClick = { showConversationPicker = true },
                                )
                            } else {
                                CardGroupIcon(
                                    HugeIcons.Message02,
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            }
                        },
                        headlineContent = {
                            Text(
                                conversation?.title?.ifBlank { null }
                                    ?: stringResource(R.string.lorebook_update_page_conversation_pick)
                            )
                        },
                        supportingContent = { conversation?.let { Text(conversationSubtitle(it, selectedAssistant?.name)) } },
                        trailingContent = {
                            Icon(HugeIcons.ArrowRight01, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                    )
                    formItem(
                        headlineContent = { Text(stringResource(R.string.lorebook_update_page_model)) },
                    ) {
                        ModelSelector(
                            modelId = state.modelId,
                            providers = settings.providers,
                            type = ModelType.CHAT,
                            onSelect = vm::selectModel,
                        )
                    }
                    val prompt = settings.lorebookUpdatePrompt
                    item(
                        onClick = { showPromptEditor = true },
                        leadingContent = {
                            CardGroupIcon(HugeIcons.Edit03, containerColor = MaterialTheme.colorScheme.secondaryContainer, contentColor = MaterialTheme.colorScheme.onSecondaryContainer)
                        },
                        headlineContent = { Text(stringResource(R.string.lorebook_update_page_system_prompt)) },
                        supportingContent = {
                            Text(
                                text = remember(prompt) { prompt.trim().replace(Whitespace, " ") },
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                    )
                }
            }

            item(key = "generate") {
                Button(
                    onClick = vm::generate,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(HugeIcons.Sparkles, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.size(8.dp))
                    Text(stringResource(R.string.lorebook_update_page_generate))
                }
            }

            state.error?.let { error ->
                item(key = "error") {
                    Text(
                        text = error,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }

            if (state.suggestions.isNotEmpty()) {
                // 列表在下面
            } else if (state.finished && state.imported == 0) {
                item(key = "nothing") {
                    SuggestionPlaceholder(
                        title = stringResource(R.string.lorebook_update_page_nothing),
                        description = stringResource(R.string.lorebook_update_page_nothing_desc),
                    )
                }
            } else if (!state.finished && state.error == null) {
                item(key = "hint") {
                    SuggestionPlaceholder(
                        title = null,
                        description = stringResource(R.string.lorebook_update_page_empty_desc),
                    )
                }
            }

            if (state.suggestions.isNotEmpty()) {
                item(key = "suggestions_header") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            stringResource(R.string.lorebook_update_page_suggestions_format, state.suggestions.size),
                            style = MaterialTheme.typography.titleSmallEmphasized,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        FilledTonalButton(onClick = vm::importAll) {
                            Icon(HugeIcons.Download04, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.size(8.dp))
                            Text(stringResource(R.string.lorebook_update_page_import_all))
                        }
                    }
                }
                items(state.suggestions, key = { it.id }) { suggestion ->
                    SuggestionCard(
                        suggestion = suggestion,
                        onImport = {
                            vm.importSuggestion(suggestion)
                        },
                        onEdit = { editing = suggestion },
                        onDelete = { vm.removeSuggestion(suggestion) },
                    )
                }
            }
        }
    }

    if (showConversationPicker) {
        ConversationPickerSheet(
            conversations = state.conversations,
            selectedId = state.conversationId,
            assistants = assistantsById,
            onSelect = {
                showConversationPicker = false
                vm.selectConversation(it)
            },
            onDismiss = { showConversationPicker = false },
        )
    }

    if (showPromptEditor) {
        PromptEditorSheet(
            value = settings.lorebookUpdatePrompt,
            onSave = {
                vm.updatePrompt(it)
                showPromptEditor = false
            },
            onDismiss = { showPromptEditor = false },
        )
    }

    editing?.let { suggestion ->
        SuggestionEditDialog(
            suggestion = suggestion,
            onDismiss = { editing = null },
            onConfirm = { draft ->
                vm.updateSuggestion(suggestion, draft)
                editing = null
            },
        )
    }
}

private val Whitespace = Regex("\\s+")

private fun conversationSubtitle(conversation: Conversation, assistantName: String?): String {
    val date = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
        .format(Date(conversation.updateAt.toEpochMilli()))
    return listOfNotNull(assistantName?.ifBlank { null }, date).joinToString(" · ")
}

// 等模型回复：和聊天消息的加载指示器一样，可以取消
@Composable
private fun GeneratingState(progress: String, onCancel: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        ContainedLoadingIndicator(modifier = Modifier.size(40.dp))
        Spacer(modifier = Modifier.size(16.dp))
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = progress,
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(R.string.lorebook_update_page_loading_slow),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        Spacer(modifier = Modifier.size(16.dp))
        TextButton(onClick = onCancel) {
            Text(stringResource(R.string.cancel))
        }
    }
}

@Composable
private fun SuggestionPlaceholder(title: String?, description: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 24.dp, horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            HugeIcons.Sparkles,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(32.dp),
        )
        title?.let { Text(it, style = MaterialTheme.typography.titleMedium) }
        Text(
            text = description,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun SuggestionCard(
    suggestion: LorebookSuggestion,
    onImport: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    var expanded by rememberSaveable(suggestion.id) { mutableStateOf(false) }
    // 新旧内容的差异视图：新增的字标绿，删掉的划掉
    var showDiff by rememberSaveable(suggestion.id) { mutableStateOf(false) }
    val keywords = suggestion.draft.keywords.joinToString(", ")
    val diff = remember(suggestion.draft.content, suggestion.existing?.content) {
        diffLorebookEntry(suggestion.existing?.content.orEmpty(), suggestion.draft.content)
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Tag(type = if (suggestion.isUpdate) TagType.INFO else TagType.SUCCESS) {
                    Text(
                        stringResource(
                            if (suggestion.isUpdate) R.string.lorebook_update_page_tag_update
                            else R.string.lorebook_update_page_tag_new
                        )
                    )
                }
                Text(
                    text = suggestion.draft.title.ifBlank { stringResource(R.string.prompt_page_unnamed_entry) },
                    style = MaterialTheme.typography.titleSmallEmphasized,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (keywords.isNotBlank()) {
                Text(
                    text = stringResource(R.string.prompt_page_keywords_format, keywords),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = if (expanded) Int.MAX_VALUE else 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded },
            ) {
                if (showDiff) {
                    Text(
                        text = diffAnnotatedString(diff),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                } else {
                    Text(
                        text = suggestion.draft.content,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = if (expanded) Int.MAX_VALUE else 4,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = stringResource(
                            if (expanded) R.string.lorebook_update_page_show_less else R.string.lorebook_update_page_show_more
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = { showDiff = !showDiff }) {
                    Text(
                        stringResource(
                            if (showDiff) R.string.lorebook_update_page_show_entry
                            else R.string.lorebook_update_page_show_diff
                        )
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                IconButton(onClick = onDelete) {
                    Icon(HugeIcons.Delete01, contentDescription = stringResource(R.string.delete))
                }
                IconButton(onClick = onEdit) {
                    Icon(HugeIcons.PencilEdit01, contentDescription = stringResource(R.string.edit))
                }
                FilledTonalButton(onClick = onImport) {
                    Icon(HugeIcons.Download04, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.size(8.dp))
                    Text(stringResource(R.string.lorebook_update_page_import))
                }
            }
        }
    }
}

// 差异视图的文字：新增的标绿，删掉的划掉
@Composable
private fun diffAnnotatedString(parts: List<LorebookDiffPart>): AnnotatedString = buildAnnotatedString {
    val colors = MaterialTheme.extendColors
    parts.forEach { part ->
        when (part.kind) {
            LorebookDiffKind.UNCHANGED -> append(part.text)
            LorebookDiffKind.ADDED -> withStyle(SpanStyle(color = colors.green8, background = colors.green2)) {
                append(part.text)
            }
            LorebookDiffKind.REMOVED -> withStyle(SpanStyle(color = colors.red8, textDecoration = TextDecoration.LineThrough)) {
                append(part.text)
            }
        }
    }
}

@Composable
private fun AssistantPickerAvatar(
    assistant: Assistant?,
    onClick: () -> Unit,
) {
    val name = assistant?.name?.ifBlank { null }
        ?: stringResource(R.string.assistant_page_default_assistant)
    UIAvatar(
        name = name,
        value = assistant?.avatar ?: Avatar.Dummy,
        shape = assistant?.expressiveShape()?.toShape() ?: CircleShape,
        // 头像自己会吃掉点击，转发给整行
        onClick = onClick,
        modifier = Modifier.size(40.dp),
    )
}

@Composable
private fun ConversationPickerSheet(
    conversations: List<Conversation>,
    selectedId: Uuid?,
    assistants: Map<Uuid, Assistant>,
    onSelect: (Conversation) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = stringResource(R.string.lorebook_update_page_conversation_pick),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            )
            if (conversations.isEmpty()) {
                Text(
                    text = stringResource(R.string.lorebook_update_page_conversation_none),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(24.dp),
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(bottom = 24.dp),
                ) {
                    items(conversations, key = { it.id }) { conversation ->
                        val selected = conversation.id == selectedId
                        val assistant = assistants[conversation.assistantId]
                        ListItem(
                            leadingContent = {
                                AssistantPickerAvatar(
                                    assistant = assistant,
                                    onClick = { onSelect(conversation) },
                                )
                            },
                            headlineContent = {
                                Text(
                                    conversation.title.ifBlank { stringResource(R.string.lorebook_update_page_untitled_chat) },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            supportingContent = {
                                Text(conversationSubtitle(conversation, assistant?.name))
                            },
                            trailingContent = {
                                if (selected) {
                                    Icon(HugeIcons.ArrowRight01, contentDescription = null, modifier = Modifier.size(16.dp))
                                }
                            },
                            modifier = Modifier.clickable { onSelect(conversation) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PromptEditorSheet(
    value: String,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    // 改动先留在输入框里，按保存才写进设置并关闭
    var draft by rememberSaveable { mutableStateOf(value) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        // 直接全展开，半展开时键盘会把输入框整个盖住
        sheetState = rememberBottomSheetState(
            initialValue = SheetValue.Hidden,
            enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp)
                .imePadding(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.lorebook_update_page_system_prompt),
                style = MaterialTheme.typography.titleLarge,
            )
            Text(
                text = stringResource(R.string.lorebook_update_page_system_prompt_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = { draft = Settings().lorebookUpdatePrompt }) {
                    Text(stringResource(R.string.setting_model_page_reset_to_default))
                }
                Button(onClick = { onSave(draft) }) {
                    Text(stringResource(R.string.lorebook_update_page_save))
                }
            }
        }
    }
}

// 导入前改标题（更新的是否能改由调用方决定）、关键词和内容
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SuggestionEditDialog(
    suggestion: LorebookSuggestion,
    onDismiss: () -> Unit,
    onConfirm: (LorebookEntryDraft) -> Unit,
) {
    var draft by remember(suggestion.id) { mutableStateOf(suggestion.draft) }
    var newKeyword by remember(suggestion.id) { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.prompt_page_edit_entry)) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .imePadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedTextField(
                    value = draft.title,
                    onValueChange = { draft = draft.copy(title = it) },
                    label = { Text(stringResource(R.string.prompt_page_name)) },
                    // 更新的条目标题用来对应已有条目，改了就变成新增
                    enabled = !suggestion.isUpdate,
                    modifier = Modifier.fillMaxWidth(),
                )

                Text(stringResource(R.string.prompt_page_keywords_label), style = MaterialTheme.typography.titleSmall)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    draft.keywords.forEach { keyword ->
                        InputChip(
                            selected = false,
                            onClick = {},
                            label = { Text(keyword) },
                            trailingIcon = {
                                IconButton(
                                    onClick = { draft = draft.copy(keywords = draft.keywords - keyword) },
                                    modifier = Modifier.size(16.dp),
                                ) {
                                    Icon(HugeIcons.Cancel01, null, modifier = Modifier.size(12.dp))
                                }
                            },
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = newKeyword,
                        onValueChange = { newKeyword = it },
                        label = { Text(stringResource(R.string.prompt_page_new_keyword)) },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                    )
                    IconButton(
                        onClick = {
                            if (newKeyword.isNotBlank()) {
                                draft = draft.copy(keywords = draft.keywords + newKeyword.trim())
                                newKeyword = ""
                            }
                        },
                    ) {
                        Icon(HugeIcons.Add01, stringResource(R.string.prompt_page_add))
                    }
                }

                OutlinedTextField(
                    value = draft.content,
                    onValueChange = { draft = draft.copy(content = it) },
                    label = { Text(stringResource(R.string.prompt_page_injection_content)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 150.dp),
                    minLines = 4,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(draft) },
                enabled = draft.title.isNotBlank() && draft.content.isNotBlank(),
            ) {
                Text(stringResource(R.string.prompt_page_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.prompt_page_cancel))
            }
        },
    )
}
