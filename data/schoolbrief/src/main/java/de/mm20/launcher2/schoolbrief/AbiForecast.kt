package de.mm20.launcher2.schoolbrief

import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull

/** What Abi-Stand says about the Abitur right now (round 42). An estimate, shown as one. */
data class AbiForecast(
    val points: Int,
    val maxPoints: Int = 900,
    /** Both half years' courses and the exams, each with its maximum; null when Abi-Stand leaves them out. */
    val courses: Pair<Int, Int>? = null,
    val exams: Pair<Int, Int>? = null,
    val passed: Boolean? = null,
    /** What the next grade does, per subject (round 44); null until Abi-Stand was opened once with the link. */
    val next: AbiNext? = null,
    /** When this was fetched, ms. */
    val at: Long = 0L,
)

/** Abi-Stand's "Zielrechner": it computes, this only reads. All points are 0 to 15. */
data class AbiNext(val subjects: List<Subject>, val total: Int?, /** ISO time, when Abi-Stand computed it. */ val computedAt: String?) {
    /** [now] = the half-year [term] as it stands, null without a grade; [kinds] = kinds of grade, the class test first. */
    data class Subject(val name: String, val term: String, val now: Int?, val kinds: List<Kind>)
    data class Kind(val name: String?, val rows: List<Row>)
    /** A grade of [from] to [to] makes the half-year [term]; [total] and [grade] = the Abitur then, grade null = not passed. */
    data class Row(val from: Int, val to: Int, val term: Int, val total: Int?, val grade: Double?)
}

/** The answer for one subject, for its first kind of grade. */
data class AbiGoal(
    val subject: AbiNext.Subject,
    /** The lowest grade that keeps or brings the half-year to 5 points; null = one grade is not enough. */
    val pass: Int?,
    /** The lowest grade that lifts the half-year, what it becomes and the Abitur points that brings. */
    val up: Int?, val upTo: Int?, val gain: Int?,
) {
    /** Below 5 points now, or no grade yet: passing comes before improving. */
    val passFirst: Boolean get() = subject.now == null || subject.now < AbiRules.PassTerm
    val kind: String? get() = subject.kinds.first().name
}

sealed interface AbiState {
    /** No link saved on this device. */
    data object NoLink : AbiState
    data class Loaded(val forecast: AbiForecast, val problem: Problem? = null) : AbiState
    data object Loading : AbiState
    data class Failed(val problem: Problem) : AbiState

    enum class Problem { Offline, LinkRejected, Unreadable }
}

interface AbiRepository {
    val state: StateFlow<AbiState>
    /** At most once an hour, unless [force]. */
    fun refresh(force: Boolean = false)
    /** The private forecast link; true if it is one. Null forgets it and the saved numbers. */
    fun setLink(text: String?): Boolean
}

object AbiRules {
    /** The private address in whatever was pasted; only Abi-Stand's own forecast address counts. */
    private val Link = Regex("""https://abi-stand\.pages\.dev/api/forecast/([A-Za-z0-9_\-]{8,200})""")
    fun token(text: String): String? = Link.find(text)?.groupValues?.get(1)
    fun url(token: String) = "https://abi-stand.pages.dev/api/forecast/$token"

    /** The average in tenths: 5 2/3 minus points / 180, cut after one digit; 1,0 is the best. */
    fun tenths(points: Int): Int = ((1020 - points) / 18).coerceIn(10, 60)
    fun grade(points: Int): Double = tenths(points) / 10.0

    /** Below this the Abitur is not passed, so there is no average. */
    const val PassPoints = 300

    /** A half-year under 5 points is not passed; at most 7 of them may count. */
    const val PassTerm = 5

    /** Subjects under 5 points first, then what brings the most, then what needs the least. */
    fun goals(n: AbiNext): List<AbiGoal> = n.subjects.filter { it.kinds.firstOrNull()?.rows?.isNotEmpty() == true }.map { s ->
        val rows = s.kinds.first().rows.sortedBy { it.from }
        val up = s.now?.let { now -> rows.firstOrNull { it.term > now } }
        AbiGoal(s, rows.firstOrNull { it.term >= PassTerm }?.from, up?.from, up?.term, if (up?.total != null && n.total != null) up.total - n.total else null)
    }.sortedWith(compareByDescending<AbiGoal> { it.subject.now != null && it.passFirst }.thenByDescending { it.gain ?: -1 }.thenBy { it.up ?: 99 })

    private fun next(o: JsonObject): AbiNext? = runCatching {
        val z = o["zielrechner"] as? JsonObject ?: return null
        fun JsonObject.num(k: String) = (this[k] as? JsonPrimitive)?.let { it.intOrNull ?: it.doubleOrNull?.toInt() }
        fun JsonObject.str(k: String) = (this[k] as? JsonPrimitive)?.takeIf { it.isString }?.content
        fun JsonObject.list(k: String) = (this[k] as? kotlinx.serialization.json.JsonArray).orEmpty().mapNotNull { it as? JsonObject }
        val subjects = z.list("subjects").mapNotNull { s ->
            val kinds = s.list("nextGrade").map { c ->
                AbiNext.Kind(c.str("category"), c.list("outcomes").mapNotNull { r ->
                    AbiNext.Row(r.num("pointsFrom") ?: return@mapNotNull null, r.num("pointsTo") ?: return@mapNotNull null, r.num("termPoints") ?: return@mapNotNull null, r.num("abiPoints"), (r["abiGrade"] as? JsonPrimitive)?.doubleOrNull)
                })
            }.filter { it.rows.isNotEmpty() }
            if (kinds.isEmpty()) null else AbiNext.Subject(s.str("subject") ?: return@mapNotNull null, s.str("term").orEmpty(), s.num("termPointsNow"), kinds)
        }
        if (subjects.isEmpty()) null else AbiNext(subjects, (z["now"] as? JsonObject)?.num("E"), z.str("computedAt"))
    }.getOrNull()

    /** Points missing to the next better tenth; null at 1,0. */
    fun toNext(points: Int): Int? = if (tenths(points) <= 10) null else firstBetter(points) - points

    /** The lowest total that gives a better tenth than [points]. */
    private fun firstBetter(points: Int): Int {
        val now = tenths(points)
        var p = points
        while (tenths(p) == now) p++
        return p
    }

    fun parse(body: String, at: Long): AbiForecast? = runCatching {
        val o = Json.parseToJsonElement(body) as JsonObject
        fun num(k: String) = (o[k] as? JsonPrimitive)?.let { it.intOrNull ?: it.doubleOrNull?.toInt() }
        fun flag(k: String) = (o[k] as? JsonPrimitive)?.booleanOrNull
        if (flag("ok") == false) return null
        val max = num("maxPoints")?.takeIf { it > 0 } ?: 900
        AbiForecast(
            points = num("points")?.takeIf { it in 0..max } ?: return null,
            maxPoints = max,
            courses = num("eI")?.let { it to (num("maxEI") ?: 600) },
            exams = num("eII")?.let { it to (num("maxEII") ?: 300) },
            passed = flag("passed"),
            next = next(o),
            at = at,
        )
    }.getOrNull()
}
