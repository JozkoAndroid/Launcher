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
    data class Test(val title: String) : HomeSheet
}

@Stable
class HomeSheets {
    var open by mutableStateOf<HomeSheet?>(null)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeSheetHost(sheets: HomeSheets) {
    val close = { sheets.open = null }
    when (val s = sheets.open) {
        null -> {}
        HomeSheet.Add -> AddEventSheet(onDismiss = close)
        HomeSheet.Habits -> HabitsFull(onClose = close)
        HomeSheet.NewHabit -> HabitsFull(adding = true, onClose = close)
        is HomeSheet.Test -> RevisionSheet(s.title, onDismiss = close)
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
    SchoolFunction("focus", R.string.focus_label, R.drawable.timer_24px, "sustredenie ucenie casovac focus blokovat"),
    SchoolFunction("habits", R.string.habits_title, R.drawable.task_alt_24px, "navyky ciele habits"),
    SchoolFunction("brief", R.string.fn_brief, R.drawable.newspaper_24px, "prehlad spravy noviny news brief"),
    SchoolFunction("add", R.string.fn_add, R.drawable.add_24px, "pridat uloha test termin add"),
    SchoolFunction("ask", R.string.day_mode_ask, R.drawable.chat_24px, "opytaj asistent chat gemini"),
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
    val sheets = remember { HomeSheets() }
    val run: (String) -> Unit = { id ->
        when (id) {
            "day" -> { DayRequest.mode.value = DayBarMode.Task; onPage(SchoolPage.Day) }
            "focus" -> { DayRequest.mode.value = DayBarMode.Focus; onPage(SchoolPage.Day) }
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
        FunctionsContent(SchoolFunctions, values, run)
    } else {
        val found = SchoolFunctions.filter { matches(it, stringResource(it.label), query) }
        if (found.isNotEmpty()) FunctionsContent(found, emptyList(), run)
    }
    HomeSheetHost(sheets)
}

@Composable
internal fun FunctionsContent(functions: List<SchoolFunction>, values: List<ContextItem>, onFunction: (String) -> Unit) {
    val wide = LocalConfiguration.current.screenWidthDp >= 600
    val cols = if (wide) 8 else 4
    Column(
        Modifier.fillMaxWidth().padding(bottom = 8.dp)
            .clip(RoundedCornerShape(SchoolTokens.CardRadius))
            .background(MaterialTheme.colorScheme.surfaceContainer.copy(alpha = SchoolTokens.CardAlpha))
            .padding(horizontal = 6.dp, vertical = 10.dp),
    ) {
        for (row in functions.chunked(cols)) {
            Row(Modifier.fillMaxWidth()) {
                for (f in row) {
                    Column(
                        Modifier.weight(1f).heightIn(min = 72.dp).clip(RoundedCornerShape(SchoolTokens.ItemRadius))
                            .clickable(role = Role.Button) { onFunction(f.id) }.padding(vertical = 10.dp),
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
        if (values.isNotEmpty()) {
            Box(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp).height(1.dp).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f)))
            val valueCols = if (wide) 6 else 3
            for (row in values.chunked(valueCols)) {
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
