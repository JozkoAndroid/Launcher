package de.mm20.launcher2.ui.launcher.widgets.school.habits

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

/**
 * One habit (round 37, user: "a motivator, a habit tracker for my goals in 2027: reading, working out,
 * on days I set"). [days]: the weekdays it is planned for. [goal]: free text shown with it ("20 strán").
 * [monthTarget]: how many times a month, if the user set a number (round 38: a month, not the year).
 * [done]: the days it was done. Sync (round 38): [edited] = when the definition last changed (ms),
 * [changes] = when each recent day was ticked or unticked (ms), so devices agree on un-ticks.
 */
data class Habit(
    val id: String,
    val name: String,
    val icon: String = HabitIcons.Default,
    val days: Set<DayOfWeek> = DayOfWeek.entries.toSet(),
    val goal: String = "",
    val monthTarget: Int? = null,
    val created: LocalDate,
    val done: Set<LocalDate> = emptySet(),
    val edited: Long = 0L,
    val changes: Map<LocalDate, Long> = emptyMap(),
)

/** What a day is for a habit, for the dot grid and the week strip. */
enum class DayState { Done, Missed, Open, Rest, Future, Before }

/** What [HabitRules.push] has to say. */
sealed interface HabitPush {
    /** Nothing in a row yet: today is the first. */
    data object Start : HabitPush
    /** A run ended; the best one so far shows it can be done. */
    data class Again(val best: Int) : HabitPush
    /** Today makes it [n] in a row. */
    data class Today(val n: Int) : HabitPush
    /** Today makes it [n] in a row, more than ever. */
    data class Record(val n: Int) : HabitPush
    /** Done (or a day off): [run] in a row, [left] more to [goal]; 0 = past every goal. */
    data class Next(val run: Int, val left: Int, val goal: Int) : HabitPush
    /** A day off and nothing in a row. */
    data object Rest : HabitPush
}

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

    private val Goals = listOf(3, 7, 14, 21, 30, 50, 75, 100, 150, 200, 300, 365)

    /**
     * One true sentence that makes the next tick worth it (round 46, user: "a bit more motivation for the
     * habit"). Only from what was ticked; a missed day is never held against the user.
     */
    fun push(h: Habit, today: LocalDate): HabitPush {
        val run = streak(h, today)
        val best = bestStreak(h, today)
        val open = isPlanned(h, today) && today !in h.done
        return when {
            open && run == 0 -> if (best >= 3) HabitPush.Again(best) else HabitPush.Start
            // [best] includes the run that is going on: with it, today makes a new one.
            open && run == best && run >= 3 && h.done.size > run -> HabitPush.Record(run + 1)
            open -> HabitPush.Today(run + 1)
            run == 0 -> HabitPush.Rest
            else -> Goals.firstOrNull { it > run }?.let { HabitPush.Next(run, it - run, it) } ?: HabitPush.Next(run, 0, run)
        }
    }

    /** The last seven days, today last. */
    fun week(h: Habit, today: LocalDate): List<Pair<LocalDate, DayState>> =
        (6L downTo 0L).map { today.minusDays(it) }.map { it to state(h, it, today) }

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
    fun month(h: Habit, today: LocalDate): Pair<Int, Int> = month(h, YearMonth.from(today), today)

    /** Done / planned in [ym]: a past month whole, the current one up to today, a future one empty. */
    fun month(h: Habit, ym: YearMonth, today: LocalDate): Pair<Int, Int> {
        val last = if (YearMonth.from(today) == ym) today else ym.atEndOfMonth()
        var planned = 0
        var done = 0
        var d = ym.atDay(1)
        while (!d.isAfter(last)) {
            if (isPlanned(h, d)) planned++
            if (d in h.done) done++
            d = d.plusDays(1)
        }
        return done to maxOf(planned, done)
    }

    /** The months before the current one since the habit started, newest first, at most [max]. */
    fun pastMonths(h: Habit, today: LocalDate, max: Int = 6): List<YearMonth> {
        val start = YearMonth.from(h.created)
        val out = mutableListOf<YearMonth>()
        var m = YearMonth.from(today).minusMonths(1)
        while (!m.isBefore(start) && out.size < max) { out += m; m = m.minusMonths(1) }
        return out
    }

    /**
     * The habit to nudge (round 38, user: on the weekend, "the habit I was not so consistent in"): of the
     * habits planned today and not done yet, the one with the lowest share done this month; ties go to the
     * shorter streak. Null when there is nothing open today.
     */
    fun weakest(habits: List<Habit>, today: LocalDate): Habit? = habits
        .filter { isPlanned(it, today) && today !in it.done }
        .minWithOrNull(compareBy<Habit>({ h -> month(h, today.minusDays(1)).let { (d, p) -> if (p == 0) 1f else d.toFloat() / p } }, { streak(it, today) }))

    /**
     * What the daily brief may say about habits (round 38, user: habits "in the Prehľad text"): today's
     * plan with streaks and month numbers, the weakest marked. Plain Slovak for the model; null = none today.
     */
    fun briefContext(habits: List<Habit>, today: LocalDate): String? {
        val todays = forDay(habits, today)
        if (todays.isEmpty()) return null
        val weak = weakest(habits, today)
        return todays.joinToString("; ") { h ->
            val (d, p) = month(h, today)
            buildString {
                append(h.name)
                if (h.goal.isNotBlank()) append(" (").append(h.goal).append(")")
                append(if (today in h.done) ": dnes už splnené" else ": dnes ešte nie")
                append(", séria ").append(streak(h, today))
                append(", tento mesiac ").append(d).append(" z ").append(p)
                if (h.id == weak?.id) append(", najmenej pravidelný")
            }
        }
    }

    fun yearCount(h: Habit, year: Int): Int = h.done.count { it.year == year }

    /** The habits planned for [day] (or already ticked that day), in the user's order. */
    fun forDay(habits: List<Habit>, day: LocalDate): List<Habit> = habits.filter { isPlanned(it, day) || day in it.done }

    /** Ticks or unticks [day] and notes when ([at], ms), so a sync knows which device changed it last. */
    fun toggle(h: Habit, day: LocalDate, at: Long = System.currentTimeMillis()): Habit =
        h.copy(done = if (day in h.done) h.done - day else h.done + day, changes = h.changes + (day to at))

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
                h.monthTarget?.let { "cieľ: $it× za mesiac" },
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
