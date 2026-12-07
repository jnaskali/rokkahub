package me.rerere.rikkahub.ui.pages.assistant.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.Add01
import me.rerere.hugeicons.stroke.Workflow
import me.rerere.rikkahub.R
import me.rerere.rikkahub.Screen
import me.rerere.rikkahub.data.model.Workflow
import me.rerere.rikkahub.data.model.WorkflowTrigger
import me.rerere.rikkahub.ui.components.ai.ExtensionEmptyState
import me.rerere.rikkahub.ui.components.nav.BackButton
import me.rerere.rikkahub.ui.components.workflow.WorkflowCard
import me.rerere.rikkahub.ui.context.LocalNavController
import me.rerere.rikkahub.ui.theme.CustomColors
import me.rerere.ui.components.RikkaConfirmDialog
import org.koin.androidx.compose.koinViewModel
import org.koin.core.parameter.parametersOf
import kotlin.uuid.Uuid
import me.rerere.rikkahub.utils.plus

// Rokka (downstream feature): Workflows

/** The workflows of one assistant. Tapping a workflow opens its editor; clone and delete are in its menu. */
@Composable
fun AssistantWorkflowsPage(id: String) {
    val vm: AssistantDetailVM = koinViewModel(parameters = { parametersOf(id) })
    val assistant by vm.assistant.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val navController = LocalNavController.current
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    var deleteTarget by remember { mutableStateOf<Workflow?>(null) }
    // The assistant is a placeholder until the settings load
    val loaded = assistant.id.toString() == id
    val placeNames = settings.places.associate { it.id to it.name }

    fun replaceWorkflows(workflows: List<Workflow>) {
        val current = vm.assistant.value
        if (current.id.toString() == id) vm.update(current.copy(workflows = workflows))
    }

    fun create() {
        if (!loaded) return
        val created = Workflow()
        replaceWorkflows(vm.assistant.value.workflows + created)
        navController.navigate(Screen.AssistantWorkflowDetail(id, created.id.toString()))
    }

    Scaffold(
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text(stringResource(R.string.assistant_page_tab_workflows)) },
                navigationIcon = { BackButton() },
                scrollBehavior = scrollBehavior,
                colors = CustomColors.topBarColors,
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = ::create) {
                Icon(HugeIcons.Add01, contentDescription = stringResource(R.string.workflow_page_add))
            }
        },
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = CustomColors.topBarColors.containerColor,
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = innerPadding + PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (assistant.workflows.isEmpty()) {
                item {
                    ExtensionEmptyState(
                        message = stringResource(R.string.workflow_page_empty_title),
                        description = stringResource(R.string.workflow_page_empty_hint),
                        buttonText = stringResource(R.string.workflow_page_add),
                        onAction = ::create,
                        icon = HugeIcons.Workflow,
                    )
                }
            }

            items(assistant.workflows, key = { it.id }) { workflow ->
                WorkflowCard(
                    workflow = workflow,
                    placeName = (workflow.trigger as? WorkflowTrigger.Geofence)?.let { placeNames[it.placeId] },
                    onClick = { navController.navigate(Screen.AssistantWorkflowDetail(id, workflow.id.toString())) },
                    onClone = {
                        if (loaded) {
                            val base = workflow.name.ifBlank { workflow.prompt }
                            replaceWorkflows(
                                vm.assistant.value.workflows + workflow.copy(
                                    id = Uuid.random(),
                                    name = if (base.isBlank()) "" else "$base (Clone)",
                                    enabled = true,
                                    lastRunAt = null,
                                )
                            )
                        }
                    },
                    onDelete = { deleteTarget = workflow },
                )
            }
        }
    }

    RikkaConfirmDialog(
        show = deleteTarget != null,
        title = stringResource(R.string.workflow_page_delete_title),
        confirmText = stringResource(R.string.delete),
        dismissText = stringResource(R.string.cancel),
        onConfirm = {
            deleteTarget?.let { target -> replaceWorkflows(vm.assistant.value.workflows.filterNot { it.id == target.id }) }
            deleteTarget = null
        },
        onDismiss = { deleteTarget = null },
    ) {
        Text(stringResource(R.string.common_delete_confirm_message, deleteTarget?.let { it.name.ifBlank { it.prompt } } ?: ""))
    }
}
