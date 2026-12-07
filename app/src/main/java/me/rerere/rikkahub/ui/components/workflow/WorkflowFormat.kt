package me.rerere.rikkahub.ui.components.workflow

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.Calendar03
import me.rerere.hugeicons.stroke.Clock01
import me.rerere.hugeicons.stroke.Copy01
import me.rerere.hugeicons.stroke.Delete01
import me.rerere.hugeicons.stroke.Location04
import me.rerere.hugeicons.stroke.Repeat
import me.rerere.rikkahub.R
import me.rerere.rikkahub.data.model.GeofenceTransition
import me.rerere.rikkahub.data.model.Workflow
import me.rerere.rikkahub.data.model.WorkflowTrigger
import me.rerere.rikkahub.service.workflow.WorkflowSchedule
import me.rerere.rikkahub.ui.components.ui.CardGroupIcon
import me.rerere.rikkahub.ui.components.ui.ItemAction
import me.rerere.rikkahub.ui.components.ui.ItemActionMenu
import me.rerere.rikkahub.ui.theme.CustomColors
import java.text.DateFormat
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Calendar
import java.util.Date
import java.util.Locale

// Rokka (downstream feature): Workflows

fun WorkflowTrigger.icon(): ImageVector = when (this) {
    is WorkflowTrigger.Scheduled, is WorkflowTrigger.Monthly -> HugeIcons.Calendar03
    is WorkflowTrigger.Interval -> HugeIcons.Repeat
    is WorkflowTrigger.Once -> HugeIcons.Clock01
    is WorkflowTrigger.Geofence -> HugeIcons.Location04
}

/** "08:00" in the device's time format; the raw text when it doesn't parse. */
@Composable
fun formatTime(text: String): String {
    val time = WorkflowSchedule.parseTime(text) ?: return text
    val calendar = Calendar.getInstance().apply { set(2000, Calendar.JANUARY, 1, time.hour, time.minute) }
    return android.text.format.DateFormat.getTimeFormat(LocalContext.current).format(calendar.time)
}

fun dayOfWeek(isoNumber: Int): DayOfWeek? = DayOfWeek.entries.getOrNull(isoNumber - 1)

/** One line describing when the trigger runs, e.g. "Mon, Fri at 08:00" or "When entering Home". */
@Composable
fun WorkflowTrigger.describe(placeName: String? = null): String = when (this) {
    is WorkflowTrigger.Scheduled -> {
        val time = formatTime(time)
        val days = days.sorted().mapNotNull { dayOfWeek(it) }
        if (days.isEmpty()) {
            stringResource(R.string.workflow_schedule_daily, time)
        } else {
            val names = days.joinToString(", ") { it.getDisplayName(TextStyle.SHORT, Locale.getDefault()) }
            stringResource(R.string.workflow_schedule_weekly, names, time)
        }
    }

    is WorkflowTrigger.Interval -> {
        val minutes = minutes.coerceAtLeast(WorkflowSchedule.MIN_INTERVAL_MINUTES)
        if (minutes % 60 == 0) {
            stringResource(R.string.workflow_schedule_interval_hours, minutes / 60)
        } else {
            stringResource(R.string.workflow_schedule_interval_minutes, minutes)
        }
    }

    is WorkflowTrigger.Monthly -> stringResource(
        R.string.workflow_schedule_monthly,
        dayOfMonth.coerceIn(1, 31),
        formatTime(time),
    )

    is WorkflowTrigger.Once -> stringResource(
        R.string.workflow_schedule_once,
        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(at)),
    )

    is WorkflowTrigger.Geofence -> {
        val place = placeName ?: stringResource(R.string.workflow_schedule_unknown_place)
        when (transition) {
            GeofenceTransition.ENTER -> stringResource(R.string.workflow_schedule_geofence_enter, place)
            GeofenceTransition.EXIT -> stringResource(R.string.workflow_schedule_geofence_exit, place)
        }
    }
}

/** A one-shot that has already run; there is nothing left to schedule. */
val Workflow.isSpent: Boolean get() = trigger is WorkflowTrigger.Once && lastRunAt != null

@Composable
fun Workflow.title(): String = name.ifBlank {
    prompt.ifBlank { stringResource(R.string.workflow_page_untitled) }
}

/** A workflow in a list. Tap opens the editor; clone and delete sit in the overflow menu, as on assistants. */
@Composable
fun WorkflowCard(
    workflow: Workflow,
    placeName: String?,
    onClick: () -> Unit,
    onClone: () -> Unit,
    onDelete: () -> Unit,
) {
    val title = workflow.title()
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = CustomColors.listItemColors.containerColor,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CardGroupIcon(
                icon = workflow.trigger.icon(),
                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val schedule = workflow.trigger.describe(placeName)
                val state = when {
                    workflow.isSpent -> stringResource(R.string.workflow_page_done)
                    !workflow.enabled -> stringResource(R.string.workflow_page_disabled)
                    else -> null
                }
                Text(
                    text = if (state != null) "$schedule · $state" else schedule,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (workflow.prompt.isNotBlank() && workflow.prompt != title) {
                    Text(
                        text = workflow.prompt,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            ItemActionMenu(
                actions = listOf(
                    ItemAction(
                        text = stringResource(R.string.assistant_page_clone),
                        icon = HugeIcons.Copy01,
                        onClick = onClone,
                    ),
                    ItemAction(
                        text = stringResource(R.string.delete),
                        icon = HugeIcons.Delete01,
                        destructive = true,
                        onClick = onDelete,
                    ),
                ),
            )
        }
    }
}
