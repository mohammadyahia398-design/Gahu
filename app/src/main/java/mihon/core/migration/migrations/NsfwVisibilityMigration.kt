package mihon.core.migration.migrations

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoSet
import dev.zacsweers.metro.Inject
import eu.kanade.domain.source.service.SourcePreferences
import mihon.core.migration.Migration
import mihon.core.migration.MigrationContext
import mihon.domain.extension.model.ContentWarning

@Inject
@ContributesIntoSet(AppScope::class)
class NsfwVisibilityMigration(
    private val sourcePreferences: SourcePreferences,
) : Migration {
    override val version: Float = 40f

    override suspend fun invoke(migrationContext: MigrationContext): Boolean {
        val warningsPreference = sourcePreferences.enabledContentWarnings
        val showNsfwPreference = sourcePreferences.showNsfwContent

        // Preserve an explicit previous opt-in, but hide NSFW for users who relied on the old default.
        if (!showNsfwPreference.isSet()) {
            val wasExplicitlyEnabled = warningsPreference.isSet() &&
                ContentWarning.NSFW in warningsPreference.get()
            showNsfwPreference.set(wasExplicitlyEnabled)
        }

        val currentWarnings = warningsPreference.get()
        val safeWarnings = currentWarnings - ContentWarning.NSFW
        warningsPreference.set(
            if (safeWarnings.isEmpty()) {
                setOf(ContentWarning.SAFE, ContentWarning.MIXED)
            } else {
                safeWarnings
            },
        )

        return true
    }
}
