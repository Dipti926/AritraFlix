package com.aritraflix.app.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aritraflix.app.domain.model.CatalogItem
import com.aritraflix.app.domain.repository.AddonRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SearchUiState(
    val query: String = "",
    val isSearching: Boolean = false,
    val results: List<CatalogItem> = emptyList()
)

@HiltViewModel
class SearchViewModel @Inject constructor(
    private val addonRepository: AddonRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(SearchUiState())
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

    private var searchJob: Job? = null

    fun onQueryChanged(query: String) {
        _uiState.value = _uiState.value.copy(query = query)
        searchJob?.cancel()
        val clean = query.trim()
        if (clean.length < 2) {
            _uiState.value = _uiState.value.copy(isSearching = false, results = emptyList())
            return
        }
        searchJob = viewModelScope.launch {
            // Very tight debounce so typing feels instant while avoiding wasted requests mid-keystroke
            delay(100L)
            _uiState.value = _uiState.value.copy(isSearching = true)
            runCatching {
                addonRepository.observeSearchProgressive(clean).collect { partial ->
                    _uiState.value = _uiState.value.copy(
                        results = partial,
                        isSearching = true
                    )
                }
            }
            _uiState.value = _uiState.value.copy(isSearching = false)
        }
    }
}
