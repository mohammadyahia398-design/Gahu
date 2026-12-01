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
 * Adds the current Keiyoushi catalog, whose published index includes Arabic manga/manhwa
 * sources and adult-tagged Arabic extensions, through signature-verified installation.
 */
@Inject
@ContributesIntoSet(AppScope::class)
class AddArabicExtensionCatalogMigration(
    private val repository: ExtensionStoreRepository,
    private val sourcePreferences: SourcePreferences,
) : Migration {

    override val version: Float = Migration.ALWAYS

    override suspend fun invoke(migrationContext: MigrationContext): Boolean {
        // Keep a fresh install focused on Arabic; preserve an existing language choice.
        if (!sourcePreferences.enabledLanguages.isSet()) {
            sourcePreferences.enabledLanguages.set(setOf("ar"))
        }

        // Adult-tagged sources stay hidden on fresh installs; never overwrite an explicit choice.
        if (!sourcePreferences.enabledContentWarnings.isSet()) {
            sourcePreferences.enabledContentWarnings.set(setOf(ContentWarning.SAFE))
        }

        repository.remove(
            "https://raw.githubusercontent.com/skpassegna/Mihon-extensions/repo/repo.json",
        )
        repository.upsert(
            ExtensionStore(
                indexUrl = "https://raw.githubusercontent.com/keiyoushi/extensions/repo/index.pb",
                name = "Keiyoushi (Arabic + 18+)",
                badgeLabel = "Arabic + 18+",
                signingKey = "9add655a78e96c4ec7a53ef89dccb557cb5d767489fac5e785d671a5a75d4da2",
                contact = ExtensionStore.Contact(
                    website = "https://github.com/keiyoushi/extensions",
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
