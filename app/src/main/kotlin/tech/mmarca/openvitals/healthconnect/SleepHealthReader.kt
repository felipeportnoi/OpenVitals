package tech.mmarca.openvitals.healthconnect

import tech.mmarca.healthcalculations.model.asleepDurationMs
import tech.mmarca.openvitals.domain.daily.sleepDays
import tech.mmarca.openvitals.domain.daily.SleepDay
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.time.TimeRangeFilter
import tech.mmarca.healthcalculations.model.DailySleepDuration
import tech.mmarca.healthcalculations.model.SleepData
import tech.mmarca.healthcalculations.model.SleepReadData
import tech.mmarca.healthcalculations.model.mergeSleepSessions
import tech.mmarca.healthcalculations.model.mergedSleepSessionComponentIds
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.Period
import java.time.ZoneId

internal class SleepHealthReader(
    private val support: HealthConnectReaderSupport,
) {
    suspend fun readSleepSession(date: LocalDate): SleepData? {
        val (start, end) = support.dayRange(date)
        val queryStart = start.minus(Duration.ofDays(1))
        return support.withNullableLogging("readSleepSession[$date][$queryStart..$end]") {
            val sessions = support.client().readRecordsPaged(
                recordType = SleepSessionRecord::class,
                timeRangeFilter = TimeRangeFilter.between(queryStart, end),
                ascendingOrder = false,
                pageSize = 50,
            ).map { it.toSleepData() }

            mergeSleepSessions(sessions).firstOrNull { session ->
                !session.endTime.isBefore(start) && session.endTime.isBefore(end)
            }
        }
    }

    suspend fun readLastSleepSession(): SleepData? =
        support.withNullableLogging("readLastSleepSession") {
            val sessions = support.client().readRecordsPaged(
                recordType = SleepSessionRecord::class,
                timeRangeFilter = TimeRangeFilter.before(Instant.now()),
                ascendingOrder = false,
                pageSize = 50,
                maxRecords = 50,
            ).map { it.toSleepData() }

            mergeSleepSessions(sessions).firstOrNull()
        }

    suspend fun readSleepSessions(start: Instant, end: Instant): List<SleepData> =
        support.withLogging("readSleepSessions[$start..$end]", emptyList()) {
            val sessions = support.client().readRecordsPaged(
                recordType = SleepSessionRecord::class,
                timeRangeFilter = TimeRangeFilter.between(start, end),
                ascendingOrder = false,
                pageSize = 50,
            ).map { it.toSleepData() }

            mergeSleepSessions(sessions)
        }

    suspend fun readSleepData(
        startDate: LocalDate,
        endDate: LocalDate,
    ): SleepReadData {
        if (startDate.isAfter(endDate)) return SleepReadData()

        val zone = ZoneId.systemDefault()
        val days = readSleepDays(startDate, endDate, zone)
        return SleepReadData(
            sessions = days.values.flatMap { it.nightSessions + it.naps }.sortedByDescending { it.endTime },
            dailyAggregateDurations = days.toDurations(startDate, endDate),
        )
    }

    /** How long each day's night was slept, naps left out: the figure every screen shows. */
    suspend fun readDailySleepDurations(
        startDate: LocalDate,
        endDate: LocalDate,
    ): List<DailySleepDuration> {
        if (startDate.isAfter(endDate)) return emptyList()
        return readSleepDays(startDate, endDate, ZoneId.systemDefault()).toDurations(startDate, endDate)
    }

    private suspend fun readSleepDays(startDate: LocalDate, endDate: LocalDate, zone: ZoneId): Map<LocalDate, SleepDay> {
        // Days wider than asked for: a night slept in parts must be whole before it is filed.
        val sessions = readSleepSessions(
            startDate.minusDays(2).atStartOfDay(zone).toInstant(),
            endDate.plusDays(2).atStartOfDay(zone).toInstant(),
        )
        return sleepDays(sessions, zone).filterKeys { it in startDate..endDate }
    }

    private fun Map<LocalDate, SleepDay>.toDurations(startDate: LocalDate, endDate: LocalDate): List<DailySleepDuration> =
        datesBetween(startDate, endDate).map { date ->
            DailySleepDuration(date = date, durationMs = this[date]?.night?.asleepDurationMs() ?: 0L)
        }

    suspend fun readSleepSession(id: String): SleepData? =
        support.withNullableLogging("readSleepSession[$id]") {
            val componentIds = mergedSleepSessionComponentIds(id)
            if (componentIds == null) {
                support.client().readRecord(SleepSessionRecord::class, id).record.toSleepData()
            } else {
                val client = support.client()
                val sessions = componentIds.map { componentId ->
                    client.readRecord(SleepSessionRecord::class, componentId).record.toSleepData()
                }
                mergeSleepSessions(sessions).firstOrNull()
            }
        }
}

private fun datesBetween(startDate: LocalDate, endDate: LocalDate): List<LocalDate> =
    generateSequence(startDate) { current ->
        current.plusDays(1).takeUnless { it.isAfter(endDate) }
    }.toList()
