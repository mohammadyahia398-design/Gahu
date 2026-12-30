package mihon.core.migration.migrations

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class ArabicSourceLanguageMigrationTest {

    @Test
    fun addsArabicToLegacyDefault() {
        assertEquals(
            setOf("all", "en", "fr", "ar"),
            addArabicToLegacyDefaultLanguages(setOf("all", "en", "fr"), "fr"),
        )
    }

    @Test
    fun preservesAutomaticallyAddedDeviceSubLanguages() {
        assertEquals(
            setOf("all", "en", "zh", "zh-Hans", "zh-Hant", "ar"),
            addArabicToLegacyDefaultLanguages(
                setOf("all", "en", "zh", "zh-Hans", "zh-Hant"),
                "zh",
            ),
        )
    }

    @Test
    fun doesNotChangeCustomizedLanguages() {
        assertNull(
            addArabicToLegacyDefaultLanguages(setOf("all", "en", "fr", "ja"), "fr"),
        )
    }

    @Test
    fun doesNotChangeWhenArabicIsAlreadyEnabled() {
        assertNull(
            addArabicToLegacyDefaultLanguages(setOf("all", "en", "ar"), "en"),
        )
    }

    @Test
    fun doesNotChangeWhenLegacyBaseIsIncomplete() {
        assertNull(
            addArabicToLegacyDefaultLanguages(setOf("all", "fr"), "fr"),
        )
    }

    @Test
    fun doesNotChangeForBlankDeviceLanguage() {
        assertNull(
            addArabicToLegacyDefaultLanguages(setOf("all", "en"), ""),
        )
    }
}
