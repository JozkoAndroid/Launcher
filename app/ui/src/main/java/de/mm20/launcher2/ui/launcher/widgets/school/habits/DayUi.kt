package de.mm20.launcher2.ui.launcher.widgets.school.habits

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.launcher.widgets.school.SchoolFonts
import de.mm20.launcher2.ui.launcher.widgets.school.SchoolTokens
import de.mm20.launcher2.ui.launcher.widgets.school.Secondary
import de.mm20.launcher2.ui.launcher.widgets.school.pages.QuietInk
import de.mm20.launcher2.ui.launcher.widgets.school.pages.RoundButton
import de.mm20.launcher2.ui.launcher.widgets.school.pages.WideInk
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle as DateStyle

// ------------------------------------------------------------------------------------------- the dots

/** The days as light: a better day is bigger and brighter. One scale from the accent, no colour per mood. */
internal class MoodInk(private val ink: Color, private val accent: Color, private val ground: Color) {
    val rest = ink.copy(alpha = 0.34f)
    fun of(mood: Int): Color = when (mood) {
        5 -> ink
        4 -> accent
        3 -> lerp(accent, ground, 0.22f)
        2 -> lerp(accent, ground, 0.42f)
        else -> lerp(accent, ground, 0.58f)
    }
}

private val Scale = floatArrayOf(0.5f, 0.36f, 0.5f, 0.66f, 0.82f, 1f)

@Composable
internal fun moodInk(ink: Color = MaterialTheme.colorScheme.onSurface, accent: Color = MaterialTheme.colorScheme.primary, ground: Color = MaterialTheme.colorScheme.surface) =
    remember(ink, accent, ground) { MoodInk(ink, accent, ground.copy(alpha = 1f)) }

/** [mood] 0 = nothing was entered: an empty ring, never a bad day. */
private fun DrawScope.mood(mood: Int, full: Float, at: Offset, m: MoodInk, alpha: Float = 1f) {
    val r = full / 2 * Scale[mood]
    if (mood > 0) drawCircle(m.of(mood), r, at, alpha = alpha)
    else drawCircle(m.rest, r, at, style = Stroke(1.5.dp.toPx()), alpha = alpha)
}

@Composable
internal fun MoodDot(mood: Int, size: Dp, m: MoodInk = moodInk()) = Canvas(Modifier.size(size)) { mood(mood, this.size.minDimension, center, m) }

@Composable
internal fun moodName(mood: Int): String = stringResource(
    when (mood) { 1 -> R.string.feel_1; 2 -> R.string.feel_2; 3 -> R.string.feel_3; 4 -> R.string.feel_4; 5 -> R.string.feel_5; else -> R.string.feel_none }
)

/** Ids this version does not know (a newer one wrote them) are kept, and not shown. */
@Composable
private fun reasonName(id: String): String? = when (id) {
    "school" -> R.string.why_school; "friends" -> R.string.why_friends; "family" -> R.string.why_family; "sport" -> R.string.why_sport
    "rest" -> R.string.why_rest; "sleep" -> R.string.why_sleep; "stress" -> R.string.why_stress; "ill" -> R.string.why_ill
    else -> null
}?.let { stringResource(it) }

@Composable
internal fun dayLog(): DayLog {
    val context = LocalContext.current
    remember { DayStore.load(context) }
    return DayStore.log.collectAsState().value
}

// ------------------------------------------------------------------------------------------ the question

/**
 * "Aký bol deň?" (round 48). One tap answers and is saved at once; habits, reasons and a note are there for
 * whoever wants them. [auto] = it came up by itself: a tap that was meant for home must not answer it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DaySheet(day: LocalDate, auto: Boolean, next: Pair<String, () -> Unit>?, onDismiss: () -> Unit) {
    val entry = DayRules.entry(dayLog(), day)
    val list = HabitRules.forDay(habits(), day)
    var ready by remember { mutableStateOf(!auto) }
    LaunchedEffect(Unit) { kotlinx.coroutines.delay(600); ready = true }
    val existed = remember { entry != null }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        DaySheetContent(
            day, rememberToday(), entry, list, ready,
            onChange = { f -> DayStore.change(day, f) },
            next = next, onRemove = if (existed) ({ DayStore.remove(day); onDismiss() }) else null, onClose = onDismiss,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DaySheetContent(
    day: LocalDate, today: LocalDate, entry: DayEntry?, habits: List<Habit>, ready: Boolean = true,
    onChange: ((DayEntry) -> DayEntry) -> Unit = {}, next: Pair<String, () -> Unit>? = null, onRemove: (() -> Unit)? = null, onClose: () -> Unit = {},
) {
    val locale = LocalConfiguration.current.locales[0]
    val calm = reducedMotion()
    Column(
        (if (calm) Modifier else Modifier.animateContentSize()).fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 20.dp),
    ) {
        Secondary(day.format(DateTimeFormatter.ofPattern("EEEE d. MMMM", locale)))
        Text(stringResource(if (day == today) R.string.feel_title else R.string.feel_title_past), style = SchoolFonts.serifDisplay(32))
        Spacer(Modifier.height(14.dp))
        FeelLevels(entry, ready, onChange)
        if (habits.isNotEmpty()) {
            Label(stringResource(if (day == today) R.string.feel_habits else R.string.habits_title))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (h in habits) Row(verticalAlignment = Alignment.CenterVertically) {
                    HabitKey(h, day, 48.dp, enabled = ready)
                    Spacer(Modifier.width(10.dp))
                    Text(h.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        if (entry != null) {
            FeelDetails(day, entry, onChange)
        }
        Spacer(Modifier.height(18.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            when {
                entry == null -> { Spacer(Modifier.weight(1f)); QuietInk(stringResource(R.string.feel_later), onClick = onClose) }
                else -> {
                    if (onRemove != null) QuietInk(stringResource(R.string.feel_remove), onClick = onRemove)
                    else if (next != null) QuietInk(next.first, onClick = next.second)
                    Spacer(Modifier.width(8.dp))
                    Box(Modifier.weight(1f)) { WideInk(stringResource(R.string.task_done), onClick = onClose) }
                }
            }
        }
    }
}

/** The five levels, one tap each. */
@Composable
internal fun FeelLevels(entry: DayEntry?, ready: Boolean = true, onChange: ((DayEntry) -> DayEntry) -> Unit) {
    val haptic = LocalHapticFeedback.current
    val ink = MaterialTheme.colorScheme.onSurface
    Row(Modifier.fillMaxWidth()) {
        for (n in 1..5) {
            val on = entry?.mood == n
            val name = moodName(n)
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(SchoolTokens.ItemRadius)).clickable(enabled = ready, role = Role.RadioButton) {
                    haptic.performHapticFeedback(HapticFeedbackType.ToggleOn)
                    onChange { it.copy(mood = n) }
                }.semantics { this.selected = on }.padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(Modifier.size(58.dp).then(if (on) Modifier.border(2.dp, ink, CircleShape) else Modifier), contentAlignment = Alignment.Center) { MoodDot(n, 42.dp) }
                Text(
                    name, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal),
                    color = if (on) ink else MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
    }
}

/** What was behind it, and a note. Both optional. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FeelDetails(day: LocalDate, entry: DayEntry, onChange: ((DayEntry) -> DayEntry) -> Unit) {
    val ink = MaterialTheme.colorScheme.onSurface
    Column(Modifier.fillMaxWidth()) {
        Label(stringResource(R.string.feel_why))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (id in DayRules.Reasons) {
                val on = id in entry.why
                Box(
                    Modifier.heightIn(min = 48.dp).clip(CircleShape).background(if (on) ink else Color.Transparent)
                        .border(1.dp, ink.copy(alpha = if (on) 0f else 0.28f), CircleShape)
                        .clickable(role = Role.Checkbox) { onChange { DayRules.reason(it, id) } }.semantics { this.selected = on }.padding(horizontal = 16.dp),
                    contentAlignment = Alignment.Center,
                ) { Text(reasonName(id).orEmpty(), style = MaterialTheme.typography.bodyLarge, color = if (on) MaterialTheme.colorScheme.surface.copy(alpha = 1f) else ink) }
            }
        }
        Spacer(Modifier.height(16.dp))
        // What is typed stays as it is typed, also when a sync brings something while the keyboard is open.
        var note by rememberSaveable(day) { mutableStateOf(entry.note) }
        val focus = LocalFocusManager.current
        OutlinedTextField(
            note, { text -> note = text.replace('\n', ' ').take(DayRules.MaxNote); onChange { it.copy(note = note.trim()) } },
            placeholder = { Text(stringResource(R.string.feel_note)) }, maxLines = 3, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
        )
    }
}

/** The reasons and the note of a day in one line; empty when there are none. */
@Composable
internal fun feelLine(entry: DayEntry): String = (entry.why.mapNotNull { reasonName(it) } + entry.note).filter { it.isNotBlank() }.joinToString(", ")

@Composable
private fun Label(text: String) = Secondary(text, Modifier.padding(top = 18.dp, bottom = 10.dp))

// ------------------------------------------------------------------------------------ month and year

/** "Mesiac" or "Rok", for the day and for every habit. */
@Composable
internal fun SpanTabs(year: Boolean, onYear: (Boolean) -> Unit) {
    val ink = MaterialTheme.colorScheme.onSurface
    Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (y in listOf(false, true)) {
            val on = y == year
            Box(
                Modifier.heightIn(min = 48.dp).clip(CircleShape).background(ink.copy(alpha = if (on) 0.14f else 0f)).clickable(role = Role.Tab) { onYear(y) }
                    .semantics { selected = on }.padding(horizontal = 18.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    stringResource(if (y) R.string.span_year else R.string.span_month),
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal),
                    color = if (on) ink else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** A serif title with its number, and the way to the one before and after (null = there is none). */
@Composable
private fun SpanHead(title: String, number: String, onBack: (() -> Unit)?, onNext: (() -> Unit)?) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = SchoolFonts.serifDisplay(26), maxLines = 1)
            Text(number, style = MaterialTheme.typography.bodyMedium.merge(SchoolTokens.Tabular), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (onBack != null || onNext != null) {
            Turn(R.drawable.chevron_backward_24px, R.string.span_before, onBack)
            Turn(R.drawable.chevron_forward_24px, R.string.span_after, onNext)
        }
    }
}

@Composable
private fun Turn(icon: Int, label: Int, onClick: (() -> Unit)?) =
    if (onClick != null) RoundButton(icon, stringResource(label), onClick = onClick) else Spacer(Modifier.size(48.dp))

/** A month of days: a dot with its number, a tap opens the day. Below it the month's notes. */
@Composable
internal fun DayMonth(log: DayLog, today: LocalDate, onDay: (LocalDate) -> Unit) {
    val locale = LocalConfiguration.current.locales[0]
    val now = YearMonth.from(today)
    val first = DayRules.first(log)
    val oldest = minOf(now.minusMonths(12), first?.let { YearMonth.from(it) } ?: now)
    var back by rememberSaveable { mutableStateOf(0) }
    val ym = now.minusMonths(back.toLong())
    val m = moodInk()
    val ink = MaterialTheme.colorScheme.onSurface
    val (good, all) = DayRules.good(log) { YearMonth.from(it) == ym }
    Column(Modifier.fillMaxWidth()) {
        SpanHead(
            ym.month.getDisplayName(DateStyle.FULL_STANDALONE, locale).replaceFirstChar { it.titlecase(locale) } + if (ym.year != today.year) " ${ym.year}" else "",
            if (all == 0) stringResource(R.string.feel_nothing_yet) else stringResource(R.string.feel_good_of, good, all),
            if (ym > oldest) ({ back++ }) else null, if (back > 0) ({ back-- }) else null,
        )
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth()) {
            for (d in DayOfWeek.entries) Text(
                HabitRules.shortDay(d), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center, modifier = Modifier.weight(1f),
            )
        }
        val lead = ym.atDay(1).dayOfWeek.value - 1
        for (r in 0 until (lead + ym.lengthOfMonth() + 6) / 7) Row(Modifier.fillMaxWidth()) {
            for (c in 0 until 7) {
                val n = r * 7 + c - lead + 1
                val day = if (n in 1..ym.lengthOfMonth()) ym.atDay(n) else null
                val open = day != null && !day.isAfter(today)
                val mood = day?.let { DayRules.entry(log, it)?.mood } ?: 0
                val name = moodName(mood)
                Column(
                    Modifier.weight(1f).height(58.dp).clip(RoundedCornerShape(14.dp))
                        .then(if (day != null && open) Modifier.clickable(role = Role.Button) { onDay(day) }.semantics { contentDescription = "$n. $name" } else Modifier),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                ) {
                    if (day != null) {
                        Canvas(Modifier.size(32.dp)) {
                            when {
                                mood > 0 -> mood(mood, size.minDimension, center, m)
                                day == today -> drawCircle(m.of(4), size.minDimension / 3, style = Stroke(2.dp.toPx()))
                                open && first != null && day > first -> mood(0, size.minDimension, center, m)
                                else -> drawCircle(m.rest, 1.5.dp.toPx())
                            }
                        }
                        Text(
                            "$n", style = MaterialTheme.typography.labelMedium.merge(SchoolTokens.Tabular),
                            color = ink.copy(alpha = if (day == today) 1f else if (open) 0.72f else 0.4f), fontWeight = if (day == today) FontWeight.Bold else null,
                        )
                    }
                }
            }
        }
        val notes = log.filter { (d, e) -> e.mood > 0 && e.note.isNotEmpty() && YearMonth.from(d) == ym }.toSortedMap(reverseOrder())
        if (notes.isNotEmpty()) Spacer(Modifier.height(12.dp))
        for ((d, e) in notes) Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(SchoolTokens.ItemRadius)).clickable(role = Role.Button) { onDay(d) }.padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) { MoodDot(e.mood, 18.dp) }
            Text("${d.dayOfMonth}.", style = MaterialTheme.typography.bodyLarge.merge(SchoolTokens.Tabular), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 10.dp).width(36.dp))
            Text(e.note, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        }
    }
}

/**
 * The whole year, one dot per day. With [habit] only the days it was done stay lit (one without an answer as a
 * bright ring). Upright the months are columns, with room they are rows. A tap picks a day, written out below.
 */
@Composable
internal fun DayYear(log: DayLog, habit: Habit?, today: LocalDate, onDay: (LocalDate) -> Unit) {
    val locale = LocalConfiguration.current.locales[0]
    val years = remember(log, habit, today) { (log.filterValues { it.mood > 0 }.keys.map { it.year } + habit?.done.orEmpty().map { it.year } + today.year).filter { it <= today.year }.toSortedSet().toList() }
    var year by rememberSaveable { mutableStateOf(today.year) }
    var chosen by rememberSaveable { mutableStateOf(today.toEpochDay()) }
    val day = LocalDate.ofEpochDay(chosen)
    val first = DayRules.first(log)
    val m = moodInk()
    val ink = MaterialTheme.colorScheme.onSurface
    val turn = { y: Int -> year = y; chosen = (if (y == today.year) today else LocalDate.of(y, 12, 31)).toEpochDay() }
    Column(Modifier.fillMaxWidth()) {
        val answered = log.count { (d, e) -> d.year == year && e.mood > 0 }
        SpanHead(
            "$year",
            if (habit == null) stringResource(R.string.feel_entered, answered) else stringResource(R.string.feel_habit_days, HabitRules.yearCount(habit, year)),
            years.lastOrNull { it < year }?.let { y -> { turn(y) } }, years.firstOrNull { it > year }?.let { y -> { turn(y) } },
        )
        Spacer(Modifier.height(8.dp))
        val measure = rememberTextMeasurer()
        val small = MaterialTheme.typography.labelSmall.merge(SchoolTokens.Tabular).copy(fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        val label = stringResource(R.string.feel_year_label, year)
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val rows = maxWidth >= 560.dp // months as rows
            val side = if (rows) 40.dp else 24.dp
            val head = 22.dp
            val line = if (rows) 30.dp else 16.dp
            val across = if (rows) 31 else 12
            val down = if (rows) 12 else 31
            val pick by rememberUpdatedState { at: Offset, cw: Float, lh: Float ->
                val x = (at.x / cw).toInt().coerceIn(0, across - 1)
                val y = (at.y / lh).toInt().coerceIn(0, down - 1)
                val month = YearMonth.of(year, (if (rows) y else x) + 1)
                chosen = minOf(month.atDay(((if (rows) x else y) + 1).coerceAtMost(month.lengthOfMonth())), today).toEpochDay()
            }
            Canvas(
                Modifier.fillMaxWidth().height(head + line * down).semantics { contentDescription = label }.pointerInput(rows) {
                    detectTapGestures { o -> pick(Offset(o.x - side.toPx(), o.y - head.toPx()), (size.width - side.toPx()) / across, line.toPx()) }
                },
            ) {
                val cw = (size.width - side.toPx()) / across
                val lh = line.toPx()
                fun at(month: Int, d: Int) = Offset(side.toPx() + cw * ((if (rows) d else month) - 0.5f), head.toPx() + lh * ((if (rows) month else d) - 0.5f))
                for (mo in 1..12) {
                    val name = java.time.Month.of(mo).getDisplayName(DateStyle.SHORT_STANDALONE, locale)
                    val t = measure.measure(if (rows) name else name.take(1).uppercase(locale), small)
                    val p = at(mo, 1)
                    drawText(t, topLeft = if (rows) Offset(0f, p.y - t.size.height / 2f) else Offset(p.x - t.size.width / 2f, 0f))
                }
                for (d in listOf(1, 5, 10, 15, 20, 25, 30)) {
                    val t = measure.measure("$d", small)
                    val p = at(1, d)
                    drawText(t, topLeft = if (rows) Offset(p.x - t.size.width / 2f, 0f) else Offset(0f, p.y - t.size.height / 2f))
                }
                val full = minOf(cw, lh) - 2.dp.toPx()
                for (mo in 1..12) for (n in 1..YearMonth.of(year, mo).lengthOfMonth()) {
                    val d = LocalDate.of(year, mo, n)
                    val p = at(mo, n)
                    if (d == day) drawRoundRect(ink.copy(alpha = 0.18f), Offset(p.x - cw / 2, p.y - lh / 2), Size(cw, lh), CornerRadius(5.dp.toPx()))
                    val feel = if (d > today) 0 else DayRules.entry(log, d)?.mood ?: 0
                    val did = habit == null || d in habit.done
                    when {
                        feel > 0 -> mood(feel, full, p, m, if (did) 1f else 0.2f)
                        habit != null && did -> drawCircle(ink, full / 2 * 0.6f, p, style = Stroke(1.5.dp.toPx()))
                        habit == null && first != null && d > first && d < today -> mood(0, full, p, m)
                        else -> drawCircle(m.rest, 1.2.dp.toPx(), p)
                    }
                }
            }
        }
        // The chosen day in words; the arrows walk day by day, a tap opens it.
        val e = DayRules.entry(log, day)
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(SchoolTokens.ItemRadius)).clickable(role = Role.Button, onClickLabel = stringResource(R.string.feel_edit)) { onDay(day) }.padding(vertical = 6.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(day.format(DateTimeFormatter.ofPattern("EEEE d. MMMM", locale)), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    Icon(painterResource(R.drawable.edit_20px), null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 8.dp).size(18.dp))
                }
                val did = habits().filter { day in it.done }.map { it.name }
                Secondary((listOf(moodName(e?.mood ?: 0)) + e?.why.orEmpty().mapNotNull { reasonName(it) } + did).joinToString(", "))
                if (!e?.note.isNullOrEmpty()) Text(e!!.note, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 2.dp))
            }
            Turn(R.drawable.chevron_backward_24px, R.string.span_day_before, if (day.dayOfYear > 1) ({ chosen-- }) else null)
            Turn(R.drawable.chevron_forward_24px, R.string.span_day_after, if (day < today && day.dayOfYear < day.lengthOfYear()) ({ chosen++ }) else null)
        }
        if (habit == null && answered > 0) Row(Modifier.fillMaxWidth().padding(top = 12.dp)) {
            for (n in 1..5) Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(26.dp), contentAlignment = Alignment.Center) { MoodDot(n, 22.dp) }
                Text("${log.count { (d, x) -> d.year == year && x.mood == n }}", style = MaterialTheme.typography.titleMedium.merge(SchoolTokens.Tabular))
                Text(moodName(n), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
        }
    }
}

/** "Keď splníš: 68 % dobrých dní. Keď nie: 52 %." Only with enough days on both sides. */
@Composable
internal fun HabitFeel(h: Habit, log: DayLog) {
    val (with, without) = remember(h, log) { DayRules.compare(h, log) } ?: return
    Secondary(stringResource(R.string.feel_compare, with, without), Modifier.padding(top = 10.dp))
}

/** Whether home asks in the evening. */
@Composable
internal fun AskRow() {
    val context = LocalContext.current
    val on by DayStore.asks.collectAsState()
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(SchoolTokens.ItemRadius)).clickable(role = Role.Switch) { DayStore.setAsks(context, !on) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
            Text(stringResource(R.string.feel_ask), style = MaterialTheme.typography.bodyLarge)
            Text(stringResource(R.string.feel_ask_info), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = on, onCheckedChange = null)
    }
}
