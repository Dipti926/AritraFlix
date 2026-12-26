package com.aritraflix.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aritraflix.app.data.local.PreferencesStore
import com.aritraflix.app.data.local.SecureCredentialStore
import com.aritraflix.app.domain.model.AppSettings
import com.aritraflix.app.domain.model.DecoderMode
import com.aritraflix.app.domain.model.DeviceAuthSession
import com.aritraflix.app.domain.model.StreamSelectionMode
import com.aritraflix.app.domain.model.SubtitleStyle
import com.aritraflix.app.domain.model.TrackingAccountStatus
import com.aritraflix.app.domain.model.TrackingProvider
import com.aritraflix.app.domain.repository.TrackingRepository
import com.aritraflix.app.engine.torrent.TorrentEngine
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SettingsUiState(
    val cacheSizeBytes: Long = 0L,
    val tmdbKeyDraft: String = "",
    val traktClientIdDraft: String = "",
    val traktClientSecretDraft: String = "",
    val simklClientIdDraft: String = "",
    val activeAuthSession: DeviceAuthSession? = null,
    val statusMessage: String? = null
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val preferencesStore: PreferencesStore,
    private val credentials: SecureCredentialStore,
    private val trackingRepository: TrackingRepository,
    private val torrentEngine: TorrentEngine
) : ViewModel() {

    val settings: StateFlow<AppSettings> = preferencesStore.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    val trackingStatuses: StateFlow<List<TrackingAccountStatus>> = trackingRepository.observeAccountStatuses()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _uiState = MutableStateFlow(
        SettingsUiState(
            cacheSizeBytes = torrentEngine.getCacheSizeBytes(),
            tmdbKeyDraft = credentials.tmdbApiKey,
            traktClientIdDraft = credentials.traktClientId,
            traktClientSecretDraft = credentials.traktClientSecret,
            simklClientIdDraft = credentials.simklClientId
        )
    )
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    private var pollJob: Job? = null

    fun setDecoderMode(mode: DecoderMode) {
        viewModelScope.launch { preferencesStore.setDecoderMode(mode) }
    }

    fun setStreamSelectionMode(mode: StreamSelectionMode) {
        viewModelScope.launch { preferencesStore.setStreamSelectionMode(mode) }
    }

    fun setSubtitleStyle(style: SubtitleStyle) {
        viewModelScope.launch { preferencesStore.setSubtitleStyle(style) }
    }

    fun setP2pEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setP2pEnabled(enabled) }
    }

    fun setHideTorrentStats(hide: Boolean) {
        viewModelScope.launch { preferencesStore.setHideTorrentStats(hide) }
    }

    fun setTorrentProfile(profile: com.aritraflix.app.domain.model.TorrentProfile) {
        viewModelScope.launch { preferencesStore.setTorrentProfile(profile) }
    }

    fun setPrebufferPercent(pct: Float) {
        viewModelScope.launch { preferencesStore.setPrebufferPercent(pct) }
    }

    fun setCacheLimitMb(mb: Int) {
        viewModelScope.launch { preferencesStore.setCacheLimitMb(mb) }
    }

    fun setClearCacheOnClose(clear: Boolean) {
        viewModelScope.launch { preferencesStore.setClearCacheOnClose(clear) }
    }

    fun setTmdbEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setTmdbEnrichmentEnabled(enabled) }
    }

    fun updateTmdbKey(value: String) {
        _uiState.value = _uiState.value.copy(tmdbKeyDraft = value)
    }

    fun saveTmdbKey() {
        credentials.tmdbApiKey = _uiState.value.tmdbKeyDraft
        _uiState.value = _uiState.value.copy(statusMessage = "TMDB API key saved securely.")
    }

    fun updateTraktDrafts(id: String, secret: String) {
        _uiState.value = _uiState.value.copy(traktClientIdDraft = id, traktClientSecretDraft = secret)
    }

    fun updateSimklDraft(id: String) {
        _uiState.value = _uiState.value.copy(simklClientIdDraft = id)
    }

    fun startLogin(provider: TrackingProvider) {
        if (provider == TrackingProvider.TRAKT) {
            credentials.traktClientId = _uiState.value.traktClientIdDraft
            credentials.traktClientSecret = _uiState.value.traktClientSecretDraft
        } else {
            credentials.simklClientId = _uiState.value.simklClientIdDraft
        }
        viewModelScope.launch {
            trackingRepository.startDeviceAuth(provider)
                .onSuccess { session ->
                    _uiState.value = _uiState.value.copy(activeAuthSession = session, statusMessage = null)
                    startPolling(session)
                }
                .onFailure { err ->
                    _uiState.value = _uiState.value.copy(statusMessage = err.message ?: "Login start failed.")
                }
        }
    }

    private fun startPolling(session: DeviceAuthSession) {
        pollJob?.cancel()
        pollJob = viewModelScope.launch {
            val deadline = System.currentTimeMillis() + session.expiresInSeconds * 1000L
            while (System.currentTimeMillis() < deadline) {
                delay(session.intervalSeconds * 1000L)
                val result = trackingRepository.pollDeviceToken(session)
                if (result.getOrNull() == true) {
                    _uiState.value = _uiState.value.copy(
                        activeAuthSession = null,
                        statusMessage = "${session.provider.displayName} connected!"
                    )
                    return@launch
                } else if (result.isFailure) {
                    _uiState.value = _uiState.value.copy(
                        activeAuthSession = null,
                        statusMessage = result.exceptionOrNull()?.message ?: "Auth failed."
                    )
                    return@launch
                }
            }
            _uiState.value = _uiState.value.copy(
                activeAuthSession = null,
                statusMessage = "${session.provider.displayName} login code expired."
            )
        }
    }

    fun cancelLogin() {
        pollJob?.cancel()
        _uiState.value = _uiState.value.copy(activeAuthSession = null)
    }

    fun disconnect(provider: TrackingProvider) {
        viewModelScope.launch {
            trackingRepository.disconnect(provider)
            _uiState.value = _uiState.value.copy(statusMessage = "${provider.displayName} disconnected.")
        }
    }

    fun clearTorrentCache() {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            torrentEngine.clearCache()
            val remaining = torrentEngine.getCacheSizeBytes()
            _uiState.value = _uiState.value.copy(
                cacheSizeBytes = remaining,
                statusMessage = "Torrent cache cleared."
            )
        }
    }

    fun refreshCacheSize() {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            _uiState.value = _uiState.value.copy(cacheSizeBytes = torrentEngine.getCacheSizeBytes())
        }
    }
}
