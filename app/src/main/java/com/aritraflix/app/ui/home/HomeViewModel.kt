package com.aritraflix.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aritraflix.app.domain.model.CatalogItem
import com.aritraflix.app.domain.model.CatalogRow
import com.aritraflix.app.domain.model.WatchProgress
import com.aritraflix.app.domain.repository.AddonRepository
import com.aritraflix.app.domain.repository.WatchHistoryRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class HomeUiState(
    val isLoading: Boolean = true,
    val rows: List<CatalogRow> = emptyList(),
    val heroItem: CatalogItem? = null,
    val errorMessage: String? = null
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val addonRepository: AddonRepository,
    watchHistoryRepository: WatchHistoryRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    val continueWatching: StateFlow<List<WatchProgress>> =
        watchHistoryRepository.observeAllProgress()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            runCatching {
                addonRepository.fetchHomeCatalogRows()
            }.onSuccess { rows ->
                val hero = rows.asSequence()
                    .flatMap { it.items.asSequence() }
                    .firstOrNull { !it.backdropUrl.isNullOrBlank() }
                    ?: rows.firstOrNull()?.items?.firstOrNull()
                _uiState.value = HomeUiState(
                    isLoading = false,
                    rows = rows,
                    heroItem = hero,
                    errorMessage = if (rows.isEmpty()) "No catalog rows loaded yet. Check your Add-ons or connection." else null
                )
            }.onFailure { err ->
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    errorMessage = err.message ?: "Failed to load home catalogs."
                )
            }
        }
    }
}
