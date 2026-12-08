package me.rerere.rikkahub.data.ai.tools.local

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.data.datastore.Settings
import me.rerere.rikkahub.data.model.Assistant
import me.rerere.rikkahub.data.model.GeofenceTransition
import me.rerere.rikkahub.data.model.Place
import me.rerere.rikkahub.data.model.Workflow
import me.rerere.rikkahub.data.model.WorkflowTrigger
import me.rerere.rikkahub.service.workflow.WorkflowAccess
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import kotlin.uuid.Uuid

/** Keeps the workflows per assistant in memory, like the settings would. */
private class FakeWorkflowManager : WorkflowAccess {
    val created = mutableListOf<Workflow>()
    val runs = mutableListOf<Pair<Uuid, Uuid>>()
    val byAssistant = mutableMapOf<Uuid, List<Workflow>>()

    override suspend fun createWorkflow(assistantId: Uuid, workflow: Workflow): Workflow {
        created += workflow
        byAssistant[assistantId] = byAssistant[assistantId].orEmpty() + workflow
        return workflow
    }

    override suspend fun replaceWorkflow(assistantId: Uuid, workflow: Workflow): Workflow {
        byAssistant[assistantId] = byAssistant[assistantId].orEmpty().map { if (it.id == workflow.id) workflow else it }
        return workflow
    }

    override suspend fun deleteWorkflow(assistantId: Uuid, workflowId: Uuid) {
        byAssistant[assistantId] = byAssistant[assistantId].orEmpty().filterNot { it.id == workflowId }
    }

    override fun runNow(assistantId: Uuid, workflowId: Uuid) {
        runs += assistantId to workflowId
    }

    fun tool(assistantId: Uuid = Uuid.random(), settings: Settings = Settings(), manager: FakeWorkflowManager = this) =
        buildWorkflowTool(
            assistantId,
            {
                settings.copy(
                    assistants = listOf(Assistant(id = assistantId, workflows = byAssistant[assistantId].orEmpty()))
                )
            },
            manager,
        )
}

class WorkflowToolTest {
    private val placeId = Uuid.random()
    private val settings = Settings(places = listOf(Place(id = placeId, name = "Home")))

    private fun trigger(vararg fields: Pair<String, String>, current: WorkflowTrigger? = null): WorkflowTrigger =
        readTrigger(Json.parseToJsonElement(buildJson(*fields)).jsonObject, current, settings)

    private fun buildJson(vararg fields: Pair<String, String>): String =
        fields.joinToString(prefix = "{", postfix = "}") { (key, value) ->
            // Arrays and numbers go in bare, like a model would send them
            if (value.startsWith("[") || value.toLongOrNull() != null) "\"$key\": $value" else "\"$key\": \"$value\""
        }

    private fun expectFailure(message: String, block: () -> Unit) {
        try {
            block()
            fail("Expected a WorkflowInputException")
        } catch (e: WorkflowInputException) {
            assertTrue("'$e.message' should mention '$message'", e.message!!.contains(message))
        }
    }

    @Test
    fun `scheduled trigger defaults to every day at 0800`() {
        assertEquals(WorkflowTrigger.Scheduled("08:00"), trigger("trigger_type" to "scheduled"))
        assertEquals(
            WorkflowTrigger.Scheduled("07:30", days = setOf(1, 5)),
            trigger("trigger_type" to "scheduled", "time" to "07:30", "days" to "[1, 5]")
        )
        // Days outside the week are dropped rather than failing the whole call
        assertEquals(
            WorkflowTrigger.Scheduled("08:00", days = setOf(3)),
            trigger("trigger_type" to "scheduled", "days" to "[3, 9]")
        )
    }

    @Test
    fun `interval trigger enforces the minimum`() {
        assertEquals(WorkflowTrigger.Interval(60), trigger("trigger_type" to "interval"))
        expectFailure("at least 15") { trigger("trigger_type" to "interval", "minutes" to "5") }
    }

    @Test
    fun `times have to parse`() {
        expectFailure("not a valid time") { trigger("trigger_type" to "scheduled", "time" to "tomorrow") }
        expectFailure("not a valid time") { trigger("trigger_type" to "monthly", "time" to "8") }
        assertEquals(
            WorkflowTrigger.Monthly("09:15", dayOfMonth = 31),
            trigger("trigger_type" to "monthly", "time" to "09:15", "day_of_month" to "31")
        )
    }

    @Test
    fun `once trigger has to be in the future`() {
        expectFailure("in the past") { trigger("trigger_type" to "once", "at" to "2020-01-01T08:00") }
        expectFailure("'at' is required") { trigger("trigger_type" to "once") }
        val future = System.currentTimeMillis() + 60 * 60 * 1000L
        assertEquals(WorkflowTrigger.Once(future), trigger("trigger_type" to "once", "at" to future.toString()))
    }

    @Test
    fun `geofence trigger needs a known place`() {
        expectFailure("'place_id' is required") { trigger("trigger_type" to "geofence") }
        expectFailure("Unknown 'place_id'") {
            trigger(
                "trigger_type" to "geofence",
                "place_id" to Uuid.random().toString()
            )
        }
        expectFailure("'enter' or 'exit'") {
            trigger("trigger_type" to "geofence", "place_id" to placeId.toString(), "transition" to "around")
        }
        assertEquals(
            WorkflowTrigger.Geofence(placeId, GeofenceTransition.EXIT),
            trigger("trigger_type" to "geofence", "place_id" to placeId.toString(), "transition" to "exit")
        )
    }

    @Test
    fun `trigger type is required without a current trigger`() {
        expectFailure("'trigger_type' is required") { trigger("time" to "08:00") }
        expectFailure("Unknown trigger_type") { trigger("trigger_type" to "hourly") }
    }

    @Test
    fun `editing keeps the fields that weren't provided`() {
        val current = WorkflowTrigger.Scheduled("07:00", days = setOf(1, 5))
        assertEquals(
            WorkflowTrigger.Scheduled("09:00", days = setOf(1, 5)),
            trigger("time" to "09:00", current = current)
        )
        assertEquals(WorkflowTrigger.Scheduled("07:00"), trigger("days" to "[]", current = current))

        val geofence = WorkflowTrigger.Geofence(placeId, GeofenceTransition.ENTER)
        assertEquals(
            WorkflowTrigger.Geofence(placeId, GeofenceTransition.EXIT),
            trigger("transition" to "exit", current = geofence)
        )
    }

    @Test
    fun `switching the type starts from the new type's defaults`() {
        val current = WorkflowTrigger.Scheduled("07:00", days = setOf(1, 5))
        assertEquals(
            WorkflowTrigger.Interval(30),
            trigger("trigger_type" to "interval", "minutes" to "30", current = current)
        )
        // A time carries over only when asked for
        assertEquals(
            WorkflowTrigger.Monthly("12:00", dayOfMonth = 1),
            trigger("trigger_type" to "monthly", "time" to "12:00", current = current)
        )
    }

    @Test
    fun `every action but list needs approval`() {
        val tool = FakeWorkflowManager().tool(settings = settings)
        val approval = { action: String ->
            val params: JsonObject = Json.parseToJsonElement("""{"action": "$action"}""").jsonObject
            tool.needsApproval(params)
        }
        assertFalse(approval("list"))
        listOf("create", "update", "delete", "run").forEach { assertTrue(it, approval(it)) }
    }

    @Test
    fun `list doesn't touch the workflows and reports unknown actions`() = runTest {
        val tool = FakeWorkflowManager().tool(settings = settings)
        val listed = Json.parseToJsonElement(tool.execute(Json.parseToJsonElement("""{"action": "list"}""").jsonObject)
            .single().let { (it as UIMessagePart.Text).text }).jsonObject
        assertEquals(0, listed["workflows"]!!.jsonArray.size)
        assertEquals(placeId.toString(), listed["places"]!!.jsonArray.single().jsonObject["id"]!!.jsonPrimitive.content)

        val failed = Json.parseToJsonElement(
            tool.execute(Json.parseToJsonElement("""{"action": "explode"}""").jsonObject).single()
                .let { (it as UIMessagePart.Text).text }
        ).jsonObject
        assertEquals("INVALID_INPUT", failed["error"]!!.jsonPrimitive.content)
    }

    @Test
    fun `create saves the workflow and returns its id`() = runTest {
        val manager = FakeWorkflowManager()
        val tool = manager.tool(settings = settings)
        val result = Json.parseToJsonElement(
            tool.execute(
                Json.parseToJsonElement(
                    """{"action": "create", "name": " Briefing ", "prompt": "Summarize the news",
                       "trigger_type": "interval", "minutes": 120, "skip_if_late": true}"""
                ).jsonObject
            ).single().let { (it as UIMessagePart.Text).text }
        ).jsonObject
        assertTrue(result["success"]!!.jsonPrimitive.content.toBoolean())
        val saved = manager.created.single()
        assertEquals("Briefing", saved.name)
        assertEquals(WorkflowTrigger.Interval(120), saved.trigger)
        assertTrue(saved.skipIfLate)
        assertTrue(saved.enabled)
        assertNull(saved.chatModelId)
    }

    @Test
    fun `update changes only the given fields and re-arms a spent one-shot`() = runTest {
        val spent = Workflow(
            id = Uuid.random(),
            name = "Old",
            prompt = "p",
            trigger = WorkflowTrigger.Once(at = 1L),
            enabled = false,
            lastRunAt = 1L,
        )
        val manager = FakeWorkflowManager()
        val assistantId = Uuid.random()
        manager.byAssistant[assistantId] = listOf(spent)
        val tool = manager.tool(assistantId = assistantId, settings = settings)

        val renamed = Json.parseToJsonElement(
            tool.execute(
                Json.parseToJsonElement("""{"action": "update", "id": "${spent.id}", "name": "New"}""").jsonObject
            )
                .single().let { (it as UIMessagePart.Text).text }
        ).jsonObject["workflow"]!!.jsonObject
        assertEquals("New", renamed["name"]!!.jsonPrimitive.content)
        assertEquals("p", renamed["prompt"]!!.jsonPrimitive.content)
        assertFalse(renamed["enabled"]!!.jsonPrimitive.content.toBoolean())
        // Renaming doesn't touch the trigger, so the one-shot is still over
        assertTrue(renamed["spent"]!!.jsonPrimitive.content.toBoolean())

        val rearmed = Json.parseToJsonElement(
            tool.execute(
                Json.parseToJsonElement(
                    """{"action": "update", "id": "${spent.id}", "trigger_type": "once", "at": "${System.currentTimeMillis() + 3_600_000}"}"""
                ).jsonObject
            ).single().let { (it as UIMessagePart.Text).text }
        ).jsonObject["workflow"]!!.jsonObject
        assertTrue(rearmed["enabled"]!!.jsonPrimitive.content.toBoolean())
        assertFalse(rearmed["spent"]!!.jsonPrimitive.content.toBoolean())
    }

    @Test
    fun `workflows of another assistant are out of reach`() = runTest {
        val other = Workflow(id = Uuid.random(), name = "Other", prompt = "p")
        val manager = FakeWorkflowManager()
        val otherAssistant = Uuid.random()
        val tool = buildWorkflowTool(
            Uuid.random(),
            { settings.copy(assistants = listOf(Assistant(id = otherAssistant, workflows = listOf(other)))) },
            manager,
        )
        val failed = Json.parseToJsonElement(
            tool.execute(Json.parseToJsonElement("""{"action": "delete", "id": "${other.id}"}""").jsonObject).single()
                .let { (it as UIMessagePart.Text).text }
        ).jsonObject
        assertEquals("INVALID_INPUT", failed["error"]!!.jsonPrimitive.content)
    }
}
