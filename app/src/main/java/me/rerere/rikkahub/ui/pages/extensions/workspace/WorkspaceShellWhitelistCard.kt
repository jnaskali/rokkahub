package me.rerere.rikkahub.ui.pages.extensions.workspace

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.Add01
import me.rerere.hugeicons.stroke.ShieldCheck
import me.rerere.rikkahub.R
import me.rerere.rikkahub.data.ai.tools.ShellCommandWhitelist
import me.rerere.rikkahub.data.db.entity.WorkspaceEntity
import me.rerere.rikkahub.ui.components.ui.CardGroup
import me.rerere.rikkahub.ui.components.ui.CardGroupIcon

/**
 * Rokka: Execute Command 的免审批命令白名单, 在工作区 Basic 页 Tool Approval 下方。
 * 规则写法见 [ShellCommandWhitelist]: 结尾加 `*` 表示任意参数都匹配。
 */
@Composable
internal fun WorkspaceShellWhitelistCard(
    workspace: WorkspaceEntity?,
    onChange: (List<String>) -> Unit,
) {
    val entries = workspace?.shellCommandWhitelist().orEmpty()
    // null: 不显示; -1: 新增; 其余: 编辑对应下标
    var editingIndex by rememberSaveable { mutableStateOf<Int?>(null) }

    CardGroup(
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.workspace_detail_shell_whitelist))
                Text(
                    text = stringResource(R.string.workspace_detail_shell_whitelist_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
    ) {
        entries.forEachIndexed { index, entry ->
            item(
                onClick = { editingIndex = index },
                leadingContent = { CardGroupIcon(HugeIcons.ShieldCheck) },
                headlineContent = {
                    Text(
                        text = entry,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                supportingContent = { Text(entry.describe()) },
            )
        }
        item(
            onClick = if (workspace != null) {
                { editingIndex = -1 }
            } else {
                null
            },
            leadingContent = { CardGroupIcon(HugeIcons.Add01) },
            headlineContent = { Text(stringResource(R.string.workspace_detail_shell_whitelist_add)) },
        )
    }

    editingIndex?.let { index ->
        val editing = entries.getOrNull(index)
        ShellWhitelistEntryDialog(
            initial = editing,
            onDismiss = { editingIndex = null },
            onConfirm = { entry ->
                onChange(if (editing == null) entries + entry else entries.toMutableList().apply { this[index] = entry })
                editingIndex = null
            },
            onDelete = editing?.let {
                {
                    onChange(entries.filterIndexed { i, _ -> i != index })
                    editingIndex = null
                }
            },
        )
    }
}

@Composable
private fun ShellWhitelistEntryDialog(
    initial: String?,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
    onDelete: (() -> Unit)?,
) {
    var value by rememberSaveable { mutableStateOf(initial ?: "") }
    val entry = ShellCommandWhitelist.normalizeEntry(value)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(
                    if (initial == null) R.string.workspace_detail_shell_whitelist_add else R.string.edit
                )
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = value,
                    onValueChange = { value = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.workspace_detail_shell_whitelist_command)) },
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                    singleLine = false,
                    minLines = 1,
                    maxLines = 4,
                )
                // 随输入即时说明这条规则会怎么匹配
                Text(
                    text = if (entry == null) {
                        stringResource(R.string.workspace_detail_shell_whitelist_hint)
                    } else {
                        entry.describe() + "\n" + stringResource(R.string.workspace_detail_shell_whitelist_hint)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { entry?.let(onConfirm) },
                enabled = entry != null,
            ) {
                Text(stringResource(R.string.common_save))
            }
        },
        dismissButton = {
            Row {
                onDelete?.let {
                    TextButton(onClick = it) {
                        Text(stringResource(R.string.common_delete), color = MaterialTheme.colorScheme.error)
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        },
    )
}

@Composable
private fun String.describe(): String = stringResource(
    if (ShellCommandWhitelist.isPrefixEntry(this)) {
        R.string.workspace_detail_shell_whitelist_rule_prefix
    } else {
        R.string.workspace_detail_shell_whitelist_rule_exact
    }
)
