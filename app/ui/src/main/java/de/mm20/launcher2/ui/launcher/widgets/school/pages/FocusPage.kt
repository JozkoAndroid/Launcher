package de.mm20.launcher2.ui.launcher.widgets.school.pages

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.launcher.widgets.school.BlockedApps
import de.mm20.launcher2.ui.launcher.widgets.school.Focus
import de.mm20.launcher2.ui.launcher.widgets.school.FocusGuard
import de.mm20.launcher2.ui.launcher.widgets.school.FocusLog
import de.mm20.launcher2.ui.launcher.widgets.school.FocusMinutes
import de.mm20.launcher2.ui.launcher.widgets.school.FocusTimer
import de.mm20.launcher2.ui.launcher.widgets.school.SchoolFonts
import de.mm20.launcher2.ui.launcher.widgets.school.SchoolTokens
import de.mm20.launcher2.ui.launcher.widgets.school.Segmented
import de.mm20.launcher2.ui.launcher.widgets.school.clock
import de.mm20.launcher2.ui.launcher.widgets.school.rememberFocusLeft

/** The focus session as the only thing on the screen (round 42): what, how long, one dot per minute. */
@Composable
internal fun FocusPage(text: String?, start: (step: Int?, text: String, minutes: Int) -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val session by FocusTimer.current(context).collectAsState()
    var minutes by rememberSaveable { mutableStateOf(20) }
    var canBlock by remember { mutableStateOf(FocusGuard.canBlock(context)) }
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
        canBlock = FocusGuard.canBlock(context)
        onPauseOrDispose {}
    }
    // A session that ran out while this page was open stays on it as done, until the page is closed.
    var last by remember { mutableStateOf<Focus?>(null) }
    var stopped by remember { mutableStateOf(false) }
    LaunchedEffect(session) { session?.let { last = it; stopped = false } }
    val s = session
    val left = s?.let { rememberFocusLeft(it) }
    // Ended before its time ("Zastaviť" on the notification) is not done.
    val over = last?.takeIf { s == null && !stopped && it.endsAt <= System.currentTimeMillis() + 1_000L }
    val free = stringResource(R.string.focus_free)
    FocusContent(
        text = s?.text ?: over?.text ?: text, minutes = s?.minutes ?: over?.minutes ?: minutes, left = left, over = over != null,
        today = remember(session) { FocusLog.today(context) }, canBlock = canBlock, notify = FocusTimer.canNotify(context),
        onMinutes = { minutes = it },
        onStart = { start(null, text ?: free, minutes) },
        onDone = { stopped = true; FocusTimer.stop(context, done = true); onClose() },
        onStop = { stopped = true; FocusTimer.stop(context, done = false); onClose() },
        onMore = { over?.let { FocusTimer.start(context, it.step, it.text, FocusTimer.ExtendMinutes) } },
        onEnd = { FocusTimer.done(context, over?.step); onClose() },
        onSetup = { FocusGuard.requestMissing(context) },
        onClose = onClose,
    )
}

/** [left] = ms to go while a session runs; [over] = it just ran out. */
@Composable
internal fun FocusContent(
    text: String?, minutes: Int, left: Long?, over: Boolean, today: Int, canBlock: Boolean, notify: Boolean,
    onMinutes: (Int) -> Unit = {}, onStart: () -> Unit = {}, onDone: () -> Unit = {}, onStop: () -> Unit = {},
    onMore: () -> Unit = {}, onEnd: () -> Unit = {}, onSetup: () -> Unit = {}, onClose: () -> Unit = {},
) {
    val label = stringResource(R.string.focus_label)
    PageFrame(
        small = if (over) stringResource(R.string.focus_done_title) else if (text != null) label else null,
        title = text ?: label,
        onClose = onClose,
        bottom = {
            when {
                over -> {
                    WideInk(stringResource(R.string.focus_finish), onClick = onEnd)
                    QuietInk(stringResource(R.string.focus_extend, FocusTimer.ExtendMinutes), onClick = onMore)
                }
                left != null -> {
                    WideInk(stringResource(R.string.focus_finish), onClick = onDone)
                    QuietInk(stringResource(R.string.focus_cancel), onClick = onStop)
                }
                else -> {
                    Segmented(FocusMinutes.map { it to stringResource(R.string.day_minutes, it) }, minutes, onMinutes, Modifier.fillMaxWidth(), equal = true)
                    Spacer(Modifier.height(12.dp))
                    WideInk(stringResource(R.string.now_start), onClick = onStart)
                }
            }
        },
    ) {
        Spacer(Modifier.height(20.dp))
        Text(clock(if (over) 0L else left ?: (minutes * 60_000L)), style = SchoolFonts.display(96).merge(SchoolTokens.Tabular), maxLines = 1, softWrap = false,
            // With a large system font it shrinks instead of being cut off.
            autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 40.sp, maxFontSize = 96.sp))
        Spacer(Modifier.height(20.dp))
        val gone = if (over) minutes.toFloat() else if (left == null) 0f else minutes - left / 60_000f
        Dots(minutes, gone)
        Spacer(Modifier.height(24.dp))
        val names = BlockedApps.joinToString(", ") { it.second }
        when {
            over -> {}
            canBlock -> Quiet(stringResource(if (left == null) R.string.focus_will_block else R.string.focus_blocking, names))
            else -> Text(
                stringResource(R.string.focus_block_setup), style = MaterialTheme.typography.bodyLarge, textDecoration = TextDecoration.Underline,
                modifier = Modifier.clickable(role = Role.Button, onClick = onSetup).padding(vertical = 8.dp),
            )
        }
        // Honest: with notifications off, the end shows only here.
        if (left != null && !notify) Quiet(stringResource(R.string.focus_no_notifications), Modifier.padding(top = 8.dp))
        if (today > 0) Quiet(stringResource(R.string.focus_today, today), Modifier.padding(top = 8.dp))
    }
}
