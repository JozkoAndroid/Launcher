package de.mm20.launcher2.ui.launcher.widgets.school.day

import de.mm20.launcher2.schoolbrief.Feed
import de.mm20.launcher2.schoolbrief.PlanStep
import de.mm20.launcher2.schoolbrief.SampleFeed
import de.mm20.launcher2.schoolbrief.SchoolTask
import de.mm20.launcher2.schoolbrief.TaskRow
import de.mm20.launcher2.schoolbrief.TodayData
import de.mm20.launcher2.schoolbrief.Todo
import de.mm20.launcher2.ui.launcher.widgets.school.habits.Habit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime

class DayRulesTest {
    // Tuesday; lessons 08:00 to 15:35, six of them.
    private val day = LocalDate.parse("2026-11-10")
    private fun at(t: String, d: LocalDate = day) = LocalDateTime.parse("${d}T$t")
    private fun feed(vararg t: SchoolTask): Feed = SampleFeed.create(day, OffsetDateTime.parse("2026-11-10T09:00:00+01:00")).copy(tasks = t.toList(), daysOff = emptyList())
    private fun task(kind: String, id: String, days: Long, subject: String = "Mathe", time: String? = null) = SchoolTask(id, kind, id, subject, day.plusDays(days).toString(), time)
    private fun data(steps: List<PlanStep> = emptyList(), todos: List<Todo> = emptyList()) = TodayData(day.toString(), steps, todos)
    private val step = PlanStep(1, "Lernen", 25, "Ethik", false)
    private val habit = Habit("r", "Čítanie", created = day.minusDays(9))

    @Test
    fun duringSchoolTheLessonIsNowAndTheRestWaits() {
        val d = DayRules.line(feed(task(SchoolTask.Homework, "a", 1)), data(listOf(step)), listOf(habit), at("10:00"))
        assertEquals("l09:55", d.now?.key)
        assertEquals(1, d.passed.size)
        assertEquals("15:35", d.schoolUntil)
        assertEquals(listOf("l10:45", "l11:45", "l12:35", "l14:05", "wa", "s1", "hr"), d.rest.map { it.key })
        assertEquals(3, d.open)
    }

    @Test
    fun afterSchoolItIsWhatHomeSays() {
        val d = DayRules.line(feed(task(SchoolTask.Homework, "later", 5), task(SchoolTask.Homework, "due", 1)), data(listOf(step)), listOf(habit), at("16:00"))
        assertEquals("wdue", d.now?.key)
        // Work that is not due yet stays on home and in Schoolhelp.
        assertEquals(listOf("s1", "hr"), d.rest.map { it.key })
        assertEquals(6, d.passed.size)
        assertNull(d.schoolUntil)
        assertEquals(25, d.planMinutes)
    }

    @Test
    fun aPlannedTestIsOneThingNotTwo() {
        val f = feed(task(SchoolTask.Test, "test", 3, "ethik"))
        assertEquals("s1", DayRules.line(f, data(listOf(step)), emptyList(), at("16:00")).let { d -> assertEquals(1, d.open); d.now?.key })
        // The step is done: the test is still something to learn for.
        assertEquals("wtest", DayRules.line(f, data(listOf(step.copy(done = true))), emptyList(), at("16:00")).now?.key)
    }

    @Test
    fun withoutSchoolWorkThePlanThenOwnTasksThenHabits() {
        val todo = Todo("t", "Kniha", false)
        fun now(d: TodayData) = DayRules.line(feed(), d, listOf(habit), at("16:00")).now?.key
        assertEquals("s1", now(data(listOf(step), listOf(todo))))
        assertEquals("tt", now(data(todos = listOf(todo))))
        assertEquals("hr", now(data()))
        // Saturday: the habit first, like on home.
        assertEquals("hr", DayRules.line(feed(), data(todos = listOf(todo)), listOf(habit), at("10:00", day.plusDays(4))).now?.key)
    }

    @Test
    fun tickedThingsStayForThisVisit() {
        val done = data(listOf(step.copy(done = true)), listOf(Todo("t", "Kniha", true)))
        val row = TaskRow(task(SchoolTask.Homework, "a", 0), day, false)
        val d = DayRules.line(feed(), done, emptyList(), at("16:00"), kept = listOf(row), stay = setOf("s1", "wa"))
        assertEquals(listOf("wa", "s1"), d.ticked.map { it.key })
        assertEquals(listOf("tt"), d.finished.map { it.key })
        assertNull(d.now)
        assertEquals(0, d.open)
        // The feed still has the task as open for a moment: it is not shown twice.
        val twice = DayRules.line(feed(row.task), done, emptyList(), at("16:00"), kept = listOf(row), stay = setOf("s1", "wa"))
        assertNull(twice.now)
        assertEquals(1, twice.ticked.count { it.key == "wa" })
    }

    @Test
    fun todaysDateHasItsTimeAndIsNeverTheThingForNow() {
        val f = feed(task(SchoolTask.Appointment, "eltern", 0, "", "17:00"))
        val d = DayRules.line(f, data(), emptyList(), at("16:00"))
        assertNull(d.now)
        assertEquals(listOf("weltern"), d.rest.map { it.key })
        assertTrue(DayRules.line(f, data(), emptyList(), at("17:30")).rest.isEmpty())
    }

    @Test
    fun tomorrowOnlyInTheEveningBeforeSchool() {
        assertNull(DayRules.line(feed(), null, emptyList(), at("17:00")).tomorrow)
        assertEquals("Slovakisch", DayRules.line(feed(), null, emptyList(), at("19:00")).tomorrow?.subject)
        assertNull(DayRules.line(feed(), null, emptyList(), at("19:00", day.plusDays(3))).tomorrow)
        assertTrue(DayRules.line(null, null, emptyList(), at("19:00")).isEmpty)
    }

    @Test
    fun parallelLessonsAndRepeatedStepsGiveOneRowEach() {
        val f = feed().let { it.copy(timetable = it.timetable.mapValues { (_, l) -> l + l.map { x -> x.copy(subject = "Parallel") } }) }
        val d = DayRules.line(f, data(listOf(step, step)), emptyList(), at("10:00"))
        val keys = listOfNotNull(d.now).plus(d.rest).map { it.key }
        assertEquals(keys.distinct(), keys)
        assertEquals(1, d.passed.size)
    }

    @Test
    fun keysAreUnique() {
        val f = SampleFeed.create(day, OffsetDateTime.parse("2026-11-10T09:00:00+01:00"))
        for (h in 0..23) for (d in 0L..6L) {
            val l = DayRules.line(f, data(listOf(step, step.copy(index = 2)), listOf(Todo("t", "x", false), Todo("u", "y", true))), listOf(habit), at("%02d:20".format(h), day.plusDays(d)))
            val keys = (l.finished + l.ticked + listOfNotNull(l.now) + l.rest).map { it.key }
            assertEquals(keys, keys.distinct())
        }
    }
}
