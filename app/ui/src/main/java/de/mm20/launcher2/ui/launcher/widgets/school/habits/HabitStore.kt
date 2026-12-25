package de.mm20.launcher2.ui.launcher.widgets.school.habits

import android.content.Context
import android.util.Log
import de.mm20.launcher2.schoolbrief.BriefRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.LocalDate
import java.util.UUID

/**
 * The habits, on the phone (preferences "school_habits", JSON), one list for the whole app: the home
 * tile, the expanded view and "Môj deň" all read [habits]. Every change is saved at once and copied to
 * Schoolhelp a little later ([HabitSync]).
 */
object HabitStore {
    private const val Prefs = "school_habits"
    private var context: Context? = null
    private val state = MutableStateFlow<List<Habit>>(emptyList())

    val habits: StateFlow<List<Habit>> get() = state.asStateFlow()

    private var previewing = false

    /** Screenshots and previews: these habits, nothing read or saved. */
    internal fun preview(list: List<Habit>) {
        previewing = true
        state.value = list
    }

    /** Reads the saved habits once per process. */
    @Synchronized
    fun load(context: Context) {
        if (this.context != null || previewing) return
        this.context = context.applicationContext
        state.value = runCatching { decode(prefs()?.getString("habits", null)) }
            .onFailure { Log.w("Habits", "unreadable habits", it) }
            .getOrDefault(emptyList())
        // The evening nudge's alarm does not survive a reboot; the launcher starts right after one.
        HabitReminder.load(context)
        HabitReminder.schedule(context)
    }

    private fun prefs() = context?.getSharedPreferences(Prefs, Context.MODE_PRIVATE)

    private fun change(f: (List<Habit>) -> List<Habit>) {
        val next = f(state.value)
        state.value = next
        prefs()?.edit()?.putString("habits", encode(next))?.apply()
        context?.let {
            HabitSync.schedule(it)
            HabitReminder.refreshIfShown(it)
        }
    }

    fun toggle(id: String, day: LocalDate = LocalDate.now()) = change { list -> list.map { if (it.id == id) HabitRules.toggle(it, day) else it } }

    fun add(name: String, icon: String, days: Set<DayOfWeek>, goal: String, yearTarget: Int?) = change { list ->
        list + Habit(UUID.randomUUID().toString(), name.trim(), icon, days, goal.trim(), yearTarget, created = LocalDate.now())
    }

    fun update(h: Habit) = change { list -> list.map { if (it.id == h.id) h else it } }

    fun delete(id: String) = change { list -> list.filter { it.id != id } }

    fun move(id: String, by: Int) = change { list ->
        val i = list.indexOfFirst { it.id == id }
        val j = (i + by).coerceIn(0, list.lastIndex)
        if (i < 0 || i == j) list else list.toMutableList().apply { add(j, removeAt(i)) }
    }

    internal fun encode(list: List<Habit>): String = JSONArray().apply {
        for (h in list) put(
            JSONObject()
                .put("id", h.id).put("name", h.name).put("icon", h.icon)
                .put("days", JSONArray(h.days.map { it.value }.sorted()))
                .put("goal", h.goal).put("target", h.yearTarget ?: 0)
                .put("created", h.created.toString())
                .put("done", JSONArray(h.done.map { it.toString() }.sorted()))
        )
    }.toString()

    internal fun decode(raw: String?): List<Habit> {
        if (raw.isNullOrBlank()) return emptyList()
        val arr = JSONArray(raw)
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val days = o.optJSONArray("days")?.let { a -> (0 until a.length()).mapNotNull { runCatching { DayOfWeek.of(a.getInt(it)) }.getOrNull() } }
                ?.toSet()?.ifEmpty { null } ?: DayOfWeek.entries.toSet()
            val done = o.optJSONArray("done")?.let { a -> (0 until a.length()).mapNotNull { runCatching { LocalDate.parse(a.getString(it)) }.getOrNull() } }
                ?.toSet().orEmpty()
            Habit(
                id = o.optString("id").ifEmpty { UUID.randomUUID().toString() },
                name = o.optString("name"),
                icon = o.optString("icon").takeIf { it in HabitIcons.keys } ?: HabitIcons.Default,
                days = days,
                goal = o.optString("goal"),
                yearTarget = o.optInt("target", 0).takeIf { it > 0 },
                created = runCatching { LocalDate.parse(o.optString("created")) }.getOrDefault(LocalDate.now()),
                done = done,
            )
        }
    }
}

/**
 * Round 37 (user: habits also in Schoolhelp): one note per year, "Návyky 2027" in the private Fach
 * "Návyky", rewritten 30 s after the last change. Schoolhelp has no habit feature; a note is what the
 * student and their Claude chat can read. Runs through the launcher's existing Schoolhelp client
 * ([BriefRepository.schoolhelpAction]), so the connection code is untouched. Offline or logged out: it
 * tries again at the next change or the next launch.
 */
object HabitSync {
    const val Folder = "Návyky"
    private const val DelayMs = 30_000L
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    private var folderReady = false

    /** When the note was last written (ms), or 0; and the last problem, for the expanded view. */
    val lastSynced = MutableStateFlow(0L)
    val lastProblem = MutableStateFlow<String?>(null)

    fun noteName(year: Int) = "Návyky $year"

    @Synchronized
    fun schedule(context: Context, delayMs: Long = DelayMs) {
        val app = context.applicationContext
        job?.cancel()
        job = scope.launch {
            delay(delayMs)
            push(app)
        }
    }

    private suspend fun push(context: Context) {
        val prefs = context.getSharedPreferences("school_habits", Context.MODE_PRIVATE)
        val habits = HabitStore.habits.value
        val today = LocalDate.now()
        val html = HabitRules.noteHtml(habits, today)
        // Same content as last time (also the date line): nothing to write.
        val hash = html.hashCode()
        if (prefs.getInt("synced_hash", 0) == hash && prefs.getInt("synced_year", 0) == today.year) {
            lastSynced.value = prefs.getLong("synced_at", 0L)
            return
        }
        if (habits.isEmpty() && prefs.getInt("synced_year", 0) == 0) return
        val brief = runCatching { org.koin.core.context.GlobalContext.get().get<BriefRepository>() }.getOrNull() ?: return
        val name = noteName(today.year)
        runCatching {
            if (!folderReady) {
                val folders = brief.schoolhelpAction("list_folders", buildJsonObject { put("limit", 200) })
                val names = folders["items"]?.jsonArray?.mapNotNull { (it.jsonObject["name"] as? JsonPrimitive)?.contentOrNull }.orEmpty()
                if (Folder !in names) brief.schoolhelpAction("notes.create_folder", buildJsonObject { put("name", Folder) })
                folderReady = true
            }
            // Replacing needs the note's version; no version = the note does not exist yet.
            val version = runCatching {
                brief.schoolhelpAction("read_note", buildJsonObject { put("folder", Folder); put("name", name); put("format", "outline"); put("limit", 200) })
            }.getOrNull()?.get("version")?.let { (it as? JsonPrimitive)?.contentOrNull }
            brief.schoolhelpAction("write_note", buildJsonObject {
                put("folder", Folder); put("name", name); put("html", html)
                version?.let { put("base_version", it) }
            })
            if (version == null) {
                brief.schoolhelpAction("notes.set_context", buildJsonObject {
                    put("folder", Folder); put("name", name)
                    put("about", "Návyky a ciele študenta na rok ${today.year} a ich plnenie po dňoch, zapisuje spúšťač v telefóne.")
                    put("sources", buildJsonArray { add(buildJsonObject { put("kind", "other"); put("ref", "Spúšťač: sledovanie návykov") }) })
                })
            }
        }.onSuccess {
            val now = System.currentTimeMillis()
            prefs.edit().putInt("synced_hash", hash).putInt("synced_year", today.year).putLong("synced_at", now).apply()
            lastSynced.value = now
            lastProblem.value = null
        }.onFailure {
            Log.w("Habits", "Schoolhelp sync failed", it)
            lastProblem.value = it.message?.take(120) ?: it.javaClass.simpleName
        }
    }
}
