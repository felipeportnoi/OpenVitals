package tech.mmarca.openvitals.core.period

import java.time.LocalDate
import tech.mmarca.healthcalculations.model.DatePeriod

data class PeriodSelection(
    val selectedRange: TimeRange,
    val selectedDate: LocalDate,
) {
    fun selectRange(range: TimeRange, today: LocalDate = currentDay()): PeriodSelection =
        copy(selectedRange = range, selectedDate = selectedDate.coerceAtMost(today))

    fun previousPeriod(
        weekPeriodMode: WeekPeriodMode = WeekPeriodMode.MONDAY_TO_SUNDAY,
    ): PeriodSelection =
        copy(selectedDate = selectedRange.shift(selectedDate, steps = -1, weekPeriodMode = weekPeriodMode))

    fun nextPeriod(
        today: LocalDate = currentDay(),
        weekPeriodMode: WeekPeriodMode = WeekPeriodMode.MONDAY_TO_SUNDAY,
    ): PeriodSelection {
        val nextDate = selectedRange.shift(selectedDate, steps = 1, weekPeriodMode = weekPeriodMode)
        val nextPeriod = periodFor(selectedRange, nextDate, today, weekPeriodMode)
        return if (nextPeriod.start.isAfter(today) || nextPeriod.end.isAfter(today)) {
            this
        } else {
            copy(selectedDate = nextDate)
        }
    }

    fun selectDate(date: LocalDate, today: LocalDate = currentDay()): PeriodSelection =
        copy(selectedDate = date.coerceAtMost(today))

    fun period(
        today: LocalDate = currentDay(),
        weekPeriodMode: WeekPeriodMode = WeekPeriodMode.MONDAY_TO_SUNDAY,
    ): DatePeriod =
        periodFor(selectedRange, selectedDate, today, weekPeriodMode)
}
