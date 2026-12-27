package de.mm20.launcher2.ui.launcher.widgets.school.habits

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.time.DayOfWeek
import java.time.LocalDate
import java.util.UUID

/**
 * Everything the launcher knows about habits: the list, which ones were deleted (and when) and when the
 * order last changed. The same shape on the phone and in Schoolhelp (round 38: sync across devices).
 */
data class HabitState(
    val habits: List<Habit> = emptyList(),
    val deleted: Map<String, Long> = emptyMap(),
    val orderAt: Long = 0L,
)

/** The shared note exists but cannot be read: sync stops and nothing is written. */
class UnreadableHabits(message: String) : Exception(message)

/**
 * Sync (round 38, user: "the same habits on my tablet and my phone"). Each launcher keeps its own copy
 * and merges with the copy in the Schoolhelp note "Návyky dáta":
 * - a day ticked on one device and untouched on the other stays ticked; when both changed it, the later
 *   change wins (so an untick travels too) ([Habit.changes]);
 * - name, icon, days and goal: the later edit wins ([Habit.edited]);
 * - a deleted habit stays deleted ([HabitState.deleted]);
 * - the order of the device that changed it last.
 * Days are stored as one bit per day of the year (hex), so a year of ticks stays small.
 */
object HabitSyncData {
    const val Marker = "NAVYKY-DATA-V1:"
    const val End = ":END"
    const val Version = 1

    /** Change times older than this are dropped; such days merge as a union (both devices agree by then). */
    private const val KeepChangesDays = 120L

    fun merge(a: HabitState, b: HabitState): HabitState {
        val deleted = (a.deleted.keys + b.deleted.keys).associateWith { maxOf(a.deleted[it] ?: 0L, b.deleted[it] ?: 0L) }
        val (first, second) = if (a.orderAt >= b.orderAt) a to b else b to a
        val ids = (first.habits.map { it.id } + second.habits.map { it.id }).distinct().filter { it !in deleted }
        val habits = ids.map { id ->
            val x = a.habits.firstOrNull { it.id == id }
            val y = b.habits.firstOrNull { it.id == id }
            when {
                x == null -> y!!
                y == null -> x
                else -> mergeHabit(x, y)
            }
        }
        return HabitState(habits, deleted, maxOf(a.orderAt, b.orderAt))
    }

    /**
     * [local] with the ids of [remote] for habits of the same name that neither side knows by the other's id:
     * made on the phone and on the tablet before they ever met, they are one habit, not two (round 45).
     */
    fun adopt(local: HabitState, remote: HabitState): HabitState {
        fun key(h: Habit) = h.name.trim().lowercase()
        val here = local.habits.map { it.id }.toSet() + local.deleted.keys
        val there = remote.habits.map { it.id }.toSet() + remote.deleted.keys
        val free = remote.habits.filter { it.id !in here }.toMutableList()
        return local.copy(habits = local.habits.map { h ->
            val same = if (h.id in there || h.name.isBlank()) null else free.firstOrNull { key(it) == key(h) }
            if (same == null) h else { free.remove(same); h.copy(id = same.id) }
        })
    }

    fun mergeHabit(x: Habit, y: Habit): Habit {
        val base = if (x.edited >= y.edited) x else y
        val done = (x.done + y.done).toMutableSet()
        val changed = x.changes.keys + y.changes.keys
        for (d in changed) {
            val winner = if ((x.changes[d] ?: -1L) >= (y.changes[d] ?: -1L)) x else y
            if (d in winner.done) done += d else done -= d
        }
        val changes = changed.associateWith { maxOf(x.changes[it] ?: 0L, y.changes[it] ?: 0L) }
        return base.copy(done = done, changes = changes, created = minOf(x.created, y.created))
    }

    /** Deterministic JSON (sorted), so two equal states give the same text. [now] prunes old change times. */
    fun encode(s: HabitState, now: LocalDate = LocalDate.now()): String {
        val keepFrom = now.minusDays(KeepChangesDays)
        val o = buildJsonObject {
            put("v", Version)
            put("orderAt", s.orderAt)
            putJsonObject("deleted") { s.deleted.toSortedMap().forEach { (k, v) -> put(k, v) } }
            putJsonArray("habits") {
                for (h in s.habits) add(buildJsonObject {
                    put("id", h.id)
                    put("name", h.name)
                    put("icon", h.icon)
                    putJsonArray("days") { h.days.map { it.value }.sorted().forEach { add(JsonPrimitive(it)) } }
                    put("goal", h.goal)
                    put("mt", h.monthTarget ?: 0)
                    put("created", h.created.toString())
                    put("edited", h.edited)
                    putJsonObject("done") { years(h.done).forEach { (y, hex) -> put(y.toString(), hex) } }
                    putJsonObject("chg") {
                        h.changes.filterKeys { !it.isBefore(keepFrom) }.toSortedMap().forEach { (d, t) -> put(d.toString(), t) }
                    }
                })
            }
        }
        return o.toString()
    }

    /**
     * The state in the shared note's text, for a note that exists. Null only for an empty note (nothing to
     * lose). Anything else that cannot be read in full throws [UnreadableHabits]: before round 39 a damaged
     * note, or one from a newer launcher, counted as "nothing there" and was written over.
     */
    fun readNote(text: String): HabitState? {
        if (text.isBlank()) return null
        val json = unwrap(text) ?: throw UnreadableHabits("Poznámka s návykmi v Schoolhelp sa nedá prečítať. Neprepisujem ju.")
        val o = runCatching { Json.parseToJsonElement(json).jsonObject }.getOrNull()
        val v = (o?.get("v") as? JsonPrimitive)?.intOrNull
        if (v != null && v > Version) throw UnreadableHabits("Návyky uložila novšia verzia spúšťača. Aktualizuj aj tento.")
        val state = decode(json)
        // Every habit in the note must have been understood, or writing back would delete the rest.
        if (o == null || state == null || (o["habits"] as? JsonArray)?.size != state.habits.size) {
            throw UnreadableHabits("Návyky v Schoolhelp sú poškodené. Neprepisujem ich.")
        }
        return state
    }

    fun decode(json: String): HabitState? = runCatching {
        val o = Json.parseToJsonElement(json).jsonObject
        val deleted = (o["deleted"] as? JsonObject)?.mapValues { (_, v) -> (v as? JsonPrimitive)?.longOrNull ?: 0L }.orEmpty()
        val habits = (o["habits"] as? JsonArray).orEmpty().mapNotNull { e ->
            val h = e as? JsonObject ?: return@mapNotNull null
            fun str(k: String) = (h[k] as? JsonPrimitive)?.contentOrNull
            val days = (h["days"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.intOrNull?.takeIf { v -> v in 1..7 }?.let(DayOfWeek::of) }.toSet()
            val done = (h["done"] as? JsonObject).orEmpty().flatMap { (y, hex) ->
                val year = y.toIntOrNull() ?: return@flatMap emptyList()
                fromHex(year, (hex as? JsonPrimitive)?.contentOrNull.orEmpty())
            }.toSet()
            val changes = (h["chg"] as? JsonObject).orEmpty().mapNotNull { (d, t) ->
                val day = runCatching { LocalDate.parse(d) }.getOrNull() ?: return@mapNotNull null
                day to ((t as? JsonPrimitive)?.longOrNull ?: 0L)
            }.toMap()
            Habit(
                id = str("id")?.ifEmpty { null } ?: UUID.randomUUID().toString(),
                name = str("name").orEmpty(),
                icon = str("icon")?.takeIf { it in HabitIcons.keys } ?: HabitIcons.Default,
                days = days.ifEmpty { DayOfWeek.entries.toSet() },
                goal = str("goal").orEmpty(),
                monthTarget = (h["mt"] as? JsonPrimitive)?.intOrNull?.takeIf { it > 0 },
                created = str("created")?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: LocalDate.now(),
                done = done,
                edited = (h["edited"] as? JsonPrimitive)?.longOrNull ?: 0L,
                changes = changes,
            )
        }
        HabitState(habits, deleted, (o["orderAt"] as? JsonPrimitive)?.longOrNull ?: 0L)
    }.getOrNull()

    /** The data as one token, safe in any note text: marker, base64 of the JSON, end mark. */
    fun wrap(json: String): String = Marker + java.util.Base64.getEncoder().encodeToString(json.toByteArray(Charsets.UTF_8)) + End

    /** The JSON from a note's text, or null when the token is missing or damaged. */
    fun unwrap(text: String): String? {
        val start = text.indexOf(Marker).takeIf { it >= 0 } ?: return null
        val end = text.indexOf(End, start + Marker.length).takeIf { it >= 0 } ?: return null
        val b64 = text.substring(start + Marker.length, end).filterNot { it.isWhitespace() }
        return runCatching { String(java.util.Base64.getDecoder().decode(b64), Charsets.UTF_8) }.getOrNull()
    }

    /** Year -> hex of a bit per day of the year (bit 0 = 1 January). */
    internal fun years(days: Set<LocalDate>): Map<Int, String> = days.groupBy { it.year }.toSortedMap().mapValues { (_, list) ->
        val bytes = ByteArray(46)
        for (d in list) { val i = d.dayOfYear - 1; bytes[i / 8] = (bytes[i / 8].toInt() or (1 shl (i % 8))).toByte() }
        var n = bytes.size
        while (n > 0 && bytes[n - 1].toInt() == 0) n--
        (0 until n).joinToString("") { "%02x".format(bytes[it].toInt() and 0xff) }
    }

    internal fun fromHex(year: Int, hex: String): List<LocalDate> {
        val out = mutableListOf<LocalDate>()
        val first = LocalDate.of(year, 1, 1)
        for (b in 0 until hex.length / 2) {
            val v = hex.substring(b * 2, b * 2 + 2).toIntOrNull(16) ?: continue
            for (bit in 0 until 8) if (v and (1 shl bit) != 0) {
                val d = first.plusDays((b * 8 + bit).toLong())
                if (d.year == year) out += d
            }
        }
        return out
    }
}
