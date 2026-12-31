package mihon.core.migration.migrations

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoSet
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import logcat.LogPriority
import mihon.core.migration.Migration
import mihon.core.migration.MigrationContext
import mihon.domain.extension.model.ExtensionStore
import mihon.domain.extension.repository.ExtensionStoreRepository
import tachiyomi.core.common.util.system.logcat

internal const val KEIYOUSHI_INDEX_URL = "https://raw.githubusercontent.com/keiyoushi/extensions/repo/index.pb"
internal const val KEIYOUSHI_SIGNING_KEY = "9add655a78e96c4ec7a53ef89dccb557cb5d767489fac5e785d671a5a75d4da2"

@Inject
@ContributesIntoSet(AppScope::class)
class KeiyoushiExtensionStoreMigration(
    private val repository: ExtensionStoreRepository,
) : Migration {
    override val version: Float = Migration.ALWAYS

    override suspend fun invoke(migrationContext: MigrationContext): Boolean = withContext(Dispatchers.IO) {
        val stores = repository.getAll()
        if (stores.any { it.signingKey == KEIYOUSHI_SIGNING_KEY }) {
            return@withContext true
        }

        val existingUrl = stores.firstOrNull { it.indexUrl == KEIYOUSHI_INDEX_URL }
        if (existingUrl != null && existingUrl.signingKey != "NO_SIGNING_KEY") {
            logcat(LogPriority.ERROR) {
                "Keiyoushi repository URL exists with an unexpected signing key; leaving it unchanged"
            }
            return@withContext false
        }

        repository.upsert(
            ExtensionStore(
                indexUrl = KEIYOUSHI_INDEX_URL,
                name = "Keiyoushi",
                badgeLabel = "KEI",
                signingKey = KEIYOUSHI_SIGNING_KEY,
                contact = ExtensionStore.Contact(
                    website = "https://keiyoushi.github.io",
                    discord = "https://discord.gg/3FbCpdKbdY",
                ),
                isLegacy = false,
                extensionListUrl = null,
                iconUrl = "https://keiyoushi.github.io/android-chrome-192x192.png",
            ),
        )
        true
    }
}
