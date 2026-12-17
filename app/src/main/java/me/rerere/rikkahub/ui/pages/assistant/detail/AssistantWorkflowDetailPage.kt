package me.rerere.rikkahub.ui.pages.assistant.detail

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.rerere.hugeicons.HugeIcons
import me.rerere.ai.provider.ModelType
import me.rerere.ai.provider.ProviderSetting
import me.rerere.hugeicons.stroke.PlayCircle
import me.rerere.rikkahub.R
import me.rerere.rikkahub.Screen
import me.rerere.rikkahub.data.datastore.Settings
import me.rerere.rikkahub.data.model.GeofenceTransition
import me.rerere.rikkahub.data.model.Place
import me.rerere.rikkahub.data.model.Workflow
import me.rerere.rikkahub.data.model.WorkflowTrigger
import me.rerere.rikkahub.service.workflow.WorkflowManager
import me.rerere.rikkahub.service.workflow.WorkflowSchedule
import me.rerere.rikkahub.service.workflow.WorkflowScheduler
import me.rerere.rikkahub.ui.components.ai.ModelField
import me.rerere.rikkahub.ui.components.ai.ModelListSheet
import me.rerere.rikkahub.ui.components.ai.rememberModelListState
import me.rerere.rikkahub.ui.components.nav.BackButton
import me.rerere.rikkahub.ui.components.ui.CardGroup
import me.rerere.rikkahub.ui.components.ui.switchItem
import me.rerere.rikkahub.ui.components.workflow.formatTime
import me.rerere.rikkahub.ui.context.LocalNavController
import me.rerere.rikkahub.ui.context.LocalToaster
import me.rerere.rikkahub.ui.theme.CustomColors
import me.rerere.ui.components.Select
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject
import org.koin.core.parameter.parametersOf
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
import kotlin.reflect.KClass
import kotlin.uuid.Uuid
import me.rerere.rikkahub.utils.plus
import android.provider.Settings as SystemSettings

// Rokka (downstream feature): Workflows

private val TRIGGER_TYPES: List<KClass<out WorkflowTrigger>> = listOf(
    WorkflowTrigger.Scheduled::class,
    WorkflowTrigger.Interval::class,
    WorkflowTrigger.Monthly::class,
    WorkflowTrigger.Once::class,
    WorkflowTrigger.Geofence::class,
)

private val INTERVAL_CHOICES_MINUTES = listOf(15, 30, 60, 120, 180, 360, 720)

/** Edits one workflow of an assistant. Changes save immediately, as on the other assistant pages. */
@Composable
fun AssistantWorkflowDetailPage(id: String, workflowId: String) {
    val vm: AssistantDetailVM = koinViewModel(parameters = { parametersOf(id) })
    val assistant by vm.assistant.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val providers by vm.providers.collectAsStateWithLifecycle()
    val workflow = assistant.workflows.find { it.id.toString() == workflowId }
    val toaster = LocalToaster.current
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Scaffold(
        topBar = {
            LargeFlexibleTopAppBar(
                title = {
                    Text(workflow?.name?.ifBlank { stringResource(R.string.workflow_page_untitled) } ?: "")
                },
                navigationIcon = { BackButton() },
                scrollBehavior = scrollBehavior,
                colors = CustomColors.topBarColors,
            )
        },
        floatingActionButton = {
            if (workflow != null) {
                val workflowManager: WorkflowManager = koinInject()
                val started = stringResource(R.string.workflow_page_started)
                ExtendedFloatingActionButton(
                    onClick = {
                        workflowManager.runNow(assistant.id, workflow.id)
                        toaster.show(started)
                    },
                    icon = { Icon(HugeIcons.PlayCircle, contentDescription = null) },
                    text = { Text(stringResource(R.string.workflow_editor_run_now)) },
                )
            }
        },
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = CustomColors.topBarColors.containerColor,
    ) { innerPadding ->
        if (workflow != null) {
            WorkflowEditorContent(
                innerPadding = innerPadding,
                workflow = workflow,
                settings = settings,
                providers = providers,
                onSave = { transform ->
                    // The assistant may have changed since this frame; always edit the latest copy
                    val current = vm.assistant.value
                    current.workflows.find { it.id == workflow.id }?.let { existing ->
                        vm.update(
                            current.copy(workflows = current.workflows.map { if (it.id == existing.id) transform(existing) else it })
                        )
                    }
                },
            )
        }
    }
}

@Composable
private fun WorkflowEditorContent(
    innerPadding: PaddingValues,
    workflow: Workflow,
    settings: Settings,
    providers: List<ProviderSetting>,
    onSave: ((Workflow) -> Workflow) -> Unit,
) {
    val modelListState = rememberModelListState(
        modelId = workflow.chatModelId,
        providers = providers,
        type = ModelType.CHAT,
    )
    ModelListSheet(state = modelListState, onSelect = { model -> onSave { it.copy(chatModelId = model.id) } })
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = innerPadding + PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            CardGroup {
                formItem {
                    OutlinedTextField(
                        value = workflow.name,
                        onValueChange = { text -> onSave { it.copy(name = text) } },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.workflow_editor_name)) },
                        placeholder = { Text(stringResource(R.string.workflow_editor_name_hint)) },
                        singleLine = true,
                    )
                }
                formItem {
                    OutlinedTextField(
                        value = workflow.prompt,
                        onValueChange = { text -> onSave { it.copy(prompt = text) } },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.workflow_editor_prompt)) },
                        minLines = 3,
                        maxLines = 10,
                    )
                }
            }
        }

        item {
            CardGroup {
                formItem(
                    headlineContent = { Text(stringResource(R.string.workflow_editor_model)) },
                    supportingContent = { Text(stringResource(R.string.workflow_editor_model_desc)) },
                ) {
                    ModelField(
                        model = modelListState.currentModel,
                        onClick = { modelListState.open() },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = stringResource(R.string.workflow_editor_model_assistant),
                        onClear = if (workflow.chatModelId != null) {
                            { onSave { it.copy(chatModelId = null) } }
                        } else {
                            null
                        },
                    )
                }
            }
        }

        item {
            TriggerGroup(workflow = workflow, places = settings.places, onSave = onSave)
        }

        item {
            CardGroup {
                switchItem(
                    checked = workflow.enabled,
                    onCheckedChange = { checked -> onSave { it.copy(enabled = checked) } },
                    headlineContent = { Text(stringResource(R.string.workflow_editor_enabled)) },
                )
            }
        }

        item {
            Text(
                text = stringResource(R.string.workflow_editor_tools_note),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun TriggerGroup(
    workflow: Workflow,
    places: List<Place>,
    onSave: ((Workflow) -> Workflow) -> Unit,
) {
    val trigger = workflow.trigger
    val navController = LocalNavController.current
    val context = LocalContext.current
    // Checked again whenever the page comes back, such as from the system's alarm settings
    var exactAllowed by remember { mutableStateOf(WorkflowScheduler.canUseExactAlarms(context)) }
    LifecycleResumeEffect(Unit) {
        exactAllowed = WorkflowScheduler.canUseExactAlarms(context)
        onPauseOrDispose { }
    }

    CardGroup {
        formItem(headlineContent = { Text(stringResource(R.string.workflow_editor_trigger)) }) {
            Select(
                options = TRIGGER_TYPES,
                selectedOption = trigger::class,
                onOptionSelected = { type ->
                    val next = when (type) {
                        WorkflowTrigger.Scheduled::class -> WorkflowTrigger.Scheduled(time = startTimeOf(trigger))
                        WorkflowTrigger.Interval::class -> WorkflowTrigger.Interval()
                        WorkflowTrigger.Monthly::class -> WorkflowTrigger.Monthly(time = startTimeOf(trigger))
                        WorkflowTrigger.Once::class -> WorkflowTrigger.Once(at = defaultOnceAt())
                        else -> WorkflowTrigger.Geofence(placeId = places.firstOrNull()?.id ?: Uuid.NIL)
                    }
                    onSave { it.copy(trigger = next) }
                },
                modifier = Modifier.fillMaxWidth(),
                optionToString = { triggerTypeLabel(it) },
            )
        }

        when (trigger) {
            is WorkflowTrigger.Scheduled -> {
                formItem(headlineContent = { Text(stringResource(R.string.workflow_editor_time)) }) {
                    TimeField(trigger.time) { time -> onSave { it.copy(trigger = (it.trigger as WorkflowTrigger.Scheduled).copy(time = time)) } }
                }
                formItem(
                    headlineContent = { Text(stringResource(R.string.workflow_editor_days)) },
                    supportingContent = { Text(stringResource(R.string.workflow_editor_days_hint)) },
                ) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DayOfWeek.entries.forEach { day ->
                            FilterChip(
                                selected = day.value in trigger.days,
                                onClick = {
                                    onSave {
                                        val current = it.trigger as WorkflowTrigger.Scheduled
                                        it.copy(trigger = current.copy(days = if (day.value in current.days) current.days - day.value else current.days + day.value))
                                    }
                                },
                                label = { Text(day.getDisplayName(TextStyle.SHORT, Locale.getDefault())) },
                            )
                        }
                    }
                }
            }

            is WorkflowTrigger.Interval -> {
                formItem(headlineContent = { Text(stringResource(R.string.workflow_editor_every)) }) {
                    val choices = (INTERVAL_CHOICES_MINUTES + trigger.minutes).distinct().sorted()
                    Select(
                        options = choices,
                        selectedOption = trigger.minutes,
                        onOptionSelected = { minutes ->
                            onSave { it.copy(trigger = WorkflowTrigger.Interval(minutes = minutes)) }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        optionToString = { intervalLabel(it) },
                    )
                }
            }

            is WorkflowTrigger.Monthly -> {
                formItem(headlineContent = { Text(stringResource(R.string.workflow_editor_time)) }) {
                    TimeField(trigger.time) { time -> onSave { it.copy(trigger = (it.trigger as WorkflowTrigger.Monthly).copy(time = time)) } }
                }
                formItem(
                    headlineContent = { Text(stringResource(R.string.workflow_editor_day_of_month)) },
                    supportingContent = { Text(stringResource(R.string.workflow_editor_day_of_month_hint)) },
                ) {
                    Select(
                        options = (1..31).toList(),
                        selectedOption = trigger.dayOfMonth.coerceIn(1, 31),
                        onOptionSelected = { day -> onSave { it.copy(trigger = (it.trigger as WorkflowTrigger.Monthly).copy(dayOfMonth = day)) } },
                        modifier = Modifier.fillMaxWidth(),
                        optionToString = { it.toString() },
                    )
                }
            }

            is WorkflowTrigger.Once -> {
                formItem(headlineContent = { Text(stringResource(R.string.workflow_editor_date)) }) {
                    DateField(trigger.at) { millis -> onSave { it.copy(trigger = WorkflowTrigger.Once(at = millis)) } }
                }
                formItem(headlineContent = { Text(stringResource(R.string.workflow_editor_time)) }) {
                    val time = remember(trigger.at) { Instant.ofEpochMilli(trigger.at).atZone(ZoneId.systemDefault()).toLocalTime().withSecond(0).withNano(0).toString() }
                    TimeField(time) { text ->
                        WorkflowSchedule.parseTime(text)?.let { parsed ->
                            val date = Instant.ofEpochMilli(trigger.at).atZone(ZoneId.systemDefault()).toLocalDate()
                            onSave { it.copy(trigger = WorkflowTrigger.Once(at = date.atTime(parsed).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli())) }
                        }
                    }
                }
            }

            is WorkflowTrigger.Geofence -> {
                formItem(
                    headlineContent = { Text(stringResource(R.string.workflow_editor_place)) },
                    supportingContent = { Text(stringResource(R.string.workflow_editor_place_hint)) },
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (places.isEmpty()) {
                            TextButton(onClick = { navController.navigate(Screen.SettingPlaces) }) {
                                Text(stringResource(R.string.workflow_page_places))
                            }
                        } else {
                            Select(
                                options = places,
                                selectedOption = places.find { it.id == trigger.placeId } ?: places.first(),
                                onOptionSelected = { place -> onSave { it.copy(trigger = WorkflowTrigger.Geofence(placeId = place.id, transition = (it.trigger as WorkflowTrigger.Geofence).transition)) } },
                                modifier = Modifier.fillMaxWidth(),
                                optionToString = { it.name.ifBlank { it.id.toString() } },
                            )
                        }
                    }
                }
                formItem(headlineContent = { Text(stringResource(R.string.workflow_editor_transition)) }) {
                    Select(
                        options = GeofenceTransition.entries,
                        selectedOption = trigger.transition,
                        onOptionSelected = { transition ->
                            onSave { it.copy(trigger = WorkflowTrigger.Geofence(placeId = (it.trigger as WorkflowTrigger.Geofence).placeId, transition = transition)) }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        optionToString = { transitionLabel(it) },
                    )
                }
            }
        }

        if (WorkflowSchedule.isTimeBased(trigger)) {
            switchItem(
                checked = workflow.skipIfLate,
                onCheckedChange = { checked -> onSave { it.copy(skipIfLate = checked) } },
                headlineContent = { Text(stringResource(R.string.workflow_editor_skip_if_late)) },
                supportingContent = { Text(stringResource(R.string.workflow_editor_skip_if_late_desc)) },
            )

            switchItem(
                checked = workflow.precise,
                onCheckedChange = { checked -> onSave { it.copy(precise = checked) } },
                headlineContent = { Text(stringResource(R.string.workflow_editor_precise)) },
                supportingContent = { Text(stringResource(R.string.workflow_editor_precise_desc)) },
            )
            if (workflow.precise && !exactAllowed) {
                formItem(
                    supportingContent = { Text(stringResource(R.string.workflow_editor_precise_denied)) },
                ) {
                    TextButton(onClick = {
                        runCatching {
                            context.startActivity(
                                Intent(
                                    SystemSettings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                                    Uri.parse("package:${context.packageName}")
                                )
                            )
                        }
                    }) {
                        Text(stringResource(R.string.workflow_editor_precise_allow))
                    }
                }
            }
        }
    }
}

@Composable
private fun triggerTypeLabel(type: KClass<out WorkflowTrigger>): String = when (type) {
    WorkflowTrigger.Scheduled::class -> stringResource(R.string.workflow_trigger_scheduled)
    WorkflowTrigger.Interval::class -> stringResource(R.string.workflow_trigger_interval)
    WorkflowTrigger.Monthly::class -> stringResource(R.string.workflow_trigger_monthly)
    WorkflowTrigger.Once::class -> stringResource(R.string.workflow_trigger_once)
    else -> stringResource(R.string.workflow_trigger_geofence)
}

@Composable
private fun transitionLabel(transition: GeofenceTransition): String = when (transition) {
    GeofenceTransition.ENTER -> stringResource(R.string.workflow_trigger_enter)
    GeofenceTransition.EXIT -> stringResource(R.string.workflow_trigger_exit)
}

@Composable
private fun intervalLabel(minutes: Int): String {
    val minutesText = stringResource(R.string.workflow_schedule_interval_minutes, minutes)
    return if (minutes % 60 == 0) stringResource(R.string.workflow_schedule_interval_hours, minutes / 60) else minutesText
}

/** The time of the current trigger when it has one, so switching between types keeps it. */
private fun startTimeOf(trigger: WorkflowTrigger): String = when (trigger) {
    is WorkflowTrigger.Scheduled -> trigger.time
    is WorkflowTrigger.Monthly -> trigger.time
    is WorkflowTrigger.Once -> Instant.ofEpochMilli(trigger.at).atZone(ZoneId.systemDefault()).toLocalTime().withSecond(0).withNano(0).toString()
    else -> "08:00"
}

private fun defaultOnceAt(): Long = LocalDate.now().plusDays(1).atTime(8, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

/** A button showing the time that opens the Material 3 time picker. */
@Composable
private fun TimeField(value: String, onChange: (String) -> Unit) {
    var showPicker by remember { mutableStateOf(false) }
    val parsed = WorkflowSchedule.parseTime(value) ?: LocalTime.of(8, 0)
    TextButton(onClick = { showPicker = true }) {
        Text(formatTime(value), style = MaterialTheme.typography.bodyLarge)
    }
    if (showPicker) {
        val state = rememberTimePickerState(initialHour = parsed.hour, initialMinute = parsed.minute, is24Hour = is24HourFormat())
        AlertDialog(
            onDismissRequest = { showPicker = false },
            confirmButton = {
                TextButton(onClick = {
                    onChange(LocalTime.of(state.hour, state.minute).toString())
                    showPicker = false
                }) { Text(stringResource(R.string.confirm)) }
            },
            dismissButton = { TextButton(onClick = { showPicker = false }) { Text(stringResource(R.string.cancel)) } },
            text = { TimePicker(state = state) },
        )
    }
}

/** A button showing the date that opens the Material 3 date picker. */
@Composable
private fun DateField(valueMillis: Long, onChange: (Long) -> Unit) {
    var showPicker by remember { mutableStateOf(false) }
    val zone = ZoneId.systemDefault()
    val formatted = remember(valueMillis) {
        LocalDate.ofInstant(Instant.ofEpochMilli(valueMillis), zone).format(java.time.format.DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.MEDIUM))
    }
    TextButton(onClick = { showPicker = true }) {
        Text(formatted, style = MaterialTheme.typography.bodyLarge)
    }
    if (showPicker) {
        val state = rememberDatePickerState(initialSelectedDateMillis = valueMillis)
        DatePickerDialog(
            onDismissRequest = { showPicker = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { utcMillis ->
                        // The picker reports UTC midnight; keep the time of day of the current value
                        val date = Instant.ofEpochMilli(utcMillis).atZone(ZoneId.of("UTC")).toLocalDate()
                        val time = Instant.ofEpochMilli(valueMillis).atZone(zone).toLocalTime()
                        onChange(date.atTime(time).atZone(zone).toInstant().toEpochMilli())
                    }
                    showPicker = false
                }) { Text(stringResource(R.string.confirm)) }
            },
            dismissButton = { TextButton(onClick = { showPicker = false }) { Text(stringResource(R.string.cancel)) } },
        ) {
            DatePicker(state = state)
        }
    }
}

@Composable
private fun is24HourFormat(): Boolean = android.text.format.DateFormat.is24HourFormat(LocalContext.current)
