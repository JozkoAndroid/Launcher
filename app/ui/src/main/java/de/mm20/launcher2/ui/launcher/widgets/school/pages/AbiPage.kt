package de.mm20.launcher2.ui.launcher.widgets.school.pages

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.mm20.launcher2.schoolbrief.AbiForecast
import de.mm20.launcher2.schoolbrief.AbiRepository
import de.mm20.launcher2.schoolbrief.AbiRules
import de.mm20.launcher2.schoolbrief.AbiState
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.launcher.widgets.school.SchoolFonts
import de.mm20.launcher2.ui.launcher.widgets.school.SchoolTokens
import org.koin.compose.koinInject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** The Abitur as Abi-Stand sees it now, and what more points would do (round 42). */
@Composable
internal fun AbiPage(onClose: () -> Unit) {
    val repo: AbiRepository = koinInject()
    val state by repo.state.collectAsState()
    LaunchedEffect(Unit) { repo.refresh() }
    AbiContent(state, onLink = repo::setLink, onRetry = { repo.refresh(force = true) }, onClose = onClose)
}

private const val Steps = 18

@Composable
internal fun AbiContent(state: AbiState, today: LocalDate = LocalDate.now(), onLink: (String?) -> Boolean = { true }, onRetry: () -> Unit = {}, onClose: () -> Unit = {}) {
    when (state) {
        is AbiState.Loaded -> AbiNumbers(state.forecast, state.problem, today, onLink, onRetry, onClose)
        AbiState.NoLink -> PageFrame(null, stringResource(R.string.abi_title), onClose) {
            Spacer(Modifier.height(16.dp))
            AbiLinkField(onLink)
        }
        AbiState.Loading -> PageFrame(null, stringResource(R.string.abi_title), onClose) { Quiet(stringResource(R.string.abi_loading), Modifier.padding(top = 16.dp)) }
        is AbiState.Failed -> PageFrame(
            null, stringResource(R.string.abi_title), onClose,
            bottom = { WideInk(stringResource(R.string.school_retry), onClick = onRetry) },
        ) {
            Quiet(problemText(state.problem), Modifier.padding(top = 16.dp, bottom = 16.dp))
            if (state.problem == AbiState.Problem.LinkRejected) AbiLinkField(onLink)
        }
    }
}

@Composable
private fun AbiNumbers(f: AbiForecast, problem: AbiState.Problem?, today: LocalDate, onLink: (String?) -> Boolean, onRetry: () -> Unit, onClose: () -> Unit) {
    val locale = LocalConfiguration.current.locales[0]
    fun grade(points: Int) = if (points < AbiRules.PassPoints) "-" else String.format(locale, "%.1f", AbiRules.grade(points))
    var points by rememberSaveable(f.points) { mutableIntStateOf(f.points) }
    PageFrame(small = stringResource(R.string.abi_estimate), title = null, onClose = onClose) {
        Text(grade(f.points), style = SchoolFonts.display(128).merge(SchoolTokens.Tabular), maxLines = 1, softWrap = false)
        Text(stringResource(R.string.abi_points, f.points, f.maxPoints), style = MaterialTheme.typography.titleLarge.merge(SchoolTokens.Tabular))
        Spacer(Modifier.height(14.dp))
        Dots(Steps, f.points * Steps.toFloat() / f.maxPoints, perRow = Steps)
        AbiRules.toNext(f.points)?.takeIf { f.points >= AbiRules.PassPoints }?.let {
            Quiet(pluralStringResource(R.plurals.abi_to_next, it, grade(f.points + it), it), Modifier.padding(top = 8.dp))
        }
        if (f.passed == false) Quiet(stringResource(R.string.abi_not_passed), Modifier.padding(top = 8.dp))

        Spacer(Modifier.height(32.dp))
        AbiGoals(f.next, today)
        Spacer(Modifier.height(24.dp))
        PageLine()
        Spacer(Modifier.height(20.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f).padding(bottom = 6.dp)) {
                Text(stringResource(R.string.abi_if), style = MaterialTheme.typography.bodyLarge)
                val d = points - f.points
                Quiet(if (d == 0) stringResource(R.string.abi_if_hint) else pluralStringResource(R.plurals.abi_diff, kotlin.math.abs(d), points, (if (d > 0) "+" else "−") + kotlin.math.abs(d)))
            }
            Text(grade(points), style = SchoolFonts.display(56).merge(SchoolTokens.Tabular), color = if (points == f.points) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.primary, maxLines = 1)
        }
        val label = stringResource(R.string.abi_if)
        // From the pass mark to the maximum; the forecast itself is always inside.
        val from = minOf(AbiRules.PassPoints, f.points)
        Slider(
            points.toFloat(), { points = Math.round(it) }, valueRange = from.toFloat()..f.maxPoints.toFloat(),
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
        )
        Row {
            Quiet(from.toString(), Modifier.weight(1f))
            Quiet(f.maxPoints.toString())
        }
        Spacer(Modifier.height(24.dp))
        f.courses?.let { (p, m) -> PageLine(); Part(stringResource(R.string.abi_courses), p, m) }
        f.exams?.let { (p, m) -> PageLine(); Part(stringResource(R.string.abi_exams), p, m); PageLine() }
        Spacer(Modifier.height(14.dp))
        if (problem != null) {
            Quiet(problemText(problem))
            if (problem == AbiState.Problem.LinkRejected) { Spacer(Modifier.height(8.dp)); AbiLinkField(onLink) }
            else TextButton(onClick = onRetry) { Text(stringResource(R.string.school_retry)) }
        }
        if (f.at > 0) {
            val t = Instant.ofEpochMilli(f.at).atZone(ZoneId.systemDefault())
            val fmt = if (t.toLocalDate() == today) "H:mm" else "d.\u00A0M. H:mm"
            Text(
                stringResource(R.string.abi_read_at, t.format(DateTimeFormatter.ofPattern(fmt, locale))),
                style = MaterialTheme.typography.bodyMedium.merge(SchoolTokens.Tabular), color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun Part(name: String, points: Int, max: Int) {
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Quiet(stringResource(R.string.abi_points, points, max))
    }
}

@Composable
internal fun problemText(p: AbiState.Problem) = stringResource(
    when (p) {
        AbiState.Problem.Offline -> R.string.abi_offline
        AbiState.Problem.LinkRejected -> R.string.abi_rejected
        AbiState.Problem.Unreadable -> R.string.abi_unreadable
    }
)

/** Where the private link is pasted, once per device. It is kept encrypted and never shown again. */
@Composable
internal fun AbiLinkField(onLink: (String?) -> Boolean) {
    var text by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    Quiet(stringResource(R.string.abi_link_info))
    Spacer(Modifier.height(12.dp))
    OutlinedTextField(
        text, { text = it.trim(); wrong = false }, label = { Text(stringResource(R.string.abi_link)) }, singleLine = true, isError = wrong,
        supportingText = if (wrong) ({ Text(stringResource(R.string.abi_link_wrong)) }) else null, modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(8.dp))
    Button(onClick = { if (onLink(text)) text = "" else wrong = true }, enabled = text.isNotBlank()) { Text(stringResource(R.string.add_save)) }
}

/** In the school settings: is there a link, paste one, forget it. */
@Composable
fun AbiSettings() {
    val repo: AbiRepository = koinInject()
    val state by repo.state.collectAsState()
    Text(stringResource(R.string.abi_settings), style = MaterialTheme.typography.titleMedium)
    Spacer(Modifier.height(4.dp))
    if (state == AbiState.NoLink) AbiLinkField(repo::setLink)
    else {
        Quiet(stringResource(R.string.abi_link_saved))
        TextButton(onClick = { repo.setLink(null) }) { Text(stringResource(R.string.abi_link_forget)) }
    }
}
