package eu.kanade.tachiyomi.ui.browse.discover

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.State as ComposeState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.binding
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import dev.zacsweers.metrox.viewmodel.metroViewModel
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.presentation.browse.components.GlobalSearchCardRow
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.components.TabContent
import eu.kanade.tachiyomi.source.Source
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import mihon.core.navigation.LocalNavigator
import mihon.core.navigation.MangaRoute
import mihon.domain.manga.model.toDomainManga
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.Refresh
import tachiyomi.domain.manga.interactor.GetManga
import tachiyomi.domain.manga.interactor.NetworkToLocalManga
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.source.service.SourceManager
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.source.local.isLocal

@Composable
fun discoverTab(): TabContent {
    val navigator = LocalNavigator.current
    val viewModel = metroViewModel<DiscoverViewModel>()
    val state by viewModel.state.collectAsStateWithLifecycle()

    return TabContent(
        titleRes = MR.strings.label_discover,
        actions = listOf(
            AppBar.Action(
                title = stringResource(MR.strings.action_retry),
                icon = MaterialSymbols.Rounded.Refresh,
                onClick = viewModel::refresh,
            ),
        ),
        content = { contentPadding, _ ->
            androidx.compose.runtime.LaunchedEffect(viewModel) {
                viewModel.refresh()
            }
            DiscoverContent(
                state = state,
                getManga = viewModel::getManga,
                onClickManga = { navigator.push(MangaRoute(it.id, true)) },
                contentPadding = contentPadding,
            )
        },
    )
}

@Composable
private fun DiscoverContent(
    state: DiscoverViewModel.State,
    getManga: @Composable (Manga) -> ComposeState<Manga>,
    onClickManga: (Manga) -> Unit,
    contentPadding: PaddingValues,
) {
    LazyColumn(
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (state.isLoading) {
            item {
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        }
        item {
            Text(
                text = stringResource(MR.strings.popular),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(start = 16.dp, top = 12.dp),
            )
        }
        item {
            GlobalSearchCardRow(
                titles = state.popular,
                getManga = getManga,
                onClick = onClickManga,
                onLongClick = {},
            )
        }
        item {
            Text(
                text = stringResource(MR.strings.label_recent_updates),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(start = 16.dp, top = 12.dp),
            )
        }
        item {
            GlobalSearchCardRow(
                titles = state.latest,
                getManga = getManga,
                onClick = onClickManga,
                onLongClick = {},
            )
        }
        if (!state.isLoading && state.popular.isEmpty() && state.latest.isEmpty()) {
            item {
                Text(
                    text = stringResource(MR.strings.no_results_found),
                    modifier = Modifier.padding(16.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (state.failedSources > 0) {
            item {
                Text(
                    text = stringResource(MR.strings.discover_source_errors, state.failedSources),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class, binding = binding<ViewModel>())
class DiscoverViewModel(
    private val sourceManager: SourceManager,
    sourcePreferences: SourcePreferences,
    private val networkToLocalManga: NetworkToLocalManga,
    private val getManga: GetManga,
) : ViewModel() {

    private val enabledLanguages = sourcePreferences.enabledLanguages.get()
    private val disabledSources = sourcePreferences.disabledSources.get()
    private val pinnedSources = sourcePreferences.pinnedSources.get()
    private val dispatcher = Dispatchers.IO.limitedParallelism(4)
    private var refreshJob: Job? = null

    private val mutableState = MutableStateFlow(State())
    val state: StateFlow<State> = mutableState

    fun refresh() {
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            mutableState.update { it.copy(isLoading = true) }
            val sources = sourceManager.getAll()
                .filter { !it.isLocal() && it.lang in enabledLanguages && "${it.id}" !in disabledSources }
                .sortedWith(compareBy<Source>({ "${it.id}" !in pinnedSources }, { it.name.lowercase() }))

            val results = supervisorScope {
                sources.map { source ->
                    async(dispatcher) {
                        val popular = try {
                            source.getPopularManga(1).mangas.map { it.toDomainManga(source.id) }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            null
                        }
                        val latest = if (source.supportsLatest) {
                            try {
                                source.getLatestUpdates(1).mangas.map { it.toDomainManga(source.id) }
                            } catch (e: CancellationException) {
                                throw e
                            } catch (_: Exception) {
                                null
                            }
                        } else {
                            emptyList()
                        }
                        SourceResults(
                            popular = popular.orEmpty(),
                            latest = latest.orEmpty(),
                            failed = popular == null || latest == null,
                        )
                    }
                }.awaitAll()
            }

            val popular = networkToLocalManga(
                results.flatMap { it.popular }.distinctBy { it.source to it.url },
            )
            val latest = networkToLocalManga(
                results.flatMap { it.latest }.distinctBy { it.source to it.url },
            )
            mutableState.update {
                it.copy(
                    popular = popular,
                    latest = latest,
                    failedSources = results.count { result -> result.failed },
                    isLoading = false,
                )
            }
        }
    }

    @Composable
    fun getManga(initialManga: Manga): ComposeState<Manga> {
        return produceState(initialValue = initialManga) {
            getManga.subscribe(initialManga.url, initialManga.source)
                .filterNotNull()
                .collectLatest { value = it }
        }
    }

    @Immutable
    data class State(
        val popular: List<Manga> = emptyList(),
        val latest: List<Manga> = emptyList(),
        val failedSources: Int = 0,
        val isLoading: Boolean = false,
    )

    private data class SourceResults(
        val popular: List<Manga>,
        val latest: List<Manga>,
        val failed: Boolean,
    )
}
