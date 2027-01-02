package de.mm20.launcher2.ui.launcher.widgets.school.habits

import android.content.SharedPreferences
import de.mm20.launcher2.ui.launcher.widgets.school.home.TvSnapshot
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.lang.reflect.Proxy
import java.time.LocalDate

/**
 * Notes as Schoolhelp keeps them, with the limits of its live action schemas (read 27 December 2026). The sync
 * asked for 200 names, Schoolhelp allows 50, and no test knew: habits never reached the account.
 */
private class FakeSchoolhelp(start: List<String>) {
    val folders = start.toMutableList()
    val notes = linkedMapOf<String, Pair<String, Int>>()
    private var version = 0

    val call: SchoolhelpCall = { action, a ->
        fun str(k: String) = (a[k] as? JsonPrimitive)?.contentOrNull
        fun int(k: String, range: IntRange) = str(k)?.toInt()?.also { check(it in range) { "Schoolhelp: 400: Capability number out of range" } }
        fun page(all: List<String>) = buildJsonObject {
            val from = int("offset", 0..10_000) ?: 0
            val size = int("limit", 1..50) ?: 20
            putJsonArray("items") { all.drop(from).take(size).forEach { n -> addJsonObject { put("name", n) } } }
            put("next_offset", if (from + size < all.size) JsonPrimitive(from + size) else kotlinx.serialization.json.JsonNull)
        }
        val key = "${str("folder")}/${str("name")}"
        when (action) {
            "list_folders" -> page(folders)
            "list_notes" -> { check(str("folder") in folders) { "Schoolhelp: 404" }; page(notes.keys.filter { it.startsWith(str("folder") + "/") }.map { it.substringAfter("/") }) }
            "notes.create_folder" -> { check(str("name") !in this.folders); this.folders.add(str("name")!!); JsonObject(emptyMap()) }
            "notes.set_context" -> { check(str("about")!!.length <= 200); JsonObject(emptyMap()) }
            "read_note" -> {
                val (html, v) = notes[key] ?: error("Schoolhelp: 404")
                val text = html.replace("</p>", "\n").replace(Regex("<[^>]+>"), "")
                val from = int("offset", 0..2_000_000) ?: 0
                val size = int("limit", 1..16_000) ?: 12_000
                buildJsonObject {
                    put("version", "v$v")
                    if (str("format") == "text") { put("text", text.drop(from).take(size)); if (from + size < text.length) put("next_offset", from + size) }
                    else putJsonArray("outline") {}
                }
            }
            "write_note" -> {
                check(str("folder") in folders) { "Schoolhelp: 404" }
                check(str("base_version") == notes[key]?.let { "v${it.second}" }) { "Schoolhelp: 409 version" }
                notes[key] = str("html")!! to ++version
                JsonObject(emptyMap())
            }
            else -> error("Schoolhelp: unknown action $action")
        }
    }
}

class SchoolhelpSyncTest {
    private val today = LocalDate.now()
    private val prefs = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(SharedPreferences::class.java, SharedPreferences.Editor::class.java)) { self, m, args ->
        when (m.returnType) {
            Int::class.java -> args?.get(1) ?: 0
            SharedPreferences.Editor::class.java -> self
            else -> null
        }
    } as SharedPreferences

    private fun habit(id: String, name: String, vararg done: LocalDate) =
        Habit(id, name, created = today.minusDays(10), done = done.toSet(), edited = 1, changes = done.associateWith { 5L })
    private fun device(vararg h: Habit) { HabitStore.preview(h.toList()); HabitSync.folderReady = false }
    private fun sync(s: FakeSchoolhelp) = runBlocking { HabitSync.syncOnce(s.call, prefs) }

    // Each test starts and leaves with no habits: the store is one for the whole app.
    @Before @After fun reset() { device(); days() }

    /** More folders than one page, as the account may have one day. */
    private fun school() = FakeSchoolhelp(List(60) { "Fach $it" })

    @Test
    fun habitsReachSchoolhelp_andTheOtherDevice() {
        val s = school()
        device(habit("a", "Čítanie", today))
        sync(s)
        assertEquals(listOf("Návyky/Návyky dáta", "Návyky/Návyky ${today.year}"), s.notes.keys.toList())
        // The tablet starts empty, gets the habit with its tick, unticks it.
        device()
        sync(s)
        assertEquals(setOf(today), HabitStore.current().habits.single().done)
        HabitStore.toggle("a", today)
        sync(s)
        // Back on the phone, which still has it ticked.
        device(habit("a", "Čítanie", today))
        sync(s)
        assertEquals(emptySet<LocalDate>(), HabitStore.current().habits.single().done)
        assertEquals(1, s.folders.count { it == "Návyky" })
    }

    @Test
    fun aHabitMadeOnBothDevicesIsOne() {
        val s = school()
        device(habit("phone", "Čítanie", today), habit("p2", "Šport"))
        sync(s)
        device(habit("tablet", "čítanie ", today.minusDays(1)), habit("t2", "Voda"))
        sync(s)
        val h = HabitStore.current().habits
        assertEquals(setOf("phone", "p2", "t2"), h.map { it.id }.toSet())
        assertEquals(setOf(today, today.minusDays(1)), h.single { it.id == "phone" }.done)
    }

    @Test
    fun aDeletedFachIsMadeAgain_andNoTickIsLost() {
        val s = school()
        device(habit("a", "Čítanie", today))
        sync(s)
        s.folders.remove("Návyky"); s.notes.clear()
        assertTrue(runCatching { sync(s) }.isFailure)
        sync(s)
        assertTrue("Návyky/Návyky dáta" in s.notes)
        assertEquals(setOf(today), HabitStore.current().habits.single().done)
    }

    @Test
    fun aRefusedSummaryDoesNotStopTheHabits() {
        val s = school()
        device(habit("a", "Čítanie", today))
        val call: SchoolhelpCall = { action, a ->
            check(action != "write_note" || (a["name"] as JsonPrimitive).content == "Návyky dáta") { "Schoolhelp: refused" }
            s.call(action, a)
        }
        runBlocking { HabitSync.syncOnce(call, prefs) }
        assertEquals(listOf("Návyky/Návyky dáta"), s.notes.keys.toList())
    }

    @Test
    fun withoutHabitsNothingIsCreated() {
        val s = school()
        sync(s)
        assertTrue("Návyky" !in s.folders)
        assertTrue(s.notes.isEmpty())
    }

    @Test
    fun theTvNoteIsWrittenAndWrittenAgain() = runBlocking {
        val s = school()
        TvSnapshot.write(s.call, buildJsonObject { put("v", 1) }, 1)
        TvSnapshot.write(s.call, buildJsonObject { put("v", 1) }, 2)
        assertEquals(listOf("Návyky/TV dáta"), s.notes.keys.toList())
        assertTrue(TvSnapshot.token(buildJsonObject { put("v", 1) }, 2) in s.notes.values.single().first)
    }

    private fun days(vararg d: Pair<LocalDate, DayEntry>) { DayStore.preview(mapOf(*d)); DayLogSync.forget(); HabitSync.folderReady = false }
    private fun syncDays(s: FakeSchoolhelp) = runBlocking { DayLogSync.syncOnce(s.call, LocalDate.parse("2027-06-16")) }

    @Test
    fun theDaysReachTheOtherDevice_oneNotePerYear() {
        val s = school()
        val a = LocalDate.parse("2027-06-15")
        val old = LocalDate.parse("2026-12-30")
        days(a to DayEntry(4, listOf("rest"), "Jazero", 5), old to DayEntry(2, at = 3))
        syncDays(s)
        assertEquals(setOf("Návyky/Dni 2027 dáta", "Návyky/Dni 2026 dáta"), s.notes.keys)
        // The tablet answers another day and changes one before it has read anything.
        val b = a.plusDays(1)
        days(b to DayEntry(5, at = 9), a to DayEntry(3, at = 1))
        syncDays(s)
        val all = mapOf(a to DayEntry(4, listOf("rest"), "Jazero", 5), old to DayEntry(2, at = 3), b to DayEntry(5, at = 9))
        assertEquals(all, DayStore.log.value)
        days()
        syncDays(s)
        assertEquals(all, DayStore.log.value)
        // Nothing new: nothing is written.
        val before = s.notes.toMap()
        syncDays(s)
        assertEquals(before, s.notes.toMap())
    }

    @Test
    fun anUnreadableDayNoteStaysAsItIs() {
        val s = school()
        days(LocalDate.parse("2027-06-15") to DayEntry(4, at = 5))
        syncDays(s)
        s.notes["Návyky/Dni 2027 dáta"] = "<p>prepísané</p>" to 99
        assertTrue(runCatching { syncDays(s) }.exceptionOrNull() is UnreadableHabits)
        assertEquals("<p>prepísané</p>", s.notes["Návyky/Dni 2027 dáta"]!!.first)
    }

    @Test
    fun withoutDaysNothingIsCreated() {
        val s = school()
        syncDays(s)
        assertTrue("Návyky" !in s.folders && s.notes.isEmpty())
    }
}
