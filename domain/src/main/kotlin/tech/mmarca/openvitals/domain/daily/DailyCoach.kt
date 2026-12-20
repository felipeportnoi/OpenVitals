package tech.mmarca.openvitals.domain.daily

import java.time.Duration
import java.time.LocalTime

/*
 * The Today screen's coach: one recommendation for the day from today's
 * recovery, yesterday's strain and last night's sleep against its need.
 * Plain thresholds on the rings' own numbers, no new health calculation; the
 * constants are app heuristics, like the rings'.
 */

/** What the day calls for. */
enum class CoachAdvice {
    /** Recovery 67 or more: a hard session fits. */
    PUSH,

    /** Recovery 34-66, or a green day right after a very hard one: steady, moderate effort. */
    MAINTAIN,

    /** Recovery under 34: active rest. */
    RECOVER,

    /** Last night covered less than [SleepDebtPerformance] of the need: overrides the others, go to bed earlier. */
    SLEEP_DEBT,

    /** No recovery score: nothing to base a recommendation on. */
    NO_DATA,
}

data class DailyCoaching(
    val advice: CoachAdvice,
    /** The strain range the day suggests; null with [CoachAdvice.NO_DATA]. */
    val strainRange: ClosedFloatingPointRange<Double>?,
    /** True when a green recovery was held to [CoachAdvice.MAINTAIN] by yesterday's strain. */
    val afterHardDay: Boolean = false,
    /** Last night's asleep over need, 0.0 upward; null without a night. */
    val sleepPerformance: Double? = null,
    /** With [CoachAdvice.SLEEP_DEBT]: last night's wake time less the need, to be asleep by tonight. */
    val suggestedBedtime: LocalTime? = null,
)

/** Below this share of the need, last night was short enough to override the advice. */
const val SleepDebtPerformance = 0.85

/** Yesterday's strain at or above this holds a green day to moderate. */
const val HardDayStrain = 18.0

/**
 * Today's recommendation. [recoveryScore] is today's recovery (0-100),
 * [previousDayStrain] yesterday's strain (0-21), [sleepPerformance] last
 * night's asleep over need, [wakeTime] last night's local wake time and
 * [sleepNeed] the need it was measured against.
 *
 * The band of the recovery picks the advice and the strain range (green
 * 14-18, yellow 10-14, red 0-10, as [optimalStrainRange]). A green day after a
 * strain of [HardDayStrain] or more is held to the yellow range. A night under
 * [SleepDebtPerformance] of its need overrides with [CoachAdvice.SLEEP_DEBT],
 * keeping the range at most yellow, and suggests a bedtime of the wake time
 * less the need.
 */
fun coachDay(
    recoveryScore: Int?,
    previousDayStrain: Double?,
    sleepPerformance: Double?,
    wakeTime: LocalTime?,
    sleepNeed: Duration?,
): DailyCoaching {
    if (recoveryScore == null) return DailyCoaching(advice = CoachAdvice.NO_DATA, strainRange = null)
    val band = recoveryBand(recoveryScore)
    val afterHardDay = band == RecoveryBand.GREEN && previousDayStrain != null && previousDayStrain >= HardDayStrain
    val effectiveBand = if (afterHardDay) RecoveryBand.YELLOW else band
    val sleepDebt = sleepPerformance != null && sleepPerformance < SleepDebtPerformance
    if (sleepDebt) {
        val capped = if (effectiveBand == RecoveryBand.GREEN) RecoveryBand.YELLOW else effectiveBand
        return DailyCoaching(
            advice = CoachAdvice.SLEEP_DEBT,
            strainRange = optimalStrainRange(capped),
            afterHardDay = afterHardDay,
            sleepPerformance = sleepPerformance,
            suggestedBedtime = if (wakeTime != null && sleepNeed != null) wakeTime.minus(sleepNeed) else null,
        )
    }
    return DailyCoaching(
        advice = when (effectiveBand) {
            RecoveryBand.GREEN -> CoachAdvice.PUSH
            RecoveryBand.YELLOW -> CoachAdvice.MAINTAIN
            RecoveryBand.RED -> CoachAdvice.RECOVER
        },
        strainRange = optimalStrainRange(effectiveBand),
        afterHardDay = afterHardDay,
        sleepPerformance = sleepPerformance,
    )
}
