package de.mm20.launcher2.ui.launcher.widgets.school.home

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.PermissionController
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.launcher.widgets.school.SchoolFonts
import de.mm20.launcher2.ui.launcher.widgets.school.SchoolTokens
import de.mm20.launcher2.ui.launcher.widgets.school.context.ContextCard
import de.mm20.launcher2.ui.launcher.widgets.school.context.ContextSources
import de.mm20.launcher2.ui.launcher.widgets.school.habits.DayState
import de.mm20.launcher2.ui.launcher.widgets.school.habits.Habit
import de.mm20.launcher2.ui.launcher.widgets.school.habits.HabitPush
import de.mm20.launcher2.ui.launcher.widgets.school.habits.HabitRules
import de.mm20.launcher2.ui.launcher.widgets.school.schoolAccent
import de.mm20.launcher2.ui.launcher.widgets.school.schoolContentColor
import de.mm20.launcher2.ui.launcher.widgets.school.wallpaperShadow
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.sp
import de.mm20.launcher2.schoolbrief.AbiRepository
import de.mm20.launcher2.schoolbrief.AbiRules
import de.mm20.launcher2.schoolbrief.AbiState
import de.mm20.launcher2.schoolbrief.BriefLogic
import de.mm20.launcher2.schoolbrief.Feed
import de.mm20.launcher2.ui.launcher.widgets.school.pages.Dots
import de.mm20.launcher2.ui.launcher.widgets.school.pages.goalText
import de.mm20.launcher2.ui.launcher.widgets.school.pages.problemText
import de.mm20.launcher2.ui.launcher.widgets.school.habits.DayLog
import de.mm20.launcher2.ui.launcher.widgets.school.habits.DayRules
import de.mm20.launcher2.ui.launcher.widgets.school.habits.MoodDot
import de.mm20.launcher2.ui.launcher.widgets.school.habits.DayTile
import de.mm20.launcher2.ui.launcher.widgets.school.bringList
import de.mm20.launcher2.ui.launcher.widgets.school.dueLabel
import de.mm20.launcher2.ui.launcher.widgets.school.lessonsOn
import de.mm20.launcher2.schoolbrief.SchoolTask
import org.koin.compose.koinInject
import java.time.OffsetDateTime
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/** What the watch and the phone measured; null = not known, never guessed. */
internal data class HomeHealth(
    val steps: Long?, val goal: Long,
    /** The six days before today, oldest first. */
    val before: List<Long?> = emptyList(),
    val sleepMinutes: Int? = null, val workouts: Int? = null,
    /** Asks for steps, sleep and workouts; null = nothing to ask. */
    val onAllow: (() -> Unit)? = null,
)

/** Null on a device without Samsung Health and without steps: there the part is left out. */
@Composable
internal fun homeHealth(cards: List<ContextCard>, today: LocalDate, onGranted: () -> Unit): HomeHealth? {
    val context = LocalContext.current
    var reads by remember { mutableIntStateOf(0) }
    var more by remember { mutableStateOf<HomeHealth?>(null) }
    var missing by remember { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) { reads++; onGranted() }
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) { reads++; onPauseOrDispose {} }
    LaunchedEffect(reads, today) {
        val (sleep, workouts) = TvHealth.forHome(context, today)
        more = HomeHealth(null, 0, ContextSources.stepsBefore(context, today, 6), sleep, workouts)
        // Asked once: after two refusals Android shows nothing any more, and a dead button is worse than none.
        missing = !HomeStore.healthAsked(context) && hasSamsungHealth(context) && ContextSources.healthConnectAvailable(context) &&
            !(ContextSources.hasStepsPermission(context) && TvHealth.granted(context).isNotEmpty())
    }
    val steps = cards.firstNotNullOfOrNull { it as? ContextCard.Steps }
    val m = more
    val allow = if (missing) ({ HomeStore.setHealthAsked(context); runCatching { ask.launch(TvHealth.Permissions + ContextSources.StepsPermission) }; Unit }) else null
    if (steps == null && m?.sleepMinutes == null && m?.workouts == null && allow == null) return null
    return HomeHealth(steps?.steps, steps?.goal ?: 0, m?.before.orEmpty(), m?.sleepMinutes, m?.workouts, allow)
}

private fun hasSamsungHealth(context: Context) =
    context.packageManager.getLaunchIntentForPackage(ContextSources.SamsungHealthPackage) != null

/**
 * Below the first page of home (round 46, user: "if I scroll down, I have some more things like Schoolhelp
 * messages, and health, and a bit more motivation for the habit"). The first page stays the answer to "what
 * now?"; nothing here is urgent, so nothing here has a filled button. A part without data is left out.
 */
@Composable
internal fun HomeMore(
    parts: Set<HomePart>, feed: Feed?, abi: AbiState?, health: HomeHealth?, habits: List<Habit>, habitProblem: String?, now: LocalDateTime,
    onHealth: () -> Unit, onHabits: (String) -> Unit, onBrief: () -> Unit, onAbi: () -> Unit, onEdit: () -> Unit,
    log: DayLog = emptyMap(), asks: Boolean = false,
) {
    val content = schoolContentColor()
    val wide = LocalConfiguration.current.screenWidthDp >= 600
    val today = now.toLocalDate()
    fun part(p: HomePart): (@Composable (Modifier) -> Unit)? = if (p !in parts) null else when (p) {
        HomePart.Brief -> feed?.takeIf { HomeMoreRules.short(it, now) != null }?.let { f -> { DayOverview(f, now, content, it, onBrief) } }
        HomePart.Abi -> abi?.let { a -> { Framed(content, it, onAbi) { Abi(a, content) } } }
        HomePart.Health -> health?.let { h -> { Health(h, content, it, onHealth) } }
        HomePart.Habits -> if (habits.isEmpty() && !asks && log.isEmpty()) null else ({ Habits(habits, log, asks, habitProblem, today, content, it, onHabits) })
    }
    CompositionLocalProvider(LocalContentColor provides content) {
        Column(Modifier.fillMaxWidth().padding(horizontal = if (wide) 32.dp else 16.dp).padding(top = 20.dp, bottom = 16.dp)) {
            val right = if (!wide) emptyList() else listOfNotNull(HomePart.Habits, HomePart.Health.takeIf { HomePart.Abi in parts })
            val (b, a) = HomePart.entries.partition { it in right }.let { (r, l) -> r.sortedDescending().mapNotNull(::part) to l.mapNotNull(::part) }
            // One side alone gets the whole width's first half, not a hole next to it.
            val sides = listOf(a, b).filter { it.isNotEmpty() }
            // Both sides end at the same height.
            if (wide) Row(Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Max)) {
                Column(Modifier.weight(1f)) { Stack(sides.getOrNull(0).orEmpty(), Modifier.weight(1f)) }
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) { Stack(sides.getOrNull(1).orEmpty(), Modifier.weight(1f)) }
            } else Stack(a)
            Box(Modifier.fillMaxWidth().padding(top = if (sides.isEmpty()) 0.dp else 20.dp), contentAlignment = Alignment.Center) {
                QuietText(stringResource(R.string.parts_edit), content, onEdit)
            }
        }
    }
}

@Composable
private fun Stack(parts: List<@Composable (Modifier) -> Unit>, last: Modifier = Modifier) = parts.forEachIndexed { i, p ->
    if (i > 0) Spacer(Modifier.height(16.dp))
    p(if (i == parts.lastIndex) last else Modifier)
}

/** Every part has the same quiet frame (round 49, user: "they should all get some kind of border"), made like the folders. */
@Composable
private fun Framed(content: Color, modifier: Modifier = Modifier, onOpen: (() -> Unit)? = null, inside: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(28.dp)
    Column(
        modifier.fillMaxWidth().clip(shape).background(content.copy(alpha = 0.08f)).border(1.dp, content.copy(alpha = 0.24f), shape)
            .then(if (onOpen != null) Modifier.clickable(role = Role.Button, onClick = onOpen) else Modifier).padding(start = 18.dp, end = 18.dp, top = 6.dp, bottom = 18.dp),
        content = inside,
    )
}

@Composable
private fun Head(text: String, content: Color, end: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = line(14, content, FontWeight.SemiBold), color = content.copy(alpha = 0.78f), modifier = Modifier.weight(1f), maxLines = 1)
        end()
    }
}

// ----------------------------------------------------------------------------------- day and Abitur

/**
 * The short "Prehľad dňa": when school is, what to bring, and the next test that is not in the list above (round 49,
 * user: "make sure it doesn't duplicate the tasks"). The brief's own sentences are almost only those tasks; a tap opens them.
 */
@Composable
internal fun DayOverview(f: Feed, now: LocalDateTime, content: Color, modifier: Modifier = Modifier, onOpen: () -> Unit) {
    val s = HomeMoreRules.short(f, now) ?: return
    val locale = LocalConfiguration.current.locales[0]
    val today = now.toLocalDate()
    val stale = BriefLogic.isStale(f, OffsetDateTime.now()) && !LocalInspectionMode.current
    Framed(content, modifier, onOpen) {
        Head(stringResource(R.string.brief_title), content) {
            if (stale) Text(stringResource(R.string.school_stale), style = line(14, content), color = content.copy(alpha = 0.78f), maxLines = 1)
        }
        val first = s.day?.let { d ->
            val far = today.until(d, java.time.temporal.ChronoUnit.DAYS)
            when {
                far == 0L && now.toLocalTime().toString() < s.from -> stringResource(R.string.short_today, s.from, s.to)
                far == 0L -> stringResource(R.string.short_until, s.to)
                far == 1L -> stringResource(R.string.short_tomorrow, s.from, s.to)
                else -> stringResource(R.string.short_day, d.format(DateTimeFormatter.ofPattern(if (far < 7) "EEEE" else "EEEE d.\u00A0MMMM", locale)), s.from, s.to)
            }
        }
        val off = s.offUntil?.let { stringResource(R.string.short_off, it.format(DateTimeFormatter.ofPattern("d.\u00A0MMMM", locale))) }
        if (off != null || first != null) Text(
            listOfNotNull(off, first).joinToString(" "),
            style = SchoolFonts.serifDisplay(21).copy(lineHeight = 29.sp, shadow = wallpaperShadow(content)), color = content.copy(alpha = if (stale) 0.78f else 1f),
        )
        val rest = listOfNotNull(
            s.day?.let { bringList(lessonsOn(f, it)) }?.let { stringResource(R.string.myday_bring, it) },
            s.test?.let { stringResource(R.string.short_test, it.first.title, dueLabel(it.second, today, null)) },
        )
        for (l in rest) Text(l, style = line(16, content), color = content.copy(alpha = 0.9f), maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp))
    }
}

@Composable
internal fun homeAbi(): AbiState {
    val repo: AbiRepository = koinInject()
    // At most once an hour, the repository sees to that.
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) { repo.refresh(); onPauseOrDispose {} }
    return repo.state.collectAsState().value
}

/** The estimate, how far it is to the next tenth, and the one grade that matters most now. */
@Composable
private fun Abi(state: AbiState, content: Color) {
    val locale = LocalConfiguration.current.locales[0]
    Head(stringResource(R.string.abi_title), content)
    val f = when (state) {
        is AbiState.Loaded -> state.forecast
        AbiState.NoLink -> { Quiet(R.drawable.trophy_24px, stringResource(R.string.more_abi_link), content); return }
        AbiState.Loading -> { Quiet(R.drawable.trophy_24px, stringResource(R.string.abi_loading), content); return }
        is AbiState.Failed -> { Quiet(R.drawable.trophy_24px, problemText(state.problem), content); return }
    }
    fun grade(points: Int) = if (points < AbiRules.PassPoints) "-" else String.format(locale, "%.1f", AbiRules.grade(points))
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(grade(f.points), style = SchoolFonts.display(72).merge(SchoolTokens.Tabular).copy(shadow = wallpaperShadow(content)), maxLines = 1, softWrap = false)
            Spacer(Modifier.width(20.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.abi_points, f.points, f.maxPoints), style = line(17, content, FontWeight.Medium), maxLines = 1)
                AbiRules.toNext(f.points)?.takeIf { f.points >= AbiRules.PassPoints }?.let {
                    Text(pluralStringResource(R.plurals.abi_to_next, it, grade(f.points + it), it), style = line(14, content), color = content.copy(alpha = 0.86f), maxLines = 2)
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Dots(18, f.points * 18f / f.maxPoints, Modifier.widthIn(max = 420.dp), perRow = 18, color = schoolAccent(content), rest = content.copy(alpha = 0.3f))
        val goal = remember(f.next) { f.next?.let { AbiRules.goals(it).firstOrNull() } }
        if (goal != null) Text("${goal.subject.name}: ${goalText(goal)}", style = line(16, content), maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp, bottom = 4.dp))
        (state as AbiState.Loaded).problem?.takeIf { it == AbiState.Problem.LinkRejected }?.let {
            Text(problemText(it), style = line(14, content), color = content.copy(alpha = 0.78f), modifier = Modifier.padding(top = 4.dp))
        }
    }
}

// ------------------------------------------------------------------------------------------ rules

internal object HomeMoreRules {
    /** Beside the moment on a tablet lying flat, below it on one held upright; elsewhere the brief is further down. */
    fun briefOnFirstPage(widthDp: Int, minHeight: androidx.compose.ui.unit.Dp) = widthDp >= 1000 || (widthDp >= 600 && minHeight >= 960.dp)

    /** [day] = the school day it is about, [from] to [to]; [offUntil] = today is a day off, the last one; [test] = not in home's own list. */
    data class Short(val day: LocalDate?, val from: String, val to: String, val offUntil: LocalDate?, val test: Pair<SchoolTask, LocalDate>?)

    /** Null = nothing is known. Home lists up to three things and one as the moment: a test among those is not said again. */
    fun short(f: Feed, now: LocalDateTime): Short? {
        val today = now.toLocalDate()
        val day = (0L..70L).map { today.plusDays(it) }.firstOrNull { d ->
            val l = lessonsOn(f, d)
            l.isNotEmpty() && (d != today || l.maxOf { it.end } > now.toLocalTime().toString())
        }
        val lessons = day?.let { lessonsOn(f, it) }.orEmpty()
        val off = f.daysOff.firstOrNull { !today.isBefore(LocalDate.parse(it.start)) && !today.isAfter(LocalDate.parse(it.end)) }?.let { LocalDate.parse(it.end) }
        val listed = BriefLogic.visibleTasks(f.tasks, today).take(HomeRules.MaxTasks + 1).map { it.task.id }
        // Further ahead than home's list looks: a test needs the time.
        val test = f.tasks.filter { it.kind == SchoolTask.Test && !it.done && it.id !in listed }
            .mapNotNull { t -> runCatching { LocalDate.parse(t.due) }.getOrNull()?.takeIf { it >= today && it <= today.plusDays(30) }?.let { t to it } }.minByOrNull { it.second }
        if (day == null && off == null && test == null) return null
        return Short(day, lessons.minOfOrNull { it.start }.orEmpty(), lessons.maxOfOrNull { it.end }.orEmpty(), off, test)
    }

    /** The habit whose next tick brings most: one still open today, the longest run first. */
    fun cheer(habits: List<Habit>, today: LocalDate): Habit? =
        habits.filter { HabitRules.isPlanned(it, today) && today !in it.done }.maxByOrNull { HabitRules.streak(it, today) }
            ?: habits.filter { HabitRules.streak(it, today) > 0 }.maxByOrNull { HabitRules.streak(it, today) }

    /** The height of a day's bar, 0..1: the goal is at 0.8 unless a day went higher. */
    fun bars(days: List<Long?>, goal: Long): List<Float?> {
        val top = maxOf(goal * 5 / 4, days.maxOfOrNull { it ?: 0L } ?: 0L, 1L)
        return days.map { it?.let { n -> n.toFloat() / top } }
    }
}

@Composable
private fun Quiet(icon: Int, text: String, content: Color) = Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
    androidx.compose.material3.Icon(androidx.compose.ui.res.painterResource(icon), null, tint = content.copy(alpha = 0.86f), modifier = Modifier.size(24.dp))
    Spacer(Modifier.width(14.dp))
    Text(text, style = line(16, content), maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
}

// ----------------------------------------------------------------------------------------- health

@Composable
private fun Health(h: HomeHealth, content: Color, modifier: Modifier, onOpen: () -> Unit) {
    val nf = java.text.NumberFormat.getIntegerInstance(LocalConfiguration.current.locales[0])
    val accent = schoolAccent(content)
    val nothing = h.steps == null && h.sleepMinutes == null && h.workouts == null
    Framed(content, modifier, if (nothing) h.onAllow else onOpen) {
        Head(stringResource(R.string.more_health), content) {
            if (!nothing) h.onAllow?.let { QuietText(stringResource(if (h.steps == null) R.string.more_allow_steps else R.string.more_allow_sleep), content, it) }
        }
        if (nothing) {
            Quiet(R.drawable.directions_walk_24px, stringResource(R.string.more_allow_all), content)
        } else {
            if (h.steps != null) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                Column(Modifier.weight(1f)) {
                    Text(nf.format(h.steps), style = SchoolFonts.display(44).copy(shadow = wallpaperShadow(content)), maxLines = 1)
                    Text(stringResource(R.string.more_steps_of, nf.format(h.goal)), style = line(14, content), color = content.copy(alpha = 0.78f), maxLines = 1)
                }
                Spacer(Modifier.width(16.dp))
                // The week in bars, today in the accent, the goal as a line across.
                val bars = HomeMoreRules.bars(h.before + h.steps, h.goal)
                val goalAt = HomeMoreRules.bars(h.before + h.steps + h.goal, h.goal).last()!!
                Canvas(Modifier.width(132.dp).height(64.dp)) {
                    val w = 10.dp.toPx()
                    val gap = if (bars.size > 1) (size.width - w * bars.size) / (bars.size - 1) else 0f
                    val y = size.height * (1f - goalAt)
                    drawLine(content.copy(alpha = 0.3f), Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
                    bars.forEachIndexed { i, f ->
                        val tall = (size.height * (f ?: 0f)).coerceAtLeast(3.dp.toPx())
                        drawRoundRect(
                            if (i == bars.lastIndex) accent else content.copy(alpha = if (f == null) 0.24f else 0.62f),
                            topLeft = Offset(i * (w + gap), size.height - tall), size = Size(w, tall), cornerRadius = CornerRadius(minOf(w, tall) / 2),
                        )
                    }
                }
            }
            val rest = listOfNotNull(
                h.sleepMinutes?.let { stringResource(R.string.more_sleep, it / 60, it % 60) },
                h.workouts?.let { pluralStringResource(R.plurals.more_workouts, it, it) },
            )
            // One line each: in half a Fold both together broke in the middle of "7 dní".
            rest.forEachIndexed { i, l -> Text(l, style = line(16, content), modifier = Modifier.padding(top = if (i == 0 && h.steps != null) 14.dp else if (i > 0) 4.dp else 0.dp)) }
        }
    }
}

// ----------------------------------------------------------------------------------------- habits

/**
 * The habits page in small (round 49, user: "so it matches this new thing"): the same first line "Deň", the same dots,
 * one week over all of them. A line opens exactly that line's page.
 */
@Composable
private fun Habits(habits: List<Habit>, log: DayLog, asks: Boolean, problem: String?, today: LocalDate, content: Color, modifier: Modifier, onOpen: (String) -> Unit) {
    val locale = LocalConfiguration.current.locales[0]
    val accent = schoolAccent(content)
    val m = homeMoodInk(content)
    val week = (6L downTo 0L).map { today.minusDays(it) }
    Framed(content, modifier) {
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.habits_title), style = line(14, content, FontWeight.SemiBold), color = content.copy(alpha = 0.78f), modifier = Modifier.weight(1f), maxLines = 1)
            for (d in week) Text(
                HabitRules.shortDay(d.dayOfWeek, locale), style = line(12, content, if (d == today) FontWeight.SemiBold else FontWeight.Normal),
                color = content.copy(alpha = if (d == today) 1f else 0.72f), maxLines = 1, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.width(WeekCell),
            )
        }
        if (asks || log.isNotEmpty()) {
            val first = DayRules.first(log)
            val (good, all) = DayRules.good(log) { it > today.minusDays(7) && it <= today }
            Line(stringResource(R.string.feel_tile), if (all > 0) stringResource(R.string.feel_good_short, good, all) else null, content, { onOpen(DayTile) }) {
                for (d in week) {
                    val mood = DayRules.entry(log, d)?.mood ?: 0
                    Box(Modifier.width(WeekCell), contentAlignment = Alignment.Center) {
                        when {
                            mood > 0 -> MoodDot(mood, 22.dp, m)
                            d == today -> WeekDot(DayState.Open, content, accent)
                            first != null && d > first -> WeekDot(DayState.Missed, content, accent)
                            else -> WeekDot(DayState.Before, content, accent)
                        }
                    }
                }
            }
        }
        for (h in habits) {
            val run = HabitRules.streak(h, today)
            Line(h.name, if (run > 0) stringResource(R.string.habits_run_short, run) else null, content, { onOpen(h.id) }) {
                for ((_, state) in HabitRules.week(h, today)) Box(Modifier.width(WeekCell), contentAlignment = Alignment.Center) { WeekDot(state, content, accent) }
            }
        }
        // Beside taller cards the sentence stays at the bottom edge.
        Spacer(Modifier.weight(1f))
        HomeMoreRules.cheer(habits, today)?.let { h ->
            Text("${h.name}: ${pushText(HabitRules.push(h, today)).replaceFirstChar { it.lowercase(locale) }}", style = line(14, content), color = content.copy(alpha = 0.86f), modifier = Modifier.padding(top = 10.dp))
        }
        if (!problem.isNullOrEmpty()) Text(
            stringResource(R.string.habits_sync_failed, problem), style = line(14, content), color = content.copy(alpha = 0.78f), modifier = Modifier.padding(top = 10.dp),
        )
    }
}

private val WeekCell = 27.dp

@Composable
private fun Line(name: String, sub: String?, content: Color, onOpen: () -> Unit, dots: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    Hairline(content)
    Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).clickable(role = Role.Button, onClick = onOpen), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 4.dp)) {
            Text(name, style = line(16, content, FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (sub != null) Text(sub, style = line(13, content), color = content.copy(alpha = 0.78f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        dots()
    }
}

/** Done = filled, open today = the accent ring, missed = a faint ring, a day off = a small dot. */
@Composable
private fun WeekDot(state: DayState, content: Color, accent: Color) = Canvas(Modifier.size(20.dp)) {
    val stroke = 2.dp.toPx()
    val r = size.minDimension / 2
    when (state) {
        DayState.Done -> drawCircle(content, r)
        DayState.Open -> drawCircle(accent, r - stroke / 2, style = Stroke(stroke))
        DayState.Missed -> drawCircle(content.copy(alpha = 0.32f), r - stroke / 2, style = Stroke(stroke))
        else -> drawCircle(content.copy(alpha = 0.32f), 2.dp.toPx())
    }
}

@Composable
private fun pushText(p: HabitPush): String = when (p) {
    HabitPush.Start -> stringResource(R.string.push_start)
    is HabitPush.Again -> stringResource(R.string.push_again, p.best)
    is HabitPush.Today -> stringResource(R.string.push_today, p.n)
    is HabitPush.Record -> stringResource(R.string.push_record, p.n)
    is HabitPush.Next -> if (p.left == 0) stringResource(R.string.push_past, p.run) else stringResource(R.string.push_next, p.left, p.goal)
    HabitPush.Rest -> stringResource(R.string.push_rest)
}
