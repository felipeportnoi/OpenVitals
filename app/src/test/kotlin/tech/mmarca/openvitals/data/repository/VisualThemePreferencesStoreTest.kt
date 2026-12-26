package tech.mmarca.openvitals.data.repository

import org.junit.Assert.assertEquals
import org.junit.Test
import tech.mmarca.openvitals.domain.preferences.AppVisualTheme
import tech.mmarca.openvitals.util.FakeSharedPreferences

class VisualThemePreferencesStoreTest {

    @Test
    fun `the look survives a restart, and an unknown one is the standard`() {
        val prefs = FakeSharedPreferences()
        val store = VisualThemePreferencesStore(prefs)
        assertEquals(AppVisualTheme.STANDARD, store.visualThemeFlow.value)

        store.setVisualTheme(AppVisualTheme.NIGHT)

        assertEquals(AppVisualTheme.NIGHT, store.visualThemeFlow.value)
        assertEquals(AppVisualTheme.NIGHT, VisualThemePreferencesStore(prefs).visualThemeFlow.value)
        prefs.edit().putString("app_visual_theme", "NEON").apply()
        assertEquals(AppVisualTheme.STANDARD, VisualThemePreferencesStore(prefs).visualThemeFlow.value)
    }
}
