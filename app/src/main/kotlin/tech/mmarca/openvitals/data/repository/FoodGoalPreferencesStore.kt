package tech.mmarca.openvitals.data.repository

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import tech.mmarca.openvitals.data.repository.contract.FoodGoalPreferences
import tech.mmarca.openvitals.domain.daily.MacroSplit

/** In the app's preferences file, so a backup carries it. */
@Singleton
class FoodGoalPreferencesStore internal constructor(
    private val prefs: SharedPreferences,
) : FoodGoalPreferences {

    @Inject
    constructor(@ApplicationContext context: Context) :
        this(context.getSharedPreferences(PreferencesRepository.PREFS_FILE, Context.MODE_PRIVATE))

    override var macroSplit: MacroSplit?
        get() = prefs.getString(KEY_SPLIT, null)
            ?.split('/')
            ?.mapNotNull { it.toIntOrNull() }
            ?.takeIf { it.size == 3 }
            ?.let { (carbs, protein, fat) -> MacroSplit(carbs, protein, fat) }
            ?.takeIf { it.isWhole }
        set(value) = prefs.edit {
            putString(KEY_SPLIT, value?.let { "${it.carbs}/${it.protein}/${it.fat}" })
        }

    override var includesExercise: Boolean
        get() = prefs.getBoolean(KEY_EXERCISE, false)
        set(value) = prefs.edit { putBoolean(KEY_EXERCISE, value) }

    private companion object {
        const val KEY_SPLIT = "food_goal_macro_split"
        const val KEY_EXERCISE = "food_goal_includes_exercise"
    }
}
