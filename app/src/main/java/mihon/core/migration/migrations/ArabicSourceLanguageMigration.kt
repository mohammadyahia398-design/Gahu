package mihon.core.migration.migrations

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoSet
import dev.zacsweers.metro.Inject
import eu.kanade.domain.source.service.SourcePreferences
import mihon.core.migration.Migration
import mihon.core.migration.MigrationContext
import java.util.Locale

@Inject
@ContributesIntoSet(AppScope::class)
class ArabicSourceLanguageMigration(
    private val sourcePreferences: SourcePreferences,
) : Migration {
    override val version: Float = 41f

    override suspend fun invoke(migrationContext: MigrationContext): Boolean {
        val enabledLanguages = sourcePreferences.enabledLanguages
        // An unset preference follows the new default automatically. Never persist over it.
        if (!enabledLanguages.isSet()) return true

        val migrated = addArabicToLegacyDefaultLanguages(
            savedLanguages = enabledLanguages.get(),
            deviceLanguage = Locale.getDefault().language,
        ) ?: return true

        enabledLanguages.set(migrated)
        return true
    }
}

/**
 * Returns an updated set only when the saved value matches the old automatically generated
 * language set (including device-language subtags). A deliberately customized set is left alone.
 */
internal fun addArabicToLegacyDefaultLanguages(
    savedLanguages: Set<String>,
    deviceLanguage: String,
): Set<String>? {
    if (deviceLanguage.isBlank() || "ar" in savedLanguages) return null

    val legacyBase = setOf("all", "en", deviceLanguage)
    if (!savedLanguages.containsAll(legacyBase)) return null

    val additionalLanguages = savedLanguages - legacyBase
    if (additionalLanguages.any { !it.startsWith("$deviceLanguage-") }) return null

    return savedLanguages + "ar"
}
