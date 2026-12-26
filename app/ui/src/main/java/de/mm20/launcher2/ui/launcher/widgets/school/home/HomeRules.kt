package de.mm20.launcher2.ui.launcher.widgets.school.home

import de.mm20.launcher2.schoolbrief.BriefLogic
import de.mm20.launcher2.schoolbrief.Feed
import de.mm20.launcher2.schoolbrief.Lesson
import de.mm20.launcher2.schoolbrief.LessonState
import de.mm20.launcher2.schoolbrief.SchoolTask
import de.mm20.launcher2.schoolbrief.TaskRow
import de.mm20.launcher2.ui.launcher.widgets.school.context.ContextCard
import de.mm20.launcher2.ui.launcher.widgets.school.context.ContextRules
import de.mm20.launcher2.ui.launcher.widgets.school.context.ContextSettings
import de.mm20.launcher2.ui.launcher.widgets.school.habits.Habit
import de.mm20.launcher2.ui.launcher.widgets.school.habits.HabitRules
import de.mm20.launcher2.ui.launcher.widgets.school.lessonsOn
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.ChronoUnit

/** The one thing the home screen puts first right now (round 40). */
sealed interface HomeMoment {
    data class InLesson(val lesson: Lesson, val next: Lesson?, val minutesLeft: Int) : HomeMoment
    /** Before school or in a break. */
    data class NextLesson(val lesson: Lesson) : HomeMoment
    /** Something to work on: homework, a project or a test to learn for. */
    data class Study(val row: TaskRow) : HomeMoment
    data class OpenHabit(val habit: Habit) : HomeMoment
    /** Late evening before a school day. */
    data class Tomorrow(val first: Lesson) : HomeMoment
    data object Free : HomeMoment
}

/** A segment of the day line; [fill] = how much of it is over (0..1). */
data class DayPart(val name: Name, val current: Boolean, val fill: Float) {
    enum class Name { Morning, School, Afternoon, Day, Evening }
}

object HomeRules {
    const val MaxTasks = 3
    private const val TestSoonDays = 3L
    private val EveningFrom: LocalTime = LocalTime.of(18, 0)
    private val TomorrowFrom: LocalTime = LocalTime.of(21, 0)

    /**
     * School time shows the lesson. After it, what helps most: work due today or tomorrow, a test within three
     * days, overdue work, then a test this week, then the next work. On free days the weakest open habit comes before anything that is not due yet
     * (round 38). Late in the evening, once nothing is due, tomorrow's first lesson.
     */
    fun moment(feed: Feed, now: LocalDateTime, habits: List<Habit>): HomeMoment {
        val today = now.toLocalDate()
        val state = BriefLogic.lessonState(feed, now)
        when (state) {
            is LessonState.InLesson -> {
                val left = ChronoUnit.MINUTES.between(now.toLocalTime(), LocalTime.parse(state.current.end)).coerceAtLeast(0)
                return HomeMoment.InLesson(state.current, state.next, left.toInt())
            }
            is LessonState.Upcoming -> return HomeMoment.NextLesson(state.next)
            else -> {}
        }
        val free = state is LessonState.Weekend || state is LessonState.DayOff
        val rows = BriefLogic.visibleTasks(feed.tasks, today)
        val work = rows.filter { it.task.kind == SchoolTask.Homework || it.task.kind == SchoolTask.Project }
        // Round 43: something overdue no longer hides a test in the next days.
        val urgent = work.firstOrNull { !it.overdue && !it.due.isAfter(today.plusDays(1)) }
        val late = work.firstOrNull { it.overdue }
        val test = rows.firstOrNull { it.task.kind == SchoolTask.Test && it.due.isAfter(today) }
        if (urgent != null) return HomeMoment.Study(urgent)
        if (test != null && test.due == today.plusDays(1)) return HomeMoment.Study(test)
        if (late != null) return HomeMoment.Study(test?.takeIf { !it.due.isAfter(today.plusDays(TestSoonDays)) } ?: late)
        if (!now.toLocalTime().isBefore(TomorrowFrom)) {
            BriefLogic.nextSchoolDay(feed, today)?.takeIf { it.date == today.plusDays(1) }?.let { return HomeMoment.Tomorrow(it.first) }
        }
        val habit = HabitRules.weakest(habits, today)
        if (free && habit != null) return HomeMoment.OpenHabit(habit)
        (test ?: work.firstOrNull())?.let { return HomeMoment.Study(it) }
        return if (habit != null) HomeMoment.OpenHabit(habit) else HomeMoment.Free
    }

    /** The day as a line: morning, school, afternoon, evening; without school morning, day, evening. */
    fun dayParts(feed: Feed?, now: LocalDateTime): List<DayPart> {
        val today = now.toLocalDate()
        val state = feed?.let { BriefLogic.lessonState(it, now) }
        val lessons = if (feed == null || state is LessonState.DayOff || state is LessonState.Weekend) emptyList() else lessonsOn(feed, today)
        val bounds: List<Triple<DayPart.Name, LocalTime, LocalTime>> = if (lessons.isNotEmpty()) {
            val start = LocalTime.parse(lessons.first().start)
            val end = lessons.maxOf { LocalTime.parse(it.end) }
            val evening = maxOf(EveningFrom, end.plusHours(1))
            listOf(
                Triple(DayPart.Name.Morning, LocalTime.of(5, 0), start),
                Triple(DayPart.Name.School, start, end),
                Triple(DayPart.Name.Afternoon, end, evening),
                Triple(DayPart.Name.Evening, evening, LocalTime.MAX),
            )
        } else listOf(
            Triple(DayPart.Name.Morning, LocalTime.of(5, 0), LocalTime.NOON),
            Triple(DayPart.Name.Day, LocalTime.NOON, EveningFrom),
            Triple(DayPart.Name.Evening, EveningFrom, LocalTime.MAX),
        )
        val t = now.toLocalTime()
        return bounds.mapIndexed { i, (name, from, to) ->
            val current = t < to && (t >= from || i == 0)
            val fill = when {
                t >= to -> 1f
                t <= from -> 0f
                else -> (t.toSecondOfDay() - from.toSecondOfDay()).toFloat() / (to.toSecondOfDay() - from.toSecondOfDay()).coerceAtLeast(1)
            }
            DayPart(name, current, fill)
        }
    }

    /** "Mathe: Arbeitsblatt 2" under a line that already says Mathe reads as "Arbeitsblatt 2". */
    fun shortTitle(t: SchoolTask): String {
        val s = t.subject.trim()
        if (s.isEmpty() || !t.title.startsWith(s, ignoreCase = true)) return t.title
        val rest = t.title.drop(s.length)
        if (!rest.startsWith(":")) return t.title
        return rest.drop(1).trim().ifEmpty { t.title }.replaceFirstChar { it.titlecase() }
    }

    // ------------------------------------------------------------------------------------- warnings

    private val LunchFrom: LocalTime = LocalTime.of(10, 0)
    private val LunchUntil: LocalTime = LocalTime.of(13, 30)
    private val StepsFrom: LocalTime = LocalTime.of(18, 0)

    /**
     * What may interrupt at the top of the home screen: only what matters now. Data almost used up,
     * Instagram over the limit, today's lunch around noon, birthdays, messages, steps in the evening.
     * Null for a card that has nothing to say. The key changes when it gets worse (data every 10 %,
     * Instagram every further limit), so a closed warning comes back then, else the next day.
     */
    fun warningKey(c: ContextCard, now: LocalDateTime, s: ContextSettings): String? {
        val t = now.toLocalTime()
        val day: LocalDate = now.toLocalDate()
        return when (c) {
            is ContextCard.MobileData -> if (!ContextRules.showData(c.usedBytes, s)) null
                // Once per step and plan period, not every day.
                else "data:${ContextRules.cycleStart(day, s)}:${c.usedBytes * 10 / s.planBytes}"
            is ContextCard.Instagram -> if (!ContextRules.showInstagram(c.minutes, s)) null else "instagram:$day:${c.minutes / s.instagramLimit.coerceAtLeast(1)}"
            is ContextCard.Lunch -> if (c.tomorrow || t.isBefore(LunchFrom) || t.isAfter(LunchUntil)) null else "lunch:$day"
            is ContextCard.Birthday -> "birthday:$day:${c.contactId}"
            is ContextCard.NameDay -> c.contactId?.let { "nameday:$day:$it" }
            is ContextCard.Chats -> "chats:$day:${c.unread}"
            is ContextCard.Steps -> if (t.isBefore(StepsFrom) || c.steps >= c.goal) null else "steps:$day"
            is ContextCard.TestSoon, is ContextCard.Music -> null
        }
    }

    private fun weight(c: ContextCard): Int = when (c) {
        is ContextCard.Instagram -> 0
        is ContextCard.MobileData -> 1
        is ContextCard.Lunch -> 2
        is ContextCard.Birthday -> 3
        is ContextCard.NameDay -> 4
        is ContextCard.Chats -> 5
        else -> 6
    }

    /** The one warning to show, with its key; closed ones are skipped. */
    fun warning(cards: List<ContextCard>, now: LocalDateTime, s: ContextSettings, closed: Set<String>): Pair<ContextCard, String>? =
        cards.sortedBy(::weight).firstNotNullOfOrNull { c -> warningKey(c, now, s)?.takeIf { it !in closed }?.let { c to it } }
}
