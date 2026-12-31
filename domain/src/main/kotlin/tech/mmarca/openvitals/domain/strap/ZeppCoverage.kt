package tech.mmarca.openvitals.domain.strap

import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.reflect.KClass

/**
 * What Zepp already wrote of the same strap, so that nothing counts twice. Zepp's copy stands: steps and heart
 * rate by the quarter of an hour, a night or a workout by overlap, and a single figure by the day.
 */
class ZeppCoverage(spans: Map<KClass<out Record>, List<TimeSpan>>, private val zone: ZoneId) {

    private val slots: Map<KClass<out Record>, Set<Long>> = listOf<KClass<out Record>>(StepsRecord::class, HeartRateRecord::class).associateWith { type ->
        spans[type].orEmpty().flatMapTo(HashSet()) { slotsOf(it) }
    }
    private val sessions = listOf<KClass<out Record>>(SleepSessionRecord::class, ExerciseSessionRecord::class).associateWith { spans[it].orEmpty() }
    private val days: Map<KClass<out Record>, Set<LocalDate>> =
        spans.filterKeys { it !in slots && it !in sessions }.mapValues { (_, covered) -> covered.mapTo(HashSet()) { dayOf(it.start) } }

    fun covers(type: KClass<out Record>, span: TimeSpan): Boolean = when (type) {
        in slots -> slotsOf(span).any { it in slots.getValue(type) }
        in sessions -> sessions.getValue(type).any(span::overlaps)
        else -> dayOf(span.start) in days[type].orEmpty()
    }

    private fun slotsOf(span: TimeSpan): LongRange =
        span.start.epochSecond / SlotSeconds..(span.end.epochSecond - 1).coerceAtLeast(span.start.epochSecond) / SlotSeconds

    private fun dayOf(time: Instant): LocalDate = time.atZone(zone).toLocalDate()

    private companion object {
        const val SlotSeconds = 15 * 60L
    }
}
