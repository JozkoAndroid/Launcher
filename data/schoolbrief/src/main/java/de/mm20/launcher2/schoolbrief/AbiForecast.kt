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
    /** When this was fetched, ms. */
    val at: Long = 0L,
)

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
            at = at,
        )
    }.getOrNull()
}
