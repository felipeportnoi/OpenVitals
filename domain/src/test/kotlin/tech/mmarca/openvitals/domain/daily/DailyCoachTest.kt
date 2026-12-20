package tech.mmarca.openvitals.domain.daily

import com.google.common.truth.Truth.assertThat
import java.time.Duration
import java.time.LocalTime
import org.junit.Test

class DailyCoachTest {

    private fun coach(
        recovery: Int?,
        yesterdayStrain: Double? = 8.0,
        sleep: Double? = 1.0,
        wake: LocalTime? = LocalTime.of(7, 0),
        need: Duration? = Duration.ofHours(8),
    ) = coachDay(recovery, yesterdayStrain, sleep, wake, need)

    @Test fun `recovery bands pick the advice and the strain range at their edges`() {
        assertThat(coach(67).advice).isEqualTo(CoachAdvice.PUSH)
        assertThat(coach(67).strainRange).isEqualTo(14.0..18.0)
        assertThat(coach(66).advice).isEqualTo(CoachAdvice.MAINTAIN)
        assertThat(coach(34).advice).isEqualTo(CoachAdvice.MAINTAIN)
        assertThat(coach(34).strainRange).isEqualTo(10.0..14.0)
        assertThat(coach(33).advice).isEqualTo(CoachAdvice.RECOVER)
        assertThat(coach(33).strainRange).isEqualTo(0.0..10.0)
    }

    @Test fun `without a recovery score there is no advice`() {
        val coaching = coach(null)
        assertThat(coaching.advice).isEqualTo(CoachAdvice.NO_DATA)
        assertThat(coaching.strainRange).isNull()
    }

    @Test fun `a green day after a very hard one is held to moderate`() {
        val held = coach(80, yesterdayStrain = HardDayStrain)
        assertThat(held.advice).isEqualTo(CoachAdvice.MAINTAIN)
        assertThat(held.afterHardDay).isTrue()
        assertThat(held.strainRange).isEqualTo(10.0..14.0)
        assertThat(coach(80, yesterdayStrain = 17.9).advice).isEqualTo(CoachAdvice.PUSH)
        // Yesterday's strain only ever lowers a green day.
        assertThat(coach(20, yesterdayStrain = 20.0).afterHardDay).isFalse()
    }

    @Test fun `a short night overrides the advice and suggests a bedtime`() {
        val coaching = coach(80, sleep = 0.84, wake = LocalTime.of(6, 30), need = Duration.ofMinutes(8 * 60 + 15))
        assertThat(coaching.advice).isEqualTo(CoachAdvice.SLEEP_DEBT)
        // Never above moderate after a short night.
        assertThat(coaching.strainRange).isEqualTo(10.0..14.0)
        assertThat(coaching.suggestedBedtime).isEqualTo(LocalTime.of(22, 15))
        assertThat(coaching.sleepPerformance).isEqualTo(0.84)
    }

    @Test fun `sleep debt keeps a red day's rest range and the threshold is exclusive`() {
        assertThat(coach(20, sleep = 0.5).strainRange).isEqualTo(0.0..10.0)
        assertThat(coach(80, sleep = SleepDebtPerformance).advice).isEqualTo(CoachAdvice.PUSH)
        assertThat(coach(50, sleep = null).advice).isEqualTo(CoachAdvice.MAINTAIN)
    }

    @Test fun `sleep debt without a wake time has no bedtime`() {
        assertThat(coach(50, sleep = 0.6, wake = null).suggestedBedtime).isNull()
    }
}
