package com.aritraflix.app.ui.addons

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aritraflix.app.domain.model.AddonConfig
import com.aritraflix.app.domain.repository.AddonRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AddonsUiState(
    val inputUrl: String = "",
    val isInstalling: Boolean = false,
    val statusMessage: String? = null,
    val isError: Boolean = false
)

@HiltViewModel
class AddonsViewModel @Inject constructor(
    private val addonRepository: AddonRepository
) : ViewModel() {

    val addons: StateFlow<List<AddonConfig>> = addonRepository.observeAddons()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _uiState = MutableStateFlow(AddonsUiState())
    val uiState: StateFlow<AddonsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch { addonRepository.ensureDefaultAddonSeeded() }
    }

    fun onInputChanged(url: String) {
        _uiState.value = _uiState.value.copy(inputUrl = url, statusMessage = null, isError = false)
    }

    fun addAddon() {
        val url = _uiState.value.inputUrl.trim()
        if (url.isBlank()) return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isInstalling = true, statusMessage = null, isError = false)
            addonRepository.addAddon(url)
                .onSuccess { added ->
                    _uiState.value = AddonsUiState(
                        statusMessage = "Installed ${added.manifest.name} (${added.manifest.version})"
                    )
                }
                .onFailure { err ->
                    _uiState.value = _uiState.value.copy(
                        isInstalling = false,
                        isError = true,
                        statusMessage = err.message ?: "Failed to install add-on manifest."
                    )
                }
        }
    }

    fun toggleEnabled(url: String, enabled: Boolean) {
        viewModelScope.launch { addonRepository.setAddonEnabled(url, enabled) }
    }

    fun moveUp(url: String) {
        viewModelScope.launch { addonRepository.moveAddon(url, -1) }
    }

    fun moveDown(url: String) {
        viewModelScope.launch { addonRepository.moveAddon(url, +1) }
    }

    fun remove(url: String) {
        viewModelScope.launch { addonRepository.removeAddon(url) }
    }
}
