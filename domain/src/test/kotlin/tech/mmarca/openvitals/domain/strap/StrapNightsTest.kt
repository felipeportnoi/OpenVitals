package tech.mmarca.openvitals.domain.strap

import com.google.common.truth.Truth.assertThat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Test
import org.openstrap.protocol.history.SkinTemperatureSample
import org.openstrap.protocol.history.SleepResult
import org.openstrap.protocol.history.SleepStage

class StrapNightsTest {

    private val day = LocalDate.of(2026, 12, 30)
    private val midnight = day.atStartOfDay(ZoneOffset.UTC).toEpochSecond()

    /** Asleep from 23:00 to 07:00, in minutes from the midnight before. */
    private val sleep = SleepResult(
        timestamp = midnight, belongTime = midnight, version = 1, hasMainSleep = true,
        mainSleepStart = 1380, mainSleepEnd = 1860, onBedTime = 1380, offBedTime = 1860, isRemSupported = true,
        isShortSleepSupported = true, hasShortSleep = false, averageHeartRate = 52, sleepScore = 80, shortSleeps = emptyList(),
        mainStages = listOf(SleepStage(1380, 1859, 4)), shortStages = emptyList(),
        remSleepLength = 0, lightSleepLength = 480, deepSleepLength = 0, wakeLength = 0,
    )

    private fun nights(minutes: IntRange, celsius: (Int) -> Int?) = nightTemperatures(
        StrapReadings(
            records = listOf(sleep) + minutes.map { SkinTemperatureSample(midnight + it * 60L, celsius(it), 2_200) },
            workouts = emptyList(), nextStart = emptyMap(), failed = emptySet(),
        ),
        ZoneOffset.UTC,
    )

    @Test fun `a night is its middle temperature from midnight on, minutes awake left out`() {
        val night = nights(-120..600) { if (it in 0 until 420) 3_450 else 3_000 }.single()
        assertThat(night.date).isEqualTo(day)
        assertThat(night.span).isEqualTo(TimeSpan(Instant.ofEpochSecond(midnight), Instant.ofEpochSecond(midnight + 420 * 60)))
        assertThat(night.celsius).isWithin(0.001).of(34.5)
    }

    @Test fun `a night half measured, or begun before the readings, is not known`() {
        assertThat(nights(-120..600) { if (it < 200) 3_450 else null }).isEmpty()
        assertThat(nights(30..600) { 3_450 }).isEmpty()
    }

    @Test fun `what is usual takes three earlier nights and never the night itself`() {
        val known = (1L..3L).associate { day.minusDays(it) to 34.0 + it } + (day to 40.0) + (day.minusDays(60) to 20.0)
        assertThat(temperatureBaseline(day, known)).isWithin(0.001).of(36.0)
        assertThat(temperatureBaseline(day.minusDays(1), known)).isNull()
    }

    @Test fun `an empty temperature says how many nights are missing until the fourth, which shows`() {
        fun gap(measured: Int, night: LocalDate = day) =
            skinTemperatureGap(night, day, (0L until measured).map { day.minusDays(it) }.toSet())
        assertThat((1..3).map { gap(it) }).containsExactly(
            SkinTemperatureGap.NightsMissing(3), SkinTemperatureGap.NightsMissing(2), SkinTemperatureGap.NightsMissing(1),
        ).inOrder()
        assertThat(gap(4)).isNull()
        // Once one shows, those before it only said what is usual.
        assertThat(gap(4, day.minusDays(2))).isEqualTo(SkinTemperatureGap.ReferenceNight)
        assertThat(skinTemperatureGap(day, day, setOf(day.minusDays(1)))).isEqualTo(SkinTemperatureGap.NotMeasured)
    }

    @Test fun `nights too old to compare with are not counted`() {
        val old = (40L..43L).map { day.minusDays(it) }.toSet()
        assertThat(skinTemperatureGap(day, day, old + day)).isEqualTo(SkinTemperatureGap.NightsMissing(3))
    }
}
