package de.mm20.launcher2.ui.launcher.widgets.school.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import de.mm20.launcher2.schoolbrief.BriefLogic
import de.mm20.launcher2.schoolbrief.BriefStatus
import de.mm20.launcher2.schoolbrief.Feed
import de.mm20.launcher2.schoolbrief.Recording
import de.mm20.launcher2.schoolbrief.SchoolTask
import de.mm20.launcher2.schoolbrief.TaskRow
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.launcher.helper.claimLongPress
import de.mm20.launcher2.ui.launcher.widgets.clock.parts.DateWeatherPartProvider
import de.mm20.launcher2.ui.launcher.widgets.school.pages.CloseRules
import de.mm20.launcher2.ui.launcher.widgets.school.pages.focusText
import de.mm20.launcher2.ui.launcher.widgets.school.BriefStatusContent
import de.mm20.launcher2.ui.launcher.widgets.school.DayBarMode
import de.mm20.launcher2.ui.launcher.widgets.school.FolderAppsSheet
import de.mm20.launcher2.ui.launcher.widgets.school.FolderEditor
import de.mm20.launcher2.ui.launcher.widgets.school.FoldersVM
import de.mm20.launcher2.ui.launcher.widgets.school.Links
import de.mm20.launcher2.ui.launcher.widgets.school.MiniGrid
import de.mm20.launcher2.ui.launcher.widgets.school.RegisterSubjects
import de.mm20.launcher2.ui.launcher.widgets.school.SchoolBriefVM
import de.mm20.launcher2.ui.launcher.widgets.school.SchoolFonts
import de.mm20.launcher2.ui.launcher.widgets.school.SchoolTokens
import de.mm20.launcher2.ui.launcher.widgets.school.context.ContextCard
import de.mm20.launcher2.ui.launcher.widgets.school.context.ContextSettings
import de.mm20.launcher2.ui.launcher.widgets.school.context.ContextVM
import de.mm20.launcher2.ui.launcher.widgets.school.dueLabel
import de.mm20.launcher2.ui.launcher.widgets.school.habits.Habit
import de.mm20.launcher2.ui.launcher.widgets.school.habits.HabitKey
import de.mm20.launcher2.ui.launcher.widgets.school.habits.HabitRules
import de.mm20.launcher2.ui.launcher.widgets.school.habits.HabitStore
import de.mm20.launcher2.ui.launcher.widgets.school.habits.HabitSync
import de.mm20.launcher2.ui.launcher.widgets.school.habits.habits
import de.mm20.launcher2.ui.launcher.widgets.school.habits.reducedMotion
import de.mm20.launcher2.ui.launcher.widgets.school.FocusTimer
import de.mm20.launcher2.ui.launcher.widgets.school.habits.DayRules
import de.mm20.launcher2.ui.launcher.widgets.school.habits.DayStore
import de.mm20.launcher2.ui.launcher.widgets.school.habits.MoodDot
import de.mm20.launcher2.ui.launcher.widgets.school.habits.dayLog
import de.mm20.launcher2.ui.launcher.widgets.school.habits.rememberTickBurst
import de.mm20.launcher2.ui.launcher.widgets.school.pages.PageVeil
import kotlinx.coroutines.flow.first
import de.mm20.launcher2.ui.launcher.widgets.school.habits.tickBurst
import de.mm20.launcher2.ui.launcher.widgets.school.pillSurface
import de.mm20.launcher2.ui.launcher.widgets.school.rememberFocusStarter
import de.mm20.launcher2.ui.launcher.widgets.school.schoolAccent
import de.mm20.launcher2.ui.launcher.widgets.school.schoolContentColor
import de.mm20.launcher2.ui.launcher.widgets.school.wallpaperShadow
import androidx.lifecycle.repeatOnLifecycle
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter

/** Length of the session the home button starts (one of the bar's 15, 20, 30). */
private const val StudyMinutes = 20

/**
 * The new home (round 40). It answers one question, "what now?", and keeps the rest one tap away: the
 * moment with its one action, what is due, today's habits, the folders (news: round 43, only in Prehľad). Everything else is
 * behind the handle above the dock. Drawn on the wallpaper, no cards. Fits without scrolling on the phones
 * it is made for; [minHeight] spreads it over the page. Scrolling down shows [HomeMore] (round 46).
 */
@Composable
fun HomeScreen(minHeight: Dp, isFree: () -> Boolean = { true }, onPage: (SchoolPage) -> Unit) {
    val vm: SchoolBriefVM = viewModel(key = "school-brief")
    val ctxVm: ContextVM = viewModel(key = "school-context")
    val context = LocalContext.current
    val feed by vm.feed.collectAsState(null)
    val status by vm.status.collectAsState()
    val now by vm.now.collectAsState(LocalDateTime.now())
    val recording by vm.recording.collectAsState()
    val cards by ctxVm.allCards.collectAsState(emptyList())
    val settings by ctxVm.settings.collectAsState()
    val closed by remember { HomeStore.closedWarnings(context) }.collectAsState()
    val list = habits()
    val sheets = rememberHomeSheets()
    val startFocus = rememberFocusStarter()
    val date = remember { DateWeatherPartProvider() }
    val parts = remember { HomeStore.parts(context) }.collectAsState().value.orEmpty()

    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
        // Back on home: fresh values, and what the other device ticked.
        vm.wake()
        ctxVm.refresh()
        HabitSync.pullSoon(context)
        onPauseOrDispose {}
    }
    // "Aký bol deň?" (round 48, user: "I like the pop-up"): once every evening by itself, then "Zavrieť deň" carries it until it is answered.
    val log = dayLog()
    val asks by DayStore.asks.collectAsState()
    val free by androidx.compose.runtime.rememberUpdatedState {
        isFree() && sheets.open == null && recording == null && PageVeil.value == 0f && FocusTimer.current(context).value == null
    }
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    LaunchedEffect(asks) {
        if (asks) lifecycleOwner.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.RESUMED) {
            val due = { DayRules.popUp(DayStore.log.value, LocalDateTime.now(), DayStore.shownFor())?.takeIf { free() } }
            kotlinx.coroutines.delay(700)
            while (true) {
                if (due() != null) {
                    // Answered on the other device a minute ago: the sync that started on return knows.
                    kotlinx.coroutines.withTimeoutOrNull(3_000) { HabitSync.busy.first { !it } }
                    due()?.let { day -> DayStore.setShown(day); sheets.open = HomeSheet.Feel(day, auto = true) }
                }
                kotlinx.coroutines.delay(20_000)
            }
        }
    }
    // The TV reads steps, data and lunch from Schoolhelp (only if switched on in the settings).
    // Two quiet seconds first: right after a night the old values are still here, until the refresh above arrives.
    val readOn by ctxVm.readOn.collectAsState()
    val bag by remember { de.mm20.launcher2.ui.launcher.widgets.school.BagStore.state(context) }.collectAsState()
    val sport = stringResource(R.string.myday_sport)
    val art = stringResource(R.string.myday_art)
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    LaunchedEffect(cards, readOn, bag, feed) {
        owner.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.RESUMED) {
            kotlinx.coroutines.delay(2_000)
            while (true) {
                if (readOn == LocalDate.now()) TvSnapshot.offer(context, cards, TvSnapshot.bag(feed, LocalDateTime.now(), bag::on, sport, art))
                kotlinx.coroutines.delay(60_000)
            }
        }
    }

    HomeContent(
        minHeight = minHeight, feed = feed, now = now, recording = recording, habits = list,
        warning = HomeRules.warning(cards, now, settings, closed), settings = settings,
        music = cards.firstNotNullOfOrNull { it as? ContextCard.Music },
        dateLine = { date.Component(compactLayout = false) },
        folders = { FoldersRow() },
        brief = HomePart.Brief in parts,
        ask = if (asks) DayRules.ask(log, now) else null,
        status = { BriefStatusContent(status, hasFeed = feed != null, onLogin = { vm.login(context) }, onRetry = { vm.retry() }) },
        actions = HomeActions(
            // The countdown takes the screen; closing it leaves the pill above the dock (round 42).
            onStudy = { title -> startFocus(null, title, StudyMinutes); sheets.open = HomeSheet.Focus(title) },
            onOpenTask = { t -> openTask(t, sheets, context) },
            onDone = { id, done -> vm.markDone(id, done) },
            onDay = { DayRequest.mode.value = DayBarMode.Task; onPage(SchoolPage.Day) },
            onSheet = { sheets.open = it },
            onSchoolhelp = { Links.openSchoolhelp(context) },
            onPause = { vm.pauseRecording(context, it) },
            onStop = { vm.stopRecording(context) },
            onOpenCard = ctxVm::open,
            onTogglePlay = ctxVm::togglePause,
            onCloseWarning = { HomeStore.close(context, it) },
        ),
    )
    val chats by vm.chats.collectAsState()
    HomeMore(
        parts = if (HomeMoreRules.briefOnFirstPage(LocalConfiguration.current.screenWidthDp, minHeight)) parts - HomePart.Brief else parts,
        feed = feed, abi = if (HomePart.Abi in parts) homeAbi() else null,
        chats = if (status == BriefStatus.NeedsLogin) emptyList() else chats,
        health = if (HomePart.Health in parts) homeHealth(cards, now.toLocalDate(), ctxVm::refresh) else null,
        log = log, onDays = { sheets.open = HomeSheet.Days },
        habits = list, habitProblem = HabitSync.lastProblem.collectAsState().value, now = now,
        onChats = { Links.openSchoolhelp(context) }, onHealth = { ctxVm.open(ContextCard.Steps(0, 0)) }, onHabits = { sheets.open = HomeSheet.Habits },
        onBrief = { sheets.open = HomeSheet.Brief }, onAbi = { sheets.open = HomeSheet.Abi }, onEdit = { sheets.open = HomeSheet.Parts },
    )
    HomeSheetHost(sheets)
}

/** A tap on a school task: a test shows what it covers, an appointment its documents, the rest Schoolhelp. */
internal fun openTask(t: SchoolTask, sheets: HomeSheets, context: android.content.Context) = when (t.kind) {
    SchoolTask.Test -> sheets.open = HomeSheet.Test(t.title)
    SchoolTask.Appointment -> sheets.open = HomeSheet.Meeting(t.id)
    else -> Links.openSchoolhelp(context)
}

internal class HomeActions(
    val onStudy: (String) -> Unit = {},
    val onOpenTask: (SchoolTask) -> Unit = {},
    val onDone: (String, Boolean) -> Unit = { _, _ -> },
    val onDay: () -> Unit = {},
    val onSheet: (HomeSheet) -> Unit = {},
    val onSchoolhelp: () -> Unit = {},
    val onPause: (Boolean) -> Unit = {},
    val onStop: () -> Unit = {},
    val onOpenCard: (ContextCard) -> Unit = {},
    val onTogglePlay: () -> Unit = {},
    val onCloseWarning: (String) -> Unit = {},
)

@Composable
internal fun HomeContent(
    minHeight: Dp,
    feed: Feed?,
    now: LocalDateTime,
    recording: Recording?,
    habits: List<Habit>,
    warning: Pair<ContextCard, String>?,
    settings: ContextSettings,
    music: ContextCard.Music?,
    dateLine: @Composable () -> Unit,
    folders: @Composable () -> Unit,
    status: @Composable () -> Unit,
    actions: HomeActions,
    brief: Boolean = false,
    /** The day still waiting for "Aký bol deň?". */
    ask: LocalDate? = null,
) {
    val content = schoolContentColor()
    val wide = LocalConfiguration.current.screenWidthDp >= 600
    val today = now.toLocalDate()
    // Three tasks side by side only where a title fits in a third; the open Fold keeps the list.
    val columns = LocalConfiguration.current.screenWidthDp >= 1000
    val moment = feed?.let { HomeRules.moment(it, now, habits) }
    // The task that is the moment is not listed again below. With less room (button navigation, music, news) two rows.
    // While tonight's question waits the evening starts with it, at 19:00.
    val askTonight = ask != null && ask == now.minusHours(4).toLocalDate()
    val evening = askTonight || now.toLocalTime().let { it >= CloseRules.From || it.hour < 4 }
    val needed = 634.dp + (if (evening || ask != null) 56.dp else 0.dp) + (if (music != null) 49.dp else 0.dp) + (if (warning != null) 64.dp else 0.dp)
    val room = HomeRules.MaxTasks - if (wide || minHeight >= needed) 0 else if (needed - minHeight > 53.dp) 2 else 1
    // Undo for a few seconds after a tick, in the tasks' header: nothing moves twice.
    var undo by remember { mutableStateOf<SchoolTask?>(null) }
    LaunchedEffect(undo) { if (undo != null) { kotlinx.coroutines.delay(6_000); undo = null } }
    val done: (SchoolTask) -> Unit = { t -> undo = t; actions.onDone(t.id, true) }
    CompositionLocalProvider(LocalContentColor provides content) {
        Column(
            Modifier.fillMaxWidth().heightIn(min = minHeight).padding(horizontal = if (wide) 32.dp else 16.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                // The date part brings its own 8dp inset: pull it back to the page's edge.
                Box(Modifier.fillMaxWidth().height(58.dp).offset(x = (-8).dp), contentAlignment = Alignment.CenterStart) { dateLine() }
                News(warning, settings, now, actions)
                Spacer(Modifier.height(if (wide) 24.dp else 18.dp))
                // The day in a few sentences, where a tablet has room for it: beside the moment, upright below it.
                val overview: @Composable () -> Unit = {
                    if (brief && feed != null && HomeMoreRules.briefOnFirstPage(LocalConfiguration.current.screenWidthDp, minHeight)) DayOverview(feed, content) { actions.onSheet(HomeSheet.Brief) }
                }
                Row(Modifier.fillMaxWidth()) {
                    Column(Modifier.weight(1f)) {
                        if (feed != null && moment != null) {
                            RegisterSubjects(feed)
                            Moment(moment, recording, today, wide, content, actions, done)
                        }
                        // In the evening the way to close the day is always here, whatever the moment is about (round 47), and the
                        // question is part of it (round 48, user: "put into one"). Not when it is the moment's own button.
                        if (evening && (moment !is HomeMoment.Tomorrow || recording != null)) {
                            Spacer(Modifier.height(8.dp))
                            QuietRow(R.drawable.bed_24px, stringResource(R.string.close_title), content, dots = askTonight) { actions.onSheet(HomeSheet.CloseDay) }
                        } else if (ask != null && !askTonight) {
                            Spacer(Modifier.height(8.dp))
                            QuietRow(R.drawable.mood_24px, stringResource(R.string.feel_title_yesterday), content, dots = true) { actions.onSheet(HomeSheet.Feel(ask)) }
                        }
                        status()
                        if (!columns) { Spacer(Modifier.height(if (brief) 32.dp else 0.dp)); overview() }
                    }
                    if (columns && brief) { Spacer(Modifier.width(48.dp)); Column(Modifier.weight(1f)) { overview() } }
                }
            }
            Column(Modifier.padding(top = 12.dp)) {
                if (feed != null) {
                    Tasks(feed, today, (moment as? HomeMoment.Study)?.row?.task?.id, room, undo, { undo = null }, columns, content, actions, done)
                    Hairline(content)
                }
                if (wide) {
                    Row(Modifier.fillMaxWidth().padding(top = 14.dp), verticalAlignment = Alignment.Top) {
                        Box(Modifier.weight(1f)) { HabitRow(habits, today, content, actions) }
                        Spacer(Modifier.width(32.dp))
                        Box(Modifier.weight(1f)) { folders() }
                    }
                    Spacer(Modifier.height(8.dp))
                    music?.let { MusicRow(it, content, actions) }
                } else {
                    Box(Modifier.padding(top = 12.dp, bottom = 4.dp)) { HabitRow(habits, today, content, actions) }
                    music?.let { Hairline(content); MusicRow(it, content, actions) }
                    Spacer(Modifier.height(8.dp))
                    folders()
                }
            }
        }
    }
}

@Composable
internal fun Hairline(content: Color) =
    Box(Modifier.fillMaxWidth().height(1.dp).background(content.copy(alpha = 0.18f)))

@Composable
internal fun line(size: Int, content: Color, weight: FontWeight = FontWeight.Normal): TextStyle =
    MaterialTheme.typography.bodyLarge.merge(SchoolTokens.Tabular).copy(fontSize = size.sp, fontWeight = weight, shadow = wallpaperShadow(content))

// --------------------------------------------------------------------------------------- what is new

/**
 * Under the date, only while there is something: messages, data, lunch, a birthday, steps in the evening
 * (round 46, user: the line with the parts of the day said nothing the clock does not; "the dynamic widget is
 * quite good"). Until then it took the date's place. It opens and closes its own room.
 */
@Composable
private fun News(warning: Pair<ContextCard, String>?, settings: ContextSettings, now: LocalDateTime, actions: HomeActions) {
    val calm = reducedMotion()
    AnimatedContent(
        warning,
        contentKey = { it?.second },
        transitionSpec = {
            val t = if (calm) 0 else 220
            (fadeIn(tween(t, delayMillis = t / 3)) togetherWith fadeOut(tween(t / 2))).using(
                androidx.compose.animation.SizeTransform(clip = false) { _, _ -> tween(if (calm) 0 else 320, easing = SchoolTokens.EnterEasing) }
            )
        },
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.TopStart,
        label = "news",
    ) { w ->
        if (w == null) Spacer(Modifier.fillMaxWidth())
        else Box(Modifier.fillMaxWidth().padding(top = 8.dp)) {
            WarningPill(w.first, settings, now, onOpen = { actions.onOpenCard(w.first) }, onClose = { actions.onCloseWarning(w.second) })
        }
    }
}

@Composable
private fun WarningPill(c: ContextCard, s: ContextSettings, now: LocalDateTime, onOpen: () -> Unit, onClose: () -> Unit) {
    val (icon, title, sub) = warningText(c, s)
    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
        Row(
            Modifier.widthIn(max = 420.dp).fillMaxWidth().height(56.dp).pillSurface(CircleShape)
                .clickable(enabled = c !is ContextCard.Instagram, role = Role.Button, onClick = onOpen)
                .padding(start = 18.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(painterResource(icon), null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge.merge(SchoolTokens.Tabular).copy(fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 20.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(sub, style = MaterialTheme.typography.bodyMedium.merge(SchoolTokens.Tabular).copy(fontSize = 13.sp, lineHeight = 17.sp), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            val close = stringResource(R.string.close)
            Box(
                Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClose).semantics { contentDescription = close },
                contentAlignment = Alignment.Center,
            ) { Icon(painterResource(R.drawable.close_24px), null, modifier = Modifier.size(20.dp)) }
        }
    }
}

@Composable
private fun warningText(c: ContextCard, s: ContextSettings): Triple<Int, String, String> {
    val locale = LocalConfiguration.current.locales[0]
    val nf = java.text.NumberFormat.getIntegerInstance(locale)
    return when (c) {
        is ContextCard.MobileData -> Triple(
            R.drawable.data_usage_24px, stringResource(R.string.warn_data, (c.usedBytes * 100 / c.planBytes.coerceAtLeast(1)).toInt()),
            stringResource(R.string.warn_data_sub, c.renews?.format(DateTimeFormatter.ofPattern("d.\u00A0MMMM", locale)).orEmpty()),
        )
        is ContextCard.Instagram -> Triple(R.drawable.timer_24px, stringResource(R.string.warn_instagram, c.minutes.toInt()), stringResource(R.string.warn_instagram_sub, s.instagramLimit.toInt()))
        is ContextCard.Lunch -> Triple(R.drawable.restaurant_24px, stringResource(R.string.context_lunch, c.text), stringResource(R.string.warn_today))
        is ContextCard.Birthday -> Triple(R.drawable.cake_24px, c.name, stringResource(R.string.warn_birthday))
        is ContextCard.NameDay -> Triple(R.drawable.celebration_24px, c.contactName ?: c.names.joinToString(", "), stringResource(R.string.warn_nameday))
        is ContextCard.Chats -> Triple(R.drawable.chat_24px, androidx.compose.ui.res.pluralStringResource(R.plurals.more_new_messages, c.unread, c.unread), stringResource(R.string.fn_schoolhelp))
        is ContextCard.Steps -> Triple(R.drawable.directions_walk_24px, stringResource(R.string.warn_steps, nf.format(c.goal - c.steps)), stringResource(R.string.warn_steps_sub, nf.format(c.steps), nf.format(c.goal)))
        is ContextCard.TestSoon -> Triple(R.drawable.history_edu_24px, c.title, c.subject)
        is ContextCard.Music -> Triple(R.drawable.music_note_24px, c.title, c.artist.orEmpty())
    }
}

// ----------------------------------------------------------------------------------------- moment

/** One small line, one large, at most one button. */
@Composable
private fun Moment(m: HomeMoment, recording: Recording?, today: LocalDate, wide: Boolean, content: Color, actions: HomeActions, onDone: (SchoolTask) -> Unit) {
    val small: String
    val title: String
    var number = false
    var open: (() -> Unit)? = actions.onSchoolhelp
    var action: Pair<String, () -> Unit>? = null
    var second: Pair<String, () -> Unit>? = null
    when (m) {
        is HomeMoment.InLesson -> {
            small = listOfNotNull(
                stringResource(R.string.moment_lesson_until, m.lesson.subject, m.lesson.end),
                m.next?.let { stringResource(R.string.moment_then, it.subject) },
            ).joinToString(", ")
            title = stringResource(R.string.day_minutes, m.minutesLeft)
            number = true
        }
        is HomeMoment.NextLesson -> { small = stringResource(R.string.moment_next_at, m.lesson.start); title = m.lesson.subject }
        is HomeMoment.Study -> {
            val t = m.row.task
            small = taskWhy(m.row, today)
            title = HomeRules.shortTitle(t)
            open = { actions.onOpenTask(t) }
            val work = focusText(t)
            action = stringResource(R.string.moment_start, StudyMinutes) to { actions.onStudy(work) }
            if (t.kind != SchoolTask.Test) second = stringResource(R.string.moment_done) to { onDone(t) }
        }
        is HomeMoment.OpenHabit -> {
            val (d, p) = HabitRules.month(m.habit, today)
            small = stringResource(R.string.moment_habit, d, p)
            title = m.habit.name
            open = { actions.onSheet(HomeSheet.Habits) }
            action = stringResource(R.string.moment_habit_done) to { HabitStore.toggle(m.habit.id, today) }
        }
        is HomeMoment.Tomorrow -> {
            small = stringResource(R.string.moment_tomorrow_at, m.first.start); title = m.first.subject
            action = stringResource(R.string.close_title) to { actions.onSheet(HomeSheet.CloseDay) }
            second = stringResource(R.string.moment_plan) to actions.onDay
        }
        HomeMoment.Free -> {
            small = stringResource(R.string.moment_free_sub); title = stringResource(R.string.moment_free)
            open = { actions.onSheet(HomeSheet.Now) }
        }
    }
    // A running recording is the moment, whatever the lesson: its pause is the button.
    if (recording != null) {
        action = stringResource(if (recording.paused) R.string.recording_resume_long else R.string.recording_pause_long) to { actions.onPause(!recording.paused) }
        second = stringResource(R.string.recording_stop) to actions.onStop
    }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(SchoolTokens.ItemRadius))
            .then(open?.let { Modifier.clickable(role = Role.Button, onClick = it) } ?: Modifier)
    ) {
        Text(small, style = line(17, content), color = content.copy(alpha = 0.86f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(2.dp))
        // Long titles get smaller instead of cut off.
        val size = when {
            title.length <= 14 -> 46
            title.length <= 30 -> 34
            else -> 27
        } + if (wide) 12 else 0
        Text(
            title,
            style = (if (number) SchoolFonts.display(52 + if (wide) 12 else 0) else SchoolFonts.serifDisplay(size)).copy(shadow = wallpaperShadow(content)),
            maxLines = if (size >= 46 && title.length <= 14) 1 else 2, overflow = TextOverflow.Ellipsis,
        )
    }
    if (action != null) {
        Spacer(Modifier.height(14.dp))
        // With a large font the second one goes on its own line instead of off the screen.
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
            InkPill(action.first, content, action.second)
            second?.let { (label, onClick) ->
                Box(
                    Modifier.heightIn(min = 48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center,
                ) { Text(label, style = line(16, content, FontWeight.Medium), maxLines = 1, softWrap = false) }
            }
        }
    }
}

/** What the big title is: "Úloha, Physik, zajtra". A title alone does not say what to do or why it is there. */
@Composable
internal fun taskWhy(row: TaskRow, today: LocalDate, time: String? = null): String {
    val due = if (row.overdue) stringResource(R.string.task_overdue) else dueLabel(row.due, today, time)
    val kind = when (row.task.kind) {
        SchoolTask.Test -> R.string.moment_test
        SchoolTask.Project -> R.string.moment_project
        SchoolTask.Homework -> R.string.moment_homework
        else -> null
    }?.let { stringResource(it) }
    // A test's title already names its subject.
    val subject = row.task.subject.takeIf { row.task.kind != SchoolTask.Test }
    return listOfNotNull(kind, subject, due).filter { it.isNotBlank() }.joinToString(", ").replaceFirstChar { it.titlecase() }
}

/** The page's one filled button. */
@Composable
internal fun InkPill(label: String, content: Color, onClick: () -> Unit) {
    val onInk = if (content.luminance() > 0.5f) Color(0xFF16181C) else Color(0xFFF4F4F6)
    Box(
        Modifier.heightIn(min = 50.dp).clip(CircleShape).background(content).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 22.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, style = MaterialTheme.typography.titleMedium.merge(SchoolTokens.Tabular).copy(fontWeight = FontWeight.SemiBold, fontSize = 17.sp), color = onInk, maxLines = 1) }
}

// ------------------------------------------------------------------------------------------ tasks

@Composable
private fun Tasks(
    feed: Feed, today: LocalDate, skip: String?, room: Int, undo: SchoolTask?, onUndone: () -> Unit, wide: Boolean, content: Color,
    actions: HomeActions, done: (SchoolTask) -> Unit,
) {
    val all = remember(feed, today, skip) { BriefLogic.visibleTasks(feed.tasks, today).filter { it.task.id != skip } }
    val shown = all.take(room)
    val more = all.size - shown.size
    val stale = BriefLogic.isStale(feed, OffsetDateTime.now()) && !androidx.compose.ui.platform.LocalInspectionMode.current
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        val u = undo
        Text(
            if (u != null) stringResource(R.string.task_done_label)
            else listOfNotNull(stringResource(R.string.widget_name_school_tasks), stringResource(R.string.school_stale).takeIf { stale }).joinToString(" · "),
            style = line(14, content, FontWeight.SemiBold), color = content.copy(alpha = 0.78f), modifier = Modifier.weight(1f), maxLines = 1,
        )
        if (u != null) QuietText(stringResource(R.string.task_undo), content) { actions.onDone(u.id, false); onUndone() }
        else if (more > 0) QuietText(stringResource(R.string.home_more, more), content, actions.onSchoolhelp)
        val add = stringResource(R.string.add_title)
        Box(
            Modifier.offset(x = 12.dp).size(48.dp).clip(CircleShape).clickable(role = Role.Button) { actions.onSheet(HomeSheet.Add) }.semantics { contentDescription = add },
            contentAlignment = Alignment.Center,
        ) { Icon(painterResource(R.drawable.add_24px), null, tint = content) }
    }
    if (shown.isEmpty()) {
        Text(stringResource(if (skip == null) R.string.tasks_empty else R.string.home_nothing_more), style = line(16, content), color = content.copy(alpha = 0.86f), modifier = Modifier.padding(bottom = 14.dp))
        return
    }
    if (wide) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            for (r in shown) Column(Modifier.weight(1f)) {
                Hairline(content)
                TaskLine(r, today, stacked = true, content, { done(r.task) }) { actions.onOpenTask(r.task) }
            }
            repeat(room - shown.size) { Spacer(Modifier.weight(1f)) }
        }
    } else for (r in shown) {
        Hairline(content)
        TaskLine(r, today, stacked = false, content, { done(r.task) }) { actions.onOpenTask(r.task) }
    }
}

@Composable
internal fun QuietText(label: String, content: Color, onClick: () -> Unit) {
    Box(
        Modifier.heightIn(min = 48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, style = line(14, content, FontWeight.Medium), color = content.copy(alpha = 0.86f)) }
}

/** A circle to tick (homework, projects) or the kind's icon (tests, dates), the title, the day. */
@Composable
private fun TaskLine(row: TaskRow, today: LocalDate, stacked: Boolean, content: Color, onDone: () -> Unit, onOpen: () -> Unit) {
    val t = row.task
    val checkable = t.kind == SchoolTask.Homework || t.kind == SchoolTask.Project
    val burst = rememberTickBurst()
    val accent = schoolAccent(content)
    val due = if (row.overdue) stringResource(R.string.task_overdue) else dueLabel(row.due, today, t.time)
    val height = if (stacked) 64.dp else 48.dp
    Row(Modifier.fillMaxWidth().heightIn(min = height), verticalAlignment = Alignment.CenterVertically) {
        val doneLabel = stringResource(R.string.task_done)
        Box(
            Modifier.offset(x = (-9).dp).width(44.dp).height(48.dp).tickBurst(burst.progress, content, accent).clip(CircleShape)
                .then(if (checkable) Modifier.clickable(role = Role.Checkbox) { burst.play(); onDone() }.semantics { contentDescription = "$doneLabel: ${t.title}" } else Modifier),
            contentAlignment = Alignment.Center,
        ) {
            if (checkable) Box(Modifier.size(26.dp).border(2.dp, content.copy(alpha = 0.9f), CircleShape))
            else Icon(painterResource(if (t.kind == SchoolTask.Test) R.drawable.history_edu_24px else R.drawable.event_24px), null, tint = content.copy(alpha = 0.9f), modifier = Modifier.size(24.dp))
        }
        val open = Modifier.weight(1f).heightIn(min = height).clip(RoundedCornerShape(SchoolTokens.ItemRadius)).clickable(role = Role.Button, onClick = onOpen)
        if (stacked) Column(open, verticalArrangement = Arrangement.Center) {
            Text(t.title, style = line(17, content, FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(due, style = line(14, content), color = content.copy(alpha = 0.78f), maxLines = 1)
        } else Row(open, verticalAlignment = Alignment.CenterVertically) {
            Text(t.title, style = line(16, content), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(12.dp))
            Text(due, style = line(14, content), color = content.copy(alpha = 0.78f), maxLines = 1)
        }
    }
}

// ----------------------------------------------------------------------------------------- habits

/** Today's habits on the folders' grid of four: tick the circle, tap the name for the full view. */
@Composable
private fun HabitRow(all: List<Habit>, today: LocalDate, content: Color, actions: HomeActions) {
    val todays = HabitRules.forDay(all, today)
    val onInk = if (content.luminance() > 0.5f) Color(0xFF16181C) else Color(0xFFF4F4F6)
    if (todays.isEmpty()) {
        QuietRow(R.drawable.task_alt_24px, stringResource(if (all.isEmpty()) R.string.habits_add else R.string.habits_rest_day), content) {
            actions.onSheet(if (all.isEmpty()) HomeSheet.NewHabit else HomeSheet.Habits)
        }
        return
    }
    val shown = if (todays.size > 4) todays.take(3) else todays
    Row(Modifier.fillMaxWidth()) {
        for (h in shown) Cell(h.name, content, { actions.onSheet(HomeSheet.Habits) }) { HabitKey(h, today, 46.dp, ink = content, onInk = onInk) }
        if (todays.size > 4) {
            val rest = todays.drop(3)
            Cell(stringResource(R.string.home_habits_rest, rest.count { today in it.done }, rest.size), content, { actions.onSheet(HomeSheet.Habits) }) {
                Box(
                    Modifier.size(46.dp).clip(CircleShape).background(content.copy(alpha = 0.14f)).clickable(role = Role.Button) { actions.onSheet(HomeSheet.Habits) },
                    contentAlignment = Alignment.Center,
                ) { Text("+${rest.size}", style = line(16, content, FontWeight.SemiBold)) }
            }
        }
        repeat(4 - minOf(4, todays.size)) { Spacer(Modifier.weight(1f)) }
    }
}

@Composable
private fun RowScope.Cell(label: String, content: Color, onLabel: () -> Unit, key: @Composable () -> Unit) {
    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
        key()
        Text(
            label, style = line(13, content), color = content.copy(alpha = 0.9f), maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
            modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button, onClick = onLabel).padding(horizontal = 4.dp, vertical = 6.dp),
        )
    }
}

// --------------------------------------------------------------------------------- music

@Composable
internal fun QuietRow(icon: Int, text: String, content: Color, dots: Boolean = false, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(SchoolTokens.ItemRadius)).clickable(role = Role.Button, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(icon), null, tint = content.copy(alpha = 0.86f), modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(14.dp))
        Text(text, style = line(16, content), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = if (dots) Modifier else Modifier.weight(1f))
        // The five levels: how the day felt is still to be said.
        if (dots) {
            Spacer(Modifier.width(18.dp))
            val m = homeMoodInk(content)
            for (n in 1..5) Box(Modifier.width(22.dp), contentAlignment = Alignment.Center) { MoodDot(n, 16.dp, m) }
        }
    }
}

/** The days' dots in the wallpaper's colours. */
@Composable
internal fun homeMoodInk(content: Color) = de.mm20.launcher2.ui.launcher.widgets.school.habits.moodInk(content, schoolAccent(content), if (content.luminance() > 0.5f) Color(0xFF15181E) else Color(0xFFE6E8EE))

@Composable
private fun MusicRow(m: ContextCard.Music, content: Color, actions: HomeActions) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) {
            QuietRow(R.drawable.music_note_24px, listOfNotNull(m.title, m.artist?.takeIf { it.isNotBlank() }).joinToString(" · "), content) { actions.onOpenCard(m) }
        }
        val label = stringResource(if (m.playing) R.string.home_pause else R.string.home_play)
        Box(
            Modifier.offset(x = 12.dp).size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = actions.onTogglePlay).semantics { contentDescription = label },
            contentAlignment = Alignment.Center,
        ) { Icon(painterResource(if (m.playing) R.drawable.pause_24px_filled else R.drawable.play_arrow_24px), null, tint = content) }
    }
}

// ---------------------------------------------------------------------------------------- folders

/** The first four app folders; an empty place offers a new one. Hold a folder to edit it. */
@Composable
internal fun FoldersRow() {
    val vm: FoldersVM = viewModel(key = "school-folders")
    val folders by vm.folders.collectAsState(null)
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    var creating by rememberSaveable { mutableStateOf(false) }
    val list = folders ?: return
    val content = LocalContentColor.current
    Row(Modifier.fillMaxWidth()) {
        for (f in list.take(4)) {
            val items by remember(f) { vm.items(f) }.collectAsState(emptyList())
            FolderCell(f, content, onClick = { open = f }, onLong = { editing = f }) { MiniGrid(items.take(4), vm.icons) }
        }
        if (list.size < 4) {
            FolderCell(stringResource(R.string.folders_new), content, onClick = { creating = true }, onLong = null) {
                Icon(painterResource(R.drawable.add_24px), null, tint = content.copy(alpha = 0.86f))
            }
            repeat(3 - list.size) { Spacer(Modifier.weight(1f)) }
        }
    }
    open?.let { tag -> FolderAppsSheet(tag, vm, onEdit = { editing = tag; open = null }, onDismiss = { open = null }) }
    if (creating || editing != null) FolderEditor(editing, vm, onDismiss = { creating = false; editing = null })
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun RowScope.FolderCell(label: String, content: Color, onClick: () -> Unit, onLong: (() -> Unit)?, inside: @Composable () -> Unit) {
    Column(
        Modifier.weight(1f).then(if (onLong != null) Modifier.claimLongPress() else Modifier)
            .clip(RoundedCornerShape(SchoolTokens.ItemRadius)).combinedClickable(role = Role.Button, onLongClick = onLong, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(60.dp).clip(RoundedCornerShape(20.dp)).background(content.copy(alpha = 0.14f)).border(1.dp, content.copy(alpha = 0.16f), RoundedCornerShape(20.dp)),
            contentAlignment = Alignment.Center,
        ) { inside() }
        Text(
            label, style = line(13, content), color = content.copy(alpha = 0.9f), maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
        )
    }
}

// ----------------------------------------------------------------------------------------- handle

/**
 * Above the dock: says in words what is behind it and does what swiping up does (round 40, user: the
 * "Všetko" button was cramped and unclear).
 */
@Composable
internal fun AppsHandle(onClick: () -> Unit) {
    val content = schoolContentColor()
    Row(
        Modifier.heightIn(min = 48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick).padding(start = 14.dp, end = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(R.drawable.keyboard_arrow_up_24px), null, tint = content.copy(alpha = 0.86f), modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(6.dp))
        Text(stringResource(R.string.home_handle), style = line(15, content, FontWeight.Medium), color = content.copy(alpha = 0.9f))
    }
}
