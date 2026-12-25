package de.mm20.launcher2.ui.launcher.widgets.school.habits

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

/**
 * One habit (round 37, user: "a motivator, a habit tracker for my goals in 2027: reading, working out,
 * on days I set"). [days]: the weekdays it is planned for. [goal]: free text shown with it ("20 strán").
 * [yearTarget]: how many times in the year, if the user set a number. [done]: the days it was done.
 */
data class Habit(
    val id: String,
    val name: String,
    val icon: String = HabitIcons.Default,
    val days: Set<DayOfWeek> = DayOfWeek.entries.toSet(),
    val goal: String = "",
    val yearTarget: Int? = null,
    val created: LocalDate,
    val done: Set<LocalDate> = emptySet(),
)

/** What a day is for a habit, for the dot grid and the week strip. */
enum class DayState { Done, Missed, Open, Rest, Future, Before }

/** The rules, without Android, so they are tested on the JVM. */
object HabitRules {

    fun isPlanned(h: Habit, day: LocalDate): Boolean = day.dayOfWeek in h.days && !day.isBefore(h.created)

    fun state(h: Habit, day: LocalDate, today: LocalDate): DayState = when {
        day in h.done -> DayState.Done
        day.isAfter(today) -> DayState.Future
        day.isBefore(h.created) -> DayState.Before
        day.dayOfWeek !in h.days -> DayState.Rest
        day == today -> DayState.Open
        else -> DayState.Missed
    }

    /**
     * Planned days done in a row up to today. Today still open does not break it (the day is not over);
     * days off do not count and do not break it either. A tick on a day off still counts as done.
     */
    fun streak(h: Habit, today: LocalDate): Int {
        var n = 0
        var d = today
        var guard = 0
        while (!d.isBefore(h.created) && guard++ < 2000) {
            when {
                d in h.done -> n++
                d == today -> {}
                isPlanned(h, d) -> return n
            }
            d = d.minusDays(1)
        }
        return n
    }

    /** The longest run of planned days done (days off skipped), from the start up to today. */
    fun bestStreak(h: Habit, today: LocalDate): Int {
        var best = 0
        var run = 0
        var d = h.created
        var guard = 0
        while (!d.isAfter(today) && guard++ < 4000) {
            when {
                d in h.done -> { run++; best = maxOf(best, run) }
                d == today -> {}
                isPlanned(h, d) -> run = 0
            }
            d = d.plusDays(1)
        }
        return best
    }

    /** Done / planned in the current month, up to today (a tick on a day off counts as an extra done). */
    fun month(h: Habit, today: LocalDate): Pair<Int, Int> {
        val start = YearMonth.from(today).atDay(1)
        var planned = 0
        var done = 0
        var d = start
        while (!d.isAfter(today)) {
            if (isPlanned(h, d)) planned++
            if (d in h.done) done++
            d = d.plusDays(1)
        }
        return done to maxOf(planned, done)
    }

    fun yearCount(h: Habit, year: Int): Int = h.done.count { it.year == year }

    /** The habits planned for [day] (or already ticked that day), in the user's order. */
    fun forDay(habits: List<Habit>, day: LocalDate): List<Habit> = habits.filter { isPlanned(it, day) || day in it.done }

    fun toggle(h: Habit, day: LocalDate): Habit = h.copy(done = if (day in h.done) h.done - day else h.done + day)

    /** Day of the year and the year's length: "deň 3 z 365". */
    fun yearDay(today: LocalDate): Pair<Int, Int> = today.dayOfYear to today.lengthOfYear()

    /** "Po St Pi", "Každý deň", "Pracovné dni", "Víkend" (Slovak, as the UI). */
    fun daysLabel(days: Set<DayOfWeek>, locale: Locale = Locale.forLanguageTag("sk")): String {
        val work = setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY)
        val sk = locale.language == "sk"
        return when (days) {
            DayOfWeek.entries.toSet() -> if (sk) "Každý deň" else "Every day"
            work -> if (sk) "Pracovné dni" else "Weekdays"
            setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY) -> if (sk) "Víkend" else "Weekend"
            else -> DayOfWeek.entries.filter { it in days }.joinToString(" ") { shortDay(it, locale) }
        }
    }

    /** "Po", "Ut", "St", "Št", "Pi", "So", "Ne". */
    fun shortDay(d: DayOfWeek, locale: Locale = Locale.forLanguageTag("sk")): String =
        if (locale.language == "sk") listOf("Po", "Ut", "St", "Št", "Pi", "So", "Ne")[d.value - 1]
        else d.getDisplayName(TextStyle.SHORT, locale).take(2)

    /** The Monday that starts [day]'s week. */
    fun weekStart(day: LocalDate): LocalDate = day.minusDays((day.dayOfWeek.value - 1).toLong())

    /**
     * The Schoolhelp note (round 37): what the habits are and how each one went, month by month, in plain
     * HTML a person and Claude can read. Only the given [year].
     */
    fun noteHtml(habits: List<Habit>, today: LocalDate, year: Int = today.year): String {
        fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
        val months = listOf("Január", "Február", "Marec", "Apríl", "Máj", "Jún", "Júl", "August", "September", "Október", "November", "December")
        val sb = StringBuilder()
        sb.append("<h1>Návyky $year</h1>")
        sb.append("<p>Zo spúšťača v telefóne, aktualizované ${today.dayOfMonth}. ${today.monthValue}. ${today.year}. Zmeny rob v spúšťači; tento zápis sa prepisuje.</p>")
        if (habits.isEmpty()) sb.append("<p>Zatiaľ žiadne návyky.</p>")
        for (h in habits) {
            sb.append("<h2>").append(esc(h.name)).append("</h2>")
            val meta = listOfNotNull(
                daysLabel(h.days),
                h.goal.takeIf { it.isNotBlank() }?.let { "cieľ: " + esc(it) },
                h.yearTarget?.let { "za rok: ${yearCount(h, year)} z $it" },
            )
            sb.append("<p>").append(meta.joinToString(" · ")).append("</p>")
            val (md, mp) = month(h, today)
            sb.append("<p>Séria: ${streak(h, today)} · najdlhšia: ${bestStreak(h, today)} · tento mesiac: $md z $mp · spolu v $year: ${yearCount(h, year)}</p>")
            sb.append("<ul>")
            for (m in 1..12) {
                val ym = YearMonth.of(year, m)
                if (ym.atDay(1).isAfter(today)) break
                val last = if (ym == YearMonth.from(today)) today else ym.atEndOfMonth()
                val doneDays = h.done.filter { it.year == year && it.monthValue == m }.map { it.dayOfMonth }.sorted()
                var planned = 0
                var d = ym.atDay(1)
                while (!d.isAfter(last)) { if (isPlanned(h, d)) planned++; d = d.plusDays(1) }
                if (planned == 0 && doneDays.isEmpty()) continue
                sb.append("<li>").append(months[m - 1]).append(": ")
                sb.append(if (doneDays.isEmpty()) "nič" else doneDays.joinToString(", "))
                sb.append(" (${doneDays.size} z ${maxOf(planned, doneDays.size)})</li>")
            }
            sb.append("</ul>")
        }
        return sb.toString()
    }
}

/** The icons a habit can have; keys are stored, so never rename one. */
object HabitIcons {
    const val Default = "dot"
    val keys = listOf("book", "fitness", "school", "walk", "sleep", "language", "music", "food", "art", "code", "journal", "heart", "sun", Default)
}
