package tech.mmarca.openvitals.healthconnect

import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.time.TimeRangeFilter
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import tech.mmarca.openvitals.core.period.DayTurn
import tech.mmarca.openvitals.core.period.PersonalDays
import tech.mmarca.openvitals.domain.daily.personalDays

/**
 * Keeps [PersonalDays] in step with the sleep: read again when the health data changed since, so a night that
 * comes late moves its day by itself. Sleep that could not be read leaves the days as they were, and is asked
 * for again after [RetryAfter]: not knowing is not the same as not having slept.
 */
internal class PersonalDaysSource(
    private val support: () -> HealthConnectReaderSupport,
    private val dataChangedMillis: () -> Long,
    private val turn: () -> DayTurn,
    private val now: () -> Instant = Instant::now,
) {
    private class Read(val dataChangedMillis: Long, val at: Instant, val worked: Boolean, val zone: ZoneId)

    private val mutex = Mutex()

    @Volatile
    private var last: Read? = null

    suspend fun refresh() {
        if (isFresh()) return
        mutex.withLock {
            if (isFresh()) return
            val changed = dataChangedMillis()
            val at = now()
            val zone = ZoneId.systemDefault()
            val sessions = try {
                support().withNullableLogging("readNightsForDays") {
                    support().client().readRecordsPaged(
                        recordType = SleepSessionRecord::class,
                        timeRangeFilter = TimeRangeFilter.between(at.minus(Reach), at),
                        ascendingOrder = true,
                        pageSize = 200,
                    ).map { it.toSleepData() }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // A writer's read throws instead of falling back; the days do not matter to it.
                null
            }
            if (sessions != null) PersonalDays.update(personalDays(sessions, turn(), zone))
            last = Read(changed, at, worked = sessions != null, zone = zone)
        }
    }

    private fun isFresh(): Boolean {
        val read = last ?: return false
        return if (read.worked) {
            read.dataChangedMillis == dataChangedMillis() && read.zone == ZoneId.systemDefault()
        } else {
            Duration.between(read.at, now()) < RetryAfter
        }
    }

    private companion object {
        /** The year on screen and the one it is compared with. */
        val Reach: Duration = Duration.ofDays(2 * 366)
        val RetryAfter: Duration = Duration.ofMinutes(1)
    }
}
