package de.mm20.launcher2.ui.launcher.widgets.school.home

import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import de.mm20.launcher2.schoolbrief.BriefRepository
import de.mm20.launcher2.ui.launcher.widgets.school.context.ContextCard
import de.mm20.launcher2.ui.launcher.widgets.school.habits.HabitSync
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import org.koin.core.context.GlobalContext
import java.time.LocalDate
import java.util.Base64

/**
 * What only the phone knows, for the student's TV app (round 40): steps, mobile data and the school lunch,
 * nothing else. One private note in the Fach "Návyky", "TV dáta", holding one token
 * `TV-DATA-V1:<base64 JSON>:END`. Written while home is on screen, at most every 30 minutes and only when a
 * value changed. Off unless switched on; meant for one device, the phone (the tablet has no mobile data).
 * Uses the launcher's existing Schoolhelp client like [HabitSync]; the connection code is untouched.
 */
object TvSnapshot {
    const val Note = "TV dáta"
    private const val EveryMs = 30 * 60_000L
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private val on = MutableStateFlow<Boolean?>(null)
    @Volatile private var lastTry = 0L

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences("school_tv", Context.MODE_PRIVATE)

    @Synchronized
    fun enabled(context: Context): StateFlow<Boolean?> {
        if (on.value == null) on.value = prefs(context).getBoolean("on", false)
        return on
    }

    fun setEnabled(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean("on", value).remove("hash").apply()
        on.value = value
        lastTry = 0L
    }

    fun isPhone(context: Context) = context.packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)

    /** The values without the time of writing; null = nothing to tell. */
    internal fun values(cards: List<ContextCard>, today: LocalDate): JsonObject? {
        val steps = cards.firstNotNullOfOrNull { it as? ContextCard.Steps }
        val data = cards.firstNotNullOfOrNull { it as? ContextCard.MobileData }
        val lunch = cards.firstNotNullOfOrNull { it as? ContextCard.Lunch }
        if (steps == null && data == null && lunch == null) return null
        return buildJsonObject {
            put("v", 1)
            put("day", today.toString())
            steps?.let { putJsonObject("steps") { put("n", it.steps); put("goal", it.goal) } }
            // Whole tens of megabytes: a few kilobytes more are no reason to write again.
            data?.let { putJsonObject("data") { put("used", it.usedBytes / 10_000_000L * 10_000_000L); put("plan", it.planBytes); it.renews?.let { d -> put("renews", d.toString()) } } }
            lunch?.let { putJsonObject("lunch") { put("text", it.text); put("day", (if (it.tomorrow) today.plusDays(1) else today).toString()) } }
        }
    }

    internal fun token(values: JsonObject, at: Long): String {
        val json = Json.encodeToString(JsonObject.serializer(), JsonObject(values + ("at" to JsonPrimitive(at))))
        return "TV-DATA-V1:" + Base64.getEncoder().encodeToString(json.toByteArray(Charsets.UTF_8)) + ":END"
    }

    /** Called with every change of the values; cheap when there is nothing to do. */
    fun offer(context: Context, cards: List<ContextCard>) {
        if (enabled(context).value != true) return
        val app = context.applicationContext
        val now = System.currentTimeMillis()
        val p = prefs(app)
        if (now - p.getLong("written", 0L) < EveryMs || now - lastTry < 60_000L) return
        val v = values(cards, LocalDate.now()) ?: return
        val hash = v.toString().hashCode()
        if (p.getInt("hash", 0) == hash) return
        lastTry = now
        scope.launch {
            mutex.withLock {
                runCatching { write(v, now) }
                    .onSuccess { p.edit().putLong("written", now).putInt("hash", hash).apply() }
                    // Offline or logged out: the next change tries again.
                    .onFailure { Log.w("TvSnapshot", "not written", it) }
            }
        }
    }

    private suspend fun write(values: JsonObject, at: Long) {
        val brief = GlobalContext.get().get<BriefRepository>()
        val folder = HabitSync.Folder
        if (folder !in HabitSync.names(brief.schoolhelpAction("list_folders", buildJsonObject { put("limit", 200) }))) {
            brief.schoolhelpAction("notes.create_folder", buildJsonObject { put("name", folder) })
        }
        val exists = Note in HabitSync.names(brief.schoolhelpAction("list_notes", buildJsonObject { put("folder", folder); put("limit", 200) }))
        // Only the phone writes this note and each write replaces it all, so its old text does not matter.
        val version = if (!exists) null else (brief.schoolhelpAction("read_note", buildJsonObject {
            put("folder", folder); put("name", Note); put("format", "outline"); put("limit", 50)
        })["version"] as? JsonPrimitive)?.contentOrNull
        brief.schoolhelpAction("write_note", buildJsonObject {
            put("folder", folder); put("name", Note)
            put("html", "<p>Kroky, mobilné dáta a obed z telefónu pre aplikáciu v televízore. Zapisuje spúšťač, nemeň tento zápis.</p><p>" + token(values, at) + "</p>")
            version?.let { put("base_version", it) }
        })
        if (!exists) runCatching {
            brief.schoolhelpAction("notes.set_context", buildJsonObject {
                put("folder", folder); put("name", Note)
                put("about", "Kroky, mobilné dáta a obed z telefónu študenta pre jeho aplikáciu v televízore, nie na čítanie.")
                put("sources", buildJsonArray { add(buildJsonObject { put("kind", "other"); put("ref", "Spúšťač v telefóne") }) })
            })
        }
    }
}
