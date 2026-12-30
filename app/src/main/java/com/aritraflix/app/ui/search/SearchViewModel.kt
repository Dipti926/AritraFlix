package com.aritraflix.app.ui.search

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aritraflix.app.data.remote.TmdbService
import com.aritraflix.app.domain.model.CatalogItem
import com.aritraflix.app.domain.repository.AddonRepository
import com.aritraflix.app.domain.usecase.SearchRelevanceRanker
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import javax.inject.Inject

@Immutable
data class SearchUiState(
    val query: String = "",
    val isSearching: Boolean = false,
    val results: List<CatalogItem> = emptyList(),
    val recommended: List<CatalogItem> = emptyList()
)

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
@HiltViewModel
class SearchViewModel @Inject constructor(
    private val addonRepository: AddonRepository,
    private val tmdbService: TmdbService
) : ViewModel() {

    private val queryFlow = MutableStateFlow("")
    private val _uiState = MutableStateFlow(SearchUiState())
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val cached = runCatching { addonRepository.getCachedHomeCatalogRows() }.getOrDefault(emptyList())
            val recs = cached.asSequence()
                .flatMap { it.items.asSequence() }
                .distinctBy { "${it.type.apiValue}:${it.id}" }
                .take(24)
                .toList()
            if (recs.isNotEmpty()) {
                _uiState.value = _uiState.value.copy(recommended = recs)
            }
        }
        viewModelScope.launch {
            val debouncedQuery = queryFlow
                .map { it.trim() }
                .debounce(150L)
                .distinctUntilChanged()

            combine(debouncedQuery, tmdbService.tmdbConfigVersion) { clean, version ->
                clean to version
            }.flatMapLatest { (clean, _) ->
                if (clean.length < 2) {
                    flowOf(SearchEmission(query = clean, items = emptyList(), isSearching = false))
                } else {
                    addonRepository.observeSearchProgressive(clean)
                        .map { items ->
                            SearchEmission(query = clean, items = items, isSearching = true)
                        }
                        .onStart {
                            emit(
                                SearchEmission(
                                    query = clean,
                                    items = SearchRelevanceRanker.rankAndDeduplicate(clean, _uiState.value.results),
                                    isSearching = true
                                )
                            )
                        }
                        .catch {
                            emit(SearchEmission(query = clean, items = _uiState.value.results, isSearching = false))
                        }
                        .onCompletion { cause ->
                            if (cause == null) {
                                _uiState.value = _uiState.value.copy(isSearching = false)
                            }
                        }
                }
            }.collect { emission ->
                if (emission.query == _uiState.value.query.trim()) {
                    _uiState.value = _uiState.value.copy(
                        results = emission.items,
                        isSearching = emission.isSearching
                    )
                }
            }
        }
    }

    fun onQueryChanged(query: String) {
        val clean = query.trim()
        // Immediately drop stale mismatched items before the debounced remote search runs
        val filteredExisting = if (clean.length < 2) {
            emptyList()
        } else {
            SearchRelevanceRanker.rankAndDeduplicate(clean, _uiState.value.results)
        }
        _uiState.value = _uiState.value.copy(
            query = query,
            isSearching = clean.length >= 2,
            results = filteredExisting
        )
        queryFlow.value = query
    }

    private data class SearchEmission(
        val query: String,
        val items: List<CatalogItem>,
        val isSearching: Boolean
    )
}
