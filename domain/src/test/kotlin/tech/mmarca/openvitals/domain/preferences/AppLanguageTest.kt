package tech.mmarca.openvitals.domain.preferences

import org.junit.Assert.assertEquals
import org.junit.Test

class AppLanguageTest {

    @Test
    fun `shipped languages round trip through storage`() {
        listOf(AppLanguage.SYSTEM, AppLanguage.ENGLISH, AppLanguage.PORTUGUESE).forEach { language ->
            assertEquals(language, AppLanguage.fromStorageValue(language.storageValue))
        }
    }

    @Test
    fun `a stored choice of a retired language falls back to the device setting`() {
        listOf("SPANISH", "es", "GERMAN", "de", "fr", "zh-CN").forEach { stored ->
            assertEquals(AppLanguage.SYSTEM, AppLanguage.fromStorageValue(stored))
        }
    }
}
