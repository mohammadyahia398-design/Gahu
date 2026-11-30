package mihon.core.migration.migrations

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoSet
import dev.zacsweers.metro.Inject
import eu.kanade.domain.source.service.SourcePreferences
import mihon.core.migration.Migration
import mihon.core.migration.MigrationContext
import mihon.domain.extension.model.ContentWarning
import mihon.domain.extension.model.ExtensionStore
import mihon.domain.extension.repository.ExtensionStoreRepository

/**
 * Adds the maintained Keiyoushi extension catalog so Arabic sources can be discovered
 * and installed through the existing, signature-verified Mihon extension system.
 */
@Inject
@ContributesIntoSet(AppScope::class)
class AddArabicExtensionCatalogMigration(
    private val repository: ExtensionStoreRepository,
    private val sourcePreferences: SourcePreferences,
) : Migration {

    override val version: Float = Migration.ALWAYS

    override suspend fun invoke(migrationContext: MigrationContext): Boolean {
        // Keep adult sources opt-in on fresh installs, without overriding an explicit user choice.
        if (!sourcePreferences.enabledContentWarnings.isSet()) {
            sourcePreferences.enabledContentWarnings.set(setOf(ContentWarning.SAFE))
        }

        repository.upsert(
            ExtensionStore(
                indexUrl = "https://raw.githubusercontent.com/keiyoushi/extensions/repo/repo.json",
                name = "Keiyoushi",
                badgeLabel = "Keiyoushi",
                signingKey = "9add655a78e96c4ec7a53ef89dccb557cb5d767489fac5e785d671a5a75d4da2",
                contact = ExtensionStore.Contact(
                    website = "https://keiyoushi.github.io",
                    discord = null,
                ),
                isLegacy = false,
                extensionListUrl = null,
                iconUrl = null,
            ),
        )

        return true
    }
}
