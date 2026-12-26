package de.mm20.launcher2.ui.launcher.widgets.school.pages

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import de.mm20.launcher2.schoolbrief.BriefLogic
import de.mm20.launcher2.schoolbrief.SchoolTask
import de.mm20.launcher2.schoolbrief.TaskRow
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.launcher.widgets.school.SchoolBriefVM
import de.mm20.launcher2.ui.launcher.widgets.school.SchoolFonts
import de.mm20.launcher2.ui.launcher.widgets.school.SchoolTokens
import de.mm20.launcher2.ui.launcher.widgets.school.dueLabel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.LocalDate
import java.util.UUID

/** A document for a meeting: its name, its link, and whether it was read. */
@Serializable
internal data class Doc(val id: String, val title: String, val url: String, val read: Boolean = false)

/**
 * Links to documents (JezoDrive, or anything with an https link) for an appointment, on the phone only (round
 * 42). JezoDrive's own list needs its login, which its server does not allow from the launcher yet.
 */
internal object DocStore {
    private const val Prefs = "school_docs"
    /** Documents that belong to no appointment. */
    const val Loose = ""
    private const val MaxMeetings = 30
    private val json = Json { ignoreUnknownKeys = true }
    private val state = MutableStateFlow<Map<String, List<Doc>>?>(null)

    @Synchronized
    fun all(context: Context): StateFlow<Map<String, List<Doc>>?> {
        if (state.value == null) state.value = runCatching {
            json.decodeFromString<Map<String, List<Doc>>>(prefs(context).getString("docs", null) ?: "{}")
        }.getOrDefault(emptyMap())
        return state
    }

    @Synchronized
    fun save(context: Context, meeting: String, doc: Doc) = change(context, meeting) { list ->
        if (list.any { it.id == doc.id }) list.map { if (it.id == doc.id) doc else it } else list + doc
    }

    @Synchronized
    fun remove(context: Context, meeting: String, id: String) = change(context, meeting) { list -> list.filter { it.id != id } }

    private fun change(context: Context, meeting: String, f: (List<Doc>) -> List<Doc>) {
        val now = all(context).value.orEmpty()
        val list = f(now[meeting].orEmpty())
        // The meeting that changed goes last, so the oldest ones are dropped first; the loose ones always stay.
        val rest = (now - meeting).entries.toList()
        val kept = rest.filter { it.key == Loose } + rest.filter { it.key != Loose }.takeLast(MaxMeetings - 1)
        val next = kept.associate { it.key to it.value } + if (list.isEmpty()) emptyMap() else mapOf(meeting to list)
        state.value = next
        prefs(context).edit().putString("docs", json.encodeToString(next)).apply()
    }

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(Prefs, Context.MODE_PRIVATE)

    /**
     * An appointment's own key: name and day, not its id, because one added on the phone gets another id as soon
     * as Schoolhelp has it.
     */
    fun key(t: SchoolTask) = "${t.title.trim().lowercase()}|${t.due}"

    /** Everything that belongs to no appointment in [shown]: never assigned, over, or renamed since. */
    fun loose(all: Map<String, List<Doc>>, shown: Set<String>): List<Pair<String, Doc>> =
        all.filterKeys { it !in shown }.flatMap { (k, l) -> l.map { k to it } }

    /** Only real web links: "https://…" with a host. */
    fun link(text: String): String? = text.trim().takeIf { t ->
        t.startsWith("https://", ignoreCase = true) && t.none { it.isWhitespace() } && runCatching { java.net.URI(t).host }.getOrNull()?.contains('.') == true
    }
}

@Composable
internal fun MeetingPage(id: String?, onOpenSchoolhelp: () -> Unit, onClose: () -> Unit) {
    val vm: SchoolBriefVM = viewModel(key = "school-brief")
    val context = LocalContext.current
    val feed by vm.feed.collectAsState(null)
    val docs by remember { DocStore.all(context) }.collectAsState()
    val today = LocalDate.now()
    val meetings = remember(feed, today) { feed?.let { BriefLogic.visibleTasks(it.tasks, today) }.orEmpty().filter { it.task.kind == SchoolTask.Appointment } }
    // Null = the one the page was opened for, else the next one; "" = the documents without an appointment.
    var chosen by rememberSaveable { mutableStateOf<String?>(null) }
    val meeting = when (chosen) {
        null -> meetings.find { it.task.id == id } ?: meetings.firstOrNull()
        else -> meetings.find { DocStore.key(it.task) == chosen }
    }
    val loose = DocStore.loose(docs.orEmpty(), meetings.map { DocStore.key(it.task) }.toSet())
    val shown = meeting?.let { m -> DocStore.key(m.task).let { k -> docs?.get(k).orEmpty().map { k to it } } } ?: loose
    // Where a document is kept; a new one goes to the appointment on screen.
    fun home(d: Doc) = shown.find { it.second.id == d.id }?.first ?: meeting?.let { DocStore.key(it.task) } ?: DocStore.Loose
    var editing by rememberSaveable(stateSaver = DocSaver) { mutableStateOf<Doc?>(null) }
    MeetingContent(
        meeting, meetings.filter { it != meeting }, shown.map { it.second }, today, looseCount = if (meeting == null) 0 else loose.size,
        onOpen = { d -> runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(d.url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } },
        onRead = { d -> DocStore.save(context, home(d), d.copy(read = !d.read)) },
        onEdit = { editing = it }, onAdd = { editing = Doc(UUID.randomUUID().toString(), "", "") },
        onMeeting = { chosen = it }, onSchoolhelp = onOpenSchoolhelp, onClose = onClose,
    )
    editing?.let { d ->
        DocSheet(d, onSave = { DocStore.save(context, home(d), it); editing = null }, onRemove = { DocStore.remove(context, home(d), d.id); editing = null }, onDismiss = { editing = null })
    }
}

private val DocSaver = androidx.compose.runtime.saveable.listSaver<Doc?, Any>(
    save = { d -> if (d == null) emptyList() else listOf(d.id, d.title, d.url, d.read) },
    restore = { l -> if (l.size < 4) null else Doc(l[0] as String, l[1] as String, l[2] as String, l[3] as Boolean) },
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun MeetingContent(
    meeting: TaskRow?, others: List<TaskRow>, docs: List<Doc>, today: LocalDate, looseCount: Int = 0,
    onOpen: (Doc) -> Unit = {}, onRead: (Doc) -> Unit = {}, onEdit: (Doc) -> Unit = {}, onAdd: () -> Unit = {},
    onMeeting: (String) -> Unit = {}, onSchoolhelp: () -> Unit = {}, onClose: () -> Unit = {},
) {
    val next = docs.firstOrNull { !it.read }
    PageFrame(
        small = meeting?.let { dueLabel(it.due, today, it.task.time).replaceFirstChar { c -> c.titlecase() } },
        title = meeting?.task?.title ?: stringResource(R.string.docs_title), onClose = onClose,
        bottom = {
            if (next != null) {
                WideInk(stringResource(R.string.docs_open, next.title)) { onOpen(next) }
                QuietInk(stringResource(R.string.docs_add), onClick = onAdd)
            } else WideInk(stringResource(R.string.docs_add), onClick = onAdd)
        },
    ) {
        Quiet(
            if (docs.isEmpty()) stringResource(R.string.docs_empty) else stringResource(R.string.docs_read, docs.count { it.read }, docs.size),
            Modifier.padding(top = 10.dp, bottom = 22.dp),
        )
        val card = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.09f)
        for (d in docs) {
            Row(
                Modifier.padding(bottom = 10.dp).fillMaxWidth().heightIn(min = 80.dp).clip(RoundedCornerShape(26.dp)).background(card)
                    .combinedClickable(role = Role.Button, onLongClickLabel = stringResource(R.string.docs_edit), onLongClick = { onEdit(d) }) { onOpen(d) }
                    .padding(start = 20.dp, end = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f).padding(vertical = 14.dp)) {
                    Text(d.title, style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp, fontWeight = FontWeight.Medium), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(host(d.url), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.width(12.dp))
                TickCircle(R.drawable.check_24px, d.title, d.read) { onRead(d) }
            }
        }
        if (docs.isNotEmpty()) Text(stringResource(R.string.docs_hold), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (meeting != null) TextButton(onClick = onSchoolhelp) { Text(stringResource(R.string.add_open_schoolhelp)) }
        if (others.isNotEmpty() || looseCount > 0) {
            Spacer(Modifier.height(20.dp))
            Text(stringResource(R.string.docs_others), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            for (o in others) Row(
                Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(SchoolTokens.ItemRadius)).clickable(role = Role.Button) { onMeeting(DocStore.key(o.task)) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(o.task.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Spacer(Modifier.width(12.dp))
                Quiet(dueLabel(o.due, today, o.task.time))
            }
            if (looseCount > 0) Row(
                Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(SchoolTokens.ItemRadius)).clickable(role = Role.Button) { onMeeting(DocStore.Loose) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.docs_loose), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                Quiet(looseCount.toString())
            }
        }
    }
}

private fun host(url: String) = runCatching { java.net.URI(url).host }.getOrNull().orEmpty().removePrefix("www.")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DocSheet(doc: Doc, onSave: (Doc) -> Unit, onRemove: () -> Unit, onDismiss: () -> Unit) {
    var title by rememberSaveable { mutableStateOf(doc.title) }
    var url by rememberSaveable { mutableStateOf(doc.url) }
    val link = DocStore.link(url)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 24.dp)) {
            Text(stringResource(if (doc.url.isEmpty()) R.string.docs_add else R.string.docs_edit), style = SchoolFonts.serifDisplay(26))
            Spacer(Modifier.height(16.dp))
            OutlinedTextField(title, { title = it.take(120) }, label = { Text(stringResource(R.string.add_name)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                url, { url = it.trim().take(2000) }, label = { Text(stringResource(R.string.docs_link)) }, singleLine = true,
                isError = url.isNotEmpty() && link == null,
                supportingText = if (url.isNotEmpty() && link == null) ({ Text(stringResource(R.string.docs_link_wrong)) }) else null,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(16.dp))
            Row {
                Button(onClick = { onSave(doc.copy(title = title.trim(), url = link!!)) }, enabled = title.isNotBlank() && link != null) { Text(stringResource(R.string.add_save)) }
                Spacer(Modifier.weight(1f))
                if (doc.url.isNotEmpty()) TextButton(onClick = onRemove) { Text(stringResource(R.string.habits_delete)) }
            }
        }
    }
}
