package me.rerere.rikkahub.ui.pages.setting

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.Add01
import me.rerere.hugeicons.stroke.MapPin
import me.rerere.hugeicons.stroke.Workflow
import me.rerere.rikkahub.R
import me.rerere.rikkahub.Screen
import me.rerere.rikkahub.data.model.Assistant
import me.rerere.rikkahub.data.model.Workflow
import me.rerere.rikkahub.data.model.WorkflowTrigger
import me.rerere.rikkahub.ui.components.ai.ExtensionEmptyState
import me.rerere.rikkahub.ui.components.nav.BackButton
import me.rerere.rikkahub.ui.components.ui.CardGroup
import me.rerere.rikkahub.ui.components.ui.CardGroupIcon
import me.rerere.rikkahub.ui.components.ui.UIAvatar
import me.rerere.rikkahub.ui.components.workflow.WorkflowCard
import me.rerere.rikkahub.ui.context.LocalNavController
import me.rerere.rikkahub.ui.theme.CustomColors
import me.rerere.ui.components.RikkaConfirmDialog
import org.koin.androidx.compose.koinViewModel
import kotlin.uuid.Uuid
import me.rerere.rikkahub.utils.plus

// Rokka (downstream feature): Workflows

private data class WorkflowTarget(val assistantId: Uuid, val workflow: Workflow)

/** Every workflow in the app, grouped under the assistant that owns it. Assistants without workflows are left out. */
@Composable
fun SettingWorkflowsPage(vm: SettingVM = koinViewModel()) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val navController = LocalNavController.current
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    var deleteTarget by remember { mutableStateOf<WorkflowTarget?>(null) }
    var showAssistantPicker by remember { mutableStateOf(false) }
    val assistantsWithWorkflows = settings.assistants.filter { it.workflows.isNotEmpty() }
    val placeNames = settings.places.associate { it.id to it.name }

    // The transform runs on the latest settings inside the store, so it stays atomic
    fun changeWorkflows(assistantId: Uuid, transform: (List<Workflow>) -> List<Workflow>) {
        vm.updateSettings { current ->
            current.copy(
                assistants = current.assistants.map { assistant ->
                    if (assistant.id == assistantId) assistant.copy(workflows = transform(assistant.workflows)) else assistant
                }
            )
        }
    }

    fun create(assistant: Assistant) {
        val created = Workflow()
        changeWorkflows(assistant.id) { it + created }
        showAssistantPicker = false
        navController.navigate(Screen.AssistantWorkflowDetail(assistant.id.toString(), created.id.toString()))
    }

    Scaffold(
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text(stringResource(R.string.setting_page_workflows)) },
                navigationIcon = { BackButton() },
                scrollBehavior = scrollBehavior,
                colors = CustomColors.topBarColors,
            )
        },
        floatingActionButton = {
            if (settings.assistants.isNotEmpty()) {
                FloatingActionButton(onClick = { showAssistantPicker = true }) {
                    Icon(HugeIcons.Add01, contentDescription = stringResource(R.string.workflow_page_add))
                }
            }
        },
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = CustomColors.topBarColors.containerColor,
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = innerPadding + PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item("places") {
                val containerColor = MaterialTheme.colorScheme.tertiaryContainer
                val contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                CardGroup {
                    item(
                        onClick = { navController.navigate(Screen.SettingPlaces) },
                        leadingContent = { CardGroupIcon(HugeIcons.MapPin, containerColor = containerColor, contentColor = contentColor) },
                        supportingContent = { Text(stringResource(R.string.workflow_page_places_desc)) },
                        headlineContent = { Text(stringResource(R.string.workflow_page_places)) },
                    )
                }
            }

            if (assistantsWithWorkflows.isEmpty()) {
                item("empty") {
                    ExtensionEmptyState(
                        message = stringResource(R.string.workflow_page_empty_title),
                        description = stringResource(R.string.workflow_page_empty_hint),
                        buttonText = stringResource(R.string.workflow_page_add),
                        onAction = { showAssistantPicker = true },
                        icon = HugeIcons.Workflow,
                    )
                }
            }

            assistantsWithWorkflows.forEach { assistant ->
                item("assistant_${assistant.id}") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.large)
                                .clickable { navController.navigate(Screen.AssistantDetail(assistant.id.toString())) }
                                .padding(horizontal = 4.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            UIAvatar(
                                name = assistant.name,
                                value = assistant.avatar,
                                modifier = Modifier.padding(start = 4.dp),
                            )
                            Text(
                                text = assistant.name,
                                style = MaterialTheme.typography.titleMediumEmphasized,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        assistant.workflows.forEach { workflow ->
                            WorkflowCard(
                                workflow = workflow,
                                placeName = (workflow.trigger as? WorkflowTrigger.Geofence)?.let { placeNames[it.placeId] },
                                onClick = {
                                    navController.navigate(Screen.AssistantWorkflowDetail(assistant.id.toString(), workflow.id.toString()))
                                },
                                onClone = {
                                    val base = workflow.name.ifBlank { workflow.prompt }
                                    changeWorkflows(assistant.id) { workflows ->
                                        workflows + workflow.copy(
                                            id = Uuid.random(),
                                            name = if (base.isBlank()) "" else "$base (Clone)",
                                            enabled = true,
                                            lastRunAt = null,
                                        )
                                    }
                                },
                                onDelete = { deleteTarget = WorkflowTarget(assistant.id, workflow) },
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAssistantPicker) {
        AlertDialog(
            onDismissRequest = { showAssistantPicker = false },
            title = { Text(stringResource(R.string.workflow_page_choose_assistant)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(R.string.workflow_page_choose_assistant_desc),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    LazyColumn {
                        items(settings.assistants, key = { it.id }) { assistant ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(MaterialTheme.shapes.large)
                                    .clickable { create(assistant) }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                RadioButton(selected = false, onClick = null)
                                Text(
                                    text = assistant.name,
                                    style = MaterialTheme.typography.bodyLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showAssistantPicker = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }

    RikkaConfirmDialog(
        show = deleteTarget != null,
        title = stringResource(R.string.workflow_page_delete_title),
        confirmText = stringResource(R.string.delete),
        dismissText = stringResource(R.string.cancel),
        onConfirm = {
            deleteTarget?.let { target ->
                changeWorkflows(target.assistantId) { workflows -> workflows.filterNot { it.id == target.workflow.id } }
            }
            deleteTarget = null
        },
        onDismiss = { deleteTarget = null },
    ) {
        val name = deleteTarget?.workflow?.let { it.name.ifBlank { it.prompt } } ?: ""
        Text(stringResource(R.string.common_delete_confirm_message, name))
    }
}
