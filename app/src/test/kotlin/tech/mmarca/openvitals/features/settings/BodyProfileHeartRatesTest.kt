package tech.mmarca.openvitals.features.settings

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import tech.mmarca.healthcalculations.insights.HeartRateZoneBasis
import tech.mmarca.healthcalculations.preferences.BiologicalSex
import tech.mmarca.healthcalculations.preferences.BodyProfile
import tech.mmarca.healthcalculations.preferences.HeartZoneThresholds

class BodyProfileHeartRatesTest {

    private val today = LocalDate.of(2026, 12, 21)

    @Test fun `without a birth year nothing is worked out`() {
        assertNull(bodyProfileHeartRates(BodyProfile(maxHeartRateBpm = 190), today = today))
        assertNull(bodyProfileHeartRates(BodyProfile(birthYear = 2030), today = today))
    }

    @Test fun `a birth year alone gives the Tanaka maximum and zones as shares of it`() {
        val rates = bodyProfileHeartRates(BodyProfile(birthYear = 1986), today = today)!!

        // 208 - 0.7 x 40 = 180.
        assertEquals(40, rates.ageYears)
        assertEquals(180, rates.ageEstimateBpm)
        assertEquals(180, rates.maxBpm)
        assertEquals(MaxHeartRateSource.AGE, rates.maxSource)
        assertNull(rates.restingBpm)
        // ACSM %HRmax lower bounds 0, 57, 64, 77, 96 percent of 180.
        assertEquals(
            listOf(
                HeartRateZoneRange(0, 102),
                HeartRateZoneRange(103, 115),
                HeartRateZoneRange(116, 138),
                HeartRateZoneRange(139, 172),
                HeartRateZoneRange(173, 180),
            ),
            rates.zones,
        )
    }

    @Test fun `a woman's estimate follows Gulati and moves with the sex`() {
        val rates = bodyProfileHeartRates(BodyProfile(birthYear = 1986, sex = BiologicalSex.FEMALE), today = today)!!

        // 206 - 0.88 x 40 = 170.8.
        assertEquals(171, rates.ageEstimateBpm)
        assertEquals(171, rates.maxBpm)
        assertTrue(usesGulatiFormula(BiologicalSex.FEMALE))
    }

    @Test fun `an entered maximum wins over the age, and the estimate is still shown`() {
        val rates = bodyProfileHeartRates(
            BodyProfile(birthYear = 1986, maxHeartRateBpm = 195),
            BodyProfileHeartRateReadings(observedMaxBpm = 188, nightRestingBpm = 55),
            today = today,
        )!!

        assertEquals(195, rates.maxBpm)
        assertEquals(MaxHeartRateSource.ENTERED, rates.maxSource)
        assertEquals(180, rates.ageEstimateBpm)
    }

    @Test fun `a believable measured maximum wins over the age and the zones use the reserve`() {
        val profile = BodyProfile(birthYear = 1986)
        val readings = BodyProfileHeartRateReadings(observedMaxBpm = 188, nightRestingBpm = 55)
        val rates = bodyProfileHeartRates(profile, readings, today = today)!!

        assertEquals(188, rates.maxBpm)
        assertEquals(MaxHeartRateSource.MEASURED, rates.maxSource)
        assertEquals(55, rates.restingBpm)
        val basis = HeartRateZoneBasis.of(profile, today, readings.observedMaxBpm, readings.nightRestingBpm)!!
        assertEquals(basis.maxBpm, rates.maxBpm)
        assertEquals(basis.boundsBpm, rates.zones.map { it.lowerBpm })
        assertEquals(188, rates.zones.last().upperBpm)
    }

    @Test fun `an easy week's peak does not count as measured`() {
        val rates = bodyProfileHeartRates(
            BodyProfile(birthYear = 1986),
            BodyProfileHeartRateReadings(observedMaxBpm = 140, nightRestingBpm = 55),
            today = today,
        )!!

        assertEquals(180, rates.maxBpm)
        assertEquals(MaxHeartRateSource.AGE, rates.maxSource)
    }

    @Test fun `the user's own limits replace the zones but not the maximum`() {
        val manual = HeartZoneThresholds(100, 120, 140, 160, 175)
        val rates = bodyProfileHeartRates(BodyProfile(birthYear = 1986), manualZones = manual, today = today)!!

        assertTrue(rates.manualZones)
        assertEquals(180, rates.maxBpm)
        assertEquals(HeartRateZoneRange(100, 119), rates.zones.first())
        assertEquals(HeartRateZoneRange(175, null), rates.zones.last())
    }
}
