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
import de.mm20.launcher2.schoolbrief.Feed
import de.mm20.launcher2.ui.launcher.widgets.school.context.ContextSources
import de.mm20.launcher2.ui.launcher.widgets.school.habits.SchoolhelpCall
import de.mm20.launcher2.ui.launcher.widgets.school.lessonsOn
import de.mm20.launcher2.ui.launcher.widgets.school.needsArtSupplies
import de.mm20.launcher2.ui.launcher.widgets.school.needsSportClothes
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.putJsonArray
import java.time.LocalDateTime
import java.time.LocalDate
import java.util.Base64

/**
 * What only the phone knows, for the student's TV app (round 40): steps, mobile data and the school lunch,
 * and with a second switch (round 42) sleep and workouts ([TvHealth]);
 * tomorrow's bag and the steps of the last days (round 45). One private note in the Fach "Návyky", "TV dáta", holding one token
 * `TV-DATA-V1:<base64 JSON>:END`. Written while home is on screen, at most every 30 minutes and only when a
 * value changed. Off unless switched on; meant for one device, the phone (the tablet has no mobile data).
 * Uses the launcher's existing Schoolhelp client like [HabitSync]; the connection code is untouched.
 */
object TvSnapshot {
    const val Note = "TV dáta"
    private const val EveryMs = 30 * 60_000L
    private const val BagEveryMs = 2 * 60_000L
    private const val StepDays = 6
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private val on = MutableStateFlow<Boolean?>(null)
    @Volatile private var nextTry = 0L

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences("school_tv", Context.MODE_PRIVATE)

    @Synchronized
    fun enabled(context: Context): StateFlow<Boolean?> {
        if (on.value == null) on.value = prefs(context).getBoolean("on", false)
        return on
    }

    fun setEnabled(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean("on", value).remove("hash").remove("written").apply()
        on.value = value
        nextTry = 0L
    }

    private val health = MutableStateFlow<Boolean?>(null)

    @Synchronized
    fun healthEnabled(context: Context): StateFlow<Boolean?> {
        if (health.value == null) health.value = prefs(context).getBoolean("health", false)
        return health
    }

    /** The next write follows soon, so what was switched off also leaves the note. */
    fun setHealth(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean("health", value).remove("hash").remove("written").apply()
        health.value = value
        nextTry = 0L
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

    /** The bag for the next day of school if that is tomorrow (until four in the morning: today); null = no school. */
    internal fun bag(feed: Feed?, now: LocalDateTime, packed: (LocalDate) -> Set<String>, sport: String, art: String): JsonObject? {
        val day = (if (now.hour < 4) now.minusDays(1) else now).toLocalDate().plusDays(1)
        val lessons = feed?.let { lessonsOn(it, day) }.orEmpty()
        if (lessons.isEmpty()) return null
        val subjects = lessons.map { it.subject }.distinct()
        val done = packed(day)
        // Sports clothes and art things have no tick of their own on the phone: they are in when the bag is.
        val extra = listOfNotNull(sport.takeIf { needsSportClothes(lessons) }?.let { "sport" to it }, art.takeIf { needsArtSupplies(lessons) }?.let { "art" to it })
        return buildJsonObject {
            put("day", day.toString())
            putJsonArray("items") {
                for (s in subjects) addJsonObject { put("id", s); put("text", s); put("done", s in done) }
                for ((id, text) in extra) addJsonObject { put("id", id); put("text", text); put("done", done.containsAll(subjects)) }
            }
        }
    }

    /** [days] = the steps of the days before today, oldest first, null = unknown; left out when none is known. */
    internal fun withDays(values: JsonObject, days: List<Long?>): JsonObject {
        val steps = values["steps"] as? JsonObject ?: return values
        if (days.all { it == null }) return values
        return JsonObject(values + ("steps" to JsonObject(steps + ("days" to buildJsonArray { days.forEach { add(it?.let(::JsonPrimitive) ?: JsonNull) } }))))
    }

    /** Called every minute while home is on screen and with every change; cheap when there is nothing to do. */
    fun offer(context: Context, cards: List<ContextCard>, bag: JsonObject?) {
        if (enabled(context).value != true) return
        val app = context.applicationContext
        val now = System.currentTimeMillis()
        val p = prefs(app)
        // Packing shows on the TV after two minutes, the rest after thirty.
        val bagHash = bag?.toString().hashCode()
        val packing = p.getInt("bag", 0) != bagHash
        if (now < nextTry || now - p.getLong("written", 0L) < (if (packing) BagEveryMs else EveryMs)) return
        val today = LocalDate.now()
        val fromCards = values(cards, today)
        nextTry = now + 60_000L
        scope.launch {
            mutex.withLock {
                val more = if (healthEnabled(app).value == true) runCatching { TvHealth.read(app, today) }.getOrNull() else null
                if (fromCards == null && more == null && bag == null) return@withLock
                val base = fromCards?.let { withDays(it, if ("steps" in it) ContextSources.stepsBefore(app, today, StepDays) else emptyList()) }
                    ?: buildJsonObject { put("v", 1); put("day", today.toString()) }
                val v = JsonObject(base + more.orEmpty() + listOfNotNull(bag?.let { "bag" to it }))
                val hash = v.toString().hashCode()
                if (p.getInt("hash", 0) == hash) { nextTry = now + 5 * 60_000L; return@withLock }
                runCatching { write(GlobalContext.get().get<BriefRepository>()::schoolhelpAction, v, now) }
                    .onSuccess { p.edit().putLong("written", now).putInt("hash", hash).putInt("bag", bagHash).apply() }
                    // Offline or logged out: tried again in a minute.
                    .onFailure { Log.w("TvSnapshot", "not written", it) }
            }
        }
    }

    internal suspend fun write(call: SchoolhelpCall, values: JsonObject, at: Long) {
        val folder = HabitSync.Folder
        if (folder !in HabitSync.names(call, "list_folders")) {
            call("notes.create_folder", buildJsonObject { put("name", folder) })
        }
        val exists = Note in HabitSync.names(call, "list_notes", folder)
        // Only the phone writes this note and each write replaces it all, so its old text does not matter.
        val version = if (!exists) null else (call("read_note", buildJsonObject {
            put("folder", folder); put("name", Note); put("format", "outline"); put("limit", 50)
        })["version"] as? JsonPrimitive)?.contentOrNull
        call("write_note", buildJsonObject {
            put("folder", folder); put("name", Note)
            put("html", "<p>Kroky, mobilné dáta, obed, taška a prípadne spánok a tréningy z telefónu pre aplikáciu v televízore. Zapisuje spúšťač, nemeň tento zápis.</p><p>" + token(values, at) + "</p>")
            version?.let { put("base_version", it) }
        })
        if (!exists) runCatching {
            call("notes.set_context", buildJsonObject {
                put("folder", folder); put("name", Note)
                put("about", "Kroky, mobilné dáta, obed a taška z telefónu študenta pre jeho aplikáciu v televízore, nie na čítanie.")
                put("sources", buildJsonArray { add(buildJsonObject { put("kind", "other"); put("ref", "Spúšťač v telefóne") }) })
            })
        }
    }
}
