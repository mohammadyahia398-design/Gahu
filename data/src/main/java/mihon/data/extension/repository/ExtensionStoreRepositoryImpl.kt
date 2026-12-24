package mihon.data.extension.repository

import app.cash.sqldelight.async.coroutines.awaitAsList
import app.cash.sqldelight.async.coroutines.awaitAsOne
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import eu.kanade.tachiyomi.extension.model.Extension
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.WhileSubscribed
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import logcat.LogPriority
import mihon.core.metro.AppCoroutineScope
import mihon.data.extension.service.ExtensionStoreService
import mihon.domain.extension.model.ExtensionStore
import mihon.domain.extension.repository.ExtensionStoreRepository
import tachiyomi.core.common.util.system.logcat
import tachiyomi.data.Database
import tachiyomi.data.subscribeToList
import tachiyomi.data.subscribeToOne
import java.util.concurrent.ConcurrentHashMap
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
class ExtensionStoreRepositoryImpl(
    @AppCoroutineScope scope: CoroutineScope,
    private val service: ExtensionStoreService,
    private val database: Database,
) : ExtensionStoreRepository {

    // Keep the last known-good listing per store so a temporary outage doesn't make its extensions obsolete.
    private val lastSuccessfulExtensions = ConcurrentHashMap<String, List<Extension.Available>>()

    init {
        // Seed the official Arabic-friendly extension index only when the user has no stores configured.
        scope.launch(Dispatchers.IO) {
            ensureDefaultStore()
        }
    }

    private suspend fun ensureDefaultStore() {
        if (getAll().isNotEmpty()) return

        val store = service.fetch(DEFAULT_EXTENSION_STORE_URL).getOrElse {
            logcat(LogPriority.WARN, it) { "Unable to add the default Keiyoushi extension store" }
            return
        }

        if (store.signingKey != DEFAULT_EXTENSION_STORE_SIGNING_KEY) {
            logcat(LogPriority.ERROR) {
                "Rejected the default Keiyoushi extension store because its signing key did not match the pinned key"
            }
            return
        }

        database.transaction {
            val currentStores = database.extension_storeQueries
                .getAll(::extensionStoreMapper)
                .awaitAsList()
            if (currentStores.isEmpty()) {
                upsert(store)
            }
        }
    }

    private val stores = database.extension_storeQueries.getAll(::extensionStoreMapper)
        .subscribeToList()
        .catch {
            logcat(LogPriority.ERROR, it) { "Failed to query extension stores" }
            emit(emptyList())
        }
        .shareIn(
            scope = scope,
            started = SharingStarted.WhileSubscribed(
                stopTimeout = 5.seconds,
                replayExpiration = Duration.ZERO,
            ),
            replay = 1,
        )

    override suspend fun insert(indexUrl: String): Result<Unit> {
        return service.fetch(indexUrl).mapCatching { upsert(it) }
    }

    override suspend fun insertFromPreference(indexUrl: String, name: String) {
        database.extension_storeQueries.upsert(
            indexUrl = indexUrl,
            name = name,
            badgeLabel = name,
            signingKey = "NO_SIGNING_KEY",
            contactWebsite = indexUrl,
            contactDiscord = null,
            isLegacy = false,
            extensionListUrl = null,
            iconUrl = null,
        )
    }

    override suspend fun refreshAll() {
        try {
            if (getAll().isEmpty()) ensureDefaultStore()
            val refreshed = stores.first().mapNotNull { store ->
                service.fetch(store.indexUrl)
                    .onFailure {
                        logcat(LogPriority.ERROR, it) {
                            "Failed to refresh extension store '${store.name} (${store.indexUrl})'"
                        }
                    }
                    .getOrNull()
                    ?.let { store.indexUrl to it }
            }
            database.transaction {
                refreshed.forEach { (indexUrl, store) ->
                    if (!database.extension_storeQueries.contains(indexUrl).awaitAsOne()) {
                        return@forEach
                    }
                    val currentStore = database.extension_storeQueries
                        .getAll(::extensionStoreMapper)
                        .awaitAsList()
                        .firstOrNull { it.indexUrl == indexUrl }
                    if (currentStore != null && currentStore.signingKey != store.signingKey) {
                        logcat(LogPriority.ERROR) {
                            "Rejected signing-key change for extension store '$indexUrl'. Remove and re-add the store to trust a new key."
                        }
                        return@forEach
                    }
                    upsert(store)
                    if (indexUrl != store.indexUrl) {
                        database.extension_storeQueries.delete(indexUrl)
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logcat(LogPriority.ERROR, e)
        }
    }

    override suspend fun upsert(store: ExtensionStore) {
        database.extension_storeQueries.upsert(
            indexUrl = store.indexUrl,
            name = store.name,
            badgeLabel = store.badgeLabel,
            signingKey = store.signingKey,
            contactWebsite = store.contact.website,
            contactDiscord = store.contact.discord,
            isLegacy = store.isLegacy,
            extensionListUrl = store.extensionListUrl,
            iconUrl = store.iconUrl,
        )
    }

    override suspend fun fetchExtensions(): List<Extension.Available> {
        return try {
            supervisorScope {
                val currentStores = database.extension_storeQueries.getAll(::extensionStoreMapper).awaitAsList()
                val activeUrls = currentStores.mapTo(HashSet()) { it.indexUrl }
                lastSuccessfulExtensions.keys.retainAll(activeUrls)

                currentStores.map { store ->
                    async {
                        val result = service.getExtensions(store)
                        result.fold(
                            onSuccess = { extensions ->
                                lastSuccessfulExtensions[store.indexUrl] = extensions
                                extensions
                            },
                            onFailure = { error ->
                                this@ExtensionStoreRepositoryImpl.logcat(LogPriority.ERROR, error) {
                                    "Failed to fetch extensions for store '${store.name} (${store.indexUrl})'; retaining last successful listing"
                                }
                                lastSuccessfulExtensions[store.indexUrl].orEmpty()
                            },
                        )
                    }
                }.awaitAll().flatten()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logcat(LogPriority.ERROR, e)
            emptyList()
        }
    }

    override suspend fun getAll(): List<ExtensionStore> {
        return database.extension_storeQueries.getAll(::extensionStoreMapper).awaitAsList()
    }

    override fun getAllAsFlow(): Flow<List<ExtensionStore>> {
        return stores
    }

    override fun getCountAsFlow(): Flow<Long> {
        return database.extension_storeQueries
            .getCount()
            .subscribeToOne()
    }

    override suspend fun remove(indexUrl: String) {
        database.extension_storeQueries.delete(indexUrl)
    }

    private fun extensionStoreMapper(
        indexUrl: String,
        name: String,
        badgeLabel: String,
        signingKey: String,
        contactWebsite: String,
        contactDiscord: String?,
        isLegacy: Boolean,
        extensionListUrl: String?,
        iconUrl: String?,
    ): ExtensionStore = ExtensionStore(
        indexUrl = indexUrl,
        name = name,
        badgeLabel = badgeLabel,
        signingKey = signingKey,
        contact = ExtensionStore.Contact(
            website = contactWebsite,
            discord = contactDiscord,
        ),
        isLegacy = isLegacy,
        extensionListUrl = extensionListUrl,
        iconUrl = iconUrl,
    )
}


private const val DEFAULT_EXTENSION_STORE_URL =
    "https://github.com/keiyoushi/extensions/raw/repo/index.pb"
private const val DEFAULT_EXTENSION_STORE_SIGNING_KEY =
    "9add655a78e96c4ec7a53ef89dccb557cb5d767489fac5e785d671a5a75d4da2"
