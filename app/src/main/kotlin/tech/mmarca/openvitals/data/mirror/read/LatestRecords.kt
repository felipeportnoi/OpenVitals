package tech.mmarca.openvitals.data.mirror.read

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Duration
import java.time.Instant
import javax.inject.Inject
import tech.mmarca.openvitals.data.mirror.codec.MirrorRecordType
import tech.mmarca.openvitals.data.mirror.db.MirrorRecordDao

/** Zepp, which writes the band's data to Health Connect. */
const val ZeppPackage = "com.huami.watch.hmwatchmanager"

/** How far the data goes: the end of the last record, and whether Zepp wrote it or this app read it from the band. */
data class LatestRecord(val time: Instant, val fromZepp: Boolean, val fromStrap: Boolean = false)

/** Reads from the local copy alone, so asking costs Health Connect nothing. */
class LatestRecords internal constructor(
    private val records: MirrorRecordDao,
    private val ownPackage: String,
    private val now: () -> Instant,
) {
    @Inject
    constructor(records: MirrorRecordDao, @ApplicationContext context: Context) :
        this(records, context.packageName, Instant::now)

    /** Zepp's last record of the past days when it has one, else the last of any other app; null without either. */
    suspend fun latest(): LatestRecord? {
        val until = now()
        val latest = records.latestEndByOrigin(
            types = WatchTypes,
            sinceMillis = until.minus(LookBack).toEpochMilli(),
            untilMillis = until.toEpochMilli(),
            ownPackage = ownPackage,
        )
        val chosen = latest.firstOrNull { it.originPackage == ZeppPackage } ?: latest.maxByOrNull { it.endMillis }
        return chosen?.let { LatestRecord(Instant.ofEpochMilli(it.endMillis), it.originPackage == ZeppPackage) }
    }

    private companion object {
        val LookBack: Duration = Duration.ofDays(7)

        /** What a band measures through the day and the night. */
        val WatchTypes = listOf(
            MirrorRecordType.HeartRate,
            MirrorRecordType.Steps,
            MirrorRecordType.SleepSession,
            MirrorRecordType.ExerciseSession,
            MirrorRecordType.OxygenSaturation,
        ).map { it.code }
    }
}
