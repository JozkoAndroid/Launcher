package de.mm20.launcher2.ui.launcher.widgets.school

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import de.mm20.launcher2.schoolbrief.BriefRepository
import de.mm20.launcher2.schoolbrief.SchoolTask
import de.mm20.launcher2.schoolbrief.TaskRow
import de.mm20.launcher2.schoolbrief.TodayData
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.launcher.widgets.school.day.DayActions
import de.mm20.launcher2.ui.launcher.widgets.school.day.DayHeader
import de.mm20.launcher2.ui.launcher.widgets.school.day.DayItem
import de.mm20.launcher2.ui.launcher.widgets.school.day.DayLine
import de.mm20.launcher2.ui.launcher.widgets.school.day.DayRules
import de.mm20.launcher2.ui.launcher.widgets.school.day.DayWidth
import de.mm20.launcher2.ui.launcher.widgets.school.day.dayLine
import de.mm20.launcher2.ui.launcher.widgets.school.habits.HabitStore
import de.mm20.launcher2.ui.launcher.widgets.school.home.HomeSheet
import de.mm20.launcher2.ui.launcher.widgets.school.home.HomeSheetHost
import kotlinx.coroutines.flow.StateFlow
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import java.time.LocalDateTime

class DayVM : ViewModel(), KoinComponent {
    private val brief: BriefRepository by inject()
    val today: StateFlow<TodayData?> = brief.today
    fun refresh() = brief.refreshToday()
    fun add(text: String) = brief.addTodo(text)
    fun setTodo(id: String, done: Boolean) = brief.setTodoDone(id, done)
    fun setStep(index: Int, done: Boolean) = brief.setStepDone(index, done)
    fun retry() = brief.retryNow()
}

/**
 * "Môj deň" (round 7, the page to the left of home): the day as one line (round 41, `day/DayRules`): lessons,
 * school work, Schoolhelp's plan, my own tasks and habits. The bar at the bottom adds a task (saved to
 * Schoolhelp as an "eigene Aufgabe"), asks the assistant or starts a focus session (round 15).
 */
@Composable
fun DayPage(
    listState: LazyListState = rememberLazyListState(),
    shown: androidx.compose.runtime.State<Boolean>? = null,
    progress: () -> Float = { 1f },
) {
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    val leaving = shown?.value == false
    LaunchedEffect(leaving) { if (leaving) focus.clearFocus(force = true) }
    val brief: SchoolBriefVM = viewModel(key = "school-brief")
    val vm: DayVM = viewModel(key = "school-day")
    val feed by brief.feed.collectAsState(null)
    val now by brief.now.collectAsState(LocalDateTime.now())
    val today by vm.today.collectAsState()
    LaunchedEffect(now) { vm.refresh() }
    var mode by rememberSaveable { mutableStateOf(DayBarMode.Task) }
    // Round 40: a function on the apps page or home may ask for a mode (focus, ask).
    val asked by de.mm20.launcher2.ui.launcher.widgets.school.home.DayRequest.mode.collectAsState()
    LaunchedEffect(asked) {
        asked?.let { mode = it; de.mm20.launcher2.ui.launcher.widgets.school.home.DayRequest.mode.value = null }
    }
    val context = androidx.compose.ui.platform.LocalContext.current
    // Rechecked on every return to the launcher (the user grants it in system settings).
    var canBlock by androidx.compose.runtime.remember { mutableStateOf(FocusGuard.canBlock(context)) }
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
        canBlock = FocusGuard.canBlock(context)
        brief.wake()
        onPauseOrDispose {}
    }
    val chatVM: SchoolChatVM = viewModel(key = "school-chat")
    // Round 37: today's habits, on the same line.
    val habitList = de.mm20.launcher2.ui.launcher.widgets.school.habits.habits()
    val session by FocusTimer.current(context).collectAsState()
    val startFocus = rememberFocusStarter()
    val sheets = de.mm20.launcher2.ui.launcher.widgets.school.home.rememberHomeSheets()
    // What was ticked while the page is open stays on the line, so a wrong tap can be taken back.
    var kept by androidx.compose.runtime.remember { mutableStateOf(emptyList<TaskRow>()) }
    var stay by androidx.compose.runtime.remember { mutableStateOf(emptySet<String>()) }
    LaunchedEffect(leaving, now.toLocalDate()) { if (leaving || stay.isNotEmpty()) { kept = emptyList(); stay = emptySet() } }
    val line = androidx.compose.runtime.remember(feed, today, habitList, now, kept, stay) { DayRules.line(feed, today, habitList, now, kept, stay) }
    DayContent(
        line = line, offline = today?.offline == true, pending = today?.todos?.any { it.pending } == true,
        focusing = session != null, leaving = leaving, now = now, listState = listState,
        mode = mode, onMode = { mode = it },
        canBlock = canBlock, onEnableBlocking = { FocusGuard.requestMissing(context) },
        retry = { SyncRow() },
        onAdd = vm::add,
        actions = DayActions(
            onTick = { i ->
                val done = !i.done
                stay = if (done) stay + i.key else stay - i.key
                when (i) {
                    is DayItem.Work -> {
                        kept = if (done) kept + i.row else kept.filter { it.task.id != i.row.task.id }
                        brief.markDone(i.row.task.id, done)
                    }
                    is DayItem.Step -> vm.setStep(i.step.index, done)
                    is DayItem.Own -> vm.setTodo(i.todo.id, done)
                    is DayItem.Routine -> HabitStore.toggle(i.habit.id, now.toLocalDate())
                    is DayItem.Class -> {}
                }
            },
            onFocus = { step, text, minutes -> startFocus(step, text, minutes); sheets.open = HomeSheet.Focus(text) },
            onOpen = { t -> de.mm20.launcher2.ui.launcher.widgets.school.home.openTask(t, sheets, context) },
        ),
        chat = { part, modifier -> ChatDock(modifier, bottomInset = 0.dp, part = part) },
        conversation = { chatConversation(chatVM) },
        conversationKey = chatVM.messages.size.takeIf { it > 0 }?.let { it to chatVM.thinking },
        topAction = { ChatRecentButton(it) },
        barProgress = progress,
    )
    HomeSheetHost(sheets)
}

@Composable
internal fun DayContent(
    line: DayLine,
    now: LocalDateTime,
    offline: Boolean = false,
    pending: Boolean = false,
    focusing: Boolean = false,
    leaving: Boolean = false,
    listState: LazyListState = rememberLazyListState(),
    mode: DayBarMode,
    onMode: (DayBarMode) -> Unit,
    canBlock: Boolean = true,
    onEnableBlocking: () -> Unit = {},
    retry: @Composable () -> Unit = {},
    onAdd: (String) -> Unit,
    actions: DayActions = DayActions(),
    chat: @Composable (ChatPart, Modifier) -> Unit,
    conversation: androidx.compose.foundation.lazy.LazyListScope.() -> Unit = {},
    conversationKey: Any? = null,
    topAction: @Composable (Modifier) -> Unit = {},
    barProgress: () -> Float = { 1f },
) {
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.ime.union(WindowInsets.navigationBars).asPaddingValues().calculateBottomPadding()
    // Which of the two rows of finished things are open; closed again on the next visit.
    var expanded by androidx.compose.runtime.remember(leaving) { mutableStateOf(emptySet<String>()) }
    // The list ends above the bottom frame, whatever its height in each mode (the chat's last message
    // stays visible above the bar).
    val density = androidx.compose.ui.platform.LocalDensity.current
    var frameHeight by androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(0) }
    val listBottom = if (frameHeight > 0) with(density) { frameHeight.toDp() } else bottom + 180.dp
    // A new message or answer: scroll to the end of the chat (round 30: the chat is part of the page).
    LaunchedEffect(conversationKey, mode) {
        if (mode != DayBarMode.Ask || conversationKey == null) return@LaunchedEffect
        androidx.compose.runtime.withFrameNanos { }
        val n = listState.layoutInfo.totalItemsCount
        if (n > 0) listState.animateScrollToItem(n - 1)
    }

    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
        // Transparent like the widget panel (round 13): the scaffold's page scrim slides with the page.
        Box(Modifier.fillMaxSize()) {
            LazyColumn(
                // The list fades out before the bar instead of running under it (round 41).
                Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
                    drawContent()
                    if (frameHeight > 0) {
                        val edge = size.height - frameHeight
                        drawRect(
                            Brush.verticalGradient(listOf(Color.Black, Color.Transparent), startY = edge - 12.dp.toPx(), endY = edge + 20.dp.toPx()),
                            topLeft = Offset(0f, edge - 12.dp.toPx()), blendMode = BlendMode.DstIn,
                        )
                    }
                },
                state = listState,
                contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = top + 28.dp, bottom = listBottom),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                item(key = "header") {
                    Column(Modifier.widthIn(max = DayWidth).fillMaxWidth()) {
                        DayHeader(line, now.toLocalDate())
                        // Honest status: nothing is lost, it waits on the phone.
                        if (offline) Secondary(stringResource(R.string.day_offline))
                        // Round 25: waiting changes can be sent on demand (device test: stuck after an outage).
                        if (offline || pending) retry()
                    }
                }
                item(key = "focus") { FocusPanel(Modifier.padding(bottom = 20.dp)) }
                dayLine(
                    line, now, focusing, expanded,
                    onExpand = { expanded = if (it in expanded) expanded - it else expanded + it }, actions = actions,
                )
                if (line.isEmpty) item(key = "empty") {
                    Text(
                        stringResource(R.string.day_todos_empty),
                        style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.widthIn(max = DayWidth).fillMaxWidth().padding(vertical = 8.dp),
                    )
                }
                if (mode == DayBarMode.Ask) conversation()
            }

            if (mode == DayBarMode.Ask) {
                topAction(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = top + 16.dp, end = 16.dp)
                        // Fades with the page swipe like the bar (read in the draw lambda only).
                        .graphicsLayer { alpha = barProgress().coerceIn(0f, 1f) }
                )
            }

            val travel = pillTravelPx()
            Column(
                Modifier
                    .align(Alignment.BottomCenter)
                    // The task bar arrives like the search pill (round 14).
                    .pillArriving(travel, barProgress)
                    .onSizeChanged { frameHeight = it.height }
                    .fillMaxWidth()
                    .padding(top = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // Round 15 (device test: "the bars are not consistent, the size and placement change"): one
                // frame for every mode. What a mode adds (the chat, its quick questions, the focus note) sits
                // above the switch; the switch and the bar keep the same place, width and size in all three.
                // As wide as the line above it, plus its own margin.
                val frame = Modifier.widthIn(max = DayWidth + 32.dp).fillMaxWidth().padding(horizontal = 16.dp)
                when (mode) {
                    DayBarMode.Task -> {}
                    DayBarMode.Ask -> chat(ChatPart.Above, frame.padding(bottom = 8.dp))
                    DayBarMode.Focus -> FocusNote(canBlock, onEnableBlocking, frame.padding(bottom = 8.dp))
                }
                Segmented(
                    listOf(
                        DayBarMode.Task to stringResource(R.string.day_mode_task),
                        DayBarMode.Ask to stringResource(R.string.day_mode_ask),
                        DayBarMode.Focus to stringResource(R.string.focus_label),
                    ),
                    selected = mode, onSelect = onMode, equal = true,
                    modifier = frame.padding(bottom = 10.dp),
                )
                val bar = frame.padding(bottom = bottom + 12.dp)
                when (mode) {
                    DayBarMode.Task -> CaptureBar(onAdd, bar)
                    DayBarMode.Ask -> chat(ChatPart.Bar, bar)
                    DayBarMode.Focus -> FocusBar(bar)
                }
            }
        }
    }
}

/** What the bottom bar of "Môj deň" does: add a task, ask the assistant, or focus. */
enum class DayBarMode { Task, Ask, Focus }

/** Type or say a task; Enter or the ink button saves it. */
@Composable
private fun CaptureBar(onAdd: (String) -> Unit, modifier: Modifier) {
    var input by rememberSaveable { mutableStateOf("") }
    // What is heard fills the field; the user checks or edits it and saves with the button (device test:
    // "it may hear me wrong", saving at once left no chance to fix it).
    val speak = rememberSpeechInput(onText = { input = it.take(200) }, onPartial = { input = it.take(200) })
    InputBar(
        value = input, onValue = { input = it.take(200) },
        hint = stringResource(R.string.day_capture_hint),
        submitIcon = R.drawable.add_24px, submitLabel = stringResource(R.string.day_add),
        onSubmit = { if (input.isNotBlank()) { onAdd(input); input = "" } },
        voice = speak,
        imeAction = ImeAction.Done,
        modifier = modifier,
    )
}
