package de.mm20.launcher2.ui.launcher.widgets.school.habits

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

/** Round 38: merging the phone's and the tablet's habits without losing a tick (or an untick). */
class HabitSyncDataTest {
    private fun d(s: String) = LocalDate.parse(s)
    private fun h(id: String, edited: Long = 1, done: Set<String> = emptySet(), changes: Map<String, Long> = emptyMap(), name: String = id) =
        Habit(id, name, created = d("2027-01-01"), edited = edited, done = done.map(::d).toSet(), changes = changes.mapKeys { d(it.key) })

    @Test
    fun ticksFromBothDevicesAreKept() {
        val phone = HabitState(listOf(h("r", done = setOf("2027-01-02"), changes = mapOf("2027-01-02" to 10))))
        val tablet = HabitState(listOf(h("r", done = setOf("2027-01-03"), changes = mapOf("2027-01-03" to 20))))
        val m = HabitSyncData.merge(phone, tablet)
        assertEquals(setOf(d("2027-01-02"), d("2027-01-03")), m.habits.single().done)
        // The same either way round.
        assertEquals(m.habits.single().done, HabitSyncData.merge(tablet, phone).habits.single().done)
    }

    @Test
    fun theLaterChangeOfADayWinsSoUntickTravels() {
        val phone = HabitState(listOf(h("r", done = setOf("2027-01-02"), changes = mapOf("2027-01-02" to 10))))
        // The tablet unticked it later.
        val tablet = HabitState(listOf(h("r", done = emptySet(), changes = mapOf("2027-01-02" to 30))))
        assertFalse(d("2027-01-02") in HabitSyncData.merge(phone, tablet).habits.single().done)
        // Ticked again on the phone, even later.
        val phone2 = HabitState(listOf(h("r", done = setOf("2027-01-02"), changes = mapOf("2027-01-02" to 40))))
        assertTrue(d("2027-01-02") in HabitSyncData.merge(phone2, tablet).habits.single().done)
    }

    @Test
    fun laterEditWinsAndDeletedStaysDeleted() {
        val phone = HabitState(listOf(h("r", edited = 5, name = "Čítanie"), h("g")), orderAt = 1)
        val tablet = HabitState(listOf(h("r", edited = 9, name = "Čítanie 30 strán")), deleted = mapOf("g" to 7), orderAt = 7)
        val m = HabitSyncData.merge(phone, tablet)
        assertEquals(listOf("r"), m.habits.map { it.id })
        assertEquals("Čítanie 30 strán", m.habits.single().name)
        assertEquals(7L, m.deleted["g"])
    }

    @Test
    fun aHabitAddedOnOneDeviceAppears() {
        val phone = HabitState(listOf(h("r")), orderAt = 1)
        val tablet = HabitState(listOf(h("r"), h("n")), orderAt = 2)
        assertEquals(listOf("r", "n"), HabitSyncData.merge(phone, tablet).habits.map { it.id })
    }

    @Test
    fun encodeDecodeRoundTripIsExact() {
        val s = HabitState(
            listOf(
                Habit("r", "Čítanie „ráno“", "book", setOf(DayOfWeek.MONDAY, DayOfWeek.FRIDAY), "20 strán", 15, d("2026-12-26"),
                    setOf(d("2026-12-26"), d("2026-12-31"), d("2027-01-01"), d("2027-12-31")), edited = 123, changes = mapOf(d("2027-01-01") to 456L)),
            ),
            deleted = mapOf("x" to 9L), orderAt = 77,
        )
        val json = HabitSyncData.encode(s, now = d("2027-01-02"))
        val back = HabitSyncData.decode(json)!!
        assertEquals(s, back)
        assertEquals(json, HabitSyncData.encode(back, now = d("2027-01-02")))
    }

    @Test
    fun oldChangeTimesArePruned() {
        val s = HabitState(listOf(h("r", done = setOf("2026-01-05"), changes = mapOf("2026-01-05" to 1))))
        val back = HabitSyncData.decode(HabitSyncData.encode(s, now = d("2027-01-02")))!!
        assertTrue(back.habits.single().changes.isEmpty())
        assertEquals(setOf(d("2026-01-05")), back.habits.single().done)
    }

    @Test
    fun tokenSurvivesNoteText() {
        val json = HabitSyncData.encode(HabitState(listOf(h("r", done = setOf("2027-01-02")))))
        val text = "Údaje návykov pre spúšťač.\n\n" + HabitSyncData.wrap(json) + "\n"
        assertEquals(json, HabitSyncData.unwrap(text))
        assertEquals(null, HabitSyncData.unwrap("nothing here"))
    }

    // Round 39: a note that exists but cannot be read must stop the sync, never count as "nothing there".
    private fun refused(text: String) = assertTrue(text.take(40), runCatching { HabitSyncData.readNote(text) }.exceptionOrNull() is UnreadableHabits)

    @Test
    fun aGoodNoteIsReadAndAnEmptyOneIsNothing() {
        val s = HabitState(listOf(h("r", done = setOf("2027-01-02")), h("n")))
        assertEquals(s, HabitSyncData.readNote("Text\n" + HabitSyncData.wrap(HabitSyncData.encode(s))))
        assertEquals(null, HabitSyncData.readNote("  \n"))
    }

    @Test
    fun damagedNotesAreRefused() {
        val token = HabitSyncData.wrap(HabitSyncData.encode(HabitState(listOf(h("r")))))
        refused("Údaje návykov, ale bez zápisu")
        refused(token.dropLast(HabitSyncData.End.length + 8)) // cut off
        refused(HabitSyncData.Marker + "###" + HabitSyncData.End)
        refused(HabitSyncData.wrap("{\"v\":1,\"habits\":"))
        refused(HabitSyncData.wrap("{\"v\":1}"))
        refused(HabitSyncData.wrap("{\"v\":1,\"habits\":[7]}")) // one habit not understood
    }

    @Test
    fun aNewerFormatIsRefused() = refused(HabitSyncData.wrap("{\"v\":2,\"habits\":[]}"))
}
