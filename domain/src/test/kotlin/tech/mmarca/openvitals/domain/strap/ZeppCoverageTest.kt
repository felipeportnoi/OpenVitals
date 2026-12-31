package tech.mmarca.openvitals.domain.strap

import androidx.health.connect.client.records.HeartRateVariabilityRmssdRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import com.google.common.truth.Truth.assertThat
import java.time.Instant
import java.time.ZoneId
import org.junit.Test

class ZeppCoverageTest {

    private fun span(start: String, end: String = start) = TimeSpan(Instant.parse(start), Instant.parse(end))

    private val coverage = ZeppCoverage(
        spans = mapOf(
            StepsRecord::class to listOf(span("2026-12-30T10:05:00Z", "2026-12-30T10:30:00Z")),
            SleepSessionRecord::class to listOf(span("2026-12-30T02:00:00Z", "2026-12-30T09:00:00Z")),
            HeartRateVariabilityRmssdRecord::class to listOf(span("2026-12-30T09:00:00Z")),
        ),
        zone = ZoneId.of("America/Bahia"),
    )

    @Test fun `steps are covered by the quarter of an hour`() {
        assertThat(coverage.covers(StepsRecord::class, span("2026-12-30T10:00:00Z", "2026-12-30T10:15:00Z"))).isTrue()
        assertThat(coverage.covers(StepsRecord::class, span("2026-12-30T10:30:00Z", "2026-12-30T10:45:00Z"))).isFalse()
    }

    @Test fun `a night is covered by any overlap`() {
        assertThat(coverage.covers(SleepSessionRecord::class, span("2026-12-30T01:40:00Z", "2026-12-30T08:50:00Z"))).isTrue()
        assertThat(coverage.covers(SleepSessionRecord::class, span("2026-12-30T17:00:00Z", "2026-12-30T17:40:00Z"))).isFalse()
    }

    @Test fun `a single figure is covered by the user's own day`() {
        assertThat(coverage.covers(HeartRateVariabilityRmssdRecord::class, span("2026-12-31T02:30:00Z"))).isTrue()
        assertThat(coverage.covers(HeartRateVariabilityRmssdRecord::class, span("2026-12-31T04:00:00Z"))).isFalse()
    }
}
