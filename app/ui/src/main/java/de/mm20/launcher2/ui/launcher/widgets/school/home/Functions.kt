package de.mm20.launcher2.ui.launcher.widgets.school.home

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.launcher.widgets.school.AddEventSheet
import de.mm20.launcher2.ui.launcher.widgets.school.BriefContent
import de.mm20.launcher2.ui.launcher.widgets.school.BriefStatusContent
import de.mm20.launcher2.ui.launcher.widgets.school.ContextItem
import de.mm20.launcher2.ui.launcher.widgets.school.DayBarMode
import de.mm20.launcher2.ui.launcher.widgets.school.Links
import de.mm20.launcher2.ui.launcher.widgets.school.RevisionSheet
import de.mm20.launcher2.ui.launcher.widgets.school.SchoolBriefVM
import de.mm20.launcher2.ui.launcher.widgets.school.SchoolFonts
import de.mm20.launcher2.ui.launcher.widgets.school.SchoolTokens
import de.mm20.launcher2.ui.launcher.widgets.school.context.ContextCard
import de.mm20.launcher2.ui.launcher.widgets.school.context.ContextVM
import de.mm20.launcher2.ui.launcher.widgets.school.context.kind
import de.mm20.launcher2.ui.launcher.widgets.school.contextItem
import de.mm20.launcher2.ui.launcher.widgets.school.habits.HabitsFull
import de.mm20.launcher2.ui.launcher.widgets.school.pages.AbiPage
import de.mm20.launcher2.ui.launcher.widgets.school.pages.ClosePage
import de.mm20.launcher2.ui.launcher.widgets.school.pages.CloseRules
import de.mm20.launcher2.ui.launcher.widgets.school.pages.PageVeil
import de.mm20.launcher2.ui.launcher.widgets.school.rememberFocusStarter
import de.mm20.launcher2.ui.launcher.widgets.school.pages.FocusPage
import de.mm20.launcher2.ui.launcher.widgets.school.pages.FullPage
import de.mm20.launcher2.ui.launcher.widgets.school.pages.MeetingPage
import de.mm20.launcher2.ui.launcher.widgets.school.pages.NowPage
import androidx.compose.animation.animateContentSize
import java.text.Normalizer
import java.time.OffsetDateTime

/** A page of the launcher that a function can lead to; the scaffold opens it (see LauncherScaffoldState.openPage). */
enum class SchoolPage { Day, Widgets, Apps }

/** Which mode "Môj deň" opens in when a function asked for one; read once by the page. */
object DayRequest {
    val mode = kotlinx.coroutines.flow.MutableStateFlow<DayBarMode?>(null)
}

/** What can lie over the home screen or the apps page. */
sealed interface HomeSheet {
    data object Brief : HomeSheet
    data object Add : HomeSheet
    data object Habits : HomeSheet
    data object NewHabit : HomeSheet
    /** The habits page, open on how the days felt (round 48). */
    data object Days : HomeSheet
    /** "Aký bol deň?"; [auto] = it came up by itself. */
    data class Feel(val day: java.time.LocalDate, val auto: Boolean = false) : HomeSheet
    /** What home shows. */
    data object Parts : HomeSheet
    data class Test(val title: String) : HomeSheet
    /** A full page over the launcher (round 42). */
    sealed interface Page : HomeSheet
    /** [text] = what to work on; null = nothing in particular, or the running session. */
    data class Focus(val text: String? = null) : Page
    data object Now : Page
    data object CloseDay : Page
    data object Abi : Page
    /** Documents for an appointment; null = the next one. */
    data class Meeting(val id: String? = null) : Page
}

@Stable
class HomeSheets(initial: HomeSheet? = null) {
    var open by mutableStateOf(initial)
}

/**
 * The open page survives folding and turning the device. Only that: when the launcher comes back later, after
 * Android had closed it, it starts on home.
 */
@Composable
fun rememberHomeSheets(): HomeSheets = androidx.compose.runtime.saveable.rememberSaveable(saver = SheetsSaver) { HomeSheets() }

private const val RestoreWithinMs = 10_000L

private val SheetsSaver = androidx.compose.runtime.saveable.listSaver<HomeSheets, String>(
    save = { s ->
        val (kind, arg) = when (val o = s.open) {
            is HomeSheet.Focus -> "focus" to o.text
            HomeSheet.Now -> "now" to null
            HomeSheet.CloseDay -> "close" to null
            HomeSheet.Abi -> "abi" to null
            is HomeSheet.Meeting -> "docs" to o.id
            HomeSheet.Habits -> "habits" to null
            HomeSheet.Days -> "days" to null
            is HomeSheet.Feel -> "feel" to o.day.toString()
            else -> "" to null
        }
        listOf(android.os.SystemClock.elapsedRealtime().toString(), kind, if (arg == null) "" else "=$arg")
    },
    restore = { l ->
        val age = android.os.SystemClock.elapsedRealtime() - (l[0].toLongOrNull() ?: 0L)
        val arg = l[2].takeIf { it.startsWith("=") }?.drop(1)
        HomeSheets(
            if (age !in 0..RestoreWithinMs) null else when (l[1]) {
                "focus" -> HomeSheet.Focus(arg)
                "now" -> HomeSheet.Now
                "close" -> HomeSheet.CloseDay
                "abi" -> HomeSheet.Abi
                "docs" -> HomeSheet.Meeting(arg)
                "habits" -> HomeSheet.Habits
                "days" -> HomeSheet.Days
                "feel" -> arg?.let { HomeSheet.Feel(java.time.LocalDate.parse(it)) }
                else -> null
            }
        )
    },
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeSheetHost(sheets: HomeSheets) {
    val close = { sheets.open = null }
    // Here and not in the pages: asking for the notification permission outlives the page that started it.
    val startFocus = rememberFocusStarter()
    // Home closes the sheets too; full pages do it themselves, with their animation.
    androidx.compose.runtime.LaunchedEffect(sheets) {
        PageVeil.home.collect { if (sheets.open !is HomeSheet.Page && sheets.open != HomeSheet.Habits && sheets.open != HomeSheet.Days) sheets.open = null }
    }
    when (val s = sheets.open) {
        null -> {}
        HomeSheet.Add -> AddEventSheet(onDismiss = close)
        HomeSheet.Habits -> HabitsFull(onClose = close)
        HomeSheet.Days -> HabitsFull(chosen = de.mm20.launcher2.ui.launcher.widgets.school.habits.DayTile, onClose = close)
        is HomeSheet.Feel -> de.mm20.launcher2.ui.launcher.widgets.school.habits.DaySheet(
            s.day, s.auto,
            // Tonight's question is the first part of closing the day, so it leads there (user: "put into one").
            next = if (s.day == java.time.LocalDateTime.now().minusHours(4).toLocalDate()) stringResource(R.string.close_title) to { sheets.open = HomeSheet.CloseDay }
            else stringResource(R.string.feel_see_month) to { sheets.open = HomeSheet.Days },
            onDismiss = close,
        )
        HomeSheet.NewHabit -> HabitsFull(adding = true, onClose = close)
        HomeSheet.Parts -> HomePartsSheet(close)
        is HomeSheet.Test -> RevisionSheet(s.title, onStudy = { text, minutes -> startFocus(null, text, minutes); sheets.open = HomeSheet.Focus(text) }, onDismiss = close)
        // One window for all of them: "Čo teraz" turns into the countdown without the launcher showing in between.
        is HomeSheet.Page -> FullPage(close, stay = s is HomeSheet.Focus || s is HomeSheet.Meeting) { leave ->
            val context = LocalContext.current
            when (s) {
                is HomeSheet.Focus -> FocusPage(s.text, startFocus, leave)
                HomeSheet.Now -> NowPage(onStart = { step, text, minutes -> startFocus(step, text, minutes); sheets.open = HomeSheet.Focus(text) }, onClose = leave)
                HomeSheet.CloseDay -> ClosePage(leave)
                HomeSheet.Abi -> AbiPage(leave)
                is HomeSheet.Meeting -> MeetingPage(s.id, onOpenSchoolhelp = { Links.openSchoolhelp(context) }, onClose = leave)
            }
        }
        HomeSheet.Brief -> ModalBottomSheet(onDismissRequest = close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            val vm: SchoolBriefVM = viewModel(key = "school-brief")
            val feed by vm.feed.collectAsState(null)
            val status by vm.status.collectAsState()
            val context = LocalContext.current
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 8.dp).padding(bottom = 24.dp)) {
                feed?.let { BriefContent(it, OffsetDateTime.now()) }
                BriefStatusContent(status, hasFeed = feed != null, onLogin = { vm.login(context) }, onRetry = { vm.retry() })
            }
        }
    }
}

/** One function of the launcher, shown above the apps and found by the search. */
internal data class SchoolFunction(
    val id: String,
    @StringRes val label: Int,
    @DrawableRes val icon: Int,
    /** Other words it is found by. */
    val words: String,
)

internal val SchoolFunctions = listOf(
    SchoolFunction("day", R.string.fn_day, R.drawable.today_24px, "den plan ulohy rozvrh"),
    SchoolFunction("now", R.string.now_title, R.drawable.bolt_24px, "co teraz mam cas volno navrh now"),
    SchoolFunction("focus", R.string.focus_label, R.drawable.timer_24px, "sustredenie ucenie casovac focus blokovat"),
    SchoolFunction("habits", R.string.habits_title, R.drawable.task_alt_24px, "navyky ciele dni nalada mesiac rok habits"),
    SchoolFunction("add", R.string.fn_add, R.drawable.add_24px, "pridat uloha test termin add"),
    SchoolFunction("ask", R.string.day_mode_ask, R.drawable.chat_24px, "opytaj asistent chat gemini"),
    SchoolFunction("brief", R.string.fn_brief, R.drawable.newspaper_24px, "prehlad spravy noviny news brief"),
    SchoolFunction("close", R.string.close_title, R.drawable.bed_24px, "zavriet den vecer taska budik spanok zajtra aky bol den nalada pocit poznamka close"),
    SchoolFunction("abi", R.string.abi_title, R.drawable.trophy_24px, "abitur abi stand body znamky maturita prognoza grades"),
    SchoolFunction("docs", R.string.docs_title, R.drawable.description_24px, "dokumenty jezodrive drive stretnutie subory docs"),
    SchoolFunction("widgets", R.string.fn_widgets, R.drawable.widgets_24px, "widgety tyzden kalendar poznamky"),
    SchoolFunction("schoolhelp", R.string.fn_schoolhelp, R.drawable.school_24px, "skola schoolhelp"),
)

/** Lower case without accents, so "navyky" finds Návyky. */
internal fun plain(s: String): String =
    Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")

internal fun matches(f: SchoolFunction, label: String, query: String): Boolean {
    val q = plain(query.trim())
    if (q.length < 2) return false
    return (plain(label).split(' ') + f.words.split(' ')).any { it.startsWith(q) } || plain(label).startsWith(q)
}

/**
 * Above the apps (round 40, user: "the Všetko button is not clear what it does"): the launcher's functions
 * and today's values sit where the apps are, so there is one place for everything. With a search, only the
 * functions that match.
 */
@Composable
fun FunctionsSection(query: String, onPage: (SchoolPage) -> Unit) {
    val context = LocalContext.current
    val sheets = rememberHomeSheets()
    // The assistant's window has no pages to go to.
    val pages = androidx.activity.compose.LocalActivity.current is de.mm20.launcher2.ui.launcher.LauncherActivity
    val evening = java.time.LocalTime.now().let { it >= CloseRules.From || it.hour < 4 }
    val functions = remember(pages, evening) { functionsNow(pages, evening) }
    val run: (String) -> Unit = { id ->
        when (id) {
            "day" -> { DayRequest.mode.value = DayBarMode.Task; onPage(SchoolPage.Day) }
            "focus" -> sheets.open = HomeSheet.Focus()
            "now" -> sheets.open = HomeSheet.Now
            "close" -> sheets.open = HomeSheet.CloseDay
            "abi" -> sheets.open = HomeSheet.Abi
            "docs" -> sheets.open = HomeSheet.Meeting()
            "ask" -> { DayRequest.mode.value = DayBarMode.Ask; onPage(SchoolPage.Day) }
            "habits" -> sheets.open = HomeSheet.Habits
            "brief" -> sheets.open = HomeSheet.Brief
            "add" -> sheets.open = HomeSheet.Add
            "widgets" -> onPage(SchoolPage.Widgets)
            "schoolhelp" -> Links.openSchoolhelp(context)
        }
    }
    if (query.isBlank()) {
        val vm: ContextVM = viewModel(key = "school-context")
        val all by vm.allCards.collectAsState(emptyList())
        val locale = LocalConfiguration.current.locales[0]
        val values = all.filter { it !is ContextCard.Music }.distinctBy { it.kind() }.map { c ->
            val item = contextItem(c, locale, vm)
            if (c is ContextCard.TestSoon) item.copy(onClick = { sheets.open = HomeSheet.Test(c.title) }) else item
        }
        var open by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
        FunctionsContent(functions, values, open, onAll = { open = !open }, onFunction = run)
    } else {
        val found = functions.filter { matches(it, stringResource(it.label), query) }
        if (found.isNotEmpty()) FunctionsContent(found, emptyList(), onFunction = run)
    }
    HomeSheetHost(sheets)
}

/** In the evening "Zavrieť deň" is among the first ones; without [pages] the ones that lead to a page are left out. */
internal fun functionsNow(pages: Boolean, evening: Boolean): List<SchoolFunction> {
    val all = if (pages) SchoolFunctions else SchoolFunctions.filter { it.id !in setOf("day", "ask", "widgets") }
    if (!evening) return all
    val close = all.first { it.id == "close" }
    return (all - close).toMutableList().apply { add(1, close) }
}

@Composable
internal fun FunctionsContent(functions: List<SchoolFunction>, values: List<ContextItem>, all: Boolean = false, onAll: (() -> Unit)? = null, onFunction: (String) -> Unit) {
    val wide = LocalConfiguration.current.screenWidthDp >= 600
    val cols = if (wide) 6 else 4
    // On a phone two rows of functions and one of values, so the apps start in the upper half (round 42);
    // the last cell opens the rest.
    val short = !wide && onAll != null && functions.size > 2 * cols
    val valueCols = if (wide) 6 else 3
    val more = SchoolFunction("more", if (all) R.string.fn_less else R.string.fn_more, if (all) R.drawable.keyboard_arrow_up_24px else R.drawable.keyboard_arrow_down_24px, "")
    val cells = if (!short) functions else if (all) functions + more else functions.take(2 * cols - 1) + more
    val shownValues = if (short && !all) values.take(valueCols) else values
    val calm = de.mm20.launcher2.ui.launcher.widgets.school.habits.reducedMotion()
    Column(
        Modifier.fillMaxWidth().then(if (calm) Modifier else Modifier.animateContentSize()).padding(bottom = 8.dp)
            .clip(RoundedCornerShape(SchoolTokens.CardRadius))
            .background(MaterialTheme.colorScheme.surfaceContainer.copy(alpha = SchoolTokens.CardAlpha))
            .padding(horizontal = 6.dp, vertical = 10.dp),
    ) {
        for (row in cells.chunked(cols)) {
            Row(Modifier.fillMaxWidth()) {
                for (f in row) {
                    Column(
                        Modifier.weight(1f).heightIn(min = 72.dp).clip(RoundedCornerShape(SchoolTokens.ItemRadius))
                            .clickable(role = Role.Button) { if (f === more) onAll?.invoke() else onFunction(f.id) }.padding(vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(painterResource(f.icon), null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(26.dp))
                        Spacer(Modifier.height(7.dp))
                        CellText(stringResource(f.label), 13)
                    }
                }
                repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        if (shownValues.isNotEmpty()) {
            Box(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp).height(1.dp).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f)))
            for (row in shownValues.chunked(valueCols)) {
                Row(Modifier.fillMaxWidth()) {
                    for (v in row) {
                        Column(
                            Modifier.weight(1f).alignByBaseline().heightIn(min = 60.dp).clip(RoundedCornerShape(SchoolTokens.ItemRadius))
                                .then(v.onClick?.let { Modifier.clickable(role = Role.Button, onClick = it) } ?: Modifier)
                                .padding(horizontal = 6.dp, vertical = 9.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                v.value, style = SchoolFonts.display(19).merge(SchoolTokens.Tabular), color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.height(3.dp))
                            CellText(v.short ?: v.label.orEmpty(), 12)
                        }
                    }
                    repeat(valueCols - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun CellText(text: String, size: Int) {
    Text(
        text, style = MaterialTheme.typography.bodySmall.copy(fontSize = size.sp), color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
    )
}
