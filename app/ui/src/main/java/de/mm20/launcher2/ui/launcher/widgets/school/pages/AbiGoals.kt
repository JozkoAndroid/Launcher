package de.mm20.launcher2.ui.launcher.widgets.school.pages

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.mm20.launcher2.schoolbrief.AbiGoal
import de.mm20.launcher2.schoolbrief.AbiNext
import de.mm20.launcher2.schoolbrief.AbiRules
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.launcher.widgets.school.SchoolTokens
import de.mm20.launcher2.ui.launcher.widgets.school.habits.reducedMotion
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private const val Shown = 3

/** What to get in the next grade (round 44): per subject one line, a tap shows every possible grade. */
@Composable
internal fun AbiGoals(next: AbiNext?, today: LocalDate, first: String? = null) {
    val locale = LocalConfiguration.current.locales[0]
    Text(stringResource(R.string.abi_next), style = MaterialTheme.typography.titleLarge)
    if (next == null) { Quiet(stringResource(R.string.abi_next_none), Modifier.padding(top = 4.dp)); return }
    // Computed when Abi-Stand was last open: older than today is said.
    val day = remember(next.computedAt) { runCatching { OffsetDateTime.parse(next.computedAt).atZoneSameInstant(ZoneId.systemDefault()).toLocalDate() }.getOrNull() }
    if (day != null && day.isBefore(today)) Quiet(stringResource(R.string.abi_next_day, day.format(DateTimeFormatter.ofPattern("d.\u00A0MMMM", locale))), Modifier.padding(top = 4.dp))
    Spacer(Modifier.height(12.dp))
    val goals = remember(next) { AbiRules.goals(next) }
    var all by rememberSaveable { mutableStateOf(false) }
    var open by rememberSaveable { mutableStateOf(first) }
    val calm = reducedMotion()
    Column(if (calm) Modifier else Modifier.animateContentSize()) {
        for (g in if (all) goals else goals.take(Shown)) {
            PageLine()
            val on = open == g.subject.name
            Goal(g) { open = if (on) null else g.subject.name }
            if (on) for (k in g.subject.kinds) Outcomes(k, g.subject, next.total)
        }
        PageLine()
    }
    val more = goals.size - Shown
    if (more > 0) TextButton(onClick = { all = !all }) { Text(if (all) stringResource(R.string.fn_less) else stringResource(R.string.home_more, more)) }
}

/** What the next grade has to be, in one sentence. */
@Composable
internal fun goalText(g: AbiGoal): String {
    // "Na 5 treba aspoň 3, na 8 aspoň 9": passing first, then the next better half-year.
    val pass = when {
        g.pass == null -> stringResource(R.string.abi_next_pass_no)
        g.pass!! > 0 -> stringResource(R.string.abi_next_need, AbiRules.PassTerm, g.pass!!)
        else -> null
    }
    val up = g.up?.takeIf { !g.passFirst }?.let { stringResource(if (pass == null) R.string.abi_next_need else R.string.abi_next_need_also, g.upTo ?: 0, it) }
    return listOfNotNull(pass, up).joinToString(", ").ifEmpty { stringResource(R.string.abi_next_top) }
}

@Composable
private fun Goal(g: AbiGoal, onClick: () -> Unit) {
    val s = g.subject
    val where = s.now?.let { stringResource(R.string.abi_next_now, s.term, it) } ?: stringResource(R.string.abi_next_new, s.term)
    val line = goalText(g)
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).clickable(role = Role.Button, onClick = onClick).padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(s.name, style = MaterialTheme.typography.titleMedium)
            Quiet(listOfNotNull(g.kind, where).joinToString(", "))
            Text(line, style = MaterialTheme.typography.bodyLarge.merge(SchoolTokens.Tabular))
        }
        g.gain?.takeIf { it > 0 && !g.passFirst }?.let {
            Spacer(Modifier.width(12.dp))
            Text(stringResource(R.string.abi_next_gain, it), style = MaterialTheme.typography.bodyLarge.merge(SchoolTokens.Tabular), fontWeight = FontWeight.SemiBold)
        }
    }
}

/** Every grade there is, best first: what the half-year and the Abitur become. */
@Composable
private fun Outcomes(k: AbiNext.Kind, s: AbiNext.Subject, total: Int?) {
    val locale = LocalConfiguration.current.locales[0]
    val body = MaterialTheme.typography.bodyLarge.merge(SchoolTokens.Tabular)
    @Composable fun line(a: String, b: String, c: String, strong: Boolean, head: Boolean = false) = Row(Modifier.fillMaxWidth().padding(vertical = if (head) 4.dp else 6.dp)) {
        val color = if (head) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
        val style = if (head) MaterialTheme.typography.bodyMedium else body
        for ((t, w) in listOf(a to 1f, b to 0.8f, c to 1.2f)) Text(t, style = style, color = color, fontWeight = if (strong) FontWeight.SemiBold else null, modifier = Modifier.weight(w))
    }
    Column(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
        line(k.name ?: stringResource(R.string.abi_next_get), s.term, stringResource(R.string.abi_title), false, head = true)
        for (r in k.rows.sortedByDescending { it.from }) {
            val d = if (r.total != null && total != null) r.total!! - total else 0
            line(
                if (r.from == r.to) "${r.from}" else "${r.from}\u2013${r.to}", "${r.term}",
                (r.grade?.let { String.format(locale, "%.1f", it) } ?: "-") + if (d == 0) "" else "  " + (if (d > 0) "+" else "\u2212") + kotlin.math.abs(d),
                strong = r.term == s.now,
            )
        }
    }
}
