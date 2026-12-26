package de.mm20.launcher2.ui.launcher.widgets.school.pages

import de.mm20.launcher2.schoolbrief.BriefLogic
import de.mm20.launcher2.schoolbrief.Feed
import de.mm20.launcher2.schoolbrief.Lesson
import de.mm20.launcher2.schoolbrief.SchoolTask
import de.mm20.launcher2.schoolbrief.TaskRow
import de.mm20.launcher2.schoolbrief.TodayData
import de.mm20.launcher2.ui.launcher.widgets.school.habits.Habit
import de.mm20.launcher2.ui.launcher.widgets.school.habits.HabitRules
import de.mm20.launcher2.ui.launcher.widgets.school.lessonsOn
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.ChronoUnit

/** Something worth doing with a free moment (round 42). */
sealed interface Suggestion {
    val key: String

    /** Homework, a project, or a test to learn for. */
    data class Work(val row: TaskRow, val days: Int) : Suggestion { override val key = "w" + row.task.id }
    data class Step(val index: Int, val text: String, val minutes: Int?) : Suggestion { override val key = "s$index" }
    data class Routine(val habit: Habit, val done: Int, val planned: Int) : Suggestion { override val key = "h" + habit.id }
}

/** "Čo teraz": what fits the minutes there are, the most useful first. No score, no invented reasons. */
object NowRules {
    val Minutes = listOf(10, 25, 45)

    fun suggestions(feed: Feed?, data: TodayData?, habits: List<Habit>, now: LocalDateTime, minutes: Int): List<Suggestion> {
        val today = now.toLocalDate()
        val rows = feed?.let { BriefLogic.visibleTasks(it.tasks, today) }.orEmpty()
            .filter { it.task.kind != SchoolTask.Appointment && !(it.task.kind == SchoolTask.Test && it.due == today) }
            .map { Suggestion.Work(it, ChronoUnit.DAYS.between(today, it.due).toInt()) }
        val steps = data?.steps.orEmpty().filter { !it.done }.map { Suggestion.Step(it.index, it.text, it.minutes) to it.subject }
        // The plan's step for a test is that test, once.
        val planned = steps.map { it.second.lowercase() }.filter { it.isNotBlank() }.toSet()
        val routines = habits.filter { HabitRules.isPlanned(it, today) && today !in it.done }
            .map { h -> HabitRules.month(h, today).let { (d, p) -> Suggestion.Routine(h, d, p) } }
            .sortedBy { if (it.planned == 0) 1f else it.done.toFloat() / it.planned }
        fun rank(s: Suggestion): Int = when (s) {
            is Suggestion.Work -> {
                val test = s.row.task.kind == SchoolTask.Test
                when {
                    !s.row.overdue && s.days <= 1 -> if (test) 1 else 0
                    test && s.days <= 3 -> 2
                    s.row.overdue -> 3
                    test -> 6
                    else -> 7
                }
            }
            // A step longer than the time there is still counts, but later.
            is Suggestion.Step -> if (s.minutes == null || s.minutes <= minutes) 4 else 8
            // Ten minutes are a habit's size, not a chapter's.
            is Suggestion.Routine -> if (minutes <= 10) 2 else 5
        }
        val work = rows.filter { !(it.row.task.kind == SchoolTask.Test && it.row.task.subject.lowercase() in planned) }
        return (work + steps.map { it.first } + routines).sortedBy(::rank)
    }
}

/** What is still open before the day ends (round 42). */
data class CloseList(
    /** The day that ends; before four in the morning that is still yesterday. */
    val day: LocalDate,
    val habits: List<Habit>,
    /** Homework and projects due by tomorrow that are not done. */
    val work: List<TaskRow>,
    /** Tomorrow's lessons, once each; empty when there is no school. */
    val bag: List<Lesson>,
    val first: Lesson?,
    val alarm: Alarm,
) {
    sealed interface Alarm {
        /** [sleepUntil] = when to fall asleep for eight hours; null = that is over, [minutes] are left. */
        data class Set(val at: LocalTime, val sleepUntil: LocalTime?, val minutes: Int) : Alarm
        /** School tomorrow and no alarm. */
        data object Missing : Alarm
        data object NotNeeded : Alarm
    }

    fun open(packed: Boolean): Int =
        habits.count { day !in it.done } + work.size + (if (bag.isNotEmpty() && !packed) 1 else 0) + (if (alarm == Alarm.Missing) 1 else 0)
}

object CloseRules {
    private const val Sleep = 8 * 60L

    fun list(feed: Feed?, habits: List<Habit>, now: LocalDateTime, nextAlarm: LocalDateTime?): CloseList {
        // After midnight, still awake: the day that ends is yesterday, the school day comes in a few hours.
        val today = now.toLocalDate()
        val day = if (now.hour < 4) today.minusDays(1) else today
        val school = day.plusDays(1)
        val lessons = feed?.let { lessonsOn(it, school) }.orEmpty()
        val rings = nextAlarm?.takeIf { it.isAfter(now) && it.isBefore(school.atTime(14, 0)) }
        return CloseList(
            day = day,
            habits = HabitRules.forDay(habits, day),
            work = feed?.let { BriefLogic.visibleTasks(it.tasks, today) }.orEmpty()
                .filter { (it.task.kind == SchoolTask.Homework || it.task.kind == SchoolTask.Project) && !it.due.isAfter(school) },
            bag = lessons.distinctBy { it.subject },
            first = lessons.firstOrNull(),
            alarm = when {
                rings != null -> {
                    val left = ChronoUnit.MINUTES.between(now, rings)
                    CloseList.Alarm.Set(rings.toLocalTime(), rings.minusMinutes(Sleep).takeIf { left >= Sleep }?.toLocalTime(), left.toInt())
                }
                lessons.isNotEmpty() -> CloseList.Alarm.Missing
                else -> CloseList.Alarm.NotNeeded
            },
        )
    }

    /** From when the home screen offers to close the day. */
    val From: LocalTime = LocalTime.of(20, 0)
}
