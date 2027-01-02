package tech.mmarca.openvitals.domain.strap

import java.time.Instant
import java.time.LocalDate
import org.openstrap.protocol.history.HeartRateSentinel
import org.openstrap.protocol.history.PaiRecord
import org.openstrap.protocol.history.RecoveryHeartRate
import org.openstrap.protocol.history.WorkoutSummary

/** The blood oxygen of one night. */
data class SleepOxygen(
    val lowest: Int,
    val readings: Int,
    /** Readings under [LowOxygenPercent]. */
    val low: Int,
    /** Drops the strap itself marked; null when it marked none, which it may not do at all. */
    val drops: Int?,
)

/** Zepp's activity score: what the day added, and the total of its last seven days. */
data class PaiScore(val day: Double, val week: Double)

/** The heart rate at the end of a workout, and where it was when the strap stopped following it. */
data class WorkoutRecovery(val fromBpm: Int, val toBpm: Int) {
    val drop: Int get() = fromBpm - toBpm
}

/** What the strap worked out about one workout. A figure it did not give is null. */
data class WorkoutEffect(
    val start: Instant,
    val aerobic: Double?,
    val anaerobic: Double?,
    val load: Int?,
    val recovery: WorkoutRecovery?,
)

/** What only the strap knows of a day. */
data class StrapDay(
    val date: LocalDate,
    val oxygen: SleepOxygen?,
    val pai: PaiScore?,
    val workouts: List<WorkoutEffect>,
    /** Whether the strap is read directly. */
    val isRead: Boolean,
    /** Whether the strap says it keeps the heart rate after a workout; null when it did not say. */
    val offersRecovery: Boolean?,
)

const val LowOxygenPercent = 90

/** Zepp takes anything else for a failed reading. */
val PlausibleOxygen = 80..100

/** [percents] and [drops] are the night's alone. Null without a reading. */
fun sleepOxygen(percents: List<Int>, drops: Int): SleepOxygen? = percents.filter { it in PlausibleOxygen }.takeIf { it.isNotEmpty() }?.let {
    SleepOxygen(it.min(), it.size, it.count { percent -> percent < LowOxygenPercent }, drops.takeIf { count -> count > 0 })
}

/** Null when the strap gave no usable score. */
fun PaiRecord.score(): PaiScore? =
    PaiScore(dailyPai.toDouble(), totalPai.toDouble()).takeIf { it.day.isFinite() && it.week.isFinite() && it.day >= 0 && it.week >= it.day }

/** Null when the strap gave none of the three figures. */
fun WorkoutSummary.effect(): WorkoutEffect? {
    fun of(effect: Float?) = effect?.takeIf { it > 0f && it <= HighestEffect }?.toDouble()
    val effect = WorkoutEffect(
        Instant.ofEpochSecond(trackId), of(aerobicTrainingEffect), of(anaerobicTrainingEffect), trainingLoad?.takeIf { it > 0 }, recovery = null,
    )
    return effect.takeIf { it.aerobic != null || it.anaerobic != null || it.load != null }
}

/** From the first beat after the workout to the last one the strap kept; null without two. */
fun RecoveryHeartRate.recovery(): WorkoutRecovery? = samples.filter { it in HeartRateSentinel.VALID }
    .takeIf { it.size >= 2 }?.let { WorkoutRecovery(it.first(), it.last()) }

private const val HighestEffect = 5f
