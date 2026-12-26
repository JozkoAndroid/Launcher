package de.mm20.launcher2.ui.launcher.widgets.school.day

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.mm20.launcher2.schoolbrief.Lesson
import de.mm20.launcher2.schoolbrief.SchoolTask
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.launcher.widgets.school.SchoolFonts
import de.mm20.launcher2.ui.launcher.widgets.school.SchoolTokens
import de.mm20.launcher2.ui.launcher.widgets.school.dueLabel
import de.mm20.launcher2.ui.launcher.widgets.school.habits.HabitRules
import de.mm20.launcher2.ui.launcher.widgets.school.habits.reducedMotion
import de.mm20.launcher2.ui.launcher.widgets.school.habits.rememberTickBurst
import de.mm20.launcher2.ui.launcher.widgets.school.habits.tickBurst
import de.mm20.launcher2.ui.launcher.widgets.school.home.HomeRules
import de.mm20.launcher2.ui.launcher.widgets.school.home.InkPill
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

/** Length of a session for something without its own minutes (as on the home screen). */
private const val DefaultMinutes = 20
internal val DayWidth = 640.dp
/** Where the text starts; the dots stand in the middle of the first [Dot]. */
private val Rail = 42.dp
private val Dot = 26.dp
/** Middle of a row's first line of text. */
private val LineMiddle = 28.dp

internal class DayActions(
    val onTick: (DayItem) -> Unit = {},
    val onFocus: (step: Int?, text: String, minutes: Int) -> Unit = { _, _, _ -> },
    val onOpen: (SchoolTask) -> Unit = {},
)

/** The page's title: what the day still asks for. */
@Composable
internal fun DayHeader(d: DayLine, date: LocalDate) {
    val locale = LocalConfiguration.current.locales[0]
    Column(Modifier.widthIn(max = DayWidth).fillMaxWidth().padding(bottom = 16.dp)) {
        Text(
            listOfNotNull(
                date.format(DateTimeFormatter.ofPattern("EEEE d. MMMM", locale)),
                when {
                    d.schoolUntil != null && d.open > 0 -> pluralStringResource(R.plurals.day_after_school, d.open, d.open)
                    d.schoolUntil == null && d.planMinutes > 0 -> stringResource(R.string.day_plan_minutes, d.planMinutes)
                    else -> null
                },
            ).joinToString(" · "),
            style = MaterialTheme.typography.bodyLarge.merge(SchoolTokens.Tabular), color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            when {
                d.schoolUntil != null -> stringResource(R.string.day_school_until, d.schoolUntil)
                d.open > 0 -> pluralStringResource(R.plurals.day_things_left, d.open, d.open)
                d.finished.isNotEmpty() || d.ticked.isNotEmpty() -> stringResource(R.string.day_all_done)
                else -> stringResource(R.string.moment_free)
            },
            style = SchoolFonts.serifDisplay(42), maxLines = 2,
        )
    }
}

/**
 * The day as one line (round 41): what is over in one row, what I ticked just now, the one thing for now with
 * its button, what is left, tomorrow. Clock times only where there is one (lessons, dates); a task shows
 * its day, a plan step its minutes, a habit its streak.
 */
internal fun LazyListScope.dayLine(
    d: DayLine, now: LocalDateTime, focusing: Boolean,
    expanded: Set<String>, onExpand: (String) -> Unit, actions: DayActions,
) {
    val today = now.toLocalDate()
    val time = now.toLocalTime()
    val before = d.passed.isNotEmpty() || d.finished.isNotEmpty() || d.ticked.isNotEmpty()
    val last = when {
        d.tomorrow != null -> "tomorrow"
        else -> (d.rest.lastOrNull() ?: d.now ?: d.ticked.lastOrNull())?.key ?: "finished".takeIf { d.finished.isNotEmpty() } ?: "passed"
    }
    if (d.passed.isNotEmpty()) {
        item(key = "passed", contentType = "group") {
            Group(pluralStringResource(R.plurals.day_lessons_over, d.passed.size, d.passed.size), d.passed.first().start + "–" + d.passed.last().end, "passed" in expanded, up = false, down = last != "passed") { onExpand("passed") }
        }
        if ("passed" in expanded) items(d.passed, key = { "p" + it.start }, contentType = { "lesson" }) { LessonRow(it, over = true, down = last != "passed") }
    }
    if (d.finished.isNotEmpty()) {
        item(key = "finished", contentType = "group") {
            Group(pluralStringResource(R.plurals.day_done_count, d.finished.size, d.finished.size), null, "finished" in expanded, up = d.passed.isNotEmpty(), down = last != "finished") { onExpand("finished") }
        }
        if ("finished" in expanded) items(d.finished, key = { it.key }, contentType = { "row" }) { ItemRow(it, today, true, last != "finished", !focusing, actions) }
    }
    items(d.ticked, key = { it.key }, contentType = { "row" }) { ItemRow(it, today, d.passed.isNotEmpty() || d.finished.isNotEmpty() || it != d.ticked.first(), it.key != last, !focusing, actions) }
    d.now?.let { n ->
        item(key = n.key, contentType = "now") {
            // While a session runs, its countdown is the page's one big thing.
            if (focusing) { if (n is DayItem.Class) LessonRow(n.lesson, over = false, down = n.key != last) else ItemRow(n, today, before, n.key != last, false, actions) }
            else NowItem(n, today, time, before, n.key != last, actions)
        }
    }
    items(d.rest, key = { it.key }, contentType = { "row" }) { i ->
        if (i is DayItem.Class) LessonRow(i.lesson, over = false, down = i.key != last)
        else ItemRow(i, today, before || d.now != null || i != d.rest.first(), i.key != last, !focusing, actions)
    }
    d.tomorrow?.let { l ->
        item(key = "tomorrow", contentType = "lesson") {
            LineRow(up = !d.isEmpty, down = false, dot = { SmallDot(false) }) {
                Label(stringResource(R.string.day_tomorrow_first, l.subject), dim = true)
                Trailing(l.start)
            }
        }
    }
}

@Composable
private fun LazyItemScope.motion(): Modifier =
    if (reducedMotion()) Modifier else Modifier.animateItem(placementSpec = spring(dampingRatio = 0.9f, stiffness = 380f))

/** One stop on the line: its dot, the dotted way to the next one, the text. */
@Composable
private fun LazyItemScope.LineRow(
    up: Boolean, down: Boolean, modifier: Modifier = Modifier, middle: Dp = LineMiddle, gap: Dp = 18.dp,
    dot: @Composable () -> Unit, content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit,
) {
    val rail = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.34f)
    Row(
        motion().widthIn(max = DayWidth).fillMaxWidth()
            .drawBehind {
                val x = Dot.toPx() / 2; val m = middle.toPx(); val g = gap.toPx(); val step = 8.dp.toPx(); val r = 1.25.dp.toPx()
                if (up) { var y = m - g; while (y >= 0f) { drawCircle(rail, r, Offset(x, y)); y -= step } }
                if (down) { var y = m + g; while (y <= size.height) { drawCircle(rail, r, Offset(x, y)); y += step } }
            }
    ) {
        // The dot's box is wider than the dot, for the finger; the text keeps its place.
        Box(Modifier.width(Rail).wrapContentWidth(Alignment.Start, unbounded = true)) {
            Box(Modifier.offset(x = Dot / 2 - 24.dp, y = middle - 24.dp).size(48.dp), contentAlignment = Alignment.Center) { dot() }
        }
        // Only the text is clipped for its ripple: the circle's burst may leave the row.
        Row(Modifier.weight(1f).then(modifier), content = content)
    }
}

@Composable
private fun label(): TextStyle = MaterialTheme.typography.bodyLarge.merge(SchoolTokens.Tabular).copy(fontSize = 17.sp, lineHeight = 24.sp)

@Composable
private fun androidx.compose.foundation.layout.RowScope.Label(text: String, dim: Boolean = false, struck: Boolean = false, sub: String? = null) {
    Column(Modifier.weight(1f).padding(top = 16.dp, bottom = if (sub == null) 16.dp else 10.dp)) {
        Text(
            breakable(text), style = label().copy(textDecoration = if (struck) TextDecoration.LineThrough else null),
            color = if (dim) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            maxLines = 3, overflow = TextOverflow.Ellipsis,
        )
        sub?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis) }
    }
}

@Composable
private fun Trailing(text: String) =
    Text(
        text, style = MaterialTheme.typography.bodyMedium.merge(SchoolTokens.Tabular).copy(lineHeight = 24.sp), color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1, modifier = Modifier.padding(start = 12.dp, top = 16.dp),
    )

@Composable
private fun SmallDot(filled: Boolean) {
    val c = MaterialTheme.colorScheme.onSurfaceVariant
    Box(Modifier.size(12.dp).drawBehind { if (filled) drawCircle(c) else drawCircle(c, size.minDimension / 2 - 1.dp.toPx(), style = Stroke(2.dp.toPx())) })
}

@Composable
private fun LazyItemScope.LessonRow(l: Lesson, over: Boolean, down: Boolean) =
    LineRow(up = true, down = down, gap = 14.dp, dot = { SmallDot(over) }) {
        Label(l.subject, dim = over)
        Trailing(l.start + "–" + l.end)
    }

/** Several things that are behind me, in one row; a tap shows them. */
@Composable
private fun LazyItemScope.Group(text: String, trailing: String?, open: Boolean, up: Boolean, down: Boolean, onClick: () -> Unit) {
    val turn by animateFloatAsState(if (open) 180f else 0f, label = "turn")
    LineRow(up = up, down = down, gap = 14.dp, modifier = Modifier.clip(RoundedCornerShape(SchoolTokens.ItemRadius)).clickable(role = Role.Button, onClick = onClick), dot = { SmallDot(true) }) {
        Label(text, dim = true)
        trailing?.let { Trailing(it) }
        Icon(
            painterResource(R.drawable.keyboard_arrow_down_24px), null, tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 6.dp, top = 17.dp).size(22.dp).rotate(turn),
        )
    }
}

/** "Ethik-Leistungsnachweis" may break after its hyphen; without this the line broke inside the word. */
private fun breakable(text: String) = text.replace("-", "-\u200B")

@Composable
private fun itemText(i: DayItem): String = when (i) {
    is DayItem.Class -> i.lesson.subject
    is DayItem.Work -> i.row.task.title
    is DayItem.Step -> i.step.text
    is DayItem.Own -> i.todo.text
    is DayItem.Routine -> i.habit.name
}

/** A thing to do. The circle ticks it; so does the row, except for school tasks, which open like on home. */
@Composable
private fun LazyItemScope.ItemRow(i: DayItem, today: LocalDate, up: Boolean, down: Boolean, canStart: Boolean, actions: DayActions) {
    val haptic = LocalHapticFeedback.current
    val burst = rememberTickBurst()
    val ink = MaterialTheme.colorScheme.onSurface
    val accent = MaterialTheme.colorScheme.primary
    val text = itemText(i)
    val work = i as? DayItem.Work
    val tickable = work == null || work.tickable
    val tick = {
        haptic.performHapticFeedback(if (i.done) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn)
        if (!i.done) burst.play()
        actions.onTick(i)
    }
    val label = stringResource(if (i.done) R.string.day_mark_open else R.string.task_done)
    val whole = Modifier.clip(RoundedCornerShape(SchoolTokens.ItemRadius))
        .then(if (work != null) Modifier.clickable(role = Role.Button) { actions.onOpen(work.row.task) } else Modifier.clickable { tick() })
    LineRow(up, down, whole, dot = {
        if (!tickable) Icon(
            painterResource(if (work?.row?.task?.kind == SchoolTask.Test) R.drawable.history_edu_24px else R.drawable.event_24px), null,
            tint = ink, modifier = Modifier.size(24.dp),
        ) else {
            val fill by animateFloatAsState(if (i.done) 1f else 0f, spring(dampingRatio = 0.65f, stiffness = 600f), label = "fill")
            Box(
                Modifier.size(48.dp).tickBurst(burst.progress, ink, accent).clip(CircleShape)
                    .clickable(role = Role.Checkbox) { tick() }.semantics { contentDescription = "$label: $text" }
                    .drawBehind {
                        val r = Dot.toPx() / 2; val w = 2.dp.toPx()
                        drawCircle(ink.copy(alpha = 0.9f), r - w / 2, style = Stroke(w))
                        drawCircle(ink, r * fill)
                    },
                contentAlignment = Alignment.Center,
            ) { if (i.done) Icon(painterResource(R.drawable.check_20px), null, tint = MaterialTheme.colorScheme.surface, modifier = Modifier.size(17.dp)) }
        }
    }) {
        Label(
            text, dim = i.done, struck = i.done,
            sub = when (i) {
                is DayItem.Step -> i.step.subject.takeIf { it.isNotBlank() && !i.step.text.contains(it, ignoreCase = true) }
                is DayItem.Own -> if (i.todo.pending) stringResource(R.string.day_pending) else null
                is DayItem.Routine -> i.habit.goal.takeIf { it.isNotBlank() }
                else -> null
            },
        )
        when (i) {
            is DayItem.Work -> if (!i.done) Trailing(
                when {
                    i.row.overdue -> stringResource(R.string.task_overdue)
                    i.row.task.kind == SchoolTask.Appointment && i.row.task.time != null -> i.row.task.time!!
                    else -> dueLabel(i.row.due, today, null)
                }
            )
            is DayItem.Routine -> HabitRules.streak(i.habit, today).takeIf { it > 0 }?.let { Trailing(pluralStringResource(R.plurals.habits_streak_short, it, it)) }
            is DayItem.Step -> i.step.minutes?.let { m ->
                if (i.done || !canStart) Trailing(stringResource(R.string.day_minutes, m))
                else {
                    // Any step can be started, not only the one for now.
                    val start = stringResource(R.string.focus_start, m)
                    Row(
                        Modifier.padding(top = 4.dp).height(48.dp).clip(CircleShape)
                            .clickable(role = Role.Button) { actions.onFocus(i.step.index, i.step.text, m) }
                            .semantics { contentDescription = "$start: $text" }.padding(start = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(stringResource(R.string.day_minutes, m), style = MaterialTheme.typography.bodyMedium.merge(SchoolTokens.Tabular), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(4.dp))
                        Icon(painterResource(R.drawable.play_arrow_24px), null, modifier = Modifier.size(22.dp))
                    }
                }
            }
            else -> {}
        }
    }
}

/** The one thing for now: large, why, and the page's one filled button. */
@Composable
private fun LazyItemScope.NowItem(i: DayItem, today: LocalDate, time: LocalTime, up: Boolean, down: Boolean, actions: DayActions) {
    val haptic = LocalHapticFeedback.current
    val accent by animateColorAsState(MaterialTheme.colorScheme.primary, label = "accent")
    val doneText = stringResource(R.string.moment_done)
    val done = doneText to { haptic.performHapticFeedback(HapticFeedbackType.ToggleOn); actions.onTick(i) }
    @Composable fun start(step: Int?, text: String, minutes: Int) = stringResource(R.string.moment_start, minutes) to { actions.onFocus(step, text, minutes) }
    val title: String
    val why: String
    var first: Pair<String, () -> Unit>? = null
    var second: Pair<String, () -> Unit>? = null
    when (i) {
        is DayItem.Class -> {
            val from = LocalTime.parse(i.lesson.start)
            title = i.lesson.subject
            why = if (time < from) stringResource(R.string.day_lesson_in, i.lesson.start, duration(ChronoUnit.MINUTES.between(time, from).toInt()))
            else stringResource(R.string.day_lesson_left, i.lesson.end, duration(ChronoUnit.MINUTES.between(time, LocalTime.parse(i.lesson.end)).toInt()))
        }
        is DayItem.Work -> {
            val t = i.row.task
            val due = dueLabel(i.row.due, today, t.time)
            title = HomeRules.shortTitle(t)
            why = when {
                i.row.overdue -> listOf(t.subject, stringResource(R.string.task_overdue)).filter { it.isNotBlank() }.joinToString(", ")
                t.kind == SchoolTask.Test -> stringResource(R.string.moment_test, due)
                t.subject.isBlank() -> due.replaceFirstChar { it.titlecase() }
                else -> stringResource(R.string.moment_due, t.subject, due)
            }
            first = start(null, de.mm20.launcher2.ui.launcher.widgets.school.pages.focusText(t), DefaultMinutes)
            if (i.tickable) second = done
        }
        is DayItem.Step -> {
            title = i.step.text
            why = listOf(i.step.subject, stringResource(R.string.day_from_plan)).filter { it.isNotBlank() }.joinToString(", ")
            first = start(i.step.index, title, i.step.minutes ?: DefaultMinutes); second = done
        }
        is DayItem.Own -> {
            title = i.todo.text
            why = stringResource(if (i.todo.pending) R.string.day_pending else R.string.day_own)
            first = done; second = start(null, title, DefaultMinutes)
        }
        is DayItem.Routine -> {
            val (d, p) = HabitRules.month(i.habit, today)
            title = i.habit.name
            why = listOf(i.habit.goal, stringResource(R.string.moment_habit, d, p)).filter { it.isNotBlank() }.joinToString(", ")
            first = done
        }
    }
    val font = when { title.length <= 14 -> 36; title.length <= 30 -> 30; else -> 25 }
    // Follows the font size of the system, so the dot stays on the title's first line.
    val middle = with(androidx.compose.ui.platform.LocalDensity.current) { 10.dp + (font * 1.15f / 2).sp.toDp() }
    LineRow(up, down, middle = middle, gap = 22.dp, dot = {
        Box(Modifier.size(24.dp).drawBehind { drawCircle(accent.copy(alpha = 0.28f), size.minDimension / 2 + 5.dp.toPx()); drawCircle(accent) })
    }) {
        Column(Modifier.weight(1f).padding(top = 10.dp, bottom = 22.dp)) {
            val open = (i as? DayItem.Work)?.row?.task
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(SchoolTokens.ItemRadius))
                    .then(if (open != null) Modifier.clickable(role = Role.Button) { actions.onOpen(open) } else Modifier)
            ) {
                Text(breakable(title), style = SchoolFonts.serifDisplay(font), maxLines = 4, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(4.dp))
                Text(why, style = MaterialTheme.typography.bodyLarge.merge(SchoolTokens.Tabular), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            first?.let { (text, onClick) ->
                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    InkPill(text, MaterialTheme.colorScheme.onSurface, onClick)
                    second?.let { (t, click) ->
                        Spacer(Modifier.width(8.dp))
                        Box(Modifier.heightIn(min = 48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = click).padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                            Text(t, style = MaterialTheme.typography.bodyLarge.merge(SchoolTokens.Tabular).copy(fontWeight = FontWeight.Medium), maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun duration(minutes: Int): String = minutes.coerceAtLeast(0).let {
    if (it < 60) stringResource(R.string.day_minutes, it) else stringResource(R.string.day_hours_minutes, it / 60, it % 60)
}
