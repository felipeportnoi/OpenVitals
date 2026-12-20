package tech.mmarca.openvitals.domain.preferences

import org.junit.Assert.assertEquals
import org.junit.Test

class AppColorThemeTest {

    @Test
    fun `every palette reads back from its stored value`() {
        AppColorTheme.entries.forEach { assertEquals(it, AppColorTheme.fromStorageValue(it.storageValue)) }
    }

    @Test
    fun `an unknown or missing value is the default palette`() {
        assertEquals(AppColorTheme.DEFAULT, AppColorTheme.fromStorageValue("NEON"))
        assertEquals(AppColorTheme.DEFAULT, AppColorTheme.fromStorageValue(null))
    }
}
