package tech.mmarca.openvitals.data.strap

import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.SkinTemperatureRecord
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.reflect.KClass
import kotlinx.coroutines.CancellationException
import org.openstrap.protocol.history.StressSample
import tech.mmarca.openvitals.data.local.strap.StrapDetailDao
import tech.mmarca.openvitals.data.local.strap.StrapNightTemperatureDao
import tech.mmarca.openvitals.data.local.strap.StrapNightTemperatureEntity
import tech.mmarca.openvitals.data.local.strap.StrapStressDao
import tech.mmarca.openvitals.data.local.strap.StrapStressEntity
import tech.mmarca.openvitals.data.mirror.codec.MirrorRecordType
import tech.mmarca.openvitals.data.mirror.db.MirrorRecordDao
import tech.mmarca.openvitals.data.mirror.read.ZeppPackage
import tech.mmarca.openvitals.domain.strap.NightTemperature
import tech.mmarca.openvitals.domain.strap.StrapReadings
import tech.mmarca.openvitals.domain.strap.StrapRecords
import tech.mmarca.openvitals.domain.strap.TemperatureBaselineNights
import tech.mmarca.openvitals.domain.strap.TimeSpan
import tech.mmarca.openvitals.domain.strap.nightTemperatures
import tech.mmarca.openvitals.domain.strap.skinTemperatureClientId
import tech.mmarca.openvitals.domain.strap.temperatureBaseline

/** What the grant to write skin temperature is called. */
internal val TemperatureWritePermission: String = HealthPermission.getWritePermission(SkinTemperatureRecord::class)

/**
 * What the strap measures that is not a Health Connect record as it comes: its stress, its figures in
 * [StrapDetailDao], and each night's temperature in degrees. The temperature also goes to Health Connect, which keeps how far a night was from
 * what is usual, once enough nights are known to say what that is.
 */
internal class StrapOwnData(
    private val stress: StrapStressDao,
    private val nights: StrapNightTemperatureDao,
    private val details: StrapDetailDao,
    private val mirror: MirrorRecordDao,
) {
    suspend fun save(readings: StrapReadings, zone: ZoneId) {
        val stressed = readings.records.filterIsInstance<StressSample>().filter { it.stress in 1..100 }
        stressed.chunked(InsertBatch).forEach { batch -> stress.replace(batch.map { StrapStressEntity(it.timestamp, it.stress) }) }

        details.save(readings, zone)

        val measured = nightTemperatures(readings, zone)
        if (measured.isEmpty()) return
        val known = nights.since(measured.first().date.toEpochDay()).associateBy { it.epochDay }
        nights.replace(measured.map { it.toEntity() }.filter { it != known[it.epochDay]?.copy(recorded = false) })
    }

    /**
     * Writes the nights Health Connect does not have yet, and takes back those Zepp wrote since. A failure
     * leaves them for the next read: nothing else of this one depends on them.
     */
    suspend fun recordNights(
        records: StrapRecords,
        today: LocalDate,
        insert: suspend (List<Record>) -> Unit,
        delete: suspend (KClass<out Record>, List<String>) -> Unit,
    ) {
        try {
            val stored = nights.since(today.minusDays(RecordedDays + TemperatureBaselineNights).toEpochDay())
            val celsius = stored.associate { LocalDate.ofEpochDay(it.epochDay) to it.celsius }
            val recent = stored.filter { it.epochDay >= today.minusDays(RecordedDays).toEpochDay() }
            if (recent.isEmpty()) return
            val zepp = zeppNights(Instant.ofEpochSecond(recent.first().startSecond).minus(Duration.ofDays(1)))
            val twice = recent.filter { night -> night.recorded && zepp.any(night.toNight().span::overlaps) }
            if (twice.isNotEmpty()) {
                delete(SkinTemperatureRecord::class, twice.map { skinTemperatureClientId(LocalDate.ofEpochDay(it.epochDay)) })
                nights.replace(twice.map { it.copy(recorded = false) })
            }
            val ready = recent.filterNot { it.recorded }.mapNotNull { night ->
                val known = night.toNight()
                val baseline = temperatureBaseline(known.date, celsius) ?: return@mapNotNull null
                // Zepp's own record of a night stands.
                if (zepp.any(known.span::overlaps)) null else night to records.skinTemperature(known, baseline)
            }
            if (ready.isEmpty()) return
            insert(ready.map { it.second })
            nights.replace(ready.map { it.first.copy(recorded = true) })
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            return
        }
    }

    private suspend fun zeppNights(since: Instant): List<TimeSpan> =
        mirror.spansOfOrigin(MirrorRecordType.SkinTemperature.code, ZeppPackage, since.toEpochMilli())
            .map { TimeSpan(Instant.ofEpochMilli(it.startMillis), Instant.ofEpochMilli(it.endMillis)) }

    private fun NightTemperature.toEntity() =
        StrapNightTemperatureEntity(date.toEpochDay(), span.start.epochSecond, span.end.epochSecond, celsius, recorded = false)

    private fun StrapNightTemperatureEntity.toNight() = NightTemperature(
        LocalDate.ofEpochDay(epochDay),
        TimeSpan(Instant.ofEpochSecond(startSecond), Instant.ofEpochSecond(endSecond)),
        celsius,
    )

    private companion object {
        const val InsertBatch = 500

        /** A night older than this stays out of Health Connect: the grant came too late for it. */
        const val RecordedDays = 30L
    }
}
