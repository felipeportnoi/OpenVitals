package tech.mmarca.openvitals.data.strap

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import org.openstrap.protocol.history.HistoryDataType
import org.openstrap.protocol.history.PaiRecord
import org.openstrap.protocol.history.RecoveryHeartRate
import org.openstrap.protocol.history.SleepSpO2Sample
import org.openstrap.protocol.history.SpO2OsaEvent
import tech.mmarca.openvitals.core.period.personalEnd
import tech.mmarca.openvitals.core.period.personalStart
import tech.mmarca.openvitals.data.local.strap.StrapDetailDao
import tech.mmarca.openvitals.data.local.strap.StrapOxygenDropEntity
import tech.mmarca.openvitals.data.local.strap.StrapPaiEntity
import tech.mmarca.openvitals.data.local.strap.StrapSleepOxygenEntity
import tech.mmarca.openvitals.data.local.strap.StrapWorkoutEntity
import tech.mmarca.openvitals.domain.strap.PaiScore
import tech.mmarca.openvitals.domain.strap.PlausibleOxygen
import tech.mmarca.openvitals.domain.strap.StrapDay
import tech.mmarca.openvitals.domain.strap.StrapReadings
import tech.mmarca.openvitals.domain.strap.TimeSpan
import tech.mmarca.openvitals.domain.strap.WorkoutEffect
import tech.mmarca.openvitals.domain.strap.WorkoutRecovery
import tech.mmarca.openvitals.domain.strap.effect
import tech.mmarca.openvitals.domain.strap.recovery
import tech.mmarca.openvitals.domain.strap.score
import tech.mmarca.openvitals.domain.strap.sleepOxygen

/** What the app kept of the strap's own figures for a day. Asks nothing of the strap. */
class StrapDays @Inject constructor(private val details: StrapDetailDao, private val settings: StrapSettings) {

    /** [night] is the day's main sleep; the oxygen of a day without one is not known. PAI goes by the calendar, as the strap counts it. */
    suspend fun of(date: LocalDate, night: TimeSpan?, zone: ZoneId = ZoneId.systemDefault()): StrapDay {
        val oxygen = night?.let { (start, end) ->
            sleepOxygen(
                details.oxygenBetween(start.epochSecond, end.epochSecond).map { it.percent },
                details.dropsBetween(start.epochSecond, end.epochSecond).size,
            )
        }
        return StrapDay(
            date = date,
            oxygen = oxygen,
            pai = details.paiOn(date.toEpochDay())?.let { PaiScore(it.day, it.week) },
            workouts = details.workoutsBetween(date.personalStart(zone).epochSecond, date.personalEnd(zone).epochSecond).map { it.toEffect() },
            isRead = settings.enabled,
            offersRecovery = settings.announced?.let { HistoryDataType.RECOVERY_HEART_RATE.code in it },
        )
    }
}

/** Keeps what a read brought that Health Connect has no record for. */
internal suspend fun StrapDetailDao.save(readings: StrapReadings, zone: ZoneId) {
    readings.records.filterIsInstance<SleepSpO2Sample>().filter { it.spo2 in PlausibleOxygen }
        .map { StrapSleepOxygenEntity(it.timestamp, it.spo2) }
        .chunked(InsertBatch).forEach { replaceOxygen(it) }
    val drops = readings.records.filterIsInstance<SpO2OsaEvent>().map { StrapOxygenDropEntity(it.timestamp, it.spo2Decrease) }
    if (drops.isNotEmpty()) replaceDrops(drops)
    val pai = readings.records.filterIsInstance<PaiRecord>().sortedBy { it.timestamp }.mapNotNull { record ->
        val day = Instant.ofEpochSecond(record.timestamp).atZone(zone).toLocalDate().toEpochDay()
        record.score()?.let { StrapPaiEntity(day, it.day, it.week) }
    }
    // The last of a day stands.
    if (pai.isNotEmpty()) replacePai(pai.associateBy { it.epochDay }.values.toList())
    saveWorkouts(readings)
}

/** A workout's effect and its recovery are read apart, so what one read lacks is kept from the one before. */
private suspend fun StrapDetailDao.saveWorkouts(readings: StrapReadings) {
    val effects = readings.workouts.mapNotNull { it.summary.effect() }.associateBy { it.start.epochSecond }
    val recoveries = readings.records.filterIsInstance<RecoveryHeartRate>()
        .mapNotNull { record -> record.recovery()?.let { record.trackId to it } }.toMap()
    val starts = effects.keys + recoveries.keys
    if (starts.isEmpty()) return
    val known = workoutsBetween(starts.min(), starts.max() + 1).associateBy { it.startSecond }
    replaceWorkouts(
        starts.map { start ->
            val before = known[start]
            val effect = effects[start]
            val recovery = recoveries[start]
            StrapWorkoutEntity(
                startSecond = start,
                aerobic = effect?.aerobic ?: before?.aerobic,
                anaerobic = effect?.anaerobic ?: before?.anaerobic,
                load = effect?.load ?: before?.load,
                recoveryFrom = recovery?.fromBpm ?: before?.recoveryFrom,
                recoveryTo = recovery?.toBpm ?: before?.recoveryTo,
            )
        },
    )
}

private fun StrapWorkoutEntity.toEffect() = WorkoutEffect(
    start = Instant.ofEpochSecond(startSecond),
    aerobic = aerobic,
    anaerobic = anaerobic,
    load = load,
    recovery = recoveryFrom?.let { from -> recoveryTo?.let { to -> WorkoutRecovery(from, to) } },
)

private const val InsertBatch = 500
