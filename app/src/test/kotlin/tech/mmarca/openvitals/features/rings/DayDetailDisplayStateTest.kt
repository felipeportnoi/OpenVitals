package tech.mmarca.openvitals.features.rings

import java.time.Duration
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import tech.mmarca.healthcalculations.model.HeartRateSample
import tech.mmarca.healthcalculations.model.SleepData
import tech.mmarca.healthcalculations.model.SleepStage
import tech.mmarca.openvitals.domain.daily.SleepStageMinutes

class DayDetailDisplayStateTest {

    private val bedtime = Instant.parse("2026-09-29T23:00:00Z")

    private fun night(vararg stages: Pair<Int, Long>): SleepData {
        var at = bedtime
        val built = stages.map { (type, minutes) ->
            val end = at.plusSeconds(minutes * 60)
            SleepStage(startTime = at, endTime = end, stageType = type).also { at = end }
        }
        return SleepData(
            id = "n",
            startTime = bedtime,
            endTime = at,
            durationMs = Duration.between(bedtime, at).toMillis(),
            source = "test",
            stages = built,
        )
    }

    @Test fun `lying awake at either end is time awake but not an awakening`() {
        val detail = nightDetail(
            night(
                SleepStage.STAGE_AWAKE to 10,
                SleepStage.STAGE_LIGHT to 100,
                SleepStage.STAGE_AWAKE to 5,
                SleepStage.STAGE_AWAKE_IN_BED to 5,
                SleepStage.STAGE_DEEP to 60,
                SleepStage.STAGE_AWAKE to 20,
            ),
            heartRate = emptyList(),
            restingBpm = 50,
            stages = null,
        )

        assertEquals(1, detail.awakenings)
        assertEquals(Duration.ofMinutes(40), detail.awake)
        assertNull(detail.heartRateRange)
    }

    @Test fun `only the night's own heart rate is drawn, over its own span`() {
        val detail = nightDetail(
            night(SleepStage.STAGE_LIGHT to 100),
            heartRate = listOf(-10L to 120L, 0L to 60L, 50L to 50L, 100L to 70L, 110L to 130L).map { (minute, bpm) ->
                HeartRateSample(bedtime.plusSeconds(minute * 60), bpm, "test")
            },
            restingBpm = 50,
            stages = null,
        )

        assertEquals(listOf(0f, 0.5f, 1f), detail.heartRate.map { it.x })
        assertEquals(listOf(0.5f, 0f, 1f), detail.heartRate.map { it.y })
        assertEquals(50.0..70.0, detail.heartRateRange)
    }

    @Test fun `without a resting heart rate there is no stress line`() {
        val detail = nightDetail(
            night(SleepStage.STAGE_LIGHT to 100),
            heartRate = listOf(HeartRateSample(bedtime, 60, "test")),
            restingBpm = null,
            stages = null,
        )

        assertTrue(detail.stress.isEmpty())
    }

    @Test fun `each stage is a share of the whole night, awake time included`() {
        val detail = nightDetail(
            night(SleepStage.STAGE_LIGHT to 100),
            heartRate = emptyList(),
            restingBpm = null,
            stages = SleepStageMinutes(lightMinutes = 50, deepMinutes = 20, remMinutes = 25, awakeMinutes = 5),
        )

        assertEquals(listOf(5, 50, 20, 25), detail.stages.map { it.percent })
    }
}
