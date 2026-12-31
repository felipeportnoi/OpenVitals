package tech.mmarca.openvitals.features.today

import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import tech.mmarca.healthcalculations.model.HeartRateSample

/** Reads with nothing in them, as on a day the band was not worn. */
internal fun emptyRingReads(heartRate: List<HeartRateSample> = emptyList()) = RingReads(
    heartRate = heartRate,
    sleepSessions = emptyList(),
    observedMaxBpm = null,
    sleepGoal = Duration.ofHours(8),
    zone = ZoneId.systemDefault(),
)

internal fun emptyHistoryReads(first: LocalDate, last: LocalDate) = HistoryReads(
    first = first,
    last = last,
    rings = emptyRingReads(),
    restingHeartRate = emptyList(),
    hrv = emptyList(),
    workouts = emptyList(),
    heartScale = null,
)
