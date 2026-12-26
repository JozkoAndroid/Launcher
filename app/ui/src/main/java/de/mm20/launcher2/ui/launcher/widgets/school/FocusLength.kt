package de.mm20.launcher2.ui.launcher.widgets.school

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.launcher.widgets.school.pages.RoundButton

/** The offered lengths and, last, an own one (round 43): it opens [LengthDialog] and then shows what was set. */
@Composable
internal fun LengthPicker(offered: List<Int>, minutes: Int, onMinutes: (Int) -> Unit) {
    var asking by rememberSaveable { mutableStateOf(false) }
    val own = minutes !in offered
    Segmented(
        offered.map { it to stringResource(R.string.day_minutes, it) } +
            (Own to if (own) stringResource(R.string.day_minutes, minutes) else stringResource(R.string.focus_own)),
        if (own) Own else minutes, { if (it == Own) asking = true else onMinutes(it) }, Modifier.fillMaxWidth(), equal = true,
    )
    if (asking) LengthDialog(minutes, onPick = { onMinutes(it); asking = false }, onDismiss = { asking = false })
}

private const val Own = -1

@Composable
internal fun LengthDialog(minutes: Int, onPick: (Int) -> Unit, onDismiss: () -> Unit) {
    var value by rememberSaveable { mutableIntStateOf(minutes) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.focus_own_title)) },
        text = { LengthContent(value) { value = it } },
        confirmButton = { TextButton(onClick = { onPick(value) }) { Text(stringResource(R.string.focus_own_set)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) } },
    )
}

/** The slider goes in steps of five, the buttons to the minute. */
@Composable
internal fun LengthContent(value: Int, onValue: (Int) -> Unit) {
    val title = stringResource(R.string.focus_own_title)
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RoundButton(R.drawable.remove_24px, stringResource(R.string.focus_shorter)) { onValue(FocusLength.clamp(value - 1)) }
            Text(
                stringResource(R.string.day_minutes, value), style = SchoolFonts.display(40).merge(SchoolTokens.Tabular),
                textAlign = TextAlign.Center, maxLines = 1, softWrap = false, modifier = Modifier.weight(1f),
            )
            RoundButton(R.drawable.add_24px, stringResource(R.string.focus_longer)) { onValue(FocusLength.clamp(value + 1)) }
        }
        Slider(
            value.toFloat(), { onValue(FocusLength.snap(it)) }, valueRange = FocusLength.Min.toFloat()..FocusLength.Max.toFloat(),
            modifier = Modifier.semantics { contentDescription = title },
        )
    }
}

internal object FocusLength {
    const val Min = 5
    const val Max = 180
    fun clamp(m: Int) = m.coerceIn(Min, Max)
    fun snap(m: Float) = clamp(Math.round(m / 5) * 5)
}
