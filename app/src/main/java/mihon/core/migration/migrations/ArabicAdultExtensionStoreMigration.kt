package mihon.core.migration.migrations

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoSet
import dev.zacsweers.metro.Inject
import eu.kanade.domain.source.service.SourcePreferences
import mihon.core.migration.Migration
import mihon.core.migration.MigrationContext
import mihon.domain.extension.model.ExtensionStore
import mihon.domain.extension.repository.ExtensionStoreRepository

/**
 * Adds the maintained Keiyoushi store and enables Arabic source discovery.
 *
 * NSFW visibility remains governed by the user's existing content-warning preference.
 */
@Inject
@ContributesIntoSet(AppScope::class)
class ArabicAdultExtensionStoreMigration(
    private val sourcePreferences: SourcePreferences,
    private val repository: ExtensionStoreRepository,
) : Migration {
    override val version: Float = 35f

    override suspend fun invoke(migrationContext: MigrationContext): Boolean {
        val indexUrl = "https://github.com/keiyoushi/extensions/raw/repo/index.pb"

        if (repository.getAll().none { it.indexUrl == indexUrl }) {
            repository.upsert(
                ExtensionStore(
                    indexUrl = indexUrl,
                    name = "Keiyoushi",
                    badgeLabel = "KEI",
                    signingKey = "9add655a78e96c4ec7a53ef89dccb557cb5d767489fac5e785d671a5a75d4da2",
                    contact = ExtensionStore.Contact(
                        website = "https://keiyoushi.github.io",
                        discord = "https://discord.gg/3FbCpdKbdY",
                    ),
                    isLegacy = false,
                    extensionListUrl = null,
                    iconUrl = "https://keiyoushi.github.io/android-chrome-192x192.png",
                ),
            )
        }

        sourcePreferences.enabledLanguages.set(sourcePreferences.enabledLanguages.get() + "ar")
        return true
    }
}
