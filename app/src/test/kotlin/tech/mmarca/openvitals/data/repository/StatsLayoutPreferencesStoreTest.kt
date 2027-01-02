package tech.mmarca.openvitals.data.repository

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import tech.mmarca.openvitals.data.repository.contract.StoredStatsLayout
import tech.mmarca.openvitals.util.FakeSharedPreferences

class StatsLayoutPreferencesStoreTest {

    private val prefs = FakeSharedPreferences()

    @Test
    fun `a layout survives a restart, with an empty list too`() {
        val layout = StoredStatsLayout(featured = emptyList(), order = listOf("HRV", "tile:WEIGHT"), hidden = listOf("tile:WEIGHT"))
        StatsLayoutPreferencesStore(prefs).setStatsLayout(layout)

        assertThat(StatsLayoutPreferencesStore(prefs).statsLayoutFlow.value).isEqualTo(layout)
    }

    @Test
    fun `the older pick is read and left as it was`() {
        assertThat(StatsLayoutPreferencesStore(prefs).legacyPick).isNull()
        prefs.edit().putStringSet("today_panel_metrics", setOf("HRV")).apply()

        val store = StatsLayoutPreferencesStore(prefs)
        assertThat(store.statsLayoutFlow.value).isNull()
        store.setStatsLayout(StoredStatsLayout(emptyList(), emptyList(), emptyList()))
        assertThat(store.legacyPick).containsExactly("HRV")
    }
}
