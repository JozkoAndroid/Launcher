package de.mm20.launcher2.ui.launcher.widgets.school.habits

import android.content.Context
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.MonthDay
import java.util.Base64

/**
 * How one day felt (round 48, user: "one colour, every night"): [mood] 1 (hard) to 5 (great), what was behind
 * it ([why], ids of [DayRules.Reasons]) and a short note. 0 = removed again. [at] = when it was last changed.
 */
data class DayEntry(val mood: Int, val why: List<String> = emptyList(), val note: String = "", val at: Long = 0L)

typealias DayLog = Map<LocalDate, DayEntry>

object DayRules {
    /** From when home asks how the day was. */
    val From: LocalTime = LocalTime.of(19, 0)
    const val MaxReasons = 3
    const val MaxNote = 200
    /** Fewer days than this on one side say nothing about a habit. */
    const val MinDays = 14

    val Reasons = listOf("school", "friends", "family", "sport", "rest", "sleep", "stress", "ill")

    fun entry(log: DayLog, day: LocalDate): DayEntry? = log[day]?.takeIf { it.mood in 1..5 }

    /** The day home asks about: tonight's (after midnight still that one), in the morning a forgotten yesterday. */
    fun ask(log: DayLog, now: LocalDateTime): LocalDate? {
        val today = now.toLocalDate()
        val day = when {
            now.toLocalTime() >= From -> today
            now.hour < 4 -> today.minusDays(1)
            // Only for someone who already uses it.
            now.hour < 12 && log.any { it.value.mood > 0 } -> today.minusDays(1)
            else -> return null
        }
        return day.takeIf { entry(log, it) == null }
    }

    /** Whether the question may come up by itself: in the evening, once per evening. */
    fun popUp(log: DayLog, now: LocalDateTime, shownFor: LocalDate?): LocalDate? =
        ask(log, now)?.takeIf { (now.toLocalTime() >= From || now.hour < 4) && it != shownFor }

    fun reason(e: DayEntry, id: String): DayEntry =
        e.copy(why = if (id in e.why) e.why - id else (e.why + id).takeLast(MaxReasons))

    /** The first day that counts: before it nothing was missed. */
    fun first(log: DayLog): LocalDate? = log.filterValues { it.mood > 0 }.keys.minOrNull()

    /** Good days (4 and 5) and all answered days of a span. */
    fun good(log: DayLog, days: (LocalDate) -> Boolean): Pair<Int, Int> {
        val all = log.filter { (d, e) -> e.mood > 0 && days(d) }.values
        return all.count { it.mood >= 4 } to all.size
    }

    /** Percent of good days with [h] and without it, or null while there are too few of either. A comparison, not a cause. */
    fun compare(h: Habit, log: DayLog): Pair<Int, Int>? {
        val (a, an) = good(log) { it in h.done }
        val (b, bn) = good(log) { it !in h.done && !it.isBefore(h.created) }
        return if (an < MinDays || bn < MinDays) null else (a * 100 / an) to (b * 100 / bn)
    }
}

/** The days of one year in the Schoolhelp note "Dni <year> dáta": one token, like the habits' note. */
object DayLogData {
    const val Marker = "DNI-DATA-V1:"
    const val End = ":END"
    const val Version = 1

    /** Per day the later change wins as a whole; on the same millisecond the same one on every device. */
    fun merge(a: DayLog, b: DayLog): DayLog = (a.keys + b.keys).associateWith { d ->
        val x = a[d]
        val y = b[d]
        if (x == null) y!! else if (y == null) x else maxOf(x, y, compareBy<DayEntry>({ it.at }, { it.mood }, { it.note }, { it.why.joinToString() }))
    }

    /** Deterministic (sorted), so equal days give the same text. */
    fun encode(log: DayLog, year: Int): String = buildJsonObject {
        put("v", Version)
        put("year", year)
        putJsonObject("days") {
            for ((d, e) in log.filterKeys { it.year == year }.toSortedMap()) putJsonObject("%02d-%02d".format(java.util.Locale.ROOT, d.monthValue, d.dayOfMonth)) {
                put("f", e.mood)
                if (e.why.isNotEmpty()) putJsonArray("w") { e.why.forEach { add(it) } }
                if (e.note.isNotEmpty()) put("n", e.note)
                put("at", e.at)
            }
        }
    }.toString()

    /** Null if anything in it is not understood: writing back would lose it. */
    fun decode(json: String): DayLog? = runCatching {
        val o = Json.parseToJsonElement(json).jsonObject
        if ((o["v"] as JsonPrimitive).intOrNull != Version) return null
        val year = (o["year"] as JsonPrimitive).intOrNull!!
        o["days"]!!.jsonObject.map { (k, v) ->
            val e = v.jsonObject
            MonthDay.parse("--$k").also { require(it.isValidYear(year)) }.atYear(year) to DayEntry(
                mood = (e["f"] as JsonPrimitive).intOrNull!!.also { require(it in 0..5) },
                why = (e["w"] as? JsonArray).orEmpty().map { (it as JsonPrimitive).contentOrNull!! },
                note = (e["n"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
                at = (e["at"] as JsonPrimitive).longOrNull!!,
            )
        }.toMap()
    }.getOrNull()

    fun wrap(json: String): String = Marker + Base64.getEncoder().encodeToString(json.toByteArray()) + End

    /** An empty note holds nothing to lose; any other that cannot be read in full stops the sync. */
    fun readNote(text: String): DayLog {
        if (text.isBlank()) return emptyMap()
        val token = text.substringAfter(Marker, "").substringBefore(End, "").filterNot { it.isWhitespace() }
        val json = if (token.isEmpty()) null else runCatching { String(Base64.getDecoder().decode(token)) }.getOrNull()
        return json?.let(::decode) ?: throw UnreadableHabits("Poznámka s dňami v Schoolhelp sa nedá prečítať. Neprepisujem ju.")
    }
}

/** The days on this device (preferences "school_days", one text per year); saved at once, synced with the habits. */
object DayStore {
    private const val Prefs = "school_days"
    private var context: Context? = null
    private var previewing = false
    private val state = MutableStateFlow<DayLog>(emptyMap())
    private val popUpOn = MutableStateFlow(false)

    val log: StateFlow<DayLog> = state.asStateFlow()
    /** Whether the question comes up by itself in the evening. */
    val asks: StateFlow<Boolean> = popUpOn.asStateFlow()

    /** Screenshots and tests: these days, nothing read or saved. */
    internal fun preview(log: DayLog) {
        previewing = true
        state.value = log
    }

    private fun prefs() = context?.getSharedPreferences(Prefs, Context.MODE_PRIVATE)

    @Synchronized
    fun load(context: Context) {
        if (this.context != null || previewing) return
        this.context = context.applicationContext
        val p = prefs() ?: return
        popUpOn.value = p.getBoolean("asks", false)
        state.value = p.all.filterKeys { it.startsWith("y") }.values.fold(emptyMap()) { all, text ->
            all + (DayLogData.decode(text as? String ?: "") ?: emptyMap<LocalDate, DayEntry>().also { Log.w("Habits", "unreadable days") })
        }
    }

    private fun save(next: DayLog) {
        val old = state.value
        state.value = next
        val years = (old.keys + next.keys).filter { old[it] != next[it] }.map { it.year }.toSet()
        prefs()?.edit()?.apply { for (y in years) putString("y$y", DayLogData.encode(next, y)) }?.apply()
    }

    @Synchronized
    fun change(day: LocalDate, f: (DayEntry) -> DayEntry) {
        val old = state.value[day]
        val new = f(old ?: DayEntry(0))
        if (old != null && new == old) return
        // Later than what it replaces, even if the clock went back.
        save(state.value + (day to new.copy(at = maxOf(System.currentTimeMillis(), (old?.at ?: 0L) + 1))))
        context?.let { HabitSync.schedule(it) }
    }

    /** The day is as if it was never entered, here and on the other devices. */
    fun remove(day: LocalDate) = change(day) { DayEntry(0) }

    @Synchronized
    internal fun mergeIn(remote: DayLog): DayLog {
        val merged = DayLogData.merge(state.value, remote)
        if (merged != state.value) save(merged)
        return merged
    }

    fun setAsks(context: Context, on: Boolean) {
        context.applicationContext.getSharedPreferences(Prefs, Context.MODE_PRIVATE).edit().putBoolean("asks", on).apply()
        popUpOn.value = on
    }

    fun shownFor(): LocalDate? = prefs()?.getLong("shown", -1L)?.takeIf { it >= 0 }?.let(LocalDate::ofEpochDay)
    fun setShown(day: LocalDate) { prefs()?.edit()?.putLong("shown", day.toEpochDay())?.apply() }
}

/** The days' part of a sync, in the habits' Fach, one note per year so none of them grows without end. */
internal object DayLogSync {
    val lastProblem = MutableStateFlow<String?>(null)
    /** What each year's note held when it was last read or written: past years are read once per start. */
    private val known = mutableMapOf<Int, String>()
    private val Name = Regex("Dni (\\d{4}) dáta")

    fun noteName(year: Int) = "Dni $year dáta"
    internal fun forget() = known.clear()

    suspend fun syncOnce(call: SchoolhelpCall, today: LocalDate = LocalDate.now()) {
        if (!HabitSync.ensureFolder(call, hasData = DayStore.log.value.isNotEmpty())) return
        val notes = runCatching { HabitSync.names(call, "list_notes", HabitSync.Folder) }.onFailure { HabitSync.folderReady = false }.getOrThrow()
        val there = notes.mapNotNull { Name.matchEntire(it)?.groupValues?.get(1)?.toInt() }.toSet()
        // A day of an older year changed here: its year is read and written again.
        val here = DayStore.log.value.keys.map { it.year }.toSet()
        for (year in (there + here).sortedDescending()) {
            val local = DayLogData.encode(DayStore.log.value, year)
            if (year in there && year < today.minusDays(7).year && known[year] == local) continue
            var version: String? = null
            var remote: String? = null
            if (year in there) {
                val (text, v) = HabitSync.readAll(call, noteName(year))
                version = v
                val log = DayLogData.readNote(text).filterKeys { it.year == year }
                remote = DayLogData.encode(log, year)
                DayStore.mergeIn(log)
            }
            val merged = DayLogData.encode(DayStore.log.value, year)
            if (merged != remote) {
                call("write_note", buildJsonObject {
                    put("folder", HabitSync.Folder); put("name", noteName(year))
                    put("html", "<p>Ako sa cítil deň, pre spúšťač a televízor (synchronizácia medzi zariadeniami). Nemeň tento zápis.</p><p>" + DayLogData.wrap(merged) + "</p>")
                    version?.let { put("base_version", it) }
                })
                if (year !in there) HabitSync.setContext(call, noteName(year), "Dáta o dňoch roka $year pre spúšťač a televízor (synchronizácia), nie na čítanie.")
            }
            known[year] = merged
        }
    }
}
