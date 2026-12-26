package de.mm20.launcher2.ui.launcher.widgets.school.day

import de.mm20.launcher2.schoolbrief.BriefLogic
import de.mm20.launcher2.schoolbrief.Feed
import de.mm20.launcher2.schoolbrief.Lesson
import de.mm20.launcher2.schoolbrief.LessonState
import de.mm20.launcher2.schoolbrief.PlanStep
import de.mm20.launcher2.schoolbrief.SchoolTask
import de.mm20.launcher2.schoolbrief.TaskRow
import de.mm20.launcher2.schoolbrief.TodayData
import de.mm20.launcher2.schoolbrief.Todo
import de.mm20.launcher2.ui.launcher.widgets.school.habits.Habit
import de.mm20.launcher2.ui.launcher.widgets.school.habits.HabitRules
import de.mm20.launcher2.ui.launcher.widgets.school.home.HomeMoment
import de.mm20.launcher2.ui.launcher.widgets.school.home.HomeRules
import de.mm20.launcher2.ui.launcher.widgets.school.lessonsOn
import java.time.LocalDateTime
import java.time.LocalTime

/** Something on the day's line (round 41). [key] is stable, also when it is ticked. */
sealed interface DayItem {
    val key: String
    val done: Boolean get() = false

    data class Class(val lesson: Lesson) : DayItem { override val key = "l" + lesson.start }
    /** Homework, a project, a test or an appointment from Schoolhelp. */
    data class Work(val row: TaskRow, override val done: Boolean) : DayItem {
        override val key = "w" + row.task.id
        val tickable get() = row.task.kind == SchoolTask.Homework || row.task.kind == SchoolTask.Project
    }
    data class Step(val step: PlanStep) : DayItem { override val key = "s" + step.index; override val done get() = step.done }
    data class Own(val todo: Todo) : DayItem { override val key = "t" + todo.id; override val done get() = todo.done }
    data class Routine(val habit: Habit, override val done: Boolean) : DayItem { override val key = "h" + habit.id }
}

/** The day from top to bottom: behind you, now, what is left. */
data class DayLine(
    /** Lessons that are over, shown as one row. */
    val passed: List<Lesson>,
    /** Done before this visit, shown as one row. */
    val finished: List<DayItem>,
    /** Ticked during this visit: they stay visible, so a wrong tap can be undone. */
    val ticked: List<DayItem>,
    val now: DayItem?,
    val rest: List<DayItem>,
    /** In the evening before a school day. */
    val tomorrow: Lesson?,
    /** End of the last lesson while school is not over. */
    val schoolUntil: String?,
) {
    private val left get() = listOfNotNull(now) + rest
    /** Things still to do; lessons do not count. */
    val open: Int get() = left.count { it !is DayItem.Class }
    /** What Schoolhelp's plan says is left. */
    val planMinutes: Int get() = left.sumOf { (it as? DayItem.Step)?.step?.minutes ?: 0 }
    val isEmpty get() = passed.isEmpty() && finished.isEmpty() && ticked.isEmpty() && now == null && rest.isEmpty()
}

object DayRules {
    private val TomorrowFrom: LocalTime = LocalTime.of(18, 0)

    /**
     * [kept] = school tasks ticked during this visit (the feed drops them at once), [stay] = keys of
     * everything ticked during this visit.
     *
     * "Now" is what the home screen says, so the two never disagree about school work. Only where home has
     * nothing for school (it does not know the plan or the own tasks), the first open thing of the day.
     */
    fun line(
        feed: Feed?, data: TodayData?, habits: List<Habit>, now: LocalDateTime,
        kept: List<TaskRow> = emptyList(), stay: Set<String> = emptySet(),
    ): DayLine {
        val today = now.toLocalDate()
        val time = now.toLocalTime().toString().take(5)
        val state = feed?.let { BriefLogic.lessonState(it, now) }
        // One row per key, whatever the data says: two rows with the same key would crash the list
        // (parallel lessons that start together).
        val lessons = feed?.let { lessonsOn(it, today) }.orEmpty().distinctBy { it.start }
        val (over, ahead) = lessons.partition { it.end <= time }
        val moment = feed?.let { HomeRules.moment(it, now, habits) }

        val steps = data?.steps.orEmpty().map { DayItem.Step(it) }
        val keptIds = kept.map { it.task.id }.toSet()
        val rows = feed?.let { BriefLogic.visibleTasks(it.tasks, today) }.orEmpty().filter { it.task.id !in keptIds }
        // A test the plan already has a step for is that step, not a second row.
        fun planned(r: TaskRow) = steps.find { !it.done && r.task.kind == SchoolTask.Test && r.task.subject.isNotBlank() && it.step.subject.equals(r.task.subject, ignoreCase = true) }
        val study = (moment as? HomeMoment.Study)?.row
        val work = rows.filter { r ->
            when (r.task.kind) {
                SchoolTask.Appointment -> r.due == today && (r.task.time == null || r.task.time!! >= time)
                // A test of today is written, there is nothing left to do for it.
                SchoolTask.Test -> r.due == today.plusDays(1) || r.task.id == study?.task?.id
                else -> !r.due.isAfter(today.plusDays(1)) || r.task.id == study?.task?.id
            } && planned(r) == null
        }
        val (dates, tasks) = work.partition { it.task.kind == SchoolTask.Appointment }
        val all: List<DayItem> = (
            dates.map { DayItem.Work(it, false) } +
                kept.map { DayItem.Work(it, true) } + tasks.map { DayItem.Work(it, false) } +
                steps + data?.todos.orEmpty().map { DayItem.Own(it) } +
                HabitRules.forDay(habits, today).map { DayItem.Routine(it, today in it.done) }
            ).distinctBy { it.key }
        val open = all.filter { !it.done }
        val free = state is LessonState.Weekend || state is LessonState.DayOff
        val first = when (moment) {
            is HomeMoment.InLesson -> DayItem.Class(moment.lesson)
            is HomeMoment.NextLesson -> DayItem.Class(moment.lesson)
            is HomeMoment.Study -> planned(moment.row) ?: open.find { it.key == "w" + moment.row.task.id }
            is HomeMoment.OpenHabit -> open.find { it.key == "h" + moment.habit.id }.takeIf { free }
            else -> null
        } ?: open.firstOrNull { !(it is DayItem.Work && it.row.task.kind == SchoolTask.Appointment) }

        val (ticked, finished) = all.filter { it.done }.partition { it.key in stay }
        return DayLine(
            passed = over, finished = finished, ticked = ticked, now = first,
            rest = (ahead.map { DayItem.Class(it) } + open).filter { it.key != first?.key },
            tomorrow = if (feed == null || now.toLocalTime() < TomorrowFrom) null
            else BriefLogic.nextSchoolDay(feed, today)?.takeIf { it.date == today.plusDays(1) }?.first,
            schoolUntil = ahead.maxOfOrNull { it.end },
        )
    }
}
