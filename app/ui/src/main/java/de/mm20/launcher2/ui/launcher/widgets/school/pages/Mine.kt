package de.mm20.launcher2.ui.launcher.widgets.school.pages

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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import de.mm20.launcher2.schoolbrief.Feed
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.launcher.widgets.WidgetsVM
import de.mm20.launcher2.ui.launcher.widgets.school.SchoolBriefVM
import de.mm20.launcher2.ui.launcher.widgets.school.SchoolCard
import de.mm20.launcher2.ui.launcher.widgets.school.SchoolFonts
import de.mm20.launcher2.ui.launcher.widgets.school.WeekStrip
import de.mm20.launcher2.widgets.WeekWidget
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * The top of "Moje" (round 42): what the page is, the way to change it, and the week, unless the user's own
 * widgets already have it.
 */
@Composable
internal fun MineHeader(parentId: String, onEdit: () -> Unit) {
    val widgets by viewModel<WidgetsVM>(key = "widgets-column-$parentId", factory = WidgetsVM.Factory(parentId)).widgets.collectAsState()
    val brief: SchoolBriefVM = viewModel(key = "school-brief")
    val feed by brief.feed.collectAsState(null)
    val now by brief.now.collectAsState(LocalDateTime.now())
    // While the widgets load the list is empty: no week yet, so it does not come and go.
    MineHeaderContent(feed.takeIf { widgets.isNotEmpty() && widgets.none { it is WeekWidget } }, now.toLocalDate(), onEdit)
}

@Composable
internal fun MineHeaderContent(week: Feed?, today: LocalDate, onEdit: () -> Unit) {
    val ink = MaterialTheme.colorScheme.onSurface
    Column(Modifier.widthIn(max = 900.dp).fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.panel_title), style = SchoolFonts.serifDisplay(44), color = ink, modifier = Modifier.weight(1f))
            Box(
                Modifier.heightIn(min = 48.dp).clip(CircleShape).background(ink.copy(alpha = 0.12f)).clickable(role = Role.Button, onClick = onEdit).padding(horizontal = 20.dp),
                contentAlignment = Alignment.Center,
            ) { Text(stringResource(R.string.panel_edit), style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium), color = ink) }
        }
        if (week != null) {
            SchoolCard { WeekStrip(week, today) }
            Spacer(Modifier.height(12.dp))
        }
    }
}
