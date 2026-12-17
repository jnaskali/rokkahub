package me.rerere.rikkahub.data.ai.tools.local

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import me.rerere.ai.core.InputSchema
import me.rerere.ai.core.Tool
import me.rerere.ai.provider.Model
import me.rerere.ai.provider.ModelType
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.data.datastore.Settings
import me.rerere.rikkahub.data.datastore.findModelById
import me.rerere.rikkahub.data.datastore.getAssistantById
import me.rerere.rikkahub.data.model.GeofenceTransition
import me.rerere.rikkahub.data.model.Workflow
import me.rerere.rikkahub.data.model.WorkflowTrigger
import me.rerere.rikkahub.service.workflow.WorkflowAccess
import me.rerere.rikkahub.service.workflow.WorkflowSchedule
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.uuid.Uuid

// Rokka (downstream feature): Workflows

private val TRIGGER_FIELDS = setOf(
    "trigger_type",
    "time",
    "days",
    "minutes",
    "day_of_month",
    "at",
    "place_id",
    "transition"
)

/** A problem with the tool's input, reported to the model instead of thrown. */
internal class WorkflowInputException(message: String) : Exception(message)

/**
 * The workflows of one assistant: list, create, update, delete and run them. Only the current assistant's
 * workflows are reachable, so the model can't change another assistant's automation.
 */
internal fun buildWorkflowTool(
    assistantId: Uuid,
    loadSettings: suspend () -> Settings,
    workflowManager: WorkflowAccess,
): Tool = Tool(
    name = "workflow",
    description = """
        Manage the workflows of the current assistant. A workflow runs a prompt in a new conversation of this
        assistant whenever its trigger fires. Use action: list, create, update, delete or run.
        - list: returns the existing workflows, the available places (for geofence triggers) and the available
          chat models. Call it first to get ids.
        - create: needs name, prompt and trigger_type. Returns the new workflow with its id.
        - update: needs id; only the fields you provide change. Trigger fields change the trigger in place
          (trigger_type switches to another kind of trigger).
        - delete: needs id.
        - run: starts the workflow's prompt right away, whether or not the workflow is enabled.
        Trigger fields by trigger_type:
        - scheduled: time 'HH:mm' (default 08:00), days as ISO numbers 1=Monday..7=Sunday (none means every day)
        - interval: minutes, at least ${WorkflowSchedule.MIN_INTERVAL_MINUTES} (default 60)
        - monthly: time 'HH:mm' (default 08:00), day_of_month 1..31 (default 1)
        - once: at, a local date-time 'yyyy-MM-ddTHH:mm' or ISO-8601 instant or epoch milliseconds
        - geofence: place_id (from list), transition 'enter' or 'exit' (default enter)
        The device timezone is '${ZoneId.systemDefault()}'; times without an offset are interpreted in it.
        Every action except list needs the user's confirmation. Creating a recurring workflow is a lasting
        change the user will be asked about: do it only when the user asked for it.
    """.trimIndent().replace("\n", " "),
    needsApproval = { it.jsonObject.string("action") != "list" },
    parameters = {
        InputSchema.Obj(
            properties = buildJsonObject {
                put("action", buildJsonObject {
                    put("type", "string")
                    put(
                        "enum",
                        buildJsonArray { listOf("list", "create", "update", "delete", "run").forEach { add(it) } }
                    )
                    put("description", "What to do: list, create, update, delete or run.")
                })
                put("id", buildJsonObject {
                    put("type", "string")
                    put(
                        "description",
                        "Workflow id, as returned by list or create. Required for update, delete and run."
                    )
                })
                put("name", buildJsonObject {
                    put("type", "string")
                    put("description", "Short title of the workflow. Required for create.")
                })
                put("prompt", buildJsonObject {
                    put("type", "string")
                    put("description", "The prompt to run, written as if the user sent it. Required for create.")
                })
                put("trigger_type", buildJsonObject {
                    put("type", "string")
                    put("enum", buildJsonArray {
                        listOf("scheduled", "interval", "monthly", "once", "geofence").forEach { add(it) }
                    })
                    put("description", "Kind of trigger. Required for create.")
                })
                put("time", buildJsonObject {
                    put("type", "string")
                    put("description", "Local wall-clock time 'HH:mm' for scheduled and monthly triggers.")
                })
                put("days", buildJsonObject {
                    put("type", "array")
                    put("items", buildJsonObject { put("type", "integer") })
                    put(
                        "description",
                        "ISO days of week for the scheduled trigger, 1=Monday..7=Sunday. Omit for every day."
                    )
                })
                put("minutes", buildJsonObject {
                    put("type", "integer")
                    put("description", "Interval between runs in minutes, for the interval trigger.")
                })
                put("day_of_month", buildJsonObject {
                    put("type", "integer")
                    put("description", "Day of the month, 1..31, for the monthly trigger.")
                })
                put("at", buildJsonObject {
                    put("type", "string")
                    put(
                        "description",
                        "When the once trigger runs: 'yyyy-MM-ddTHH:mm', an ISO-8601 instant, or epoch milliseconds."
                    )
                })
                put("place_id", buildJsonObject {
                    put("type", "string")
                    put("description", "Id of a place from list, for the geofence trigger.")
                })
                put("transition", buildJsonObject {
                    put("type", "string")
                    put("enum", buildJsonArray {
                        add("enter")
                        add("exit")
                    })
                    put(
                        "description",
                        "Whether the geofence trigger fires on entering or leaving the place. Default enter."
                    )
                })
                put("precise", buildJsonObject {
                    put("type", "boolean")
                    put(
                        "description",
                        "For time-based triggers: run at the exact minute with an exact alarm, which uses more battery." +
                            " Needs the exact-alarm permission, which the user may have to allow. Default false."
                    )
                })
                put("chat_model_id", buildJsonObject {
                    put("type", "string")
                    put(
                        "description",
                        "Chat model id from list that runs this workflow instead of the assistant's model. Empty string clears it."
                    )
                })
                put("enabled", buildJsonObject {
                    put("type", "boolean")
                    put("description", "Whether the trigger fires. Default true on create.")
                })
                put("skip_if_late", buildJsonObject {
                    put("type", "boolean")
                    put("description", "Skip a time-based run that starts more than an hour late. Default false.")
                })
            },
            required = listOf("action")
        )
    },
    execute = { args ->
        val params = args.jsonObject
        try {
            val settings = loadSettings()
            val action = params.string("action") ?: throw WorkflowInputException("'action' is required.")
            val payload = when (action) {
                "list" -> listPayload(settings.getWorkflowList(assistantId), settings)

                "create" -> {
                    val name = params.string("name")
                    val prompt = params.string("prompt")
                    if (name.isNullOrBlank() || prompt.isNullOrBlank()) {
                        throw WorkflowInputException("Both 'name' and 'prompt' are required to create a workflow.")
                    }
                    val trigger = readTrigger(params, current = null, settings = settings)
                    val workflow = workflowManager.createWorkflow(
                        assistantId = assistantId,
                        workflow = Workflow(
                            name = name.trim(),
                            prompt = prompt.trim(),
                            trigger = trigger,
                            chatModelId = readModelId(params, settings),
                            enabled = params.bool("enabled") ?: true,
                            skipIfLate = params.bool("skip_if_late") ?: false,
                            precise = params.bool("precise") ?: false,
                        ),
                    )
                    buildJsonObject {
                        put("success", true)
                        put("workflow", workflowPayload(workflow, settings))
                    }
                }

                "update" -> {
                    val workflow = settings.findWorkflow(assistantId, params.id())
                    val trigger = if (params.keys.any { it in TRIGGER_FIELDS }) {
                        readTrigger(params, current = workflow.trigger, settings = settings)
                    } else {
                        workflow.trigger
                    }
                    val updated = workflowManager.replaceWorkflow(
                        assistantId = assistantId,
                        workflow = workflow.copy(
                            name = params.string("name")?.trim()?.ifEmpty { null } ?: workflow.name,
                            prompt = params.string("prompt")?.trim()?.ifEmpty { null } ?: workflow.prompt,
                            trigger = trigger,
                            // A one-shot that ran is over; a new trigger arms it again, and its last run time no
                            // longer counts because the schedule of every trigger depends on it
                            enabled = params.bool("enabled")
                                ?: (if (trigger != workflow.trigger && workflow.isSpent) true else workflow.enabled),
                            lastRunAt = if (trigger != workflow.trigger) null else workflow.lastRunAt,
                            chatModelId = if ("chat_model_id" in
                                params) {
                                readModelId(params, settings)
                            } else {
                                workflow.chatModelId
                            },
                            skipIfLate = params.bool("skip_if_late") ?: workflow.skipIfLate,
                            precise = params.bool("precise") ?: workflow.precise,
                        ),
                    )
                    buildJsonObject {
                        put("success", true)
                        put("workflow", workflowPayload(updated, settings))
                    }
                }

                "delete" -> {
                    val workflow = settings.findWorkflow(assistantId, params.id())
                    workflowManager.deleteWorkflow(assistantId, workflow.id)
                    buildJsonObject {
                        put("success", true)
                        put("deleted", workflow.id.toString())
                    }
                }

                "run" -> {
                    val workflow = settings.findWorkflow(assistantId, params.id())
                    workflowManager.runNow(assistantId, workflow.id)
                    buildJsonObject {
                        put("success", true)
                        put("started", workflow.id.toString())
                        put("message", "The workflow is running in a new conversation of this assistant.")
                    }
                }

                else -> throw WorkflowInputException(
                    "Unknown action '$action', must be one of [list, create, update, delete, run]."
                )
            }
            listOf(UIMessagePart.Text(payload.toString()))
        } catch (e: WorkflowInputException) {
            errorPayload("INVALID_INPUT", e.message ?: "Invalid input.")
        }
    },
)

private val Workflow.isSpent: Boolean get() = trigger is WorkflowTrigger.Once && lastRunAt != null

private fun errorPayload(code: String, message: String) =
    listOf(UIMessagePart.Text(buildJsonObject {
        put("error", code)
        put("message", message)
    }.toString()))

private fun JsonObject.string(key: String): String? =
    this[key]?.takeUnless { it is JsonArray }?.jsonPrimitive?.contentOrNull?.takeUnless { it.isBlank() }

private fun JsonObject.bool(key: String): Boolean? = string(key)?.toBooleanStrictOrNull()

private fun JsonObject.int(key: String): Int? = string(key)?.toIntOrNull()

private fun JsonObject.long(key: String): Long? = string(key)?.toLongOrNull()

private fun JsonObject.uuid(key: String): Uuid? = string(key)?.let { runCatching { Uuid.parse(it) }.getOrNull() }

private fun JsonObject.id(): Uuid =
    uuid("id") ?: throw WorkflowInputException("'id' must be the id of a workflow from the list.")

private fun JsonObject.intList(key: String): List<Int>? = this[key]?.let { element ->
    when (element) {
        is JsonArray -> element.mapNotNull { it.jsonPrimitive.contentOrNull?.toIntOrNull() }
        else -> listOfNotNull(element.jsonPrimitive.contentOrNull?.toIntOrNull())
    }
}

private fun Settings.findWorkflow(assistantId: Uuid, id: Uuid): Workflow =
    getWorkflowList(assistantId).find { it.id == id }
        ?: throw WorkflowInputException("No workflow with id $id on this assistant. Call action 'list' to see the ids.")

private fun Settings.getWorkflowList(assistantId: Uuid): List<Workflow> =
    getAssistantById(assistantId)?.workflows.orEmpty()

/**
 * Builds the trigger from the trigger fields in [params]. Without [current] every field of the requested type must
 * come from [params]; with it, a trigger of the same type keeps the fields that weren't provided.
 */
internal fun readTrigger(params: JsonObject, current: WorkflowTrigger?, settings: Settings): WorkflowTrigger {
    val type = params.string("trigger_type") ?: current?.let {
        when (it) {
            is WorkflowTrigger.Scheduled -> "scheduled"
            is WorkflowTrigger.Interval -> "interval"
            is WorkflowTrigger.Monthly -> "monthly"
            is WorkflowTrigger.Once -> "once"
            is WorkflowTrigger.Geofence -> "geofence"
        }
    } ?: throw WorkflowInputException("'trigger_type' is required to create a workflow.")

    return when (type) {
        "scheduled" -> {
            val sameType = current as? WorkflowTrigger.Scheduled
            WorkflowTrigger.Scheduled(
                time = readTime(params, sameType?.time),
                days = (params.intList("days") ?: sameType?.days?.toList() ?: emptyList())
                    .filter { it in 1..7 }
                    .toSet(),
            )
        }

        "interval" -> {
            val sameType = current as? WorkflowTrigger.Interval
            val minutes = params.int("minutes") ?: sameType?.minutes ?: 60
            if (minutes < WorkflowSchedule.MIN_INTERVAL_MINUTES) {
                throw WorkflowInputException("'minutes' must be at least ${WorkflowSchedule.MIN_INTERVAL_MINUTES}.")
            }
            WorkflowTrigger.Interval(minutes = minutes)
        }

        "monthly" -> {
            val sameType = current as? WorkflowTrigger.Monthly
            WorkflowTrigger.Monthly(
                time = readTime(params, sameType?.time),
                dayOfMonth = params.int("day_of_month") ?: sameType?.dayOfMonth ?: 1,
            )
        }

        "once" -> {
            val raw = params.string("at") ?: throw WorkflowInputException("'at' is required for the once trigger.")
            val at = try {
                parseCalendarTime(raw, ZoneId.systemDefault()).toInstant().toEpochMilli()
            } catch (e: Exception) {
                throw WorkflowInputException(e.message ?: "'at' is not a valid time.")
            }
            if (at <= System.currentTimeMillis()) {
                throw WorkflowInputException("'at' is in the past; the once trigger needs a future time.")
            }
            WorkflowTrigger.Once(at = at)
        }

        "geofence" -> {
            val sameType = current as? WorkflowTrigger.Geofence
            val placeId = params.uuid("place_id") ?: sameType?.placeId
                ?: throw WorkflowInputException("'place_id' is required for the geofence trigger.")
            if (settings.places.none { it.id == placeId }) {
                throw WorkflowInputException(
                    "Unknown 'place_id'. Use an id from action 'list', or ask the user to add the place under Settings → Places."
                )
            }
            WorkflowTrigger.Geofence(
                placeId = placeId,
                transition = when (params.string(
                    "transition"
                )?.lowercase() ?: sameType?.transition?.name?.lowercase()) {
                    null, "enter" -> GeofenceTransition.ENTER
                    "exit" -> GeofenceTransition.EXIT
                    else -> throw WorkflowInputException("'transition' must be 'enter' or 'exit'.")
                },
            )
        }

        else -> throw WorkflowInputException(
            "Unknown trigger_type '$type', must be one of [scheduled, interval, monthly, once, geofence]."
        )
    }
}

private fun readTime(params: JsonObject, fallback: String?): String {
    val raw = params.string("time") ?: fallback ?: "08:00"
    if (WorkflowSchedule.parseTime(raw) == null) {
        throw WorkflowInputException("'$raw' is not a valid time; use 'HH:mm'.")
    }
    return raw.trim()
}

/** Every chat model with a label that names its provider. */
private fun Settings.chatModelOptions(): List<Pair<Model, String>> =
    providers.flatMap { provider -> provider.models.map { it to "${provider.name} / ${it.displayName}" } }

private fun readModelId(params: JsonObject, settings: Settings): Uuid? {
    val raw = params.string("chat_model_id") ?: return null
    val modelId = runCatching { Uuid.parse(raw) }.getOrNull()
    val isChatModel = settings.findModelById(modelId)?.type == ModelType.CHAT
    if (!isChatModel) {
        throw WorkflowInputException(
            "Unknown 'chat_model_id'. Use an id from action 'list', or omit it to keep the assistant's model."
        )
    }
    return modelId
}

private fun listPayload(workflows: List<Workflow>, settings: Settings) = buildJsonObject {
    put(
        "workflows",
        buildJsonArray { workflows.forEach { add(workflowPayload(it, settings)) } },
    )
    put(
        "places",
        buildJsonArray {
            settings.places.forEach { place ->
                add(buildJsonObject {
                    put("id", place.id.toString())
                    put("name", place.name)
                })
            }
        },
    )
    put(
        "chat_models",
        buildJsonArray {
            settings.chatModelOptions().forEach { (model, label) ->
                add(
                    buildJsonObject {
                        put("id", model.id.toString())
                        put("name", label)
                    }
                )
            }
        },
    )
}

private fun workflowPayload(workflow: Workflow, settings: Settings) = buildJsonObject {
    put("id", workflow.id.toString())
    put("name", workflow.name)
    put("prompt", workflow.prompt)
    put("enabled", workflow.enabled)
    put("skip_if_late", workflow.skipIfLate)
    put("precise", workflow.precise)
    put("chat_model_id", workflow.chatModelId?.toString())
    workflow.lastRunAt?.let { put("last_run_at", it) }
    put("spent", workflow.isSpent)
    WorkflowSchedule.nextRunAt(workflow.trigger, ZonedDateTime.now(), workflow.lastRunAt)
        ?.let { put("next_run_at", it) }
    put("trigger", triggerPayload(workflow.trigger, settings))
}

private fun triggerPayload(trigger: WorkflowTrigger, settings: Settings) = buildJsonObject {
    when (trigger) {
        is WorkflowTrigger.Scheduled -> {
            put("type", "scheduled")
            put("time", trigger.time)
            put("days", buildJsonArray { trigger.days.sorted().forEach { add(it) } })
        }

        is WorkflowTrigger.Interval -> {
            put("type", "interval")
            put("minutes", trigger.minutes.coerceAtLeast(WorkflowSchedule.MIN_INTERVAL_MINUTES))
        }

        is WorkflowTrigger.Monthly -> {
            put("type", "monthly")
            put("time", trigger.time)
            put("day_of_month", trigger.dayOfMonth.coerceIn(1, 31))
        }

        is WorkflowTrigger.Once -> {
            put("type", "once")
            put("at", trigger.at)
        }

        is WorkflowTrigger.Geofence -> {
            put("type", "geofence")
            put("place_id", trigger.placeId.toString())
            put("place_name", settings.places.find { it.id == trigger.placeId }?.name)
            put("transition", trigger.transition.name.lowercase())
        }
    }
}
