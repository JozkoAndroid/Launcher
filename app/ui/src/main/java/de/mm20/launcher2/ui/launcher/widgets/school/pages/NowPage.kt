package de.mm20.launcher2.ui.launcher.widgets.school.pages

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import de.mm20.launcher2.schoolbrief.SchoolTask
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.launcher.widgets.school.DayVM
import de.mm20.launcher2.ui.launcher.widgets.school.FocusLog
import de.mm20.launcher2.ui.launcher.widgets.school.SchoolBriefVM
import de.mm20.launcher2.ui.launcher.widgets.school.SchoolFonts
import de.mm20.launcher2.ui.launcher.widgets.school.Segmented
import de.mm20.launcher2.ui.launcher.widgets.school.dueLabel
import de.mm20.launcher2.ui.launcher.widgets.school.habits.habits
import de.mm20.launcher2.ui.launcher.widgets.school.habits.reducedMotion
import de.mm20.launcher2.ui.launcher.widgets.school.home.HomeRules
import java.time.LocalDate
import java.time.LocalDateTime

/** "Čo teraz" (round 42): a free moment, one suggestion, why, start. */
@Composable
internal fun NowPage(onStart: (step: Int?, text: String, minutes: Int) -> Unit, onClose: () -> Unit) {
    val brief: SchoolBriefVM = viewModel(key = "school-brief")
    val day: DayVM = viewModel(key = "school-day")
    val context = LocalContext.current
    val feed by brief.feed.collectAsState(null)
    val data by day.today.collectAsState()
    val now by brief.now.collectAsState(LocalDateTime.now())
    val list = habits()
    androidx.compose.runtime.LaunchedEffect(Unit) { day.refresh() }
    var minutes by rememberSaveable { mutableIntStateOf(25) }
    var skipped by rememberSaveable { mutableIntStateOf(0) }
    val all = remember(feed, data, list, now.toLocalDate(), minutes) { NowRules.suggestions(feed, data, list, now, minutes) }
    val s = if (all.isEmpty()) null else all[skipped % all.size]
    val text = s?.let { focusText(it) }
    NowContent(
        s, minutes, learned = remember(text) { text?.let { FocusLog.on(context, it, now.toLocalDate()) } ?: 0 }, today = now.toLocalDate(), more = all.size > 1,
        onMinutes = { minutes = it; skipped = 0 },
        onStart = { if (text != null) onStart((s as? Suggestion.Step)?.index, text, minutes) },
        onOther = { skipped++ }, onClose = onClose,
    )
}

@Composable
private fun focusText(s: Suggestion): String = when (s) {
    is Suggestion.Work -> focusText(s.row.task)
    is Suggestion.Step -> s.text
    is Suggestion.Routine -> s.habit.name
}

/** What a session on [t] is called, the same words everywhere, so its minutes add up. */
@Composable
internal fun focusText(t: SchoolTask): String =
    if (t.kind == SchoolTask.Test) stringResource(R.string.revision_focus_text, t.subject.ifBlank { t.title }) else HomeRules.shortTitle(t)

@Composable
internal fun NowContent(
    s: Suggestion?, minutes: Int, learned: Int, today: LocalDate, more: Boolean,
    onMinutes: (Int) -> Unit = {}, onStart: () -> Unit = {}, onOther: () -> Unit = {}, onClose: () -> Unit = {},
) {
    val calm = reducedMotion()
    PageFrame(
        small = stringResource(R.string.now_time), title = null, onClose = onClose,
        bottom = {
            if (s == null) WideInk(stringResource(R.string.close), onClick = onClose)
            else {
                WideInk(stringResource(R.string.now_start), onClick = onStart)
                if (more) QuietInk(stringResource(R.string.now_other), onClick = onOther)
            }
        },
    ) {
        Segmented(NowRules.Minutes.map { it to stringResource(R.string.day_minutes, it) }, minutes, onMinutes, Modifier.fillMaxWidth(), equal = true)
        Spacer(Modifier.height(56.dp))
        AnimatedContent(
            s, contentKey = { it?.key },
            transitionSpec = {
                if (calm) fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                else (slideInVertically(tween(280)) { it / 6 } + fadeIn(tween(220))) togetherWith fadeOut(tween(120))
            },
            label = "suggestion",
        ) { x ->
            Column(Modifier.fillMaxWidth()) {
                val title = when (x) {
                    null -> stringResource(R.string.moment_free)
                    is Suggestion.Work -> HomeRules.shortTitle(x.row.task)
                    is Suggestion.Step -> x.text
                    is Suggestion.Routine -> x.habit.name
                }
                Text(title, style = SchoolFonts.serifDisplay(titleSize(title, if (title.length > 30) 32 else if (title.length > 14) 38 else 46)), maxLines = 4, overflow = TextOverflow.Ellipsis)
                Quiet(
                    when (x) {
                        null -> stringResource(R.string.moment_free_sub)
                        is Suggestion.Work -> {
                            val t = x.row.task
                            val due = dueLabel(x.row.due, today, null)
                            when {
                                x.row.overdue -> listOf(t.subject, stringResource(R.string.task_overdue)).filter { it.isNotBlank() }.joinToString(", ")
                                t.kind == SchoolTask.Test -> stringResource(R.string.moment_test, due)
                                t.subject.isBlank() -> due.replaceFirstChar { it.titlecase() }
                                else -> stringResource(R.string.moment_due, t.subject, due)
                            }
                        }
                        is Suggestion.Step -> stringResource(R.string.now_from_plan)
                        is Suggestion.Routine -> stringResource(R.string.moment_habit, x.done, x.planned)
                    },
                    Modifier.padding(top = 10.dp),
                )
                if (x is Suggestion.Work && learned > 0) Quiet(stringResource(R.string.now_learned, learned))
            }
        }
        if (s != null) {
            Spacer(Modifier.height(36.dp))
            Dots(minutes, 0f)
        }
    }
}
