package de.mm20.launcher2.ui.launcher.widgets.school.pages

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.provider.AlarmClock
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import de.mm20.launcher2.schoolbrief.TaskRow
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.launcher.widgets.school.BagStore
import de.mm20.launcher2.ui.launcher.widgets.school.SchoolBriefVM
import de.mm20.launcher2.ui.launcher.widgets.school.SchoolFonts
import de.mm20.launcher2.ui.launcher.widgets.school.SchoolTokens
import de.mm20.launcher2.ui.launcher.widgets.school.bringList
import de.mm20.launcher2.ui.launcher.widgets.school.habits.DayEntry
import de.mm20.launcher2.ui.launcher.widgets.school.habits.DayRules
import de.mm20.launcher2.ui.launcher.widgets.school.habits.DayStore
import de.mm20.launcher2.ui.launcher.widgets.school.habits.FeelDetails
import de.mm20.launcher2.ui.launcher.widgets.school.habits.FeelLevels
import de.mm20.launcher2.ui.launcher.widgets.school.habits.HabitKey
import de.mm20.launcher2.ui.launcher.widgets.school.habits.HabitRules
import de.mm20.launcher2.ui.launcher.widgets.school.habits.dayLog
import de.mm20.launcher2.ui.launcher.widgets.school.habits.feelLine
import de.mm20.launcher2.ui.launcher.widgets.school.habits.habits
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** "Zavrieť deň" (round 42): how the day felt (round 48), what is still open tonight, and where tomorrow starts. */
@Composable
internal fun ClosePage(onClose: () -> Unit) {
    val vm: SchoolBriefVM = viewModel(key = "school-brief")
    val context = LocalContext.current
    val feed by vm.feed.collectAsState(null)
    val now by vm.now.collectAsState(LocalDateTime.now())
    val all = habits()
    // Read again after coming back from the clock app.
    var alarm by remember { mutableStateOf(nextAlarm(context)) }
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
        alarm = nextAlarm(context)
        onPauseOrDispose {}
    }
    val list = remember(feed, all, now, alarm) { CloseRules.list(feed, all, now, alarm) }
    // Ticked here: they stay on the page, so a wrong tap can be taken back.
    var ticked by remember { mutableStateOf(emptyList<TaskRow>()) }
    val school = list.day.plusDays(1)
    val entry = DayRules.entry(dayLog(), list.day)
    val asks by DayStore.asks.collectAsState()
    val packed = BagStore.state(context).collectAsState().value.on(school)
    CloseContent(
        list, now, packed, ticked, entry, asks,
        onFeel = { DayStore.change(list.day, it) },
        onPack = { BagStore.save(context, school, it) },
        onWork = { r, done ->
            ticked = if (done) ticked + r else ticked.filter { it.task.id != r.task.id }
            vm.markDone(r.task.id, done)
        },
        onAlarm = { runCatching { context.startActivity(Intent(AlarmClock.ACTION_SHOW_ALARMS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } },
        onClose = onClose,
    )
}

private fun nextAlarm(context: Context): LocalDateTime? = runCatching {
    context.getSystemService(AlarmManager::class.java).nextAlarmClock?.triggerTime?.let { Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDateTime() }
}.getOrNull()

@Composable
internal fun CloseContent(
    list: CloseList, now: LocalDateTime, packed: Set<String>, ticked: List<TaskRow>, entry: DayEntry? = null, asks: Boolean = true,
    onFeel: ((DayEntry) -> DayEntry) -> Unit = {}, onPack: (Set<String>) -> Unit = {}, onWork: (TaskRow, Boolean) -> Unit = { _, _ -> }, onAlarm: () -> Unit = {}, onClose: () -> Unit = {},
) {
    val locale = LocalConfiguration.current.locales[0]
    val subjects = list.bag.map { it.subject }
    val isPacked = subjects.isNotEmpty() && packed.containsAll(subjects)
    val tickedIds = ticked.map { it.task.id }.toSet()
    val work = list.work.filter { it.task.id !in tickedIds }
    // The question counts like the rest, unless the evening question is switched off.
    val open = list.copy(work = work).open(isPacked) + if (asks && entry == null) 1 else 0
    PageFrame(
        small = now.format(DateTimeFormatter.ofPattern("EEEE H:mm", locale)),
        title = if (open > 0) pluralStringResource(R.plurals.day_things_left, open, open) else stringResource(R.string.close_done),
        onClose = onClose,
        bottom = list.first?.let { first ->
            {
                PageLine()
                Row(Modifier.fillMaxWidth().padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Quiet(stringResource(R.string.close_tomorrow))
                        Text(first.subject, style = SchoolFonts.serifDisplay(titleSize(first.subject, 28, beside = 150)), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    Spacer(Modifier.width(16.dp))
                    Text(first.start, style = SchoolFonts.display(44).merge(SchoolTokens.Tabular), maxLines = 1, softWrap = false)
                }
            }
        },
    ) {
        Spacer(Modifier.height(24.dp))
        Quiet(stringResource(R.string.feel_title), Modifier.padding(bottom = 8.dp))
        // Reasons and the note open with the answer given here; later the line below opens them.
        var more by remember { mutableStateOf(false) }
        FeelLevels(entry) { f -> more = true; onFeel(f) }
        if (entry != null) {
            if (more) FeelDetails(list.day, entry, onFeel)
            else Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(SchoolTokens.ItemRadius)).clickable(role = Role.Button) { more = true },
                verticalAlignment = Alignment.CenterVertically,
            ) { Quiet(feelLine(entry).ifEmpty { stringResource(R.string.feel_add) }) }
        }
        Spacer(Modifier.height(20.dp))
        for (h in list.habits) {
            val streak = HabitRules.streak(h, list.day)
            CloseRow(
                h.name,
                listOfNotNull(
                    h.goal.takeIf { it.isNotBlank() },
                    if (streak > 0) pluralStringResource(R.plurals.habits_streak_short, streak, streak) + " " + stringResource(R.string.habits_in_a_row) else null,
                ).joinToString(", "),
                done = list.day in h.done,
            ) { HabitKey(h, list.day, 48.dp) }
        }
        for (r in ticked + work) {
            val done = r.task.id in tickedIds
            CloseRow(r.task.title, r.task.subject, done = done) { TickCircle(R.drawable.edit_note_24px, r.task.title, done) { onWork(r, !done) } }
        }
        if (subjects.isNotEmpty()) {
            var spread by remember { mutableStateOf(false) }
            Column(Modifier.animateContentSize()) {
                CloseRow(
                    stringResource(R.string.close_bag),
                    if (spread) bringList(list.bag).orEmpty() else (subjects + listOfNotNull(bringList(list.bag))).joinToString(", "),
                    done = isPacked, onClick = { spread = !spread },
                ) { TickCircle(R.drawable.school_24px, stringResource(R.string.close_bag), isPacked) { onPack(if (isPacked) emptySet() else subjects.toSet()) } }
                if (spread) for (s in subjects) {
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(SchoolTokens.ItemRadius))
                            .clickable(role = Role.Checkbox) { onPack(if (s in packed) packed - s else packed + s) }.padding(start = 64.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(s, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        Checkbox(s in packed, onCheckedChange = null)
                        Spacer(Modifier.width(12.dp))
                    }
                }
            }
        }
        when (val a = list.alarm) {
            is CloseList.Alarm.Set -> CloseRow(
                stringResource(R.string.close_alarm, a.at.toString().take(5)),
                a.sleepUntil?.let { stringResource(R.string.close_sleep, it.toString().take(5)) } ?: stringResource(R.string.close_sleep_now, a.minutes / 60, a.minutes % 60),
                done = false, onClick = onAlarm,
            ) { TickCircle(R.drawable.alarm_24px, null, false, null) }
            CloseList.Alarm.Missing -> CloseRow(stringResource(R.string.close_no_alarm), stringResource(R.string.close_set_alarm), done = false, onClick = onAlarm) {
                TickCircle(R.drawable.alarm_24px, null, false, null)
            }
            CloseList.Alarm.NotNeeded -> {}
        }
        if (list.first == null) Quiet(stringResource(R.string.myday_no_school), Modifier.padding(top = 20.dp))
    }
}

@Composable
private fun CloseRow(title: String, sub: String, done: Boolean, onClick: (() -> Unit)? = null, key: @Composable () -> Unit) {
    PageLine()
    Row(Modifier.fillMaxWidth().heightIn(min = 80.dp), verticalAlignment = Alignment.CenterVertically) {
        key()
        Spacer(Modifier.width(16.dp))
        Column(
            Modifier.weight(1f).clip(RoundedCornerShape(SchoolTokens.ItemRadius))
                .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier).padding(vertical = 12.dp),
        ) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium.merge(SchoolTokens.Tabular).copy(fontSize = 19.sp, fontWeight = FontWeight.Medium, textDecoration = if (done) TextDecoration.LineThrough else null),
                color = if (done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            if (sub.isNotBlank()) Text(sub, style = MaterialTheme.typography.bodyMedium.merge(SchoolTokens.Tabular), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** A circle with an icon like the habits' keys; without [onClick] it only shows. */
@Composable
internal fun TickCircle(icon: Int, label: String?, done: Boolean, onClick: (() -> Unit)?) {
    val ink = MaterialTheme.colorScheme.onSurface
    val fill by animateFloatAsState(if (done) 1f else 0f, label = "fill")
    val state = stringResource(if (done) R.string.day_mark_open else R.string.task_done)
    Box(
        Modifier.size(48.dp).clip(CircleShape)
            .drawBehind {
                val w = 1.5.dp.toPx()
                drawCircle(ink.copy(alpha = 0.34f), size.minDimension / 2 - w / 2, style = Stroke(w))
                drawCircle(ink, size.minDimension / 2 * fill)
            }
            .then(if (onClick != null) Modifier.clickable(role = Role.Checkbox, onClick = onClick).semantics { contentDescription = "$state: ${label.orEmpty()}" } else Modifier),
        contentAlignment = Alignment.Center,
    ) { Icon(painterResource(icon), null, tint = lerp(ink, MaterialTheme.colorScheme.surface.copy(alpha = 1f), fill), modifier = Modifier.size(22.dp)) }
}
