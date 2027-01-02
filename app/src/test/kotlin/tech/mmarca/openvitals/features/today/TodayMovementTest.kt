package tech.mmarca.openvitals.features.today

import com.google.common.truth.Truth.assertThat
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.After
import org.junit.Test
import org.openstrap.protocol.services.StepTotals
import tech.mmarca.openvitals.core.period.PersonalDays
import tech.mmarca.openvitals.domain.strap.KnownSteps
import tech.mmarca.openvitals.domain.strap.LiveStepCount

/** The band counts from midnight; the card counts the user's day. */
class TodayMovementTest {

    private val zone = ZoneId.of("America/Sao_Paulo")
    private val monday = LocalDate.of(2026, 9, 14)
    private val tuesday = monday.plusDays(1)

    @After fun forgetTheDays() = PersonalDays.update(PersonalDays())

    private fun at(text: String): Instant = LocalDateTime.parse(text).atZone(zone).toInstant()

    private fun page(day: LocalDate, count: Long, until: Instant, bandDay: LocalDate, sinceMidnight: Long) = TodayUiState(
        selectedDate = day,
        hasStrap = true,
        stepsHistory = StepsHistory(KnownSteps(count, until), bandDay, sinceMidnight),
    )

    @Test fun `awake after midnight the band's steps add to the evening's`() {
        PersonalDays.update(PersonalDays(mapOf(monday to at("2026-09-13T23:00"))))
        // 9000 by midnight, 300 since.
        val state = page(monday, 9_300, at("2026-09-15T00:50"), bandDay = tuesday, sinceMidnight = 9_000)
        val band = StrapTotals(StepTotals(340, 250, 12), tuesday, isLive = true)

        assertThat(LiveStepCount().movement(state, band, at("2026-09-15T01:00"), zone)).isEqualTo(MovementNow(9_340, isLive = true))
    }

    @Test fun `after the sleep the steps before it stay with the day before`() {
        PersonalDays.update(PersonalDays(mapOf(monday to at("2026-09-13T23:00"), tuesday to at("2026-09-15T02:30"))))
        // The band has 400 from before the sleep, and 100 since.
        val state = page(tuesday, 100, at("2026-09-15T10:50"), bandDay = tuesday, sinceMidnight = -400)
        val band = StrapTotals(StepTotals(520, 390, 20), tuesday, isLive = true)

        assertThat(LiveStepCount().movement(state, band, at("2026-09-15T11:00"), zone)).isEqualTo(MovementNow(120, isLive = true))
    }

    @Test fun `steps from before the sleep are not the new day's, with nothing recorded since`() {
        PersonalDays.update(PersonalDays(mapOf(monday to at("2026-09-13T23:00"), tuesday to at("2026-09-15T02:30"))))
        val state = page(tuesday, 0, at("2026-09-15T03:00"), bandDay = tuesday, sinceMidnight = -400)
        val band = StrapTotals(StepTotals(415, 310, 16), tuesday, isLive = true)

        assertThat(LiveStepCount().movement(state, band, at("2026-09-15T10:00"), zone)).isEqualTo(MovementNow(15, isLive = true))
    }

    @Test fun `the band's count alone is not the steps of a day that began at another hour`() {
        PersonalDays.update(PersonalDays(mapOf(monday to at("2026-09-13T23:00"))))
        val band = StrapTotals(StepTotals(20, 15, 1), tuesday, isLive = true)
        // Tuesday's midnight is not where Monday began.
        val state = TodayUiState(selectedDate = monday, hasStrap = true)

        assertThat(LiveStepCount().movement(state, band, at("2026-09-15T00:30"), zone)).isEqualTo(MovementNow(null, isLive = false))
    }

    @Test fun `what was read before midnight is not added to the band's new count`() {
        PersonalDays.update(PersonalDays(mapOf(monday to at("2026-09-13T23:00"))))
        val state = page(monday, 9_000, at("2026-09-14T23:50"), bandDay = monday, sinceMidnight = 0)
        val band = StrapTotals(StepTotals(20, 15, 1), tuesday, isLive = true)

        assertThat(LiveStepCount().movement(state, band, at("2026-09-15T00:05"), zone)).isEqualTo(MovementNow(9_000, isLive = false))
    }
}
