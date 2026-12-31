package tech.mmarca.openvitals.data.repository.contract

import tech.mmarca.openvitals.domain.daily.MacroSplit

/** What the food goals hold beside the daily goals in energy and grams ([DailyGoalPreferences]). */
interface FoodGoalPreferences {

    /** The split as the user typed it; null before they did. */
    var macroSplit: MacroSplit?

    /** Whether what exercise burned is added to the day's energy goal. */
    var includesExercise: Boolean
}
