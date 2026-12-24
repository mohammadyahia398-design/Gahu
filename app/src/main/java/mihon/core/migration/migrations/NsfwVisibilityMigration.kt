package mihon.core.migration.migrations

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoSet
import dev.zacsweers.metro.Inject
import eu.kanade.domain.source.service.SourcePreferences
import mihon.core.migration.Migration
import mihon.core.migration.MigrationContext
import mihon.domain.extension.model.ContentWarning
import tachiyomi.core.common.preference.PreferenceStore

@Inject
@ContributesIntoSet(AppScope::class)
class NsfwVisibilityMigration(
    private val sourcePreferences: SourcePreferences,
    private val preferenceStore: PreferenceStore,
) : Migration {
    override val version: Float = 40f

    override suspend fun invoke(migrationContext: MigrationContext): Boolean {
        val warningsPreference = sourcePreferences.enabledContentWarnings
        val showNsfwPreference = sourcePreferences.showNsfwContent
        val legacyNsfwPreference = preferenceStore.getBoolean("show_nsfw_source", true)

        // Some installations may reach this migration without having run the older version-30 migration.
        if (legacyNsfwPreference.isSet()) {
            if (!showNsfwPreference.isSet()) {
                showNsfwPreference.set(legacyNsfwPreference.get())
            }
            if (!legacyNsfwPreference.get()) {
                warningsPreference.set(setOf(ContentWarning.SAFE))
            }
            legacyNsfwPreference.delete()
        }

        // Preserve an explicit previous opt-in, but hide NSFW for users who relied on the old default.
        if (!showNsfwPreference.isSet()) {
            val wasExplicitlyEnabled = warningsPreference.isSet() &&
                ContentWarning.NSFW in warningsPreference.get()
            showNsfwPreference.set(wasExplicitlyEnabled)
        }

        val currentWarnings = warningsPreference.get()
        val migratedWarnings = if (showNsfwPreference.get()) {
            currentWarnings + ContentWarning.NSFW
        } else {
            currentWarnings - ContentWarning.NSFW
        }
        warningsPreference.set(
            if (migratedWarnings.isEmpty()) {
                setOf(ContentWarning.SAFE, ContentWarning.MIXED)
            } else {
                migratedWarnings
            },
        )

        return true
    }
}
