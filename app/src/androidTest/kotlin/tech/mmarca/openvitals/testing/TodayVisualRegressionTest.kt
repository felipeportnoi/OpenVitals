package tech.mmarca.openvitals.testing

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import org.junit.Rule
import org.junit.Test
import tech.mmarca.openvitals.domain.preferences.AppThemeMode
import tech.mmarca.openvitals.features.today.TodayDisplay
import tech.mmarca.openvitals.features.today.TodaySummary
import tech.mmarca.openvitals.ui.theme.Spacing

/** The top of the home screen in its four states. The rest of the page holds today's date, so it has no golden. */
class TodayVisualRegressionTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun fullDay() = check("today_summary_full", TodayFixtures.full)

    @Test
    fun usualRangeStillUnknown() = check("today_summary_learning", TodayFixtures.learning)

    @Test
    fun bandNotWorn() = check("today_summary_missing", TodayFixtures.missing)

    @Test
    fun firstDay() = check("today_summary_first_day", TodayFixtures.firstDay)

    @Test
    fun fullDayOnLight() = check("today_summary_full_light", TodayFixtures.full, AppThemeMode.LIGHT)

    private fun check(golden: String, display: TodayDisplay, themeMode: AppThemeMode = AppThemeMode.DARK) {
        composeRule.setContent {
            OpenVitalsVisualTestSurface(height = 264.dp, themeMode = themeMode) {
                // The app's scaffold sets this; the bare surface does not.
                CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
                    TodaySummary(display, testUnitFormatter(), TodayFixtures.navigation, Modifier.padding(horizontal = Spacing.lg))
                }
            }
        }
        composeRule.assertVisualRootMatchesGolden(golden)
    }
}
