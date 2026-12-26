package de.mm20.launcher2.ui.launcher.widgets.school.pages

import de.mm20.launcher2.schoolbrief.PlanStep
import de.mm20.launcher2.schoolbrief.SchoolTask
import de.mm20.launcher2.schoolbrief.TodayData
import de.mm20.launcher2.ui.launcher.widgets.school.FocusLog
import de.mm20.launcher2.ui.launcher.widgets.school.habits.Habit
import de.mm20.launcher2.ui.launcher.widgets.school.home.HomeFrame
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** Round 42: "Čo teraz", "Zavrieť deň", links and the focus log. Tuesday 10 November 2026, invented data. */
class PagesRulesTest {
    private val day = HomeFrame.day
    private val now = day.atTime(16, 0)
    private fun task(id: String, kind: String, inDays: Long, subject: String = "", done: Boolean = false) =
        SchoolTask(id, kind, "T$id", subject, day.plusDays(inDays).toString(), done = done)
    private fun habit(id: String, done: Set<LocalDate> = emptySet(), days: Set<DayOfWeek> = DayOfWeek.entries.toSet()) =
        Habit(id, id, days = days, created = day.minusDays(5), done = done)
    private fun feed(vararg t: SchoolTask) = HomeFrame.feed.copy(tasks = t.toList())
    private fun keys(l: List<Suggestion>) = l.map { it.key }

    @Test
    fun mostUsefulFirst() {
        val f = feed(
            task("late", SchoolTask.Homework, -1), task("t3", SchoolTask.Test, 3, "Physik"), task("t6", SchoolTask.Test, 6, "Bio"),
            task("p5", SchoolTask.Project, 5), task("today", SchoolTask.Test, 0), task("date", SchoolTask.Appointment, 1),
        )
        val data = TodayData(day.toString(), listOf(PlanStep(0, "a", 20, "", false), PlanStep(1, "b", 40, "", false), PlanStep(2, "c", 5, "", true)), emptyList())
        assertEquals(listOf("wlate", "wt3", "s0", "hr", "wt6", "wp5", "s1"), keys(NowRules.suggestions(f, data, listOf(habit("r")), now, 25)))
    }

    @Test
    fun tenMinutesBringTheHabitForward() {
        val f = feed(task("t6", SchoolTask.Test, 6, "Bio"))
        val data = TodayData(day.toString(), listOf(PlanStep(0, "a", null, "", false)), emptyList())
        assertEquals("hr", keys(NowRules.suggestions(f, data, listOf(habit("r")), now, 10)).first())
        assertEquals("s0", keys(NowRules.suggestions(f, data, listOf(habit("r")), now, 25)).first())
    }

    @Test
    fun aPlannedTestIsNotOfferedTwice_doneHabitsNotAtAll() {
        val f = feed(task("t", SchoolTask.Test, 2, "Ethik"))
        val data = TodayData(day.toString(), listOf(PlanStep(4, "Für Ethik lernen", 25, "ethik", false)), emptyList())
        assertEquals(listOf("s4"), keys(NowRules.suggestions(f, data, listOf(habit("r", setOf(day)), habit("w", days = setOf(DayOfWeek.SUNDAY))), now, 25)))
        assertTrue(NowRules.suggestions(null, null, emptyList(), now, 25).isEmpty())
    }

    @Test
    fun closing_countsWhatIsOpen() {
        val f = feed(task("h", SchoolTask.Homework, 1), task("later", SchoolTask.Homework, 3), task("t", SchoolTask.Test, 1))
        val l = CloseRules.list(f, listOf(habit("a", setOf(day)), habit("b")), day.atTime(21, 0), day.plusDays(1).atTime(6, 45))
        assertEquals(listOf("h"), l.work.map { it.task.id })
        assertEquals(CloseList.Alarm.Set(LocalTime.of(6, 45), LocalTime.of(22, 45), 585), l.alarm)
        assertEquals(3, l.open(packed = false))
        assertEquals(2, l.open(packed = true))
        assertEquals(l.bag.map { it.subject }.distinct(), l.bag.map { it.subject })
    }

    @Test
    fun closing_lateAndAfterMidnight() {
        val late = CloseRules.list(HomeFrame.feed, emptyList(), day.atTime(23, 45), day.plusDays(1).atTime(6, 45)).alarm as CloseList.Alarm.Set
        assertNull(late.sleepUntil)
        assertEquals(420, late.minutes)
        // Half past midnight on Wednesday: Tuesday is being closed, Wednesday's lessons are next.
        val h = habit("a", setOf(day))
        val after = CloseRules.list(feed(), listOf(h), day.plusDays(1).atTime(0, 30), null)
        assertEquals(day, after.day)
        assertEquals(1, after.open(true)) // only the missing alarm
        assertEquals(CloseRules.list(feed(), listOf(h), day.atTime(21, 0), null).first, after.first)
    }

    @Test
    fun closing_noSchoolNeedsNoAlarm_andAnAlarmTomorrowEveningIsNotIt() {
        val friday = day.plusDays(3)
        val l = CloseRules.list(feed(), emptyList(), friday.atTime(21, 0), null)
        assertEquals(CloseList.Alarm.NotNeeded, l.alarm)
        assertEquals(0, l.open(false))
        assertEquals(CloseList.Alarm.Missing, CloseRules.list(feed(), emptyList(), day.atTime(21, 0), day.plusDays(1).atTime(18, 0)).alarm)
        assertEquals(CloseList.Alarm.Missing, CloseRules.list(feed(), emptyList(), day.atTime(21, 0), LocalDateTime.of(day, LocalTime.of(20, 0))).alarm)
    }

    @Test
    fun onlyWebLinks() {
        assertEquals("https://drive.example.org/d/1", DocStore.link(" https://drive.example.org/d/1 "))
        for (bad in listOf("", "drive.example.org", "http://example.org", "javascript:alert(1)", "https://", "https://a b.sk", "file:///x")) assertNull(bad, DocStore.link(bad))
    }

    @Test
    fun focusLogLine() {
        val e = FocusLog.parse("20000|25|Učenie: a | b")!!
        assertEquals(25, e.minutes)
        assertEquals("Učenie: a | b", e.text)
        assertNull(FocusLog.parse("x|25|a"))
        assertNull(FocusLog.parse(""))
        assertFalse(e.day == LocalDate.now())
    }

    @Test
    fun documentsFollowTheAppointmentAndAreNeverLost() {
        val local = SchoolTask("local-1", SchoolTask.Appointment, "Stretnutie", due = day.toString())
        val key = DocStore.key(local)
        assertEquals(key, DocStore.key(local.copy(id = "remote-9", title = "Stretnutie ")))
        val all = mapOf(key to listOf(Doc("1", "a", "https://a.sk")), DocStore.Loose to listOf(Doc("2", "b", "https://b.sk")), "staré|2026-01-01" to listOf(Doc("3", "c", "https://c.sk")))
        assertEquals(listOf("2", "3"), DocStore.loose(all, setOf(key)).map { it.second.id })
        assertEquals(3, DocStore.loose(all, emptySet()).size)
    }

    @Test
    fun functionsInTheEveningAndInTheAssistant() {
        val f = de.mm20.launcher2.ui.launcher.widgets.school.home.functionsNow(pages = true, evening = true)
        assertEquals("close", f[1].id)
        assertEquals(de.mm20.launcher2.ui.launcher.widgets.school.home.SchoolFunctions.toSet(), f.toSet())
        assertTrue(de.mm20.launcher2.ui.launcher.widgets.school.home.functionsNow(pages = false, evening = false).none { it.id in setOf("day", "ask", "widgets") })
    }
}
