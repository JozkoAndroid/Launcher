package de.mm20.launcher2.schoolbrief

import de.mm20.launcher2.schoolbrief.live.PendingOp
import de.mm20.launcher2.schoolbrief.live.PendingQueue
import de.mm20.launcher2.schoolbrief.live.TickRules
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

/** Round 29: a task refused while Schoolhelp's app is away is kept, not forgotten. */
class PendingPolicyTest {
    private val add = PendingOp("today.add_todo", buildJsonObject { put("text", "Vrátiť knihu") }, localId = "local-1")

    @Test
    fun aRefusalKeepsTheTask() {
        val once = add.afterRefusal()
        assertNotNull(once)
        assertEquals(1, once!!.refusals)
    }

    @Test
    fun givenUpOnlyAfterTwentyRefusals() {
        var op: PendingOp? = add
        repeat(PendingOp.MaxRefusals - 1) { op = op!!.afterRefusal(); assertNotNull(op) }
        assertNull(op!!.afterRefusal())
    }

    @Test
    fun queueKeepsTheCountAndOldFilesStillRead() {
        val f = File.createTempFile("pending", ".json").apply { deleteOnExit() }
        val q = PendingQueue(f)
        q.add(add)
        q.replace(add, add.afterRefusal()!!)
        assertEquals(1, q.all().single().refusals)
        // A file from an older version (no "refusals" field) still reads.
        f.writeText("""[{"action":"today.add_todo","args":{"text":"Staré"},"localId":"local-2"}]""")
        assertEquals("local-2", q.all().single().localId)
    }

    private fun tick(id: String, done: Boolean) = PendingOp("mark_done", buildJsonObject { put("event_id", id); put("done", done) })
    private fun task(id: String, done: Boolean) = SchoolTask(id, SchoolTask.Homework, "T", "", "2026-11-10", done = done)

    @Test
    fun onlyTheLastTickOfATaskWaits() {
        val q = PendingQueue(File.createTempFile("pending", ".json").apply { deleteOnExit(); writeText("[]") })
        q.add(add)
        for (d in listOf(true, false, true)) tick("a", d).let { op -> q.put(op) { it.action == op.action && it.args["event_id"] == op.args["event_id"] } }
        assertEquals(listOf("today.add_todo", "mark_done"), q.all().map { it.action })
        assertEquals(mapOf("a" to true), TickRules.waiting(q.all()))
        assertEquals(mapOf("b" to false), TickRules.waiting(listOf(add, tick("b", false))))
    }

    @Test
    fun aTickFromTheTvShows_butAnOlderListNeverUndoesOneMadeHere() {
        // Ticked on the TV: the list says done, nothing was done here.
        assertEquals(true, TickRules.apply(listOf(task("a", true)), emptyMap(), emptyMap(), 100).single().done)
        // Still waiting here: counts whatever the list says.
        assertEquals(true, TickRules.apply(listOf(task("a", false)), mapOf("a" to true), emptyMap(), 100).single().done)
        // Sent after the list was read: the list is old.
        assertEquals(true, TickRules.apply(listOf(task("a", false)), emptyMap(), mapOf("a" to TickRules.Sent(true, 120)), 100).single().done)
        // Sent before: the TV has taken it back since, so the list counts.
        assertEquals(false, TickRules.apply(listOf(task("a", false)), emptyMap(), mapOf("a" to TickRules.Sent(true, 90)), 100).single().done)
    }
}
