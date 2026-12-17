package me.rerere.rikkahub.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.uuid.Uuid

// Rokka (downstream feature): Workflows

/**
 * A workflow runs [prompt] in a new conversation of its assistant whenever [trigger] fires.
 *
 * Workflows are stored on the assistant ([Assistant.workflows]); [lastRunAt] is written by the runner
 * and feeds the schedule of interval and one-shot triggers.
 */
@Serializable
data class Workflow(
    val id: Uuid = Uuid.random(),
    val name: String = "",
    val prompt: String = "",
    val trigger: WorkflowTrigger = WorkflowTrigger.Scheduled(),
    // Overrides the assistant's chat model for this workflow; null uses the assistant's
    val chatModelId: Uuid? = null,
    val enabled: Boolean = true,
    // Time-based triggers: don't run if the device got round to it more than an hour after the scheduled time
    val skipIfLate: Boolean = false,
    // Time-based triggers: fire at the scheduled minute with an exact alarm instead of within about a quarter hour
    val precise: Boolean = false,
    val lastRunAt: Long? = null, // epoch millis
)

@Serializable
sealed class WorkflowTrigger {
    /** [time] is a local wall-clock time (`HH:mm`); an empty [days] set means every day. [days] uses ISO day-of-week numbers (1 = Monday). */
    @Serializable
    @SerialName("scheduled")
    data class Scheduled(
        val time: String = "08:00",
        val days: Set<Int> = emptySet(),
    ) : WorkflowTrigger()

    @Serializable
    @SerialName("interval")
    data class Interval(
        val minutes: Int = 60,
    ) : WorkflowTrigger()

    /** Runs on [dayOfMonth]; in months without that day it runs on the last day instead. */
    @Serializable
    @SerialName("monthly")
    data class Monthly(
        val time: String = "08:00",
        val dayOfMonth: Int = 1,
    ) : WorkflowTrigger()

    /** Runs once at [at] (epoch millis), then the workflow is disabled. */
    @Serializable
    @SerialName("once")
    data class Once(
        val at: Long,
    ) : WorkflowTrigger()

    /** Runs when entering or leaving a [Place]. */
    @Serializable
    @SerialName("geofence")
    data class Geofence(
        val placeId: Uuid = Uuid.NIL,
        val transition: GeofenceTransition = GeofenceTransition.ENTER,
    ) : WorkflowTrigger()
}

@Serializable
enum class GeofenceTransition {
    @SerialName("enter")
    ENTER,

    @SerialName("exit")
    EXIT,
}

/** A named location that geofence workflows refer to. */
@Serializable
data class Place(
    val id: Uuid = Uuid.random(),
    val name: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val radiusMeters: Int = DEFAULT_RADIUS_METERS,
) {
    companion object {
        const val DEFAULT_RADIUS_METERS = 150
        const val MIN_RADIUS_METERS = 50
        const val MAX_RADIUS_METERS = 1000
    }
}
