package tech.mmarca.openvitals.core.period

import java.time.LocalDate

class PeriodSelectionDriver(
    initialRange: TimeRange,
    initialDate: LocalDate = currentDay(),
    /** The day it is: the user's, unless the screen goes by the calendar. */
    private val currentDate: () -> LocalDate = ::currentDay,
    initialWeekPeriodMode: WeekPeriodMode = WeekPeriodMode.MONDAY_TO_SUNDAY,
    private val onRangeSelected: (TimeRange) -> Unit = {},
) {
    var weekPeriodMode: WeekPeriodMode = initialWeekPeriodMode
    var selection: PeriodSelection = PeriodSelection(
        selectedRange = initialRange,
        selectedDate = initialDate.coerceAtMost(currentDate()),
    )
        private set
    private var userPinnedPastPeriod = isPastPeriod(selection)

    fun selectRange(range: TimeRange): PeriodSelection {
        onRangeSelected(range)
        return update(selection.selectRange(range, currentDate()), userPinnedPastPeriod)
    }

    fun previousPeriod(): PeriodSelection =
        updateUserSelection(selection.previousPeriod(weekPeriodMode))

    fun nextPeriod(): PeriodSelection? {
        val next = selection.nextPeriod(currentDate(), weekPeriodMode = weekPeriodMode)
        return if (next == selection) null else updateUserSelection(next)
    }

    fun selectDate(date: LocalDate): PeriodSelection =
        updateUserSelection(selection.selectDate(date, currentDate()))

    /** Drill into a single day: the Day range anchored on [date], persisted and pinned. */
    fun selectDay(date: LocalDate): PeriodSelection {
        onRangeSelected(TimeRange.DAY)
        return updateUserSelection(selection.selectRange(TimeRange.DAY, currentDate()).selectDate(date, currentDate()))
    }

    fun resumeCurrentPeriod(today: LocalDate = currentDate()): PeriodSelection? {
        // Ahead of today: opened before the sleep was read, with the day before still going on.
        val isAhead = selection.selectedDate.isAfter(today)
        if (!isAhead && (userPinnedPastPeriod || !isPastPeriod(selection, today))) return null
        return update(selection.selectDate(today, today), userPinnedPastPeriod = false)
    }

    private fun updateUserSelection(next: PeriodSelection): PeriodSelection =
        update(next, userPinnedPastPeriod = isPastPeriod(next))

    private fun update(next: PeriodSelection, userPinnedPastPeriod: Boolean): PeriodSelection {
        selection = next
        this.userPinnedPastPeriod = userPinnedPastPeriod
        return next
    }

    private fun isPastPeriod(
        selection: PeriodSelection,
        today: LocalDate = currentDate(),
    ): Boolean =
        selection.period(today, weekPeriodMode).end.isBefore(today)
}
