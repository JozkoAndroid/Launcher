package de.mm20.launcher2.ui.launcher.widgets.school.home

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import de.mm20.launcher2.schoolbrief.ChatLine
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
import de.mm20.launcher2.ui.launcher.widgets.school.updatedTime
import de.mm20.launcher2.ui.launcher.widgets.school.habits.DayLog
import de.mm20.launcher2.ui.launcher.widgets.school.habits.DayRules
import de.mm20.launcher2.ui.launcher.widgets.school.habits.MoodDot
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
    parts: Set<HomePart>, feed: Feed?, abi: AbiState?, chats: List<ChatLine>, health: HomeHealth?, habits: List<Habit>, habitProblem: String?, now: LocalDateTime,
    onChats: () -> Unit, onHealth: () -> Unit, onHabits: () -> Unit, onBrief: () -> Unit, onAbi: () -> Unit, onEdit: () -> Unit,
    log: DayLog = emptyMap(), onDays: () -> Unit = {},
) {
    val content = schoolContentColor()
    val wide = LocalConfiguration.current.screenWidthDp >= 600
    val today = now.toLocalDate()
    fun part(p: HomePart): (@Composable () -> Unit)? = if (p !in parts) null else when (p) {
        HomePart.Brief -> feed?.let { f -> { DayOverview(f, content, onBrief) } }
        HomePart.Abi -> abi?.let { a -> { Abi(a, content, onAbi) } }
        HomePart.Messages -> if (chats.isEmpty()) null else ({ Messages(chats, now, content, onChats) })
        HomePart.Health -> health?.let { h -> { Health(h, content, onHealth) } }
        HomePart.Habits -> {
            val felt = log.any { (d, e) -> e.mood > 0 && d > today.minusDays(7) }
            if (habits.isEmpty() && !felt) null else ({
                if (felt) { Days(log, today, content, onDays); if (habits.isNotEmpty()) Spacer(Modifier.height(28.dp)) }
                if (habits.isNotEmpty()) Habits(habits, habitProblem, today, content, onHabits)
            })
        }
    }
    CompositionLocalProvider(LocalContentColor provides content) {
        Column(Modifier.fillMaxWidth().padding(horizontal = if (wide) 32.dp else 16.dp).padding(top = 20.dp, bottom = 16.dp)) {
            val right = if (!wide) emptyList() else listOfNotNull(HomePart.Habits, HomePart.Health.takeIf { HomePart.Abi in parts })
            val (b, a) = HomePart.entries.partition { it in right }.let { (r, l) -> r.sortedDescending().mapNotNull(::part) to l.mapNotNull(::part) }
            // One side alone gets the whole width's first half, not a hole next to it.
            val sides = listOf(a, b).filter { it.isNotEmpty() }
            if (wide) Row(Modifier.fillMaxWidth()) {
                Column(Modifier.weight(1f)) { Stack(sides.getOrNull(0).orEmpty()) }
                Spacer(Modifier.width(48.dp))
                Column(Modifier.weight(1f)) { Stack(sides.getOrNull(1).orEmpty()) }
            } else Stack(a)
            Box(Modifier.fillMaxWidth().padding(top = if (sides.isEmpty()) 0.dp else 20.dp), contentAlignment = Alignment.Center) {
                QuietText(stringResource(R.string.parts_edit), content, onEdit)
            }
        }
    }
}

@Composable
private fun Stack(parts: List<@Composable () -> Unit>) = parts.forEachIndexed { i, p ->
    if (i > 0) Spacer(Modifier.height(28.dp))
    p()
}

@Composable
private fun Head(text: String, content: Color, end: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = line(14, content, FontWeight.SemiBold), color = content.copy(alpha = 0.78f), modifier = Modifier.weight(1f), maxLines = 1)
        end()
    }
}

// ----------------------------------------------------------------------------------- day and Abitur

/** The brief's sentences without its news (no news on home, round 43); a tap opens all of it. */
@Composable
internal fun DayOverview(f: Feed, content: Color, onOpen: () -> Unit) {
    if (f.brief.isBlank()) return
    val wide = LocalConfiguration.current.screenWidthDp >= 600
    val stale = BriefLogic.isStale(f, OffsetDateTime.now()) && !LocalInspectionMode.current
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(SchoolTokens.ItemRadius)).clickable(role = Role.Button, onClick = onOpen)) {
        Head(stringResource(R.string.brief_title), content) {
            Text(
                listOfNotNull(stringResource(R.string.school_stale).takeIf { stale }, updatedTime(f)).joinToString(" · "),
                style = line(14, content), color = content.copy(alpha = 0.78f), maxLines = 1,
            )
        }
        Text(
            f.brief, style = SchoolFonts.serifDisplay(if (wide) 22 else 20).copy(lineHeight = if (wide) 32.sp else 30.sp, shadow = wallpaperShadow(content)),
            color = content.copy(alpha = if (stale) 0.78f else 1f), maxLines = if (wide) 6 else 8, overflow = TextOverflow.Ellipsis,
        )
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
private fun Abi(state: AbiState, content: Color, onOpen: () -> Unit) {
    val locale = LocalConfiguration.current.locales[0]
    Head(stringResource(R.string.abi_title), content)
    val f = when (state) {
        is AbiState.Loaded -> state.forecast
        AbiState.NoLink -> { QuietRow(R.drawable.trophy_24px, stringResource(R.string.more_abi_link), content, onClick = onOpen); return }
        AbiState.Loading -> { QuietRow(R.drawable.trophy_24px, stringResource(R.string.abi_loading), content, onClick = onOpen); return }
        is AbiState.Failed -> { QuietRow(R.drawable.trophy_24px, problemText(state.problem), content, onClick = onOpen); return }
    }
    fun grade(points: Int) = if (points < AbiRules.PassPoints) "-" else String.format(locale, "%.1f", AbiRules.grade(points))
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(SchoolTokens.ItemRadius)).clickable(role = Role.Button, onClick = onOpen)) {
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

// --------------------------------------------------------------------------------------- messages

internal object HomeMoreRules {
    const val MaxChats = 3

    /** Beside the moment on a tablet lying flat, below it on one held upright; elsewhere the brief is further down. */
    fun briefOnFirstPage(widthDp: Int, minHeight: androidx.compose.ui.unit.Dp) = widthDp >= 1000 || (widthDp >= 600 && minHeight >= 960.dp)

    /** Unread ones, then what was written in the last week. */
    fun chats(all: List<ChatLine>, now: LocalDateTime): List<ChatLine> =
        all.filter { it.unread > 0 || (it.at != null && it.at!!.isAfter(now.minusDays(7))) }.take(MaxChats)

    /** Who wrote it, where that is not clear from the title. */
    fun snippet(c: ChatLine): String = if (c.from != null && c.from != c.title) "${c.from}: ${c.text}" else c.text

    /** The height of a day's bar, 0..1: the goal is at 0.8 unless a day went higher. */
    fun bars(days: List<Long?>, goal: Long): List<Float?> {
        val top = maxOf(goal * 5 / 4, days.maxOfOrNull { it ?: 0L } ?: 0L, 1L)
        return days.map { it?.let { n -> n.toFloat() / top } }
    }
}

@Composable
private fun Messages(all: List<ChatLine>, now: LocalDateTime, content: Color, onOpen: () -> Unit) {
    val shown = HomeMoreRules.chats(all, now)
    val onInk = if (content.luminance() > 0.5f) Color(0xFF16181C) else Color(0xFFF4F4F6)
    Head(stringResource(R.string.more_messages), content)
    if (shown.isEmpty()) {
        QuietRow(R.drawable.chat_24px, stringResource(R.string.more_no_messages), content, onClick = onOpen)
        return
    }
    for (c in shown) {
        Hairline(content)
        Row(
            Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(RoundedCornerShape(SchoolTokens.ItemRadius)).clickable(role = Role.Button, onClick = onOpen),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(c.title, style = line(16, content, if (c.unread > 0) FontWeight.SemiBold else FontWeight.Normal), maxLines = 1, overflow = TextOverflow.Ellipsis)
                val text = HomeMoreRules.snippet(c)
                if (text.isNotBlank()) Text(text, style = line(14, content), color = content.copy(alpha = 0.78f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(12.dp))
            c.at?.let {
                val today = it.toLocalDate() == now.toLocalDate()
                Text(it.format(DateTimeFormatter.ofPattern(if (today) "H:mm" else "d.\u00A0M.")), style = line(14, content), color = content.copy(alpha = 0.78f), maxLines = 1)
            }
            if (c.unread > 0) {
                Spacer(Modifier.width(10.dp))
                Box(Modifier.heightIn(min = 24.dp).widthIn(min = 24.dp).clip(CircleShape).background(content).padding(horizontal = 7.dp), contentAlignment = Alignment.Center) {
                    Text("${c.unread}", style = line(13, content, FontWeight.SemiBold).copy(shadow = null), color = onInk, maxLines = 1)
                }
            }
        }
    }
}

// ----------------------------------------------------------------------------------------- health

@Composable
private fun Health(h: HomeHealth, content: Color, onOpen: () -> Unit) {
    val nf = java.text.NumberFormat.getIntegerInstance(LocalConfiguration.current.locales[0])
    val accent = schoolAccent(content)
    val nothing = h.steps == null && h.sleepMinutes == null && h.workouts == null
    Head(stringResource(R.string.more_health), content) {
        if (!nothing) h.onAllow?.let { QuietText(stringResource(if (h.steps == null) R.string.more_allow_steps else R.string.more_allow_sleep), content, it) }
    }
    if (nothing) {
        QuietRow(R.drawable.directions_walk_24px, stringResource(R.string.more_allow_all), content) { h.onAllow?.invoke() }
        return
    }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(SchoolTokens.ItemRadius)).clickable(role = Role.Button, onClick = onOpen)) {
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
        if (rest.isNotEmpty()) Text(rest.joinToString(" · "), style = line(16, content), modifier = Modifier.padding(top = if (h.steps != null) 14.dp else 0.dp, bottom = 4.dp))
    }
}

// ----------------------------------------------------------------------------------------- habits

/** Per habit: how many in a row, the last seven days, and what the next tick brings. */
@Composable
private fun Habits(habits: List<Habit>, problem: String?, today: LocalDate, content: Color, onOpen: () -> Unit) {
    Head(stringResource(R.string.habits_title), content)
    habits.forEachIndexed { i, h ->
        if (i > 0) Spacer(Modifier.height(18.dp))
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(SchoolTokens.ItemRadius)).clickable(role = Role.Button, onClick = onOpen)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${HabitRules.streak(h, today)}", style = SchoolFonts.display(44).copy(shadow = wallpaperShadow(content)), maxLines = 1,
                    modifier = Modifier.widthIn(min = 52.dp),
                )
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(h.name, style = line(17, content, FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(pushText(HabitRules.push(h, today)), style = line(14, content), color = content.copy(alpha = 0.86f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            Spacer(Modifier.height(10.dp))
            Week(h, today, content)
        }
    }
    if (!problem.isNullOrEmpty()) Text(
        stringResource(R.string.habits_sync_failed, problem), style = line(14, content), color = content.copy(alpha = 0.78f), modifier = Modifier.padding(top = 16.dp),
    )
}

/** The last seven days as they felt, above the habits' own weeks. */
@Composable
private fun Days(log: DayLog, today: LocalDate, content: Color, onOpen: () -> Unit) {
    val locale = LocalConfiguration.current.locales[0]
    val m = homeMoodInk(content)
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(SchoolTokens.ItemRadius)).clickable(role = Role.Button, onClick = onOpen)) {
        Head(stringResource(R.string.feel_week), content)
        Row(Modifier.widthIn(max = 420.dp).fillMaxWidth().padding(top = 6.dp)) {
            for (ago in 6L downTo 0L) Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                val day = today.minusDays(ago)
                MoodDot(DayRules.entry(log, day)?.mood ?: 0, 28.dp, m)
                Text(
                    HabitRules.shortDay(day.dayOfWeek, locale), style = line(12, content, if (ago == 0L) FontWeight.SemiBold else FontWeight.Normal),
                    color = content.copy(alpha = if (ago == 0L) 1f else 0.72f), maxLines = 1, modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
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

/** Done = filled, open today = the accent ring, missed = a faint ring, a day off = a small dot. */
@Composable
private fun Week(h: Habit, today: LocalDate, content: Color) {
    val accent = schoolAccent(content)
    val locale = LocalConfiguration.current.locales[0]
    Row(Modifier.widthIn(max = 420.dp).fillMaxWidth()) {
        for ((day, state) in HabitRules.week(h, today)) Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Canvas(Modifier.size(22.dp)) {
                val stroke = 2.dp.toPx()
                val r = size.minDimension / 2
                when (state) {
                    DayState.Done -> drawCircle(content, r)
                    DayState.Open -> drawCircle(accent, r - stroke / 2, style = Stroke(stroke))
                    DayState.Missed -> drawCircle(content.copy(alpha = 0.32f), r - stroke / 2, style = Stroke(stroke))
                    else -> drawCircle(content.copy(alpha = 0.32f), 2.dp.toPx())
                }
            }
            Text(
                HabitRules.shortDay(day.dayOfWeek, locale), style = line(12, content, if (day == today) FontWeight.SemiBold else FontWeight.Normal),
                color = content.copy(alpha = if (day == today) 1f else 0.72f), maxLines = 1, modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}
