package tech.mmarca.openvitals.features.food

import androidx.annotation.StringRes
import java.time.Instant
import java.time.LocalTime
import java.util.Locale
import java.util.UUID
import kotlin.math.abs
import kotlin.math.roundToInt
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.domain.daily.Macros
import tech.mmarca.openvitals.domain.model.NutritionEntry
import tech.mmarca.openvitals.domain.model.NutritionNutrient
import tech.mmarca.openvitals.domain.model.OpenVitalsFoodClientRecordPrefix
import tech.mmarca.openvitals.domain.model.OpenVitalsManualNutritionClientRecordPrefix
import tech.mmarca.openvitals.features.manualentry.nutrition.MaxNutrientInputValue

/** A meal as it is being typed: the fields hold the user's own text. */
data class MealDraft(
    val title: String = "",
    val protein: String = "",
    val carbs: String = "",
    val fat: String = "",
    /** Null while the energy follows the macros; the user's own figure once they touch it. */
    val energy: String? = null,
) {
    /** What the macros that can be read add up to, in whole kcal. */
    val kcalFromMacros: Int
        get() = Macros(carbs = gramsOrZero(carbs), protein = gramsOrZero(protein), fat = gramsOrZero(fat))
            .energyKcal.roundToInt()

    /** The energy field's text. Cleared, it stays clear, and saves what the macros add up to. */
    val energyText: String get() = energy ?: kcalFromMacros.takeIf { it > 0 }?.toString().orEmpty()

    /**
     * What would be saved: zeros and blanks left out, for Health Connect takes no zero. Null while a
     * field cannot be read, or nothing is above zero.
     */
    val nutrientValues: Map<NutritionNutrient, Double>?
        get() {
            val typed = mapOf(
                NutritionNutrient.PROTEIN to mealAmount(protein),
                NutritionNutrient.TOTAL_CARBOHYDRATE to mealAmount(carbs),
                NutritionNutrient.TOTAL_FAT to mealAmount(fat),
                NutritionNutrient.ENERGY to
                    if (energy.isNullOrBlank()) kcalFromMacros.toDouble() else mealAmount(energy),
            )
            return typed.mapValues { it.value ?: return null }
                .filterValues { it > 0.0 }
                .takeIf { it.isNotEmpty() && it.values.all { value -> value <= MaxNutrientInputValue } }
        }

    private fun gramsOrZero(text: String): Double = mealAmount(text) ?: 0.0
}

/** What a field says: zero when blank, a comma or a point for decimals, null when it is no amount. */
internal fun mealAmount(text: String): Double? {
    if (text.isBlank()) return 0.0
    return text.trim().replace(',', '.').toDoubleOrNull()
        ?.takeIf { it.isFinite() && it in 0.0..MaxNutrientInputValue }
}

/** The form opened on a meal already logged. Its energy counts as typed when the macros do not give it. */
internal fun NutritionEntry.toMealDraft(): MealDraft {
    val macros = MealDraft(
        title = name.orEmpty(),
        protein = proteinGrams.fieldText(),
        carbs = carbsGrams.fieldText(),
        fat = fatGrams.fieldText(),
    )
    val kcal = energyKcal ?: return macros
    return if (abs(kcal - macros.kcalFromMacros) < 1.0) macros else macros.copy(energy = kcal.fieldText())
}

private fun Double?.fieldText(): String = when {
    this == null || this <= 0.0 -> ""
    this == toLong().toDouble() -> toLong().toString()
    else -> "%.1f".format(Locale.getDefault(), this)
}

/** What a meal left without a title is called, by when it was eaten. */
@StringRes
internal fun defaultMealTitleRes(time: LocalTime): Int = when (time.hour) {
    in 4..10 -> R.string.meal_breakfast
    in 11..14 -> R.string.meal_lunch
    in 18..23 -> R.string.meal_dinner
    else -> R.string.meal_snack
}

private const val MealClientRecordPrefix = "${OpenVitalsFoodClientRecordPrefix}meal_"

internal fun newMealFormId(): String = UUID.randomUUID().toString()

/** One id for as long as a form is open, so saving again after a failure cannot log the meal twice. */
internal fun mealClientRecordId(formId: String): String = "$MealClientRecordPrefix$formId"

/** In the record id of a food an earlier version logged from a pasted text. Those records stay, and open like any meal. */
private const val PastedFoodId = "pasted"

/**
 * A meal typed here, which the meal form can open again. A catalog portion stays
 * delete-only, and a drink is changed on its own screen.
 */
internal val NutritionEntry.isEditableMeal: Boolean
    get() {
        val recordId = clientRecordId ?: return false
        return id.isNotBlank() && isLoggedInOpenVitals && (
            recordId.startsWith(MealClientRecordPrefix) ||
                recordId.startsWith(OpenVitalsManualNutritionClientRecordPrefix) ||
                (recordId.startsWith(OpenVitalsFoodClientRecordPrefix) && "_${PastedFoodId}_" in recordId)
            )
    }

/** A finished form. [editingId] is the record it replaces, null for a new meal. */
data class MealToSave(
    val formId: String,
    val title: String,
    val time: Instant,
    val nutrientValues: Map<NutritionNutrient, Double>,
    val editingId: String? = null,
)

/** What the form shows, so an edit knows which of the record's nutrients it replaces. */
internal val MealFormNutrients = setOf(
    NutritionNutrient.ENERGY,
    NutritionNutrient.PROTEIN,
    NutritionNutrient.TOTAL_CARBOHYDRATE,
    NutritionNutrient.TOTAL_FAT,
)
