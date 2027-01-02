package de.mm20.launcher2.ui.launcher.widgets.school.habits

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

/** Round 48: when home asks, and that no answer is ever lost between two devices. */
class DayLogTest {
    private val day = LocalDate.parse("2027-01-04")
    private fun at(t: String) = LocalDateTime.parse(t)

    @Test
    fun asksFromSevenUntilAnswered_afterMidnightStillAboutThatDay() {
        assertNull(DayRules.ask(emptyMap(), at("2027-01-04T18:59")))
        assertEquals(day, DayRules.ask(emptyMap(), at("2027-01-04T19:00")))
        assertEquals(day, DayRules.ask(emptyMap(), at("2027-01-05T01:30")))
        assertNull(DayRules.ask(mapOf(day to DayEntry(3)), at("2027-01-04T21:00")))
        // Removed again: it may be asked again.
        assertEquals(day, DayRules.ask(mapOf(day to DayEntry(0, at = 5)), at("2027-01-04T21:00")))
    }

    @Test
    fun aForgottenYesterdayIsAskedInTheMorning_onlyOnceItIsInUse_andNeverByItself() {
        val morning = at("2027-01-05T07:00")
        assertNull(DayRules.ask(emptyMap(), morning))
        val used = mapOf(day.minusDays(1) to DayEntry(4))
        assertEquals(day, DayRules.ask(used, morning))
        assertNull(DayRules.popUp(used, morning, null))
        assertNull(DayRules.ask(used, at("2027-01-05T12:00")))
    }

    @Test
    fun comesUpByItselfOncePerEvening() {
        val now = at("2027-01-04T19:20")
        assertEquals(day, DayRules.popUp(emptyMap(), now, day.minusDays(1)))
        assertNull(DayRules.popUp(emptyMap(), now, day))
    }

    @Test
    fun threeReasonsAtMost_theOldestGoes() {
        val e = listOf("school", "sport", "rest", "ill").fold(DayEntry(2)) { e, id -> DayRules.reason(e, id) }
        assertEquals(listOf("sport", "rest", "ill"), e.why)
        assertEquals(listOf("sport", "ill"), DayRules.reason(e, "rest").why)
    }

    @Test
    fun aHabitIsComparedOnlyWithEnoughDaysOnBothSides() {
        val h = Habit("a", "Čítanie", created = day, done = (0L until 14).map { day.plusDays(it) }.toSet())
        val log = (0L until 28).associate { day.plusDays(it) to DayEntry(if (it < 7 || it == 20L) 4 else 3) }
        assertEquals(50 to 7, DayRules.compare(h, log))
        assertNull(DayRules.compare(h, log - day.plusDays(20)))
        // Days from before the habit existed say nothing about it.
        assertNull(DayRules.compare(h.copy(created = day.plusDays(20)), log))
    }

    @Test
    fun theLaterAnswerWins_alsoARemoval() {
        val a = mapOf(day to DayEntry(4, listOf("rest"), "pláž", 10), day.plusDays(1) to DayEntry(1, at = 3))
        val b = mapOf(day to DayEntry(2, at = 20), day.plusDays(1) to DayEntry(0, at = 9), day.plusDays(2) to DayEntry(5, at = 1))
        val m = DayLogData.merge(a, b)
        assertEquals(m, DayLogData.merge(b, a))
        assertEquals(mapOf(day to DayEntry(2, at = 20), day.plusDays(1) to DayEntry(0, at = 9), day.plusDays(2) to DayEntry(5, at = 1)), m)
        val same = DayEntry(3, note = "a", at = 7) to DayEntry(3, note = "b", at = 7)
        assertEquals(DayLogData.merge(mapOf(day to same.first), mapOf(day to same.second)), DayLogData.merge(mapOf(day to same.second), mapOf(day to same.first)))
    }

    @Test
    fun writtenAndReadTheSame_unknownReasonsToo() {
        val log = mapOf(day to DayEntry(4, listOf("rest", "holiday2029"), "Kľud, \"more\" & <slnko>", 10), LocalDate.parse("2028-02-29") to DayEntry(5, at = 2))
        val note = "Nemeň tento zápis.\n" + DayLogData.wrap(DayLogData.encode(log, 2027)) + "\n"
        assertEquals(log.filterKeys { it.year == 2027 }, DayLogData.readNote(note))
        assertEquals(log.filterKeys { it.year == 2028 }, DayLogData.decode(DayLogData.encode(log, 2028)))
    }

    @Test
    fun aDamagedOrNewerNoteIsNeverTakenForEmpty() {
        assertEquals(emptyMap<LocalDate, DayEntry>(), DayLogData.readNote(" "))
        val good = DayLogData.encode(mapOf(day to DayEntry(4, at = 1)), 2027)
        for (bad in listOf("hocičo", DayLogData.wrap(good).dropLast(9), DayLogData.wrap(good.replace("\"v\":1", "\"v\":2")), DayLogData.wrap(good.replace("01-04", "13-04")), DayLogData.wrap(good.replace("\"f\":4", "\"f\":9")))) {
            assertTrue(bad, runCatching { DayLogData.readNote(bad) }.exceptionOrNull() is UnreadableHabits)
        }
    }
}
