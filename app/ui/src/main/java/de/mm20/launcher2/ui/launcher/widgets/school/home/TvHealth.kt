package de.mm20.launcher2.ui.launcher.widgets.school.home

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import de.mm20.launcher2.ui.launcher.widgets.school.context.ContextSources
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/**
 * Sleep and workouts for the TV (round 42), measured by the watch and read from Health Connect, where Samsung
 * Health puts them. Nothing is estimated: what is not there is left out. Its own switch, off by default.
 */
internal object TvHealth {
    val Permissions: Set<String> = setOf(
        HealthPermission.getReadPermission(SleepSessionRecord::class), HealthPermission.getReadPermission(ExerciseSessionRecord::class),
        HealthPermission.getReadPermission(DistanceRecord::class), HealthPermission.getReadPermission(HeartRateRecord::class),
    )

    data class Night(val from: LocalDateTime, val to: LocalDateTime)
    data class Workout(val type: String, val start: LocalDateTime, val minutes: Int, val meters: Int?, val pulse: Int?)

    suspend fun granted(context: Context): Set<String> = runCatching {
        if (!ContextSources.healthConnectAvailable(context)) emptySet()
        else HealthConnectClient.getOrCreate(context).permissionController.getGrantedPermissions().intersect(Permissions)
    }.getOrDefault(emptySet())

    /** The last night and the workouts of the last 7 days, whatever of it the user allowed; null = nothing. */
    suspend fun read(context: Context, today: LocalDate): JsonObject? {
        val ok = granted(context)
        if (ok.isEmpty()) return null
        val zone = ZoneId.systemDefault()
        val client = HealthConnectClient.getOrCreate(context)
        fun may(c: kotlin.reflect.KClass<out androidx.health.connect.client.records.Record>) = HealthPermission.getReadPermission(c) in ok
        fun local(i: Instant) = i.atZone(zone).toLocalDateTime()
        val now = Instant.now()

        val nights = if (!may(SleepSessionRecord::class)) emptyList() else runCatching {
            val from = today.minusDays(1).atTime(12, 0).atZone(zone).toInstant()
            client.readRecords(ReadRecordsRequest(SleepSessionRecord::class, TimeRangeFilter.between(from, now))).records.map { Night(local(it.startTime), local(it.endTime)) }
        }.getOrDefault(emptyList())

        val workouts = if (!may(ExerciseSessionRecord::class)) emptyList() else runCatching {
            val from = today.minusDays(6).atStartOfDay(zone).toInstant()
            client.readRecords(ReadRecordsRequest(ExerciseSessionRecord::class, TimeRangeFilter.between(from, now), ascendingOrder = false, pageSize = MaxWorkouts)).records.map { r ->
                val metrics = setOfNotNull(
                    DistanceRecord.DISTANCE_TOTAL.takeIf { may(DistanceRecord::class) }, HeartRateRecord.BPM_AVG.takeIf { may(HeartRateRecord::class) },
                )
                val sum = if (metrics.isEmpty()) null else runCatching { client.aggregate(AggregateRequest(metrics, TimeRangeFilter.between(r.startTime, r.endTime))) }.getOrNull()
                Workout(
                    type(r.exerciseType), local(r.startTime), ChronoUnit.MINUTES.between(r.startTime, r.endTime).toInt(),
                    if (may(DistanceRecord::class)) sum?.get(DistanceRecord.DISTANCE_TOTAL)?.inMeters?.toInt() else null,
                    if (may(HeartRateRecord::class)) sum?.get(HeartRateRecord.BPM_AVG)?.toInt() else null,
                )
            }
        }.getOrDefault(emptyList())
        return json(nights, workouts, today)
    }

    private const val MaxWorkouts = 10

    internal fun json(nights: List<Night>, workouts: List<Workout>, today: LocalDate): JsonObject? {
        // The night that ended today; naps in the afternoon are not it, the longest one is.
        val night = nights.filter { it.to.toLocalDate() == today }.maxByOrNull { ChronoUnit.MINUTES.between(it.from, it.to) }
        if (night == null && workouts.isEmpty()) return null
        return buildJsonObject {
            night?.let { n ->
                putJsonObject("sleep") {
                    put("day", today.toString()); put("min", ChronoUnit.MINUTES.between(n.from, n.to))
                    put("from", n.from.toLocalTime().truncatedTo(ChronoUnit.MINUTES).toString()); put("to", n.to.toLocalTime().truncatedTo(ChronoUnit.MINUTES).toString())
                }
            }
            if (workouts.isNotEmpty()) putJsonArray("workouts") {
                for (w in workouts.sortedByDescending { it.start }.take(MaxWorkouts)) addJsonObject {
                    put("type", w.type); put("start", w.start.truncatedTo(ChronoUnit.MINUTES).toString()); put("min", w.minutes)
                    w.meters?.takeIf { it > 0 }?.let { put("m", it) }
                    w.pulse?.let { put("bpm", it) }
                }
            }
        }
    }

    private fun type(t: Int) = when (t) {
        ExerciseSessionRecord.EXERCISE_TYPE_RUNNING, ExerciseSessionRecord.EXERCISE_TYPE_RUNNING_TREADMILL -> "run"
        ExerciseSessionRecord.EXERCISE_TYPE_WALKING -> "walk"
        ExerciseSessionRecord.EXERCISE_TYPE_HIKING -> "hike"
        ExerciseSessionRecord.EXERCISE_TYPE_BIKING, ExerciseSessionRecord.EXERCISE_TYPE_BIKING_STATIONARY -> "bike"
        ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING, ExerciseSessionRecord.EXERCISE_TYPE_WEIGHTLIFTING, ExerciseSessionRecord.EXERCISE_TYPE_CALISTHENICS -> "strength"
        ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_POOL, ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_OPEN_WATER -> "swim"
        else -> "other"
    }
}
