package de.mm20.launcher2.ui.launcher.widgets.school.habits

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

/** Round 37: streaks, month numbers, day states and the Schoolhelp note of the habit tracker. */
class HabitRulesTest {
    private val mwf = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY)
    private fun d(s: String) = LocalDate.parse(s)
    // 2027-01-04 is a Monday.
    private fun gym(vararg done: String) = Habit("g", "Cvičenie", "fitness", mwf, "30 min", 12, created = d("2027-01-01"), done = done.map(::d).toSet())

    @Test
    fun streakSkipsDaysOffAndKeepsTodayOpen() {
        val h = gym("2027-01-04", "2027-01-06", "2027-01-08")
        // Saturday: Mon, Wed, Fri done; the weekend does not break it.
        assertEquals(3, HabitRules.streak(h, d("2027-01-09")))
        // Monday morning, not done yet: still 3 (the day is not over).
        assertEquals(3, HabitRules.streak(h, d("2027-01-11")))
        // Wednesday with Monday missed: 0.
        assertEquals(0, HabitRules.streak(h, d("2027-01-13")))
        assertEquals(3, HabitRules.bestStreak(h, d("2027-01-13")))
    }

    @Test
    fun aTickOnADayOffCounts() {
        val h = gym("2027-01-04", "2027-01-05")
        assertEquals(2, HabitRules.streak(h, d("2027-01-05")))
        assertEquals(2 to 2, HabitRules.month(h, d("2027-01-05")))
    }

    @Test
    fun monthAndYearNumbers() {
        val h = gym("2027-01-04", "2027-01-08")
        // Planned up to Fri 8 Jan: Mon 4, Wed 6, Fri 8 (1 Jan was a Friday too).
        assertEquals(2 to 4, HabitRules.month(h, d("2027-01-08")))
        assertEquals(2, HabitRules.yearCount(h, 2027))
    }

    @Test
    fun dayStatesForTheGrid() {
        val h = gym("2027-01-04")
        val today = d("2027-01-08")
        assertEquals(DayState.Done, HabitRules.state(h, d("2027-01-04"), today))
        assertEquals(DayState.Missed, HabitRules.state(h, d("2027-01-06"), today))
        assertEquals(DayState.Rest, HabitRules.state(h, d("2027-01-05"), today))
        assertEquals(DayState.Open, HabitRules.state(h, today, today))
        assertEquals(DayState.Future, HabitRules.state(h, d("2027-01-11"), today))
        assertEquals(DayState.Before, HabitRules.state(h, d("2026-12-30"), today))
    }

    @Test
    fun todaysListAndToggle() {
        val read = Habit("r", "Čítanie", created = d("2027-01-01"))
        val gym = gym()
        assertEquals(listOf("r", "g"), HabitRules.forDay(listOf(read, gym), d("2027-01-04")).map { it.id })
        assertEquals(listOf("r"), HabitRules.forDay(listOf(read, gym), d("2027-01-05")).map { it.id })
        val ticked = HabitRules.toggle(gym, d("2027-01-05"))
        assertTrue(d("2027-01-05") in ticked.done)
        assertEquals(listOf("r", "g"), HabitRules.forDay(listOf(read, ticked), d("2027-01-05")).map { it.id })
        assertFalse(d("2027-01-05") in HabitRules.toggle(ticked, d("2027-01-05")).done)
    }

    @Test
    fun labels() {
        assertEquals("Po St Pi", HabitRules.daysLabel(mwf))
        assertEquals("Každý deň", HabitRules.daysLabel(DayOfWeek.entries.toSet()))
        assertEquals("Pracovné dni", HabitRules.daysLabel(setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY)))
        assertEquals(d("2027-01-04"), HabitRules.weekStart(d("2027-01-09")))
    }

    @Test
    fun schoolhelpNoteIsPlainAndEscaped() {
        val h = gym("2027-01-04", "2027-01-08").copy(name = "Cvičenie <ráno>")
        val html = HabitRules.noteHtml(listOf(h), d("2027-01-09"))
        assertTrue(html.contains("<h1>Návyky 2027</h1>"))
        assertTrue(html.contains("Cvičenie &lt;ráno&gt;"))
        assertTrue(html.contains("Január: 4, 8 (2 z 4)"))
        assertTrue(html.contains("cieľ: 12× za mesiac"))
    }

    // Round 38.
    @Test
    fun pastMonthsAndMonthNumbers() {
        val h = gym("2027-01-04", "2027-02-01", "2027-03-01").copy(created = d("2026-12-15"))
        val today = d("2027-03-02")
        assertEquals(listOf("2027-02", "2027-01", "2026-12"), HabitRules.pastMonths(h, today).map { it.toString() })
        // February 2027: 12 Mon/Wed/Fri, one done.
        assertEquals(1 to 12, HabitRules.month(h, java.time.YearMonth.of(2027, 2), today))
    }

    @Test
    fun weakestIsTheLeastRegularOpenOne() {
        val today = d("2027-01-15") // Friday
        val read = Habit("r", "Čítanie", created = d("2027-01-01"), done = (1..14).map { d("2027-01-%02d".format(it)) }.toSet())
        val gym = gym("2027-01-04")
        assertEquals("g", HabitRules.weakest(listOf(read, gym), today)?.id)
        // Done today: no longer a candidate.
        assertEquals("r", HabitRules.weakest(listOf(read, HabitRules.toggle(gym, today)), today)?.id)
        assertEquals(null, HabitRules.weakest(listOf(HabitRules.toggle(read, today)), today))
    }

    @Test
    fun briefContextNamesTheWeakest() {
        val today = d("2027-01-15")
        val text = HabitRules.briefContext(listOf(gym("2027-01-04"), Habit("r", "Čítanie", created = d("2027-01-01"), done = setOf(today))), today)!!
        assertTrue(text, text.contains("Cvičenie (30 min): dnes ešte nie") && text.contains("najmenej pravidelný"))
        assertTrue(text, text.contains("Čítanie: dnes už splnené"))
        assertEquals(null, HabitRules.briefContext(listOf(gym()), d("2027-01-16")))
    }

    @Test
    fun whatTheNextTickBrings() {
        val run = arrayOf("2027-01-04", "2027-01-06", "2027-01-08")
        // Monday 11, open: the first run ever is not called a record.
        assertEquals(HabitPush.Today(4), HabitRules.push(gym(*run), d("2027-01-11")))
        // Done: 4 in a row, the next goal is 7. The same on the day off after it.
        assertEquals(HabitPush.Next(4, 3, 7), HabitRules.push(gym(*run, "2027-01-11"), d("2027-01-11")))
        assertEquals(HabitPush.Next(4, 3, 7), HabitRules.push(gym(*run, "2027-01-11"), d("2027-01-12")))
        // Wednesday, Monday missed: the best run is the reason to start again.
        assertEquals(HabitPush.Again(3), HabitRules.push(gym(*run), d("2027-01-13")))
        // As long as the best run before: today is a record.
        assertEquals(HabitPush.Record(4), HabitRules.push(gym(*run, "2027-01-13", "2027-01-15", "2027-01-18"), d("2027-01-20")))
        assertEquals(HabitPush.Start, HabitRules.push(gym(), d("2027-01-04")))
        assertEquals(HabitPush.Rest, HabitRules.push(gym(), d("2027-01-05")))
    }

    @Test
    fun theLastSevenDaysEndToday() {
        val w = HabitRules.week(gym("2027-01-04"), d("2027-01-06"))
        assertEquals(7, w.size)
        assertEquals(d("2027-01-06") to DayState.Open, w.last())
        assertEquals(DayState.Done, w[4].second)
        assertEquals(DayState.Before, w.first().second)
    }

    /** Round 46: "only one of the habits in the evening, which is reading". */
    @Test
    fun theReminderBelongsToOneHabit() {
        val all = listOf("gym", "read")
        // The one switch of before was on: both, until one is switched off.
        val before = HabitReminder.Settings(ids = null)
        assertTrue(before.any && before.isOn("gym") && before.isOn("read"))
        val s = before.with("gym", false, all)
        assertFalse(s.isOn("gym"))
        assertTrue(s.isOn("read") && s.any)
        assertFalse(s.isOn("new"))
        assertFalse(s.with("read", false, all).any)
        // The other device's id for the same habit.
        assertTrue(s.renamed(mapOf("read" to "tablet")).isOn("tablet"))
        assertFalse(HabitReminder.Settings().any)
    }
}
