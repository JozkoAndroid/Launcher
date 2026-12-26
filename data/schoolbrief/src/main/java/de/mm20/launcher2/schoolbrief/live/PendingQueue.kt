package de.mm20.launcher2.schoolbrief.live

import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import java.io.File

/** A Schoolhelp change made on the phone; [localId] = the temporary id of a task added offline. */
@Serializable
internal data class PendingOp(val action: String, val args: JsonObject, val localId: String? = null, val refusals: Int = 0) {
    /**
     * Round 29 (device test: tasks added while Schoolhelp was down were forgotten): Schoolhelp's server
     * answers with a tool error while the Schoolhelp app behind it is away, and that was taken as a refusal
     * and the task dropped. Now the change is kept and tried again; only after [MaxRefusals] refusals (about
     * 20 minutes of Schoolhelp answering but refusing) is it given up. Null = drop.
     */
    fun afterRefusal(): PendingOp? = if (refusals + 1 >= MaxRefusals) null else copy(refusals = refusals + 1)

    companion object { const val MaxRefusals = 20 }
}

/**
 * Changes waiting for Schoolhelp (device test: Schoolhelp was down and new tasks were lost). Kept in a
 * small file, oldest first, so nothing is lost when the app is closed; sent in order once Schoolhelp answers.
 */
internal class PendingQueue(private val file: File) {
    private val serializer = ListSerializer(PendingOp.serializer())

    @Synchronized
    // Unknown keys ignored: round 25 saved an extra field; tasks still waiting from then must not be lost.
    fun all(): List<PendingOp> = runCatching { lenient.decodeFromString(serializer, file.readText()) }.getOrDefault(emptyList())

    private val lenient = Json { ignoreUnknownKeys = true }

    @Synchronized
    fun add(op: PendingOp) = write(all() + op)

    /** [op] instead of every waiting one [same] as it: only the last tick of a task counts. */
    @Synchronized
    fun put(op: PendingOp, same: (PendingOp) -> Boolean) = write(all().filterNot(same) + op)

    @Synchronized
    fun remove(op: PendingOp) = write(all().let { list -> list.toMutableList().apply { remove(op) } })

    @Synchronized
    fun replace(old: PendingOp, new: PendingOp) = write(all().map { if (it == old) new else it })

    fun isEmpty() = all().isEmpty()

    private fun write(list: List<PendingOp>) {
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(Json.encodeToString(serializer, list))
        tmp.renameTo(file)
    }
}

/**
 * Ticks on school tasks made here against a list read from Schoolhelp (round 42). A list can be older than a
 * tick: read before it was sent, or while it still waits. Then the tick made here counts; otherwise the list
 * does, with whatever the TV or Schoolhelp itself ticked.
 */
internal object TickRules {
    const val Action = "mark_done"

    data class Sent(val done: Boolean, val at: Long)

    fun waiting(ops: List<PendingOp>): Map<String, Boolean> = ops.filter { it.action == Action }.mapNotNull { op ->
        val id = (op.args["event_id"] as? kotlinx.serialization.json.JsonPrimitive)?.content ?: return@mapNotNull null
        id to ((op.args["done"] as? kotlinx.serialization.json.JsonPrimitive)?.content != "false")
    }.toMap()

    /** [readAt] = when reading the list began. */
    fun apply(
        tasks: List<de.mm20.launcher2.schoolbrief.SchoolTask>, waiting: Map<String, Boolean>, sent: Map<String, Sent>, readAt: Long,
    ) = tasks.map { t ->
        val done = waiting[t.id] ?: sent[t.id]?.takeIf { it.at >= readAt }?.done ?: t.done
        if (done == t.done) t else t.copy(done = done)
    }
}
