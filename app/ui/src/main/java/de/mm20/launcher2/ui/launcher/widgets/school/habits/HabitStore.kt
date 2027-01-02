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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import org.json.JSONArray
import java.time.DayOfWeek
import java.time.LocalDate
import java.util.UUID

/**
 * The habits, on the phone (preferences "school_habits"), one state for the whole app: the home tile, the
 * full view, "Môj deň", the weekend nudge and the brief all read [habits]. Every change is saved at once
 * and merged with Schoolhelp a little later ([HabitSync]); what other devices changed comes in the same way.
 */
object HabitStore {
    private const val Prefs = "school_habits"
    private const val KeyState = "state_v2"
    private var context: Context? = null
    private val state = MutableStateFlow(HabitState())
    private val list = MutableStateFlow<List<Habit>>(emptyList())

    /** The habits in order; updated in the same call as every change (no lag of a frame). */
    val habits: StateFlow<List<Habit>> = list.asStateFlow()

    internal fun current(): HabitState = state.value

    private var previewing = false

    /** Screenshots and previews: these habits, nothing read or saved. */
    internal fun preview(list: List<Habit>) {
        previewing = true
        state.value = HabitState(list)
        this.list.value = list
    }

    /** Reads the saved habits once per process, then fetches what other devices changed. */
    @Synchronized
    fun load(context: Context) {
        if (this.context != null || previewing) return
        this.context = context.applicationContext
        val prefs = prefs()
        state.value = runCatching {
            prefs?.getString(KeyState, null)?.let { HabitSyncData.decode(it) }
                // Round 37's format (one night old): the list only.
                ?: HabitState(decodeV1(prefs?.getString("habits", null)))
        }.onFailure { Log.w("Habits", "unreadable habits", it) }.getOrDefault(HabitState())
        list.value = state.value.habits
        // The evening nudge's alarm does not survive a reboot; the launcher starts right after one.
        HabitReminder.load(context)
        HabitReminder.schedule(context)
        HabitSync.pullSoon(context, force = true)
        publishBriefContext()
    }

    private fun prefs() = context?.getSharedPreferences(Prefs, Context.MODE_PRIVATE)

    private fun save(s: HabitState) {
        state.value = s
        list.value = s.habits
        prefs()?.edit()?.putString(KeyState, HabitSyncData.encode(s))?.apply()
    }

    @Synchronized
    private fun change(f: (HabitState) -> HabitState) {
        save(f(state.value))
        context?.let {
            HabitSync.schedule(it)
            HabitReminder.refreshIfShown(it)
        }
        publishBriefContext()
    }

    /**
     * A merge brought changes from another device: saved, shown, nothing sent back (the sync does that).
     * Merged once more with the state of this moment: a tick made while the sync ran is newer and stays.
     */
    @Synchronized
    internal fun replaceFromSync(s: HabitState) {
        save(HabitSyncData.merge(state.value, s))
        context?.let { HabitReminder.refreshIfShown(it) }
        publishBriefContext()
    }

    /** Before a merge: a habit made on both devices is one habit ([HabitSyncData.adopt]). */
    @Synchronized
    internal fun adopt(remote: HabitState) {
        val s = HabitSyncData.adopt(state.value, remote)
        if (s == state.value) return
        val renamed = state.value.habits.zip(s.habits).filter { (a, b) -> a.id != b.id }.associate { (a, b) -> a.id to b.id }
        save(s)
        context?.let { HabitReminder.set(it, HabitReminder.settings.value.renamed(renamed)) }
    }

    private fun now() = System.currentTimeMillis()

    fun toggle(id: String, day: LocalDate = LocalDate.now()) = change { s ->
        s.copy(habits = s.habits.map { if (it.id == id) HabitRules.toggle(it, day, now()) else it })
    }

    fun add(name: String, icon: String, days: Set<DayOfWeek>, goal: String, monthTarget: Int?) = change { s ->
        val h = Habit(UUID.randomUUID().toString(), name.trim(), icon, days, goal.trim(), monthTarget, created = LocalDate.now(), edited = now())
        s.copy(habits = s.habits + h, orderAt = now())
    }

    fun update(h: Habit) = change { s -> s.copy(habits = s.habits.map { if (it.id == h.id) h.copy(edited = now()) else it }) }

    fun delete(id: String) = change { s -> s.copy(habits = s.habits.filter { it.id != id }, deleted = s.deleted + (id to now()), orderAt = now()) }

    fun move(id: String, by: Int) = change { s ->
        val list = s.habits
        val i = list.indexOfFirst { it.id == id }
        val j = (i + by).coerceIn(0, list.lastIndex)
        if (i < 0 || i == j) s else s.copy(habits = list.toMutableList().apply { add(j, removeAt(i)) }, orderAt = now())
    }

    /** Hands today's habits to the brief writer, so the Prehľad can mention one (round 38). */
    private fun publishBriefContext() {
        if (previewing) return
        val text = HabitRules.briefContext(state.value.habits, LocalDate.now())
        runCatching { org.koin.core.context.GlobalContext.get().get<BriefRepository>().setHabitContext(text) }
    }

    /** Round 37's storage (org.json list), read once when upgrading. */
    private fun decodeV1(raw: String?): List<Habit> {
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
                // The yearly number of round 37 does not carry over as a monthly one.
                monthTarget = null,
                created = runCatching { LocalDate.parse(o.optString("created")) }.getOrDefault(LocalDate.now()),
                done = done,
            )
        }
    }
}

/** One Schoolhelp action ([BriefRepository.schoolhelpAction]); a fake one in the tests. */
internal typealias SchoolhelpCall = suspend (action: String, arguments: JsonObject) -> JsonObject

/**
 * Round 38 (user: "sync across my tablet and my phone"): two notes in the private Fach "Návyky":
 * "Návyky dáta" holds the state as one token ([HabitSyncData]); every launcher reads it, merges, and
 * writes it back when its merge differs. "Návyky <year>" is the readable summary for the student and
 * Claude. All through the launcher's existing Schoolhelp client ([BriefRepository.schoolhelpAction]), so
 * the connection code is untouched. Runs 20 s after a change, at start and when the launcher comes back
 * (at most once a minute); offline or logged out it simply tries again then.
 */
object HabitSync {
    const val Folder = "Návyky"
    // No dash in the name: a name Schoolhelp might normalize would never be found again.
    const val DataNote = "Návyky dáta"
    private const val PushDelayMs = 20_000L
    private const val PullEveryMs = 60_000L
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private var pushJob: Job? = null
    private var lastPull = 0L
    internal var folderReady = false

    /** When Schoolhelp last had the same state (ms), or 0. The last problem: "" = not reachable, else what is wrong. */
    val lastSynced = MutableStateFlow(0L)
    val lastProblem = MutableStateFlow<String?>(null)
    /** A sync is running. */
    internal val busy = MutableStateFlow(false)

    fun noteName(year: Int) = "Návyky $year"

    /** After a change here. */
    @Synchronized
    fun schedule(context: Context, delayMs: Long = PushDelayMs) {
        val app = context.applicationContext
        pushJob?.cancel()
        pushJob = scope.launch {
            delay(delayMs)
            sync(app)
        }
    }

    /** At start and on return: picks up what other devices changed (at most once a minute). */
    fun pullSoon(context: Context, force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!force && now - lastPull < PullEveryMs) return
        lastPull = now
        val app = context.applicationContext
        scope.launch { delay(if (force) 3_000L else 500L); sync(app) }
    }

    private suspend fun sync(context: Context) = mutex.withLock {
        val brief = runCatching { org.koin.core.context.GlobalContext.get().get<BriefRepository>() }.getOrNull() ?: return@withLock
        val prefs = context.getSharedPreferences("school_habits", Context.MODE_PRIVATE)
        DayStore.load(context)
        busy.value = true
        try {
            lastProblem.value = attempt { syncOnce(brief::schoolhelpAction, prefs) }
            if (lastProblem.value == null) {
                val now = System.currentTimeMillis()
                prefs.edit().putLong("synced_at", now).apply()
                lastSynced.value = now
            }
            // On its own (round 48): a problem with one of the two never stops the other.
            DayLogSync.lastProblem.value = attempt { DayLogSync.syncOnce(brief::schoolhelpAction) }
        } finally {
            busy.value = false
        }
    }

    /** Null when it worked, else what is wrong ("" = not reachable). */
    private suspend fun attempt(block: suspend () -> Unit): String? {
        // One retry: a second device may have written between our read and our write (version conflict).
        var attempt = 0
        while (true) {
            val e = runCatching { block() }.exceptionOrNull() ?: return null
            if (e is kotlinx.coroutines.CancellationException) throw e
            Log.w("Habits", "Schoolhelp sync failed", e)
            // Round 45: a refusal used to read "will be saved when it is available", so nobody saw that nothing was ever saved.
            if (attempt++ >= 1 || e is UnreadableHabits) return if (e is java.io.IOException) "" else e.message?.take(160) ?: e.javaClass.simpleName
            delay(1_500L)
        }
    }

    /** False = there is no Fach and nothing to put in it: an empty one is not created. */
    internal suspend fun ensureFolder(call: SchoolhelpCall, hasData: Boolean): Boolean {
        if (folderReady) return true
        if (Folder !in names(call, "list_folders")) {
            if (!hasData) return false
            call("notes.create_folder", buildJsonObject { put("name", Folder) })
        }
        folderReady = true
        return true
    }

    internal suspend fun syncOnce(call: SchoolhelpCall, prefs: android.content.SharedPreferences) {
        val today = LocalDate.now()
        if (!ensureFolder(call, hasData = HabitStore.current().habits.isNotEmpty() || HabitStore.current().deleted.isNotEmpty())) return
        // The Fach may have been deleted since: looked for again (and made again) next time.
        val notes = runCatching { names(call, "list_notes", Folder) }.onFailure { folderReady = false }.getOrThrow()

        // 1. Read the shared state. A read that fails for a note that exists stops here (never overwrite
        //    another device's ticks with ours unread).
        var version: String? = null
        val remote: HabitState? = if (DataNote in notes) {
            val (text, v) = readAll(call, DataNote)
            version = v
            HabitSyncData.readNote(text)
        } else null

        // 2. Merge; show what came from elsewhere.
        if (remote != null) HabitStore.adopt(remote)
        val local = HabitStore.current()
        val merged = if (remote != null) HabitSyncData.merge(local, remote) else local
        val mergedJson = HabitSyncData.encode(merged, today)
        if (mergedJson != HabitSyncData.encode(local, today)) HabitStore.replaceFromSync(merged)

        // 3. Write back when Schoolhelp's copy differs.
        if (merged.habits.isEmpty() && merged.deleted.isEmpty() && remote == null) return
        if (remote == null || mergedJson != HabitSyncData.encode(remote, today)) {
            call("write_note", buildJsonObject {
                put("folder", Folder); put("name", DataNote)
                put("html", "<p>Údaje návykov pre spúšťač (synchronizácia medzi zariadeniami). Nemeň tento zápis; ak ho zmažeš, spúšťač ho zapíše znova.</p><p>" + HabitSyncData.wrap(mergedJson) + "</p>")
                version?.let { put("base_version", it) }
            })
            if (DataNote !in notes) setContext(call, DataNote, "Dáta návykov pre spúšťač v telefóne a tablete (synchronizácia), nie na čítanie.")
        }

        // 4. The readable summary, when its text changed. The habits are safe by now: a problem here is not a failed sync.
        runCatching { writeSummary(call, prefs, merged, notes, today) }.onFailure { Log.w("Habits", "summary not written", it) }
    }

    private suspend fun writeSummary(call: SchoolhelpCall, prefs: android.content.SharedPreferences, merged: HabitState, notes: List<String>, today: LocalDate) {
        val name = noteName(today.year)
        val html = HabitRules.noteHtml(merged.habits, today)
        val hash = html.hashCode()
        if (prefs.getInt("summary_hash", 0) != hash || prefs.getInt("summary_year", 0) != today.year || name !in notes) {
            val v = if (name in notes) runCatching {
                call("read_note", buildJsonObject { put("folder", Folder); put("name", name); put("format", "outline"); put("limit", 200) })
            }.getOrNull()?.get("version")?.let { (it as? JsonPrimitive)?.contentOrNull } else null
            call("write_note", buildJsonObject {
                put("folder", Folder); put("name", name); put("html", html)
                v?.let { put("base_version", it) }
            })
            if (name !in notes) setContext(call, name, "Návyky a ciele študenta na rok ${today.year} a ich plnenie po dňoch, zapisuje spúšťač.")
            prefs.edit().putInt("summary_hash", hash).putInt("summary_year", today.year).apply()
        }
    }

    /** A note's whole text (pages of 12 000 characters) and its version. */
    internal suspend fun readAll(call: SchoolhelpCall, name: String): Pair<String, String?> {
        val sb = StringBuilder()
        var offset = 0
        var version: String? = null
        repeat(20) {
            val r = call("read_note", buildJsonObject {
                put("folder", Folder); put("name", name); put("format", "text"); put("offset", offset); put("limit", 12000)
            })
            if (version == null) version = (r["version"] as? JsonPrimitive)?.contentOrNull
            sb.append((r["text"] as? JsonPrimitive)?.contentOrNull.orEmpty())
            val next = (r["next_offset"] as? JsonPrimitive)?.contentOrNull?.toIntOrNull()
            if (next == null || next <= offset) return sb.toString() to version
            offset = next
        }
        error("Poznámka $name je príliš dlhá.")
    }

    /** Schoolhelp refuses a larger page ("Capability number out of range"); with 200 nothing was ever synced before round 45. */
    private const val PageSize = 50

    /** Every name of [action] (list_folders, or list_notes of [folder]), all pages. */
    internal suspend fun names(call: SchoolhelpCall, action: String, folder: String? = null): List<String> {
        val all = mutableListOf<String>()
        var offset = 0
        repeat(40) {
            val r = call(action, buildJsonObject { folder?.let { put("folder", it) }; put("limit", PageSize); if (offset > 0) put("offset", offset) })
            (r["items"] as? JsonArray).orEmpty().mapNotNullTo(all) { ((it as? JsonObject)?.get("name") as? JsonPrimitive)?.contentOrNull }
            val next = (r["next_offset"] as? JsonPrimitive)?.contentOrNull?.toIntOrNull()
            if (next == null || next <= offset) return all
            offset = next
        }
        // Not knowing whether a note exists must not end in writing over it.
        error("Priveľa poznámok v Schoolhelp.")
    }

    internal suspend fun setContext(call: SchoolhelpCall, name: String, about: String) {
        runCatching {
            call("notes.set_context", buildJsonObject {
                put("folder", Folder); put("name", name); put("about", about)
                put("sources", buildJsonArray { add(buildJsonObject { put("kind", "other"); put("ref", "Spúšťač: sledovanie návykov") }) })
            })
        }
    }
}
