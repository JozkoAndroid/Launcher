package de.mm20.launcher2.ui.launcher.widgets.school.home

import de.mm20.launcher2.schoolbrief.BriefLogic
import de.mm20.launcher2.schoolbrief.DayOff
import de.mm20.launcher2.schoolbrief.Feed
import de.mm20.launcher2.schoolbrief.SampleFeed
import de.mm20.launcher2.schoolbrief.SchoolTask
import de.mm20.launcher2.ui.launcher.widgets.school.context.ContextCard
import de.mm20.launcher2.ui.launcher.widgets.school.context.ContextSettings
import de.mm20.launcher2.ui.launcher.widgets.school.habits.Habit
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime

class HomeRulesTest {
    // Tuesday; lessons 08:00 to 15:35.
    private val day = LocalDate.parse("2026-11-10")
    private fun at(t: String, d: LocalDate = day) = LocalDateTime.parse("${d}T$t")
    private fun feed(tasks: List<SchoolTask> = emptyList(), daysOff: List<DayOff> = emptyList()): Feed =
        SampleFeed.create(day, OffsetDateTime.parse("2026-11-10T09:00:00+01:00")).copy(tasks = tasks, daysOff = daysOff)
    private fun task(kind: String, title: String, due: LocalDate, subject: String = "Mathe") = SchoolTask(title, kind, title, subject, due.toString())
    private val habit = Habit("h", "Čítanie", "book", DayOfWeek.entries.toSet(), "", null, LocalDate.parse("2026-11-01"), emptySet())
    private val s = ContextSettings()

    @Test
    fun schoolTimeShowsTheLesson() {
        val hw = task(SchoolTask.Homework, "A", day)
        val m = HomeRules.moment(feed(listOf(hw)), at("09:10"), listOf(habit)) as HomeMoment.InLesson
        assertEquals("Physik", m.lesson.subject)
        assertEquals(25, m.minutesLeft)
        assertEquals("Wirtschaft", (HomeRules.moment(feed(listOf(hw)), at("09:40"), emptyList()) as HomeMoment.NextLesson).lesson.subject)
    }

    @Test
    fun afterSchoolTheMostUsefulWork() {
        val tomorrow = task(SchoolTask.Homework, "tomorrow", day.plusDays(1))
        val later = task(SchoolTask.Homework, "later", day.plusDays(4))
        val test = task(SchoolTask.Test, "test", day.plusDays(3))
        fun top(vararg t: SchoolTask) = (HomeRules.moment(feed(t.toList()), at("16:30"), listOf(habit)) as HomeMoment.Study).row.task.title
        assertEquals("tomorrow", top(tomorrow, later, test))
        assertEquals("test", top(later, test))
        assertEquals("later", top(later))
        assertTrue(HomeRules.moment(feed(), at("16:30"), listOf(habit)) is HomeMoment.OpenHabit)
        assertEquals(HomeMoment.Free, HomeRules.moment(feed(), at("16:30"), emptyList()))
    }

    @Test
    fun aTestTodayIsNoLongerSomethingToLearnFor() {
        assertEquals(HomeMoment.Free, HomeRules.moment(feed(listOf(task(SchoolTask.Test, "test", day))), at("16:30"), emptyList()))
    }

    @Test
    fun lateEveningShowsTomorrowUnlessWorkIsDue() {
        assertEquals("Slovakisch", (HomeRules.moment(feed(listOf(task(SchoolTask.Homework, "later", day.plusDays(4)))), at("21:30"), listOf(habit)) as HomeMoment.Tomorrow).first.subject)
        assertTrue(HomeRules.moment(feed(listOf(task(SchoolTask.Homework, "due", day.plusDays(1)))), at("21:30"), emptyList()) is HomeMoment.Study)
    }

    @Test
    fun freeDaysPutTheHabitBeforeWorkThatIsNotDue() {
        val sat = day.plusDays(4)
        val later = task(SchoolTask.Homework, "later", sat.plusDays(4))
        assertTrue(HomeRules.moment(feed(listOf(later)), at("10:00", sat), listOf(habit)) is HomeMoment.OpenHabit)
        assertTrue(HomeRules.moment(feed(listOf(later)), at("10:00", sat), listOf(habit.copy(done = setOf(sat)))) is HomeMoment.Study)
        // Holidays: no "tomorrow" in the evening.
        val off = listOf(DayOff("Ferien", day.toString(), day.plusDays(9).toString()))
        assertTrue(HomeRules.moment(feed(listOf(later), off), at("21:30"), listOf(habit)) is HomeMoment.OpenHabit)
    }

    @Test
    fun titlesDropTheSubjectTheLineAboveSays() {
        assertEquals("Arbeitsblatt 2", HomeRules.shortTitle(task(SchoolTask.Homework, "Mathe: Arbeitsblatt 2", day)))
        assertEquals("Mathematik lernen", HomeRules.shortTitle(task(SchoolTask.Homework, "Mathematik lernen", day)))
        assertEquals("Mathe:", HomeRules.shortTitle(task(SchoolTask.Homework, "Mathe:", day)))
    }

    @Test
    fun instagramWarnsFromTheLimitAndAgainAtTheNext() {
        fun key(min: Long) = HomeRules.warningKey(ContextCard.Instagram(min), at("16:00"), s)
        assertNull(key(29))
        assertEquals(key(30), key(59))
        assertTrue(key(60) != key(59))
        val cards = listOf(ContextCard.Instagram(35))
        assertEquals(cards[0], HomeRules.warning(cards, at("16:00"), s, emptySet())?.first)
        assertNull(HomeRules.warning(cards, at("16:00"), s, setOf(key(30)!!)))
    }

    @Test
    fun warningsOnlyWhenTheyMatter() {
        fun key(c: ContextCard, t: String) = HomeRules.warningKey(c, at(t), s)
        assertNull(key(ContextCard.MobileData(2_000_000_000, s.planBytes), "12:00"))
        assertTrue(key(ContextCard.MobileData(2_900_000_000, s.planBytes), "12:00") != null)
        assertNull(key(ContextCard.Lunch("Z2", "x"), "08:00"))
        assertTrue(key(ContextCard.Lunch("Z2", "x"), "11:00") != null)
        assertNull(key(ContextCard.Lunch("Z2", "x", tomorrow = true), "11:00"))
        assertNull(key(ContextCard.Steps(100, 8000), "15:30"))
        assertTrue(key(ContextCard.Steps(100, 8000), "18:30") != null)
        assertNull(key(ContextCard.Steps(9000, 8000), "18:30"))
        assertNull(key(ContextCard.NameDay(listOf("René"), null, null), "12:00"))
    }

    @Test
    fun functionsAreFoundWithoutAccents() {
        val habits = SchoolFunctions.single { it.id == "habits" }
        assertTrue(matches(habits, "Návyky", "navy"))
        assertTrue(matches(habits, "Návyky", "Náv"))
        assertFalse(matches(habits, "Návyky", "n"))
        assertFalse(matches(habits, "Návyky", "youtube"))
        assertTrue(matches(SchoolFunctions.single { it.id == "day" }, "Môj deň", "moj d"))
    }

    @Test
    fun theTvGetsStepsDataAndLunchOnly() {
        val cards = listOf(
            ContextCard.Steps(3120, 8000), ContextCard.MobileData(1_304_999_999, 3_500_000_000, day.plusDays(8)),
            ContextCard.Lunch("Z2", "x", tomorrow = true), ContextCard.Instagram(47), ContextCard.Birthday("Osoba", 1),
        )
        val v = TvSnapshot.values(cards, day)!!
        assertEquals(setOf("v", "day", "steps", "data", "lunch"), v.keys)
        val raw = TvSnapshot.token(v, 5).removePrefix("TV-DATA-V1:").removeSuffix(":END")
        val back = Json.parseToJsonElement(String(java.util.Base64.getDecoder().decode(raw))).jsonObject
        assertEquals("1300000000", back["data"]!!.jsonObject["used"]!!.jsonPrimitive.content)
        assertEquals("2026-11-11", back["lunch"]!!.jsonObject["day"]!!.jsonPrimitive.content)
        assertEquals("5", back["at"]!!.jsonPrimitive.content)
        assertNull(TvSnapshot.values(listOf(ContextCard.Instagram(47)), day))
    }

    @Test
    fun healthForTheTv_onlyWhatWasMeasured() {
        val night = TvHealth.Night(day.minusDays(1).atTime(23, 10), day.atTime(6, 40))
        val nap = TvHealth.Night(day.atTime(15, 0), day.atTime(15, 30))
        val run = TvHealth.Workout("run", day.minusDays(2).atTime(17, 5), 31, 5200, 152)
        val gym = TvHealth.Workout("strength", day.minusDays(1).atTime(18, 0), 45, 0, null)
        assertEquals(
            """{"sleep":{"day":"$day","min":450,"from":"23:10","to":"06:40"},"workouts":[{"type":"strength","start":"${day.minusDays(1)}T18:00","min":45},{"type":"run","start":"${day.minusDays(2)}T17:05","min":31,"m":5200,"bpm":152}]}""",
            TvHealth.json(listOf(nap, night), listOf(run, gym), day).toString(),
        )
        // Yesterday's night is not today's sleep, and nothing measured says nothing.
        assertNull(TvHealth.json(listOf(TvHealth.Night(day.minusDays(2).atTime(23, 0), day.minusDays(1).atTime(7, 0))), emptyList(), day))
    }

    @Test
    fun aTestSoonComesBeforeOverdueWork_butNotBeforeWorkForTomorrow() {
        val late = task(SchoolTask.Homework, "late", day.minusDays(2))
        val tomorrow = task(SchoolTask.Homework, "tomorrow", day.plusDays(1))
        fun top(vararg t: SchoolTask) = (HomeRules.moment(feed(t.toList()), at("16:30"), emptyList()) as HomeMoment.Study).row.task.title
        assertEquals("soon", top(late, task(SchoolTask.Test, "soon", day.plusDays(3))))
        assertEquals("late", top(late, task(SchoolTask.Test, "far", day.plusDays(5))))
        assertEquals("tomorrow", top(late, tomorrow, task(SchoolTask.Test, "soon", day.plusDays(3))))
    }

    @Test
    fun anOwnFocusLengthStaysInItsRange() {
        assertEquals(listOf(5, 45, 180), listOf(1f, 46.4f, 300f).map { de.mm20.launcher2.ui.launcher.widgets.school.FocusLength.snap(it) })
        assertEquals(47, de.mm20.launcher2.ui.launcher.widgets.school.FocusLength.clamp(47))
    }

    @Test
    fun theTvGetsTomorrowsBagAndTheLastDaysSteps() {
        fun bag(now: LocalDateTime, vararg packed: String) = TvSnapshot.bag(HomeFrame.feed, now, { packed.toSet() }, "športové", "výtvarné")
        val evening = bag(day.atTime(20, 0), "Slovakisch")!!
        assertEquals(day.plusDays(1).toString(), evening["day"]!!.jsonPrimitive.content)
        val items = evening["items"]!!.jsonArray.map { it.jsonObject["text"]!!.jsonPrimitive.content to (it.jsonObject["done"]!!.jsonPrimitive.content == "true") }
        assertEquals("Slovakisch" to true, items.first())
        assertEquals(1, items.count { it.second })
        // Half past midnight it is still that same school day; on Friday evening there is none.
        assertEquals(evening["day"], bag(day.plusDays(1).atTime(0, 30))!!["day"])
        assertNull(bag(day.plusDays(3).atTime(20, 0)))
        val v = TvSnapshot.values(listOf(ContextCard.Steps(3120, 8000)), day)!!
        assertEquals("[7400,null,9100]", TvSnapshot.withDays(v, listOf(7400, null, 9100))["steps"]!!.jsonObject["days"].toString())
        assertEquals(v, TvSnapshot.withDays(v, listOf(null, null)))
    }

    @Test
    fun theShortOverviewSaysOnlyWhatHomeDoesNot() {
        val f = HomeFrame.feed
        val tue = HomeFrame.day
        // Tuesday afternoon: school until the last lesson, then the next day.
        assertEquals(listOf(tue, "08:00", "15:35"), HomeMoreRules.short(f, tue.atTime(12, 0))!!.let { listOf(it.day, it.from, it.to) })
        assertEquals(tue.plusDays(1), HomeMoreRules.short(f, tue.atTime(15, 35))!!.day)
        // Friday evening: Monday. In the holidays: until when, and the first day after.
        assertEquals(tue.plusDays(6), HomeMoreRules.short(f, tue.plusDays(3).atTime(18, 0))!!.day)
        val off = HomeMoreRules.short(f, java.time.LocalDateTime.parse("2026-12-29T10:00"))!!
        assertEquals(java.time.LocalDate.parse("2027-01-06") to java.time.LocalDate.parse("2027-01-07"), off.offUntil to off.day)
        // The test that home's own list can show is not said again; the one further down is.
        val listed = BriefLogic.visibleTasks(f.tasks, tue).take(HomeRules.MaxTasks + 1).map { it.task.id }
        val test = HomeMoreRules.short(f, tue.atTime(12, 0))!!.test!!
        assertTrue(test.first.id !in listed && test.first.kind == SchoolTask.Test)
        assertNull(HomeMoreRules.short(f.copy(tasks = emptyList(), timetable = emptyMap()), tue.atTime(12, 0)))
    }

    @Test
    fun messagesComeBeforeBirthdays() {
        val s = ContextSettings()
        val cards = listOf(ContextCard.NameDay(listOf("Ema"), "Ema", 1), ContextCard.Chats(2))
        assertEquals(cards[1], HomeRules.warning(cards, HomeFrame.day.atTime(16, 0), s, emptySet())?.first)
    }

    @Test
    fun aDayWithoutStepsIsNotADayWithZero() {
        assertEquals(listOf(null, 0.4f, 0f), HomeMoreRules.bars(listOf(null, 5_000, 0), 10_000))
        assertEquals(1f, HomeMoreRules.bars(listOf(20_000), 10_000).single())
    }

    @Test
    fun theTabletShowsTheDayAndTheAbiturInsteadOfSteps() {
        val tablet = HomeStore.defaultParts(true)
        assertEquals(setOf(HomePart.Brief, HomePart.Abi, HomePart.Habits), tablet)
        assertEquals(setOf(HomePart.Brief, HomePart.Health, HomePart.Habits), HomeStore.defaultParts(false))
    }
}
