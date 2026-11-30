package eu.kanade.tachiyomi.ui.browse.discover

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.paging.PagingSource
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.binding
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import dev.zacsweers.metrox.viewmodel.metroViewModel
import eu.kanade.presentation.components.TabContent
import eu.kanade.tachiyomi.source.model.FilterList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeout
import mihon.core.navigation.BrowseSourceRoute
import mihon.core.navigation.LocalNavigator
import mihon.core.navigation.MangaRoute
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.source.interactor.GetRemoteManga
import tachiyomi.domain.source.service.SourceManager
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource

@Composable
fun discoverTab(): TabContent {
    val navigator = LocalNavigator.current
    val viewModel = metroViewModel<DiscoverViewModel>()
    val state by viewModel.state.collectAsStateWithLifecycle()

    return TabContent(
        titleRes = MR.strings.label_discover,
        content = { contentPadding, _ ->
            LazyColumn(
                contentPadding = contentPadding,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = stringResource(MR.strings.discover_latest_heading),
                                style = MaterialTheme.typography.headlineSmall,
                            )
                            TextButton(
                                onClick = viewModel::refresh,
                                enabled = !state.isLoading,
                            ) {
                                Text(stringResource(MR.strings.discover_refresh))
                            }
                        }
                        Text(
                            text = stringResource(MR.strings.discover_latest_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (state.hasFailures) {
                            Text(
                                text = stringResource(MR.strings.discover_source_error),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }

                if (state.isLoading && state.sections.isEmpty()) {
                    item {
                        CircularProgressIndicator(modifier = Modifier.padding(24.dp))
                    }
                }

                if (!state.isLoading && state.sections.isEmpty()) {
                    item {
                        Text(
                            text = stringResource(MR.strings.discover_empty),
                            modifier = Modifier.padding(16.dp),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                items(state.sections, key = { it.sourceId }) { section ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = section.sourceName,
                                        style = MaterialTheme.typography.titleMedium,
                                    )
                                    Text(
                                        text = section.language,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                TextButton(
                                    onClick = {
                                        navigator.push(
                                            BrowseSourceRoute(
                                                section.sourceId,
                                                GetRemoteManga.QUERY_LATEST,
                                            ),
                                        )
                                    },
                                ) {
                                    Text(stringResource(MR.strings.discover_open))
                                }
                            }

                            section.manga.forEach { manga ->
                                TextButton(
                                    onClick = { navigator.push(MangaRoute(manga.id, true)) },
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = manga.title,
                                        modifier = Modifier.fillMaxWidth(),
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
    )
}

@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class, binding = binding<ViewModel>())
class DiscoverViewModel(
    private val sourceManager: SourceManager,
    private val getRemoteManga: GetRemoteManga,
) : ViewModel() {

    private val _state = MutableStateFlow(State())
    val state = _state.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true) }

            val sources = runCatching { sourceManager.getOnlineSources() }.getOrElse {
                _state.update { state -> state.copy(isLoading = false, hasFailures = true) }
                return@launch
            }.filter { it.supportsLatest }

            val semaphore = Semaphore(4)
            val results = coroutineScope {
                sources.map { source ->
                    async(Dispatchers.IO) {
                        semaphore.withPermit {
                            runCatching {
                                withTimeout(25_000) {
                                    val result = getRemoteManga(
                                        source.id,
                                        GetRemoteManga.QUERY_LATEST,
                                        FilterList(),
                                    ).load(
                                        PagingSource.LoadParams.Refresh(
                                            key = null,
                                            loadSize = 10,
                                            placeholdersEnabled = false,
                                        ),
                                    )
                                    val manga = when (result) {
                                        is PagingSource.LoadResult.Page -> result.data.distinctBy { it.url }
                                        is PagingSource.LoadResult.Error -> throw result.throwable
                                        is PagingSource.LoadResult.Invalid -> emptyList()
                                    }
                                    Section(
                                        sourceId = source.id,
                                        sourceName = source.name,
                                        language = source.lang,
                                        manga = manga,
                                    )
                                }
                            }
                        }
                    }
                }.awaitAll()
            }

            val sections = results.mapNotNull { it.getOrNull() }
                .filter { it.manga.isNotEmpty() }
                .sortedBy { it.sourceName.lowercase() }

            _state.update {
                it.copy(
                    sections = sections,
                    isLoading = false,
                    hasFailures = results.any { result -> result.isFailure },
                )
            }
        }
    }

    data class Section(
        val sourceId: Long,
        val sourceName: String,
        val language: String,
        val manga: List<Manga>,
    )

    data class State(
        val sections: List<Section> = emptyList(),
        val isLoading: Boolean = true,
        val hasFailures: Boolean = false,
    )
}
