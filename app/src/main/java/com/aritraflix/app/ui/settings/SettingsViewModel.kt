package com.aritraflix.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aritraflix.app.data.local.PreferencesStore
import com.aritraflix.app.data.local.SecureCredentialStore
import com.aritraflix.app.data.remote.TmdbAuthHelper
import com.aritraflix.app.data.remote.TmdbKeyType
import com.aritraflix.app.data.remote.TmdbService
import com.aritraflix.app.data.remote.TmdbVerificationResult
import com.aritraflix.app.domain.model.AppSettings
import com.aritraflix.app.domain.model.AppThemeMode
import com.aritraflix.app.domain.model.AudioDecoderMode
import com.aritraflix.app.domain.model.DecoderMode
import com.aritraflix.app.domain.model.DeviceAuthSession
import com.aritraflix.app.domain.model.NightMode
import com.aritraflix.app.domain.model.StreamSelectionMode
import com.aritraflix.app.domain.model.SubtitleStyle
import com.aritraflix.app.domain.model.TorrentProfile
import com.aritraflix.app.domain.model.TrackingAccountStatus
import com.aritraflix.app.domain.model.TrackingProvider
import com.aritraflix.app.domain.repository.AddonRepository
import com.aritraflix.app.domain.repository.TrackingRepository
import com.aritraflix.app.engine.torrent.TorrentEngine
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class TmdbStatusType {
    IDLE,
    VALID,
    INVALID,
    NETWORK_ERROR
}

data class SettingsUiState(
    val cacheSizeBytes: Long = 0L,
    val tmdbKeyDraft: String = "",
    val isTestingTmdb: Boolean = false,
    val tmdbStatusType: TmdbStatusType = TmdbStatusType.IDLE,
    val tmdbStatusMessage: String? = null,
    val tmdbKeyTypeLabel: String? = null,
    val tmdbVerifiedTick: Long = 0L,
    val traktClientIdDraft: String = "",
    val traktClientSecretDraft: String = "",
    val simklClientIdDraft: String = "",
    val activeAuthSession: DeviceAuthSession? = null,
    val isStartingAuthFor: TrackingProvider? = null,
    val syncingProvider: TrackingProvider? = null,
    val statusMessage: String? = null,
    val isErrorStatus: Boolean = false
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val preferencesStore: PreferencesStore,
    private val credentials: SecureCredentialStore,
    private val trackingRepository: TrackingRepository,
    private val addonRepository: AddonRepository,
    private val tmdbService: TmdbService,
    private val torrentEngine: TorrentEngine,
    private val trackerListManager: com.aritraflix.app.engine.torrent.TrackerListManager
) : ViewModel() {

    val trackerStatus: StateFlow<com.aritraflix.app.engine.torrent.TrackerListStatus> = trackerListManager.status

    val settings: StateFlow<AppSettings> = preferencesStore.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    val trackingStatuses: StateFlow<List<TrackingAccountStatus>> = trackingRepository.observeAccountStatuses()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val profileSummary: StateFlow<Triple<String, String, Pair<String?, String?>>> =
        kotlinx.coroutines.flow.combine(preferencesStore.profileFlow, credentials.authChangeTick) { profile, _ ->
            Triple(profile.first, profile.second, credentials.googleEmail to credentials.googlePhotoUrl)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Triple("Guest", "preset:1", null to null))

    private val _uiState = MutableStateFlow(
        SettingsUiState(
            cacheSizeBytes = torrentEngine.getCacheSizeBytes(),
            tmdbKeyDraft = credentials.tmdbApiKey,
            tmdbKeyTypeLabel = TmdbAuthHelper.detectKeyType(credentials.tmdbApiKey)
                .takeIf { it != TmdbKeyType.NONE }?.displayLabel,
            traktClientIdDraft = credentials.traktClientId,
            traktClientSecretDraft = credentials.traktClientSecret,
            simklClientIdDraft = credentials.simklClientId
        )
    )
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    private var pollJob: Job? = null

    init {
        viewModelScope.launch {
            val saved = preferencesStore.settingsFlow.first()
            val storedKey = credentials.tmdbApiKey
            val keyType = TmdbAuthHelper.detectKeyType(storedKey)
            if (keyType != TmdbKeyType.NONE && saved.lastTmdbCheckAt > 0L) {
                _uiState.value = _uiState.value.copy(
                    tmdbStatusType = if (saved.tmdbKeyVerified) TmdbStatusType.VALID else TmdbStatusType.INVALID,
                    tmdbStatusMessage = if (saved.tmdbKeyVerified) {
                        "TMDB connected • Valid key"
                    } else {
                        "Invalid TMDB key or token. Check your API settings."
                    },
                    tmdbKeyTypeLabel = keyType.displayLabel
                )
            }
        }
    }

    val introSoundEnabled: StateFlow<Boolean> = preferencesStore.introSoundEnabled

    fun setIntroSoundEnabled(enabled: Boolean) = preferencesStore.setIntroSoundEnabled(enabled)

    fun setAppThemeMode(mode: AppThemeMode) {
        viewModelScope.launch { preferencesStore.setAppThemeMode(mode) }
    }

    fun setDecoderMode(mode: DecoderMode) {
        viewModelScope.launch { preferencesStore.setDecoderMode(mode) }
    }

    fun setStreamSelectionMode(mode: StreamSelectionMode) {
        viewModelScope.launch { preferencesStore.setStreamSelectionMode(mode) }
    }

    fun setSubtitleStyle(style: SubtitleStyle) {
        viewModelScope.launch { preferencesStore.setSubtitleStyle(style) }
    }

    fun setNightMode(mode: NightMode) {
        viewModelScope.launch { preferencesStore.setNightMode(mode) }
    }

    fun setAudioAmplificationDb(db: Int) {
        viewModelScope.launch { preferencesStore.setAudioAmplificationDb(db) }
    }

    fun setWatchedThresholdPercent(percent: Int) {
        viewModelScope.launch { preferencesStore.setWatchedThresholdPercent(percent) }
    }

    fun setWatchProgressSource(source: com.aritraflix.app.domain.model.WatchProgressSource) {
        viewModelScope.launch { preferencesStore.setWatchProgressSource(source) }
    }

    fun setVideoScaleMode(mode: com.aritraflix.app.domain.model.VideoScaleMode) {
        viewModelScope.launch { preferencesStore.setVideoScaleMode(mode) }
    }

    fun setHdrHandlingMode(mode: com.aritraflix.app.domain.model.HdrHandlingMode) {
        viewModelScope.launch { preferencesStore.setHdrHandlingMode(mode) }
    }

    fun setRememberLastVideoEffect(remember: Boolean) {
        viewModelScope.launch { preferencesStore.setRememberLastVideoEffect(remember) }
    }

    fun saveCustomVideoEffect(effect: com.aritraflix.app.domain.model.CustomVideoEffect) {
        viewModelScope.launch {
            val current = settings.value.customVideoEffects.toMutableList()
            val idx = current.indexOfFirst { it.id == effect.id }
            if (idx >= 0) current[idx] = effect else current.add(effect)
            preferencesStore.setCustomVideoEffects(current)
            _uiState.value = _uiState.value.copy(
                statusMessage = "Saved custom video effect \"${effect.name}\".",
                isErrorStatus = false
            )
        }
    }

    fun deleteCustomVideoEffect(effectId: String) {
        viewModelScope.launch {
            val current = settings.value.customVideoEffects.filterNot { it.id == effectId }
            preferencesStore.setCustomVideoEffects(current)
            val pic = preferencesStore.getCachedVideoPictureConfig()
            if (pic.customEffectId == effectId) {
                preferencesStore.setVideoPictureConfig(
                    pic.copy(
                        preset = com.aritraflix.app.domain.model.VideoPicturePreset.OFF,
                        customEffectId = null,
                        customShaderBody = null,
                        customEffectUsesTime = false
                    ),
                    commitCacheSync = true
                )
            }
        }
    }

    fun setP2pEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setP2pEnabled(enabled) }
    }

    fun setDefaultStreamQuality(quality: String) {
        viewModelScope.launch { preferencesStore.setDefaultStreamQuality(quality) }
    }

    fun setVideoBufferSizeMb(sizeMb: Int) {
        viewModelScope.launch { preferencesStore.setVideoBufferSizeMb(sizeMb) }
    }

    fun setSmartStreamFailover(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setSmartStreamFailover(enabled) }
    }

    fun setHardwareAcceleration(enabled: Boolean) {
        val next = if (enabled) DecoderMode.AUTO else DecoderMode.SOFTWARE
        viewModelScope.launch { preferencesStore.setDecoderMode(next) }
    }

    fun setAudioPassthrough(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setAudioPassthrough(enabled) }
    }

    fun setBitPerfectUsbEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setBitPerfectUsbEnabled(enabled) }
    }

    fun setIemStereoMode(mode: com.aritraflix.app.domain.model.IemStereoMode) {
        viewModelScope.launch { preferencesStore.setIemStereoMode(mode) }
    }

    fun setAllowVolumeBoost(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setAllowVolumeBoost(enabled) }
    }

    fun setAudioDecoderMode(mode: AudioDecoderMode) {
        viewModelScope.launch { preferencesStore.setAudioDecoderMode(mode) }
    }

    fun setPreferredAudioLanguage(code: String) {
        viewModelScope.launch { preferencesStore.setPreferredAudioLanguage(code) }
    }

    fun setPreferredSubtitleLanguage(code: String) {
        viewModelScope.launch { preferencesStore.setPreferredSubtitleLanguage(code) }
    }

    fun setSeekIntervalSeconds(seconds: Int) {
        viewModelScope.launch { preferencesStore.setSeekIntervalSeconds(seconds) }
    }

    fun setAutoPlayNextEpisode(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setAutoPlayNextEpisode(enabled) }
    }

    fun setCountdownDurationSeconds(seconds: Int) {
        viewModelScope.launch { preferencesStore.setCountdownDurationSeconds(seconds) }
    }

    fun setAutoSkipIntro(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setAutoSkipIntro(enabled) }
    }

    fun setSkipIntroDurationSeconds(seconds: Int) {
        viewModelScope.launch { preferencesStore.setSkipIntroDurationSeconds(seconds) }
    }

    fun setSkipOutroDurationSeconds(seconds: Int) {
        viewModelScope.launch { preferencesStore.setSkipOutroDurationSeconds(seconds) }
    }

    fun setExternalSubtitlesEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setExternalSubtitlesEnabled(enabled) }
    }

    fun resetPlaybackDefaults() {
        viewModelScope.launch {
            preferencesStore.resetPlaybackDefaults()
            _uiState.value = _uiState.value.copy(
                statusMessage = "Playback settings reset to defaults.",
                isErrorStatus = false
            )
        }
    }

    fun setHideTorrentStats(hide: Boolean) {
        viewModelScope.launch { preferencesStore.setHideTorrentStats(hide) }
    }

    fun setTorrentProfile(profile: TorrentProfile) {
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
        viewModelScope.launch {
            preferencesStore.setTmdbEnrichmentEnabled(enabled)
            addonRepository.clearMetadataAndSearchCaches()
        }
    }

    fun updateTmdbKey(value: String) {
        val detected = TmdbAuthHelper.detectKeyType(value)
        _uiState.value = _uiState.value.copy(
            tmdbKeyDraft = value,
            tmdbKeyTypeLabel = detected.takeIf { it != TmdbKeyType.NONE }?.displayLabel,
            tmdbStatusType = TmdbStatusType.IDLE,
            tmdbStatusMessage = null
        )
    }

    fun saveTmdbKey() {
        val normalized = TmdbAuthHelper.normalizeCredential(_uiState.value.tmdbKeyDraft)
        credentials.tmdbApiKey = normalized
        addonRepository.clearMetadataAndSearchCaches()
        _uiState.value = _uiState.value.copy(
            tmdbKeyDraft = normalized,
            tmdbKeyTypeLabel = TmdbAuthHelper.detectKeyType(normalized)
                .takeIf { it != TmdbKeyType.NONE }?.displayLabel,
            statusMessage = if (normalized.isBlank()) "TMDB credential cleared." else "TMDB credential saved securely.",
            isErrorStatus = false
        )
        if (normalized.isNotBlank()) {
            testTmdbConnection()
        } else {
            viewModelScope.launch {
                preferencesStore.setTmdbVerificationState(verified = false, checkedAtMs = 0L, bumpConfigVersion = true)
            }
            _uiState.value = _uiState.value.copy(
                tmdbStatusType = TmdbStatusType.IDLE,
                tmdbStatusMessage = null
            )
        }
    }

    fun testTmdbConnection() {
        if (_uiState.value.isTestingTmdb) return
        val candidate = TmdbAuthHelper.normalizeCredential(
            _uiState.value.tmdbKeyDraft.ifBlank { credentials.tmdbApiKey }
        )
        _uiState.value = _uiState.value.copy(
            isTestingTmdb = true,
            tmdbKeyDraft = candidate,
            tmdbStatusType = TmdbStatusType.IDLE,
            tmdbStatusMessage = null
        )
        viewModelScope.launch {
            val result = tmdbService.verifyCredential(candidate)
            val now = System.currentTimeMillis()
            when (result) {
                is TmdbVerificationResult.Valid -> {
                    credentials.tmdbApiKey = candidate
                    addonRepository.clearMetadataAndSearchCaches()
                    preferencesStore.setTmdbVerificationState(
                        verified = true,
                        checkedAtMs = now,
                        bumpConfigVersion = true
                    )
                    _uiState.value = _uiState.value.copy(
                        isTestingTmdb = false,
                        tmdbStatusType = TmdbStatusType.VALID,
                        tmdbStatusMessage = "TMDB connected • Valid key",
                        tmdbKeyTypeLabel = result.keyType.displayLabel,
                        tmdbVerifiedTick = _uiState.value.tmdbVerifiedTick + 1L
                    )
                }
                is TmdbVerificationResult.Invalid -> {
                    preferencesStore.setTmdbVerificationState(
                        verified = false,
                        checkedAtMs = now,
                        bumpConfigVersion = false
                    )
                    _uiState.value = _uiState.value.copy(
                        isTestingTmdb = false,
                        tmdbStatusType = TmdbStatusType.INVALID,
                        tmdbStatusMessage = result.message
                    )
                }
                is TmdbVerificationResult.NetworkError -> {
                    _uiState.value = _uiState.value.copy(
                        isTestingTmdb = false,
                        tmdbStatusType = TmdbStatusType.NETWORK_ERROR,
                        tmdbStatusMessage = result.message
                    )
                }
            }
        }
    }

    fun updateTraktDrafts(id: String, secret: String) {
        _uiState.value = _uiState.value.copy(traktClientIdDraft = id, traktClientSecretDraft = secret)
    }

    fun updateSimklDraft(id: String) {
        _uiState.value = _uiState.value.copy(simklClientIdDraft = id)
    }

    fun saveTraktCredentials() {
        credentials.traktClientId = _uiState.value.traktClientIdDraft
        credentials.traktClientSecret = _uiState.value.traktClientSecretDraft
        _uiState.value = _uiState.value.copy(statusMessage = "Trakt credentials saved.", isErrorStatus = false)
    }

    fun saveSimklCredentials() {
        credentials.simklClientId = _uiState.value.simklClientIdDraft
        _uiState.value = _uiState.value.copy(statusMessage = "Simkl Client ID saved.", isErrorStatus = false)
    }

    fun startLogin(provider: TrackingProvider) {
        if (provider == TrackingProvider.TRAKT) {
            credentials.traktClientId = _uiState.value.traktClientIdDraft
            credentials.traktClientSecret = _uiState.value.traktClientSecretDraft
        } else {
            credentials.simklClientId = _uiState.value.simklClientIdDraft
        }
        _uiState.value = _uiState.value.copy(
            isStartingAuthFor = provider,
            statusMessage = null,
            isErrorStatus = false
        )
        viewModelScope.launch {
            trackingRepository.startDeviceAuth(provider)
                .onSuccess { session ->
                    _uiState.value = _uiState.value.copy(
                        isStartingAuthFor = null,
                        activeAuthSession = session,
                        statusMessage = null,
                        isErrorStatus = false
                    )
                    startPolling(session)
                }
                .onFailure { err ->
                    _uiState.value = _uiState.value.copy(
                        isStartingAuthFor = null,
                        statusMessage = err.message ?: "Could not start ${provider.displayName} login.",
                        isErrorStatus = true
                    )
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
                        statusMessage = "${session.provider.displayName} connected!",
                        isErrorStatus = false
                    )
                    return@launch
                } else if (result.isFailure) {
                    _uiState.value = _uiState.value.copy(
                        activeAuthSession = null,
                        statusMessage = result.exceptionOrNull()?.message ?: "${session.provider.displayName} auth failed.",
                        isErrorStatus = true
                    )
                    return@launch
                }
            }
            _uiState.value = _uiState.value.copy(
                activeAuthSession = null,
                statusMessage = "${session.provider.displayName} login code expired.",
                isErrorStatus = true
            )
        }
    }

    fun syncAccount(provider: TrackingProvider) {
        _uiState.value = _uiState.value.copy(syncingProvider = provider, statusMessage = null, isErrorStatus = false)
        viewModelScope.launch {
            trackingRepository.syncAccount(provider)
                .onSuccess {
                    _uiState.value = _uiState.value.copy(
                        syncingProvider = null,
                        statusMessage = "${provider.displayName} synced successfully.",
                        isErrorStatus = false
                    )
                }
                .onFailure { err ->
                    _uiState.value = _uiState.value.copy(
                        syncingProvider = null,
                        statusMessage = err.message ?: "${provider.displayName} sync failed.",
                        isErrorStatus = true
                    )
                }
        }
    }

    fun cancelLogin() {
        pollJob?.cancel()
        _uiState.value = _uiState.value.copy(activeAuthSession = null, isStartingAuthFor = null)
    }

    fun disconnect(provider: TrackingProvider) {
        viewModelScope.launch {
            trackingRepository.disconnect(provider)
            _uiState.value = _uiState.value.copy(
                statusMessage = "${provider.displayName} disconnected.",
                isErrorStatus = false
            )
        }
    }

    fun clearTorrentCache() {
        viewModelScope.launch(Dispatchers.IO) {
            torrentEngine.clearCache()
            val remaining = torrentEngine.getCacheSizeBytes()
            _uiState.value = _uiState.value.copy(
                cacheSizeBytes = remaining,
                statusMessage = "Torrent cache cleared.",
                isErrorStatus = false
            )
        }
    }

    fun setHttpAcceleratorEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setHttpAcceleratorEnabled(enabled) }
    }

    fun setHttpAcceleratorConnections(connections: Int) {
        viewModelScope.launch { preferencesStore.setHttpAcceleratorConnections(connections) }
    }

    fun setExperimentalGpuNextEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setExperimentalGpuNextEnabled(enabled) }
    }

    fun refreshTrackers() {
        viewModelScope.launch(Dispatchers.IO) {
            trackerListManager.refreshNow()
                .onSuccess { st ->
                    _uiState.value = _uiState.value.copy(
                        statusMessage = "Updated ${st.totalCount} trackers (${st.domainCount} domain · ${st.ipCount} IP).",
                        isErrorStatus = false
                    )
                }
                .onFailure { err ->
                    _uiState.value = _uiState.value.copy(
                        statusMessage = err.message ?: "Could not refresh trackers.",
                        isErrorStatus = true
                    )
                }
        }
    }

    fun refreshCacheSize() {
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.value = _uiState.value.copy(cacheSizeBytes = torrentEngine.getCacheSizeBytes())
        }
    }
}
