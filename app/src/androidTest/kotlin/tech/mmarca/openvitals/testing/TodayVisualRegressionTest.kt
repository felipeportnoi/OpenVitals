package tech.mmarca.openvitals.testing

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import org.junit.Rule
import org.junit.Test
import tech.mmarca.openvitals.domain.preferences.AppThemeMode
import tech.mmarca.openvitals.features.today.MovementCard
import tech.mmarca.openvitals.features.today.MovementNow
import tech.mmarca.openvitals.features.today.TodayDisplay
import tech.mmarca.openvitals.features.today.TodayHero
import tech.mmarca.openvitals.ui.theme.Spacing
import tech.mmarca.openvitals.ui.theme.dayTone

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

    @Test
    fun movementLiveThenFromTheHistoryThenUnknown() {
        composeRule.setContent {
            OpenVitalsVisualTestSurface(height = 400.dp, themeMode = AppThemeMode.DARK) {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                    for (movement in listOf(MovementNow(6300, 4512, 187, true), MovementNow(50, null, null, false), MovementNow(null, 42, 5, true))) {
                        MovementCard({ movement }, testUnitFormatter(), onClick = {}, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        }
        composeRule.assertVisualRootMatchesGolden("today_movement")
    }

    private fun check(golden: String, display: TodayDisplay, themeMode: AppThemeMode = AppThemeMode.DARK) {
        composeRule.setContent {
            OpenVitalsVisualTestSurface(height = 400.dp, themeMode = themeMode) {
                // The app's scaffold sets this; the bare surface does not.
                CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
                    TodayHero(display, display.recovery?.band.dayTone(), testUnitFormatter(), TodayFixtures.navigation)
                }
            }
        }
        composeRule.assertVisualRootMatchesGolden(golden)
    }
}
