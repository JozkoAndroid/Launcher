package de.mm20.launcher2.ui.launcher.widgets.school.habits

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.launcher.widgets.school.CardHeader
import de.mm20.launcher2.ui.launcher.widgets.school.SchoolCard
import de.mm20.launcher2.ui.launcher.widgets.school.SchoolFonts
import de.mm20.launcher2.ui.launcher.widgets.school.pages.FullPage
import de.mm20.launcher2.ui.launcher.widgets.school.pages.PageWidth
import de.mm20.launcher2.ui.launcher.widgets.school.pages.QuietInk
import de.mm20.launcher2.ui.launcher.widgets.school.pages.RoundButton
import de.mm20.launcher2.ui.launcher.widgets.school.pages.WideInk
import androidx.compose.foundation.layout.offset
import de.mm20.launcher2.ui.launcher.widgets.school.SchoolTokens
import de.mm20.launcher2.ui.launcher.widgets.school.Secondary
import de.mm20.launcher2.ui.launcher.widgets.school.pillSurface
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/*
 * Habits (round 37). Design: the instrument panel of the other blocks. Numbers are the heroes (today's
 * count, the streak), the dot grid is the history (the launcher's dot motif), ink means done, the one
 * accent means today and progress. Nothing decorative without a job: the floating dots in the open view
 * are the habits' own done days drifting, and the burst on a tick is the answer to the tap.
 */

@androidx.annotation.DrawableRes
internal fun habitIcon(key: String): Int? = when (key) {
    "book" -> R.drawable.book_24px
    "fitness" -> R.drawable.fitness_center_24px
    "school" -> R.drawable.school_24px
    "walk" -> R.drawable.directions_walk_24px
    "sleep" -> R.drawable.dark_mode_24px
    "language" -> R.drawable.language_24px
    "music" -> R.drawable.music_note_24px
    "food" -> R.drawable.restaurant_24px
    "art" -> R.drawable.palette_24px
    "code" -> R.drawable.code_24px
    "journal" -> R.drawable.edit_note_24px
    "heart" -> R.drawable.favorite_24px
    "sun" -> R.drawable.light_mode_24px
    else -> null
}

/** A fixed day for screenshots; null = the real today. */
internal val LocalHabitDay = androidx.compose.runtime.staticCompositionLocalOf<LocalDate?> { null }

/** Today, refreshed when the launcher comes back (a tile left open over midnight shows the new day). */
@Composable
internal fun rememberToday(): LocalDate {
    LocalHabitDay.current?.let { return it }
    var today by remember { mutableStateOf(LocalDate.now()) }
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
        today = LocalDate.now()
        onPauseOrDispose {}
    }
    return today
}

/** Whether the user turned animations off (Android's animator scale 0): then nothing floats. */
@Composable
internal fun reducedMotion(): Boolean {
    val context = LocalContext.current
    return remember {
        android.provider.Settings.Global.getFloat(context.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
}

@Composable
internal fun habits(): List<Habit> {
    val context = LocalContext.current
    remember { HabitStore.load(context) }
    return HabitStore.habits.collectAsState().value
}

/** The full view with its editor, opened from anywhere (round 40: the home row and the functions grid). */
@Composable
internal fun HabitsFull(adding: Boolean = false, chosen: String? = null, onClose: () -> Unit) {
    var editing by remember { mutableStateOf<Habit?>(null) }
    var add by remember { mutableStateOf(adding) }
    if (!adding) HabitsExpanded(null, chosen, onClose = onClose, onEdit = { editing = it }, onAdd = { add = true })
    if (add) HabitEditorSheet(null, onDismiss = { add = false; if (adding) onClose() })
    editing?.let { h -> HabitEditorSheet(h, onDismiss = { editing = null }) }
}

// ------------------------------------------------------------------------------------------ home tile

/**
 * The home tile: today's habits as round keys (tap = done), the count and a segment per habit. A tap on
 * the tile itself opens the full view, growing out of the tile.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HabitsWidget(@Suppress("UNUSED_PARAMETER") widget: de.mm20.launcher2.widgets.HabitsWidget) {
    val list = habits()
    val today = rememberToday()
    val todays = HabitRules.forDay(list, today)
    val done = todays.count { today in it.done }
    var origin by remember { mutableStateOf<Rect?>(null) }
    var expanded by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Habit?>(null) }
    var adding by remember { mutableStateOf(false) }
    val context = LocalContext.current
    // Round 38: back on home, fetch what the other device ticked (at most once a minute).
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
        HabitSync.pullSoon(context)
        onPauseOrDispose {}
    }
    // Confetti when the last habit of the day is ticked (not when the tile first shows a finished day).
    val confetti = remember { Animatable(1f) }
    val calm = reducedMotion()
    var wasDone by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(done, todays.size) {
        val before = wasDone
        wasDone = done
        if (before != null && before < todays.size && done == todays.size && todays.isNotEmpty() && !calm) {
            confetti.snapTo(0f)
            confetti.animateTo(1f, tween(1600, easing = LinearEasing))
        }
    }

    Box {
    SchoolCard(
        modifier = Modifier.onGloballyPositioned { origin = it.boundsInWindow() },
        onClick = { expanded = true },
    ) {
        // The longest run going on now: the motivator in the corner.
        val best = list.maxOfOrNull { HabitRules.streak(it, today) } ?: 0
        CardHeader(
            stringResource(R.string.habits_title),
            if (best >= 2) pluralStringResource(R.plurals.habits_streak_short, best, best) + " " + stringResource(R.string.habits_in_a_row) else null,
        )
        Spacer(Modifier.height(10.dp))
        when {
            list.isEmpty() -> {
                Text(stringResource(R.string.habits_empty_tile, today.year + if (today.monthValue == 12 && today.dayOfMonth >= 20) 1 else 0), style = MaterialTheme.typography.bodyLarge)
                Spacer(Modifier.height(12.dp))
                AddPill { adding = true }
            }
            todays.isEmpty() -> Secondary(stringResource(R.string.habits_rest_day))
            else -> {
                // The count as the hero number, like the other tiles.
                Row(verticalAlignment = Alignment.Bottom) {
                    Text("$done", style = SchoolFonts.display(36).merge(SchoolTokens.Tabular))
                    Text(" / ${todays.size}", style = SchoolFonts.display(20).merge(SchoolTokens.Tabular), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 4.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(
                        stringResource(if (done == todays.size) R.string.habits_all_done else R.string.habits_done_today),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (done == todays.size) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 6.dp),
                    )
                }
                Spacer(Modifier.height(8.dp))
                SegmentBar(done, todays.size)
                Spacer(Modifier.height(16.dp))
                HabitTiles(todays, today)
            }
        }
    }
    Confetti({ confetti.value }, Modifier.matchParentSize())
    }

    if (expanded) HabitsExpanded(origin, null, onClose = { expanded = false }, onEdit = { editing = it }, onAdd = { adding = true })
    if (adding) HabitEditorSheet(null, onDismiss = { adding = false })
    editing?.let { h -> HabitEditorSheet(h, onDismiss = { editing = null }) }
}

/**
 * Round 38 (user: "the design of multiple of those tiles"): one small tile per habit of today, in the
 * instrument panel's grid (hairlines between, no boxes): its key to tick, the streak as the hero number,
 * the name and goal under it. Two columns, three when the block is wide (tablet).
 */
@Composable
private fun HabitTiles(todays: List<Habit>, today: LocalDate) {
    val line = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val cols = if (maxWidth >= 520.dp) 3 else 2
        Column {
            todays.chunked(cols).forEachIndexed { r, row ->
                if (r > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(line))
                Row(Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min)) {
                    for (c in 0 until cols) {
                        if (c > 0) Box(Modifier.width(1.dp).fillMaxHeight().background(line))
                        Box(Modifier.weight(1f).padding(start = if (c > 0) 14.dp else 0.dp, end = if (c < cols - 1) 14.dp else 0.dp, top = 12.dp, bottom = 12.dp)) {
                            row.getOrNull(c)?.let { HabitTile(it, today) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HabitTile(h: Habit, today: LocalDate) {
    val streak = HabitRules.streak(h, today)
    Column {
        Row(verticalAlignment = Alignment.Top) {
            HabitKey(h, today, 44.dp)
            Spacer(Modifier.weight(1f))
            Column(horizontalAlignment = Alignment.End) {
                Text("$streak", style = SchoolFonts.display(28).merge(SchoolTokens.Tabular), color = if (streak > 0) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
                Text(pluralStringResource(R.plurals.habits_streak_days, streak), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(h.name, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
        val (d, p) = HabitRules.month(h, today)
        // The month only; the goal is in the full view (two of them did not fit a half-width tile).
        Text(stringResource(R.string.habits_month_short, d, p), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * The day's last tick (user: "even the confetti, very nice"): ink and accent bits falling and turning
 * over the block for 1.6 s, drawn only (touches pass through). Nothing when animations are off.
 */
@Composable
private fun Confetti(progress: () -> Float, modifier: Modifier) {
    val ink = MaterialTheme.colorScheme.onSurface
    val accent = MaterialTheme.colorScheme.primary
    val bits = remember { List(34) { i -> java.util.Random(i * 31L + 7).let { r -> floatArrayOf(r.nextFloat(), r.nextFloat(), r.nextFloat(), r.nextFloat(), r.nextFloat()) } } }
    Canvas(modifier) {
        val p = progress()
        if (p >= 1f) return@Canvas
        for ((i, b) in bits.withIndex()) {
            val start = b[0] * 0.25f
            val t = ((p - start) / (1f - start)).coerceIn(0f, 1f)
            if (t <= 0f) continue
            val x = size.width * (0.1f + 0.8f * b[1]) + sin((t * 6 + b[2] * 6).toDouble()).toFloat() * 14.dp.toPx()
            // Up first, then down: a short throw and a fall.
            val y = size.height * 0.35f - (1.2f * t - 2.2f * t * t) * size.height * (0.6f + 0.4f * b[3])
            val alpha = (1f - t).coerceIn(0f, 1f)
            val color = if (i % 3 == 0) accent else ink
            val w = (4f + 3f * b[4]).dp.toPx()
            if (i % 2 == 0) {
                drawCircle(color, radius = w / 2.4f, center = Offset(x, y), alpha = alpha)
            } else {
                rotate(degrees = t * 540f * (if (b[2] > 0.5f) 1 else -1), pivot = Offset(x, y)) {
                    drawRect(color, topLeft = Offset(x - w / 2, y - w / 5), size = Size(w, w / 2.5f), alpha = alpha)
                }
            }
        }
    }
}

/** One segment per habit of today; filled (the accent) when done. Progress is the accent's one meaning. */
@Composable
private fun SegmentBar(done: Int, total: Int, height: Dp = 4.dp) {
    val accent = MaterialTheme.colorScheme.primary
    val track = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
    Row(Modifier.fillMaxWidth().height(height), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        for (i in 0 until total) {
            val fill by animateFloatAsState(if (i < done) 1f else 0f, spring(dampingRatio = 0.8f, stiffness = 500f), label = "seg")
            Box(
                Modifier.weight(1f).fillMaxSize().clip(CircleShape).background(track)
                    .drawBehind { drawRoundRect(accent, size = Size(size.width * fill, size.height), cornerRadius = CornerRadius(size.height / 2)) }
            )
        }
    }
}

/**
 * A habit's key: a circle with its icon. Open = a hairline ring; done = filled ink. Ticking sends a few
 * dots floating up from it (the answer to the tap), with a toggle haptic.
 */
@Composable
internal fun HabitKey(
    h: Habit,
    day: LocalDate,
    diameter: Dp,
    enabled: Boolean = true,
    ink: Color = MaterialTheme.colorScheme.onSurface,
    onInk: Color = MaterialTheme.colorScheme.surface,
) {
    val done = day in h.done
    val haptic = LocalHapticFeedback.current
    val accent = MaterialTheme.colorScheme.primary
    val fill by animateFloatAsState(if (done) 1f else 0f, spring(dampingRatio = 0.62f, stiffness = 520f), label = "fill")
    val burst = remember { Animatable(1f) }
    val calm = reducedMotion()
    val scope = rememberCoroutineScope()
    val doneLabel = stringResource(R.string.habits_done_state)
    val openLabel = stringResource(R.string.habits_open_state)
    Box(
        Modifier
            .size(diameter)
            .tickBurst({ burst.value }, ink, accent)
            .graphicsLayer { val s = 1f + 0.08f * (fill * (1f - fill) * 4f); scaleX = s; scaleY = s }
            .clip(CircleShape)
            .drawBehind {
                val stroke = 1.5.dp.toPx()
                drawCircle(ink.copy(alpha = 0.28f * (1f - fill)), radius = size.minDimension / 2 - stroke / 2, style = Stroke(stroke))
                drawCircle(ink, radius = size.minDimension / 2 * fill)
            }
            .clickable(enabled = enabled, role = Role.Checkbox) {
                val willBeDone = !done
                haptic.performHapticFeedback(if (willBeDone) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)
                HabitStore.toggle(h.id, day)
                if (willBeDone && !calm) scope.launch { burst.snapTo(0f); burst.animateTo(1f, tween(720)) }
            }
            .semantics { contentDescription = h.name; stateDescription = if (done) doneLabel else openLabel },
        contentAlignment = Alignment.Center,
    ) {
        val tint = androidx.compose.ui.graphics.lerp(ink, onInk, fill)
        val icon = habitIcon(h.icon)
        if (icon != null) Icon(painterResource(icon), null, tint = tint, modifier = Modifier.size(diameter * 0.46f))
        else Text(h.name.take(1).uppercase(), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), color = tint)
    }
}

/**
 * The answer to a tick (round 37, round 38 also for tasks): eight dots rising from the circle and fading,
 * mostly upward. [progress] runs 0 to 1; at 1 nothing is drawn.
 */
internal fun Modifier.tickBurst(progress: () -> Float, ink: Color, accent: Color): Modifier = drawBehind {
    val b = progress()
    if (b < 1f) {
        val r0 = size.minDimension / 2
        for (i in 0 until 8) {
            val a = -PI / 2 + (i - 3.5) * (PI / 9)
            val dist = r0 + b * 22.dp.toPx() + (i % 3) * 3.dp.toPx() * b
            val c = center + Offset((cos(a) * dist).toFloat(), (sin(a) * dist).toFloat() - b * 6.dp.toPx())
            drawCircle(if (i % 2 == 0) accent else ink, radius = (2.4f - b * 1.2f).dp.toPx(), center = c, alpha = (1f - b) * 0.9f)
        }
    }
}

/** A burst to play on a tick: call [play] when something becomes done; nothing when animations are off. */
internal class TickBurst(private val anim: Animatable<Float, *>, private val scope: kotlinx.coroutines.CoroutineScope, private val calm: Boolean) {
    val progress: () -> Float = { anim.value }
    fun play() {
        if (calm) return
        scope.launch { anim.snapTo(0f); anim.animateTo(1f, tween(720)) }
    }
}

@Composable
internal fun rememberTickBurst(): TickBurst {
    val anim = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    val calm = reducedMotion()
    return remember(calm) { TickBurst(anim, scope, calm) }
}

@Composable
private fun AddPill(label: String = stringResource(R.string.habits_add), onClick: () -> Unit) {
    Row(
        Modifier
            .heightIn(min = 44.dp)
            .pillSurface(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(R.drawable.add_20px), null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(label, style = MaterialTheme.typography.labelLarge)
    }
}

/**
 * The full view (user: "a nice interface that expands when I click on it, floating things"). It grows out of
 * the tile and stands on the wallpaper like the other full pages (round 42); back or home closes it.
 */
@Composable
private fun HabitsExpanded(origin: Rect?, chosen: String?, onClose: () -> Unit, onEdit: (Habit) -> Unit, onAdd: () -> Unit) {
    val calm = reducedMotion()
    var day by remember { mutableStateOf<LocalDate?>(null) }
    FullPage(onClose, origin) { close -> ExpandedContent(onClose = close, onEdit = onEdit, onAdd = onAdd, calm = calm, chosen = chosen, onDay = { day = it }) }
    day?.let { d -> DaySheet(d, auto = false, next = null, onDismiss = { day = null }) }
}

/** The first tile: not a habit but how the days felt (round 48). */
internal const val DayTile = "day"

/**
 * Round 42: one habit at a time. The tiles on top say how each one goes (its streak) and choose which month is
 * open below; the button at the bottom ticks that one for today.
 */
@Composable
internal fun ExpandedContent(onClose: () -> Unit, onEdit: (Habit) -> Unit, onAdd: () -> Unit, calm: Boolean, chosen: String? = null, wholeYear: Boolean = false, onDay: (LocalDate) -> Unit = {}) {
    val list = habits()
    val today = rememberToday()
    val todays = HabitRules.forDay(list, today)
    val done = todays.count { today in it.done }
    val synced by HabitSync.lastSynced.collectAsState()
    val habitProblem by HabitSync.lastProblem.collectAsState()
    val dayProblem by DayLogSync.lastProblem.collectAsState()
    val log = dayLog()
    var year by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(wholeYear) }
    var selected by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(chosen) }
    val feel = selected == DayTile
    val problem = if (feel) dayProblem else habitProblem
    // Opens on the habit that is still to do today.
    val habit = if (feel) null else list.find { it.id == selected } ?: HabitRules.weakest(list, today) ?: list.firstOrNull()
    // Ticking changes which one is the weakest: the month that is open stays.
    LaunchedEffect(habit?.id) { if (habit != null) selected = habit.id }
    // The year needs the height: the page moves up to the tiles, so the whole year and the chosen day are in view.
    val scroll = androidx.compose.foundation.lazy.rememberLazyListState(if (wholeYear) 1 else 0)
    LaunchedEffect(year) { if (year) scroll.animateScrollToItem(1) else if (scroll.firstVisibleItemIndex > 0) scroll.animateScrollToItem(0) }
    val haptic = LocalHapticFeedback.current
    val confetti = remember { Animatable(1f) }
    var before by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(done, todays.size) {
        val was = before
        before = done
        if (was != null && was < done && done == todays.size && !calm) {
            confetti.snapTo(0f)
            confetti.animateTo(1f, tween(1600, easing = LinearEasing))
        }
    }
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val nav = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        // The floating dots: every done day of the year, drifting slowly behind the header.
        FloatingDots(list, today, calm, Modifier.fillMaxWidth().height(top + 220.dp))
        Column(Modifier.widthIn(max = PageWidth + 48.dp).fillMaxSize()) {
            LazyColumn(Modifier.weight(1f), scroll, contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = top + 20.dp, bottom = 24.dp)) {
                item(key = "head") {
                    Row {
                        Column(Modifier.weight(1f).padding(top = 8.dp)) {
                            Text(stringResource(R.string.habits_title), style = SchoolFonts.serifDisplay(44))
                            val (d, n) = HabitRules.yearDay(today)
                            Secondary(
                                stringResource(R.string.habits_year_day, today.year, d, n) +
                                    if (todays.isEmpty()) "" else " · " + stringResource(R.string.habits_today_of, done, todays.size),
                            )
                        }
                        if (list.isNotEmpty()) RoundButton(R.drawable.add_24px, stringResource(R.string.habits_add), onClick = onAdd)
                        RoundButton(R.drawable.close_24px, stringResource(R.string.close), Modifier.offset(x = 12.dp), onClose)
                    }
                    Spacer(Modifier.height(14.dp))
                    YearLine(today)
                    Spacer(Modifier.height(20.dp))
                }
                item(key = "tiles") { ChoiceTiles(list, if (feel) DayTile else habit?.id, DayRules.entry(log, today)?.mood ?: 0, today) { selected = it } }
                if (feel || habit != null) item(key = "span") { SpanTabs(year) { year = it } }
                if (feel) {
                    item(key = "days") { if (year) DayYear(log, null, today, onDay) else DayMonth(log, today, onDay) }
                    item(key = "ask") {
                        Spacer(Modifier.height(24.dp))
                        AskRow()
                    }
                } else if (habit == null) item(key = "empty") { EmptyHabits(onAdd) }
                else {
                    if (year) item(key = "year-${habit.id}") { DayYear(log, habit, today, onDay); HabitFeel(habit, log) }
                    else item(key = "month") { HabitSection(habit, today, log, onEdit = { onEdit(habit) }) }
                    item(key = "remind") {
                        Spacer(Modifier.height(24.dp))
                        ReminderRow(habit, list)
                    }
                }
                item(key = "sync") {
                    Spacer(Modifier.height(20.dp))
                    val text = when {
                        !problem.isNullOrEmpty() -> stringResource(if (feel) R.string.feel_sync_failed else R.string.habits_sync_failed, problem.orEmpty())
                        problem != null -> stringResource(R.string.habits_sync_waiting)
                        synced > 0 -> stringResource(
                            R.string.habits_sync_done,
                            java.time.Instant.ofEpochMilli(synced).atZone(java.time.ZoneId.systemDefault()).toLocalTime().toString().take(5),
                        )
                        else -> stringResource(R.string.habits_sync_info)
                    }
                    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                }
            }
            if (feel) Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = 8.dp, bottom = nav + 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                if (DayRules.entry(log, today) != null) QuietInk(stringResource(R.string.feel_change_today), Modifier.heightIn(min = 60.dp)) { onDay(today) }
                else WideInk(stringResource(R.string.feel_title_today)) { onDay(today) }
            }
            if (habit != null) Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = 8.dp, bottom = nav + 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                val isDone = today in habit.done
                val tick = {
                    haptic.performHapticFeedback(if (isDone) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn)
                    HabitStore.toggle(habit.id, today)
                }
                // Done: the button steps back, a tap on it takes the tick away again.
                if (isDone) QuietInk(stringResource(R.string.habits_done_today_undo), Modifier.heightIn(min = 60.dp), tick)
                else WideInk(stringResource(R.string.habits_do_today), onClick = tick)
            }
        }
        Confetti({ confetti.value }, Modifier.matchParentSize())
    }
}

/** One tile per habit: its name, its streak large, a check when today is done. The chosen one is filled. */
@Composable
private fun ChoiceTiles(list: List<Habit>, selected: String?, mood: Int, today: LocalDate, onSelect: (String) -> Unit) {
    // Null = the days.
    @Composable
    fun Tile(h: Habit?, modifier: Modifier) {
        val id = h?.id ?: DayTile
        val on = id == selected
        val ink = MaterialTheme.colorScheme.onSurface
        val text = if (on) MaterialTheme.colorScheme.surface.copy(alpha = 1f) else ink
        Column(
            modifier.height(112.dp).clip(RoundedCornerShape(26.dp)).background(if (on) ink else ink.copy(alpha = 0.10f))
                .clickable(role = Role.Tab) { onSelect(id) }.padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            Text(h?.name ?: stringResource(R.string.feel_tile), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium), color = text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.weight(1f))
            if (h == null) Box(Modifier.size(42.dp), contentAlignment = Alignment.CenterStart) {
                // On the filled tile the dots turn around with the text.
                MoodDot(mood, 34.dp, moodInk(text, if (on) MaterialTheme.colorScheme.inversePrimary else MaterialTheme.colorScheme.primary, if (on) ink else MaterialTheme.colorScheme.surface))
            } else Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${HabitRules.streak(h, today)}", style = SchoolFonts.display(38).merge(SchoolTokens.Tabular), color = text, maxLines = 1, modifier = Modifier.weight(1f))
                if (today in h.done) Icon(painterResource(R.drawable.check_24px), stringResource(R.string.habits_done_state), tint = text, modifier = Modifier.size(22.dp))
            }
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val fits = if (maxWidth >= 560.dp) 5 else 3
        val all = listOf<Habit?>(null) + list
        if (all.size <= fits) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) { for (h in all) Tile(h, Modifier.weight(1f)) }
        else {
            // Starts so that the chosen one is in view.
            val state = androidx.compose.foundation.lazy.rememberLazyListState((all.indexOfFirst { (it?.id ?: DayTile) == selected } - 1).coerceAtLeast(0))
            androidx.compose.foundation.lazy.LazyRow(state = state, horizontalArrangement = Arrangement.spacedBy(10.dp)) { items(all, key = { it?.id ?: DayTile }) { Tile(it, Modifier.width(112.dp)) } }
        }
    }
}

/**
 * The evening nudge: off by default. The switch asks for the notification permission when needed;
 * a tap on the time picks the next one of [HabitReminder.Times].
 */
@Composable
private fun ReminderRow(habit: Habit, all: List<Habit>) {
    val context = LocalContext.current
    remember { HabitReminder.load(context) }
    val s by HabitReminder.settings.collectAsState()
    val on = s.isOn(habit.id)
    val turn = { want: Boolean -> HabitReminder.set(context, HabitReminder.settings.value.with(habit.id, want, all.map { it.id })) }
    val ask = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { granted ->
        turn(granted)
    }
    val time = "%d:%02d".format(s.minutes / 60, s.minutes % 60)
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(
            Modifier.weight(1f).clip(RoundedCornerShape(SchoolTokens.ItemRadius))
                .clickable(role = Role.Button) {
                    val next = HabitReminder.Times[(HabitReminder.Times.indexOf(s.minutes) + 1).mod(HabitReminder.Times.size)]
                    HabitReminder.set(context, s.copy(minutes = next))
                }
                .padding(vertical = 6.dp),
        ) {
            Text(stringResource(R.string.habits_reminder, habit.name), maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
            Text(stringResource(R.string.habits_reminder_at, time), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        androidx.compose.material3.Switch(
            checked = on,
            onCheckedChange = { want ->
                val needs = want && android.os.Build.VERSION.SDK_INT >= 33 &&
                    context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
                if (needs) ask.launch(android.Manifest.permission.POST_NOTIFICATIONS) else turn(want)
            },
        )
    }
}

/** The year as a hairline: the part gone in the accent, the mark of today. */
@Composable
private fun YearLine(today: LocalDate) {
    val accent = MaterialTheme.colorScheme.primary
    val track = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
    val (d, n) = HabitRules.yearDay(today)
    Canvas(Modifier.fillMaxWidth().height(10.dp)) {
        val y = size.height / 2
        val x = size.width * d / n
        drawLine(track, Offset(0f, y), Offset(size.width, y), strokeWidth = 2.dp.toPx())
        drawLine(accent, Offset(0f, y), Offset(x, y), strokeWidth = 2.dp.toPx())
        drawCircle(accent, radius = 4.dp.toPx(), center = Offset(x, y))
    }
}

/**
 * Every done day of every habit as a dot, drifting slowly (the "floating things"): the more the student
 * did, the fuller the sky. Few dots in January, by design. Static when animations are off.
 */
@Composable
private fun FloatingDots(list: List<Habit>, today: LocalDate, calm: Boolean, modifier: Modifier) {
    val count = list.sumOf { h -> h.done.count { it.year == today.year } }.coerceAtMost(160)
    val ink = MaterialTheme.colorScheme.onSurface
    val accent = MaterialTheme.colorScheme.primary
    val t = if (calm) null else rememberInfiniteTransition(label = "float").animateFloat(
        0f, 1f, infiniteRepeatable(tween(24_000, easing = LinearEasing), RepeatMode.Restart), label = "t",
    )
    val seeds = remember(count) { List(count + 6) { i -> java.util.Random(i * 7919L + 13) } .map { r -> floatArrayOf(r.nextFloat(), r.nextFloat(), r.nextFloat(), r.nextFloat()) } }
    Canvas(modifier) {
        val time = t?.value ?: 0f
        seeds.forEachIndexed { i, s ->
            val isToday = i >= count
            if (isToday && i - count >= 6) return@forEachIndexed
            val phase = (time + s[2]) % 1f
            val x = size.width * s[0] + sin((phase * 2 * PI + s[3] * 6).toFloat()) * 8.dp.toPx()
            val y = size.height * (s[1] * 0.9f + 0.05f) - phase * 0 + cos((phase * 2 * PI + s[0] * 6).toFloat()) * 6.dp.toPx()
            val fade = 1f - (y / size.height).coerceIn(0f, 1f) * 0.6f
            if (isToday) return@forEachIndexed
            drawCircle(if (i % 9 == 0) accent else ink, radius = (1.4f + s[3] * 1.4f).dp.toPx(), center = Offset(x, y), alpha = 0.10f + 0.12f * fade)
        }
    }
}

@Composable
private fun EmptyHabits(onAdd: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 40.dp)) {
        Text(stringResource(R.string.habits_empty_title), style = SchoolFonts.serifDisplay(26))
        Spacer(Modifier.height(8.dp))
        Text(stringResource(R.string.habits_empty_text), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(20.dp))
        AddPill(onClick = onAdd)
    }
}

/**
 * One habit in the full view (round 38, user: "a month, not the whole year; then how consistent I was
 * in past months"): key, name and days, the streak as the hero number; this month as a calendar of dots
 * (tap a past day to set or clear it); the month's numbers and goal; the past months as one line each.
 * Space and a hairline between habits, no cards inside the card.
 */
@Composable
private fun HabitSection(h: Habit, today: LocalDate, log: DayLog, onEdit: () -> Unit) {
    val locale = LocalConfiguration.current.locales[0]
    Column(Modifier.fillMaxWidth().padding(top = 2.dp)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(SchoolTokens.ItemRadius)).clickable(role = Role.Button, onClickLabel = stringResource(R.string.habits_edit), onClick = onEdit),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Secondary(listOfNotNull(HabitRules.daysLabel(h.days), h.goal.takeIf { it.isNotBlank() }).joinToString(" · "), Modifier.weight(1f))
            Icon(painterResource(R.drawable.edit_20px), stringResource(R.string.habits_edit), tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.height(10.dp))
        val ym = java.time.YearMonth.from(today)
        val (md, mp) = HabitRules.month(h, today)
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                ym.month.getDisplayName(java.time.format.TextStyle.FULL_STANDALONE, locale).replaceFirstChar { it.titlecase(locale) },
                style = SchoolFonts.serifDisplay(26), modifier = Modifier.weight(1f),
            )
            Text(stringResource(R.string.habits_month_of, md, mp), style = MaterialTheme.typography.labelLarge.merge(SchoolTokens.Tabular), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(10.dp))
        MonthCalendar(h, today)
        h.monthTarget?.let { target ->
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f).height(4.dp).clip(CircleShape).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f))) {
                    Box(Modifier.fillMaxWidth((md.toFloat() / target).coerceIn(0f, 1f)).fillMaxSize().clip(CircleShape).background(MaterialTheme.colorScheme.primary))
                }
                Spacer(Modifier.width(12.dp))
                Text(stringResource(R.string.habits_month_target, md, target), style = MaterialTheme.typography.labelMedium.merge(SchoolTokens.Tabular), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(10.dp))
        Secondary(stringResource(R.string.habits_best_run, HabitRules.bestStreak(h, today)))
        HabitFeel(h, log)
        val past = HabitRules.pastMonths(h, today)
        if (past.isNotEmpty()) {
            Spacer(Modifier.height(14.dp))
            for (m in past) PastMonth(h, m, today)
        }
    }
}

/**
 * This month as a calendar (Monday first): each day a 44dp key with its number. Done = filled ink,
 * missed = a faint ring, a day off = the number alone, today = the accent ring, later days faint. A tap
 * sets or clears a day up to today (a forgotten tick, fixed afterwards).
 */
@Composable
private fun MonthCalendar(h: Habit, today: LocalDate) {
    val ym = java.time.YearMonth.from(today)
    val first = ym.atDay(1)
    val lead = first.dayOfWeek.value - 1
    val cells = lead + ym.lengthOfMonth()
    val rows = (cells + 6) / 7
    val ink = MaterialTheme.colorScheme.onSurface
    val accent = MaterialTheme.colorScheme.primary
    val haptic = LocalHapticFeedback.current
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth()) {
            for (d in DayOfWeek.entries) {
                Text(
                    HabitRules.shortDay(d), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center, modifier = Modifier.weight(1f),
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        for (r in 0 until rows) {
            Row(Modifier.fillMaxWidth()) {
                for (c in 0 until 7) {
                    val n = r * 7 + c - lead + 1
                    val day = if (n in 1..ym.lengthOfMonth()) ym.atDay(n) else null
                    val state = day?.let { HabitRules.state(h, it, today) }
                    // Round 39: the whole cell takes the tap, not only the drawn circle.
                    val tap = if (day != null && state != DayState.Future && state != DayState.Before) {
                        Modifier.clip(RoundedCornerShape(14.dp)).clickable(role = Role.Checkbox) {
                            haptic.performHapticFeedback(if (state == DayState.Done) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn)
                            HabitStore.toggle(h.id, day)
                        }
                    } else Modifier
                    Box(Modifier.weight(1f).height(44.dp).then(tap), contentAlignment = Alignment.Center) {
                        if (day != null && state != null) {
                            Box(
                                Modifier.size(36.dp).clip(CircleShape)
                                    .drawBehind {
                                        val rad = size.minDimension / 2
                                        when (state) {
                                            DayState.Done -> drawCircle(ink, rad)
                                            DayState.Open -> drawCircle(accent, rad - 1.dp.toPx(), style = Stroke(2.dp.toPx()))
                                            DayState.Missed -> drawCircle(ink.copy(alpha = 0.26f), rad - 0.75.dp.toPx(), style = Stroke(1.5.dp.toPx()))
                                            else -> {}
                                        }
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    "$n",
                                    style = MaterialTheme.typography.labelMedium.merge(SchoolTokens.Tabular),
                                    color = when (state) {
                                        DayState.Done -> MaterialTheme.colorScheme.surface
                                        DayState.Open -> ink
                                        DayState.Missed -> ink.copy(alpha = 0.7f)
                                        DayState.Rest -> ink.copy(alpha = 0.35f)
                                        DayState.Future, DayState.Before -> ink.copy(alpha = if (day.dayOfWeek in h.days) 0.45f else 0.22f)
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** A past month in one line: its name, a bar of the share done, "18 z 22". */
@Composable
private fun PastMonth(h: Habit, m: java.time.YearMonth, today: LocalDate) {
    val locale = LocalConfiguration.current.locales[0]
    val (d, p) = HabitRules.month(h, m, today)
    val share = if (p == 0) 0f else d.toFloat() / p
    Row(Modifier.fillMaxWidth().heightIn(min = 32.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            m.month.getDisplayName(java.time.format.TextStyle.SHORT_STANDALONE, locale).replaceFirstChar { it.titlecase(locale) } +
                if (m.year != today.year) " " + m.year else "",
            style = MaterialTheme.typography.labelLarge, modifier = Modifier.width(72.dp),
        )
        Box(Modifier.weight(1f).height(4.dp).clip(CircleShape).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f))) {
            Box(Modifier.fillMaxWidth(share.coerceIn(0f, 1f)).fillMaxSize().clip(CircleShape).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)))
        }
        Spacer(Modifier.width(12.dp))
        Text(stringResource(R.string.habits_month_of, d, p), style = MaterialTheme.typography.labelMedium.merge(SchoolTokens.Tabular), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.widthIn(min = 52.dp), textAlign = TextAlign.End)
    }
}

/**
 * The weekend nudge on the lesson block (round 38, user: on the weekend, instead of "Monday: Physik",
 * "one habit that I was not so consistent in"): the weakest open habit with its key, drawn on the
 * wallpaper in the block's own colours. Null when nothing is open today (the caller shows the lesson).
 */
@Composable
internal fun HabitNudge(today: LocalDate, content: Color, dim: Color): Boolean {
    val weak = HabitRules.weakest(habits(), today) ?: return false
    val (d, p) = HabitRules.month(weak, today)
    Spacer(Modifier.height(10.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        HabitKey(weak, today, 44.dp, ink = content, onInk = if (content.luminance() > 0.5f) Color(0xFF16181C) else Color(0xFFF4F4F6))
        Spacer(Modifier.width(14.dp))
        Column {
            Text(weak.name, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold, fontSize = 17.sp), color = content, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(stringResource(R.string.habits_weekend_nudge, d, p), style = MaterialTheme.typography.bodyMedium, color = dim, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
    return true
}

// ----------------------------------------------------------------------------------------- editor

private data class Preset(val name: Int, val icon: String, val days: Set<DayOfWeek>, val goal: Int?)

private val Weekdays = setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY)

private val Presets = listOf(
    Preset(R.string.habit_preset_reading, "book", DayOfWeek.entries.toSet(), R.string.habit_preset_reading_goal),
    Preset(R.string.habit_preset_workout, "fitness", setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY), R.string.habit_preset_workout_goal),
    Preset(R.string.habit_preset_study, "school", Weekdays, R.string.habit_preset_study_goal),
    Preset(R.string.habit_preset_walk, "walk", DayOfWeek.entries.toSet(), R.string.habit_preset_walk_goal),
    Preset(R.string.habit_preset_language, "language", DayOfWeek.entries.toSet(), R.string.habit_preset_language_goal),
    Preset(R.string.habit_preset_sleep, "sleep", DayOfWeek.entries.toSet(), null),
    Preset(R.string.habit_preset_journal, "journal", DayOfWeek.entries.toSet(), R.string.habit_preset_journal_goal),
    Preset(R.string.habit_preset_music, "music", setOf(DayOfWeek.TUESDAY, DayOfWeek.THURSDAY, DayOfWeek.SATURDAY), R.string.habit_preset_music_goal),
)

/** New habit or edit: suggestions, name, icon, days, an optional goal and a number for the year. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun HabitEditorSheet(habit: Habit?, onDismiss: () -> Unit) {
    val context = LocalContext.current
    remember { HabitStore.load(context) }
    var name by remember { mutableStateOf(habit?.name ?: "") }
    var icon by remember { mutableStateOf(habit?.icon ?: HabitIcons.Default) }
    var days by remember { mutableStateOf(habit?.days ?: DayOfWeek.entries.toSet()) }
    var goal by remember { mutableStateOf(habit?.goal ?: "") }
    var target by remember { mutableStateOf(habit?.monthTarget?.toString() ?: "") }
    var confirmDelete by remember { mutableStateOf(false) }
    val presetNames = Presets.map { stringResource(it.name) }
    val presetGoals = Presets.map { p -> p.goal?.let { stringResource(it) } ?: "" }
    val ink = MaterialTheme.colorScheme.onSurface
    androidx.compose.material3.ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 24.dp),
        ) {
            Text(stringResource(if (habit == null) R.string.habits_new else R.string.habits_edit), style = SchoolFonts.serifDisplay(28))
            if (habit == null) {
                Spacer(Modifier.height(14.dp))
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Presets.forEachIndexed { i, p ->
                        Row(
                            Modifier.heightIn(min = 44.dp).pillSurface(CircleShape)
                                .clickable(role = Role.Button) { name = presetNames[i]; icon = p.icon; days = p.days; goal = presetGoals[i] }
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            habitIcon(p.icon)?.let { Icon(painterResource(it), null, modifier = Modifier.size(18.dp)) }
                            Spacer(Modifier.width(8.dp))
                            Text(presetNames[i], style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            androidx.compose.material3.OutlinedTextField(
                name, { name = it.take(60) }, singleLine = true,
                label = { Text(stringResource(R.string.habits_name)) }, modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(16.dp))
            Text(stringResource(R.string.habits_icon), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (k in HabitIcons.keys) {
                    val on = k == icon
                    Box(
                        Modifier.size(44.dp).clip(CircleShape)
                            .background(if (on) ink else Color.Transparent)
                            .border(1.dp, ink.copy(alpha = if (on) 0f else 0.2f), CircleShape)
                            .clickable(role = Role.RadioButton) { icon = k },
                        contentAlignment = Alignment.Center,
                    ) {
                        val res = habitIcon(k)
                        val tint = if (on) MaterialTheme.colorScheme.surface else ink
                        if (res != null) Icon(painterResource(res), k, tint = tint, modifier = Modifier.size(22.dp))
                        else Box(Modifier.size(8.dp).clip(CircleShape).background(tint))
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
            Text(stringResource(R.string.habits_days), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth()) {
                for (d in DayOfWeek.entries) {
                    val on = d in days
                    // Seven equal cells, 48 dp high: the gaps between the circles take taps too (round 39).
                    Box(
                        Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(16.dp))
                            .clickable(role = Role.Checkbox) { days = if (on) days - d else days + d },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            Modifier.size(40.dp).clip(CircleShape)
                                .background(if (on) ink else Color.Transparent)
                                .border(1.dp, ink.copy(alpha = if (on) 0f else 0.2f), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(HabitRules.shortDay(d), style = MaterialTheme.typography.labelMedium, color = if (on) MaterialTheme.colorScheme.surface else ink)
                        }
                    }
                }
            }
            Row(Modifier.padding(top = 4.dp)) {
                androidx.compose.material3.TextButton(onClick = { days = DayOfWeek.entries.toSet() }) { Text(stringResource(R.string.habits_every_day)) }
                androidx.compose.material3.TextButton(onClick = { days = Weekdays }) { Text(stringResource(R.string.habits_weekdays)) }
            }
            Spacer(Modifier.height(8.dp))
            androidx.compose.material3.OutlinedTextField(
                goal, { goal = it.take(40) }, singleLine = true,
                label = { Text(stringResource(R.string.habits_goal)) }, modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(10.dp))
            androidx.compose.material3.OutlinedTextField(
                target, { v -> target = v.filter { it.isDigit() }.take(2) }, singleLine = true,
                label = { Text(stringResource(R.string.habits_month_count)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(20.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.material3.Button(
                    onClick = {
                        val t = target.toIntOrNull()?.takeIf { it > 0 }
                        if (habit == null) HabitStore.add(name, icon, days, goal, t)
                        else HabitStore.update(habit.copy(name = name.trim(), icon = icon, days = days, goal = goal.trim(), monthTarget = t))
                        onDismiss()
                    },
                    enabled = name.isNotBlank() && days.isNotEmpty(),
                ) { Text(stringResource(R.string.habits_save)) }
                Spacer(Modifier.weight(1f))
                if (habit != null) {
                    androidx.compose.material3.TextButton(onClick = {
                        if (confirmDelete) { HabitStore.delete(habit.id); onDismiss() } else confirmDelete = true
                    }) { Text(stringResource(if (confirmDelete) R.string.habits_delete_confirm else R.string.habits_delete)) }
                }
            }
        }
    }
}
