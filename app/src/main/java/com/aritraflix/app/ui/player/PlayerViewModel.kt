package com.aritraflix.app.ui.player

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aritraflix.app.data.local.PlaybackResumeStore
import com.aritraflix.app.data.local.PreferencesStore
import com.aritraflix.app.domain.model.AppSettings
import com.aritraflix.app.domain.model.DecoderMode
import com.aritraflix.app.domain.model.MediaType
import com.aritraflix.app.domain.model.PlaybackRequest
import com.aritraflix.app.domain.model.PlaybackResumeState
import com.aritraflix.app.domain.model.SubtitleStyle
import com.aritraflix.app.domain.model.SubtitleTrack
import com.aritraflix.app.domain.model.TorrentStats
import com.aritraflix.app.domain.model.VideoPictureConfig
import com.aritraflix.app.domain.model.VideoPicturePreset
import com.aritraflix.app.domain.model.WatchProgress
import com.aritraflix.app.domain.model.WatchedStatus
import com.aritraflix.app.domain.repository.AddonRepository
import com.aritraflix.app.domain.repository.TrackingRepository
import com.aritraflix.app.domain.repository.WatchHistoryRepository
import com.aritraflix.app.engine.player.HttpStreamAccelerator
import com.aritraflix.app.engine.player.SubtitleCue
import com.aritraflix.app.engine.player.SubtitleCueParser
import com.aritraflix.app.engine.torrent.TorrentEngine
import com.aritraflix.app.engine.torrent.TorrentEngineService
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import com.aritraflix.app.domain.model.StreamMediaHint
import com.aritraflix.app.domain.model.StreamSource
import com.aritraflix.app.domain.usecase.StreamFailover
import okhttp3.OkHttpClient
import okhttp3.Request
import android.net.Uri
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton

/** Passes the active [PlaybackRequest] cleanly from DetailScreen or HomeScreen ("Now Watching") to PlayerScreen. */
@Singleton
class PlaybackSessionHolder @Inject constructor() {
    private val _activeRequest = MutableStateFlow<PlaybackRequest?>(null)
    val activeRequest: StateFlow<PlaybackRequest?> = _activeRequest.asStateFlow()

    fun set(request: PlaybackRequest) {
        _activeRequest.value = request
    }

    fun clear() {
        _activeRequest.value = null
    }
}

private const val ALTERNATIVE_SEARCH_TIMEOUT_MS = 20_000L

/** What libmpv should open for a direct stream; [attempt] changes on every (re)start. */
data class HttpPlaybackTarget(val streamId: String, val url: String, val attempt: Int)

@HiltViewModel
class PlayerViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val playbackSessionHolder: PlaybackSessionHolder,
    private val preferencesStore: PreferencesStore,
    private val resumeStore: PlaybackResumeStore,
    private val watchHistoryRepository: WatchHistoryRepository,
    private val trackingRepository: TrackingRepository,
    private val libraryRepository: com.aritraflix.app.domain.repository.LibraryRepository,
    private val addonRepository: AddonRepository,
    private val torrentEngine: TorrentEngine,
    private val okHttpClient: OkHttpClient
) : ViewModel() {

    val activeRequest: StateFlow<PlaybackRequest?> = playbackSessionHolder.activeRequest

    val settings: StateFlow<AppSettings> = preferencesStore.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    val torrentStats: StateFlow<TorrentStats> = torrentEngine.stats

    private val _expectedTorrentRequestId = MutableStateFlow(0L)
    val expectedTorrentRequestId: StateFlow<Long> = _expectedTorrentRequestId.asStateFlow()

    private val httpAccelerator = HttpStreamAccelerator()
    private val httpTargetLock = Any()
    private var httpPrepareJob: Job? = null
    private var httpAttempt = 0
    private val _httpPlaybackTarget = MutableStateFlow<HttpPlaybackTarget?>(null)

    /** `null` while the hoster is being probed, so the player never loads a stream twice. */
    val httpPlaybackTarget: StateFlow<HttpPlaybackTarget?> = _httpPlaybackTarget.asStateFlow()

    private val _resumeState = MutableStateFlow<PlaybackResumeState?>(null)
    val resumeState: StateFlow<PlaybackResumeState?> = _resumeState.asStateFlow()

    // Single source of truth for live subtitle style across PlayerScreen, drawer, and Compose overlay
    private val _subtitleStyle = MutableStateFlow(SubtitleStyle())
    val subtitleStyle: StateFlow<SubtitleStyle> = _subtitleStyle.asStateFlow()

    // Single source of truth for tuned picture quality (seeded synchronously from flash cache -> zero 1.0f flash!)
    private val _pictureConfig = MutableStateFlow(preferencesStore.getCachedVideoPictureConfig())
    val pictureConfig: StateFlow<VideoPictureConfig> = _pictureConfig.asStateFlow()

    private val _hasLoadedSettings = MutableStateFlow(false)
    val hasLoadedSettings: StateFlow<Boolean> = _hasLoadedSettings.asStateFlow()

    private val _overlayCues = MutableStateFlow<List<SubtitleCue>>(emptyList())
    val overlayCues: StateFlow<List<SubtitleCue>> = _overlayCues.asStateFlow()

    private val _availableExternalSubtitles = MutableStateFlow<List<SubtitleTrack>>(emptyList())
    val availableExternalSubtitles: StateFlow<List<SubtitleTrack>> = _availableExternalSubtitles.asStateFlow()

    private val _selectedExternalSubtitleUrl = MutableStateFlow<String?>(null)
    val selectedExternalSubtitleUrl: StateFlow<String?> = _selectedExternalSubtitleUrl.asStateFlow()

    private val _isLoadingExternalSubtitles = MutableStateFlow(false)
    val isLoadingExternalSubtitles: StateFlow<Boolean> = _isLoadingExternalSubtitles.asStateFlow()

    private val _hasLoadedResume = MutableStateFlow(false)
    val hasLoadedResume: StateFlow<Boolean> = _hasLoadedResume.asStateFlow()

    @Volatile
    private var hasUserEditedSubtitleStyle = false

    @Volatile
    private var hasUserEditedPicture = false

    @Volatile
    private var userPickedTrackInSession = false

    private val subtitleLoadGeneration = AtomicLong(0L)
    private var subtitleStylePersistJob: Job? = null
    private var picturePersistJob: Job? = null
    private var onlineSubFetchJob: Job? = null

    private var hasStartedScrobble = false
    private var lastSavedPosMs = 0L
    private var lastRecordedStatsPosMs = 0L

    init {
        viewModelScope.launch(Dispatchers.IO) {
            val initialSettings = preferencesStore.settingsFlow.first()
            if (!hasUserEditedSubtitleStyle && _resumeState.value?.subtitleStyle == null) {
                _subtitleStyle.value = initialSettings.subtitleStyle
            }
            if (!hasUserEditedPicture) {
                val customEffect = if (initialSettings.videoPicturePreset == VideoPicturePreset.CUSTOM && !initialSettings.customEffectId.isNullOrBlank()) {
                    initialSettings.customVideoEffects.firstOrNull { it.id == initialSettings.customEffectId }
                } else {
                    null
                }
                val dsPic = VideoPictureConfig(
                    preset = initialSettings.videoPicturePreset,
                    brightness = initialSettings.videoBrightness,
                    contrast = initialSettings.videoContrast,
                    saturation = initialSettings.videoSaturation,
                    intensity = initialSettings.videoEffectIntensity,
                    customEffectId = initialSettings.customEffectId,
                    customShaderBody = customEffect?.glslBody,
                    customEffectUsesTime = customEffect?.usesTime == true
                ).clamped()
                val cached = _pictureConfig.value
                // If DataStore holds migrated non-neutral settings or custom shader body, sync it
                if (!dsPic.isNeutral || customEffect != null) {
                    _pictureConfig.value = dsPic
                    preferencesStore.writePictureCacheImmediate(dsPic, commitSync = false)
                } else if (dsPic.isNeutral && !cached.isNeutral) {
                    preferencesStore.setVideoPictureConfig(cached, commitCacheSync = false)
                }
            }
            _hasLoadedSettings.value = true
        }
    }

    fun loadResumeStateFor(request: PlaybackRequest) {
        onlineSubFetchJob?.cancel()
        subtitleLoadGeneration.incrementAndGet()
        hasUserEditedSubtitleStyle = false
        userPickedTrackInSession = false
        _overlayCues.value = emptyList()
        _selectedExternalSubtitleUrl.value = null
        _isLoadingExternalSubtitles.value = false
        _availableExternalSubtitles.value = request.externalSubtitles
        _hasLoadedResume.value = false

        viewModelScope.launch(Dispatchers.IO) {
            val saved = resumeStore.get(request.mediaId, request.episodeId)
            val globalSettings = preferencesStore.settingsFlow.first()
            if (!globalSettings.rememberLastVideoEffect && !hasUserEditedPicture) {
                _pictureConfig.value = _pictureConfig.value.copy(
                    preset = VideoPicturePreset.OFF,
                    customEffectId = null,
                    customShaderBody = null,
                    customEffectUsesTime = false
                )
            }
            val knownSubs = (request.externalSubtitles + saved?.externalSubtitles.orEmpty()).distinctBy { it.url }
            val effectiveStyle = if (hasUserEditedSubtitleStyle) {
                _subtitleStyle.value
            } else {
                saved?.subtitleStyle ?: globalSettings.subtitleStyle
            }

            // Immediately persist the active stream/metadata so resuming from Home always has the stream
            val mergedState = (saved ?: PlaybackResumeState(mediaId = request.mediaId, episodeId = request.episodeId)).copy(
                mediaType = request.mediaType,
                title = request.title,
                subtitle = request.subtitle ?: saved?.subtitle,
                seasonNumber = request.seasonNumber ?: saved?.seasonNumber,
                episodeNumber = request.episodeNumber ?: saved?.episodeNumber,
                imdbId = request.imdbId ?: saved?.imdbId,
                tmdbId = request.tmdbId ?: saved?.tmdbId,
                posterUrl = request.posterUrl ?: saved?.posterUrl,
                genres = if (request.genres.isNotEmpty()) request.genres else saved?.genres.orEmpty(),
                stream = request.stream,
                externalSubtitles = knownSubs,
                subtitleStyle = effectiveStyle
            )
            _resumeState.value = mergedState
            if (!hasUserEditedSubtitleStyle) {
                _subtitleStyle.value = effectiveStyle
            }
            _availableExternalSubtitles.value = knownSubs
            resumeStore.save(mergedState)

            // Mark ready immediately so subtitle network fetches never block playback start
            _hasLoadedResume.value = true

            // If user previously picked an external/local subtitle URL, preload it for live Compose overlay
            val savedExternalUrl = saved?.selectedExternalSubtitleUrl?.takeIf { it.isNotBlank() }
            if (savedExternalUrl != null) {
                _selectedExternalSubtitleUrl.value = savedExternalUrl
                loadExternalSubtitleCues(savedExternalUrl, persistUrl = false, request = request)
            }

            if (globalSettings.externalSubtitlesEnabled) {
                onlineSubFetchJob = viewModelScope.launch(Dispatchers.IO) {
                    _isLoadingExternalSubtitles.value = true
                    try {
                        val lookupId = if (request.mediaType == MediaType.SERIES) {
                            val baseImdb = request.imdbId?.takeIf { it.isNotBlank() }
                            if (baseImdb != null && request.seasonNumber != null && request.episodeNumber != null) {
                                "$baseImdb:${request.seasonNumber}:${request.episodeNumber}"
                            } else {
                                request.episodeId ?: request.mediaId
                            }
                        } else {
                            request.imdbId?.takeIf { it.isNotBlank() } ?: request.mediaId
                        }
                        val fetched = runCatching {
                            addonRepository.fetchSubtitles(request.mediaType, lookupId)
                        }.getOrDefault(emptyList())
                        val allSubs = (_availableExternalSubtitles.value + fetched).distinctBy { it.url }
                        _availableExternalSubtitles.value = allSubs
                        if (allSubs.size > knownSubs.size) {
                            _resumeState.value = _resumeState.value?.copy(externalSubtitles = allSubs)
                            resumeStore.update(request.mediaId, request.episodeId) {
                                it.copy(externalSubtitles = allSubs)
                            }
                        }

                        if (saved?.selectedExternalSubtitleUrl.isNullOrBlank() &&
                            saved?.selectedSubtitleTrackId == null &&
                            !userPickedTrackInSession &&
                            !globalSettings.preferredSubtitleLanguage.equals("off", ignoreCase = true) &&
                            _overlayCues.value.isEmpty()
                        ) {
                            val best = SubtitleCueParser.pickBestExternalSubtitle(
                                tracks = allSubs,
                                preferredLanguage = globalSettings.preferredSubtitleLanguage
                            )
                            if (best != null && !userPickedTrackInSession && _overlayCues.value.isEmpty()) {
                                loadExternalSubtitleCues(best.url, persistUrl = false, request = request)
                            }
                        }
                    } finally {
                        _isLoadingExternalSubtitles.value = false
                    }
                }
            }
        }
    }

    private fun resetHttpPlayback() {
        httpPrepareJob?.cancel()
        httpAccelerator.stop()
        synchronized(httpTargetLock) {
            httpAttempt += 1
            _httpPlaybackTarget.value = null
        }
    }

    private fun prepareHttpStream(request: PlaybackRequest) {
        val rawUrl = request.stream.url ?: return
        val attempt = synchronized(httpTargetLock) { httpAttempt }
        var fellBack = false
        fun publish(url: String, direct: Boolean) = synchronized(httpTargetLock) {
            // Ignore late results of a closed/replaced stream, and never undo a fallback.
            if (attempt != httpAttempt || (fellBack && !direct)) return@synchronized
            fellBack = fellBack || direct
            _httpPlaybackTarget.value = HttpPlaybackTarget(request.stream.id, url, attempt)
        }
        if (HttpStreamAccelerator.shouldBypass(rawUrl)) {
            publish(rawUrl, direct = true)
            return
        }
        httpPrepareJob = viewModelScope.launch(Dispatchers.IO) {
            val s = preferencesStore.settingsFlow.first()
            val localUrl = if (s.httpAcceleratorEnabled) {
                httpAccelerator.probeAndStart(
                    url = rawUrl,
                    headers = request.stream.requestHeaders,
                    connections = s.httpAcceleratorConnections,
                    onFallback = { publish(rawUrl, direct = true) }
                )
            } else {
                null
            }
            publish(localUrl ?: rawUrl, direct = localUrl == null)
        }
    }

    override fun onCleared() {
        resetHttpPlayback()
        super.onCleared()
    }

    private val triedStreams = mutableSetOf<String>()
    private var searchedForAlternatives = false
    private var foundAlternatives: List<StreamSource> = emptyList()

    private val _preparedStreamId = MutableStateFlow<String?>(null)

    /** The stream whose probe/torrent state is current; older errors must not be attributed to it. */
    val preparedStreamId: StateFlow<String?> = _preparedStreamId.asStateFlow()

    /**
     * Replaces a stream that never started with the next one of the same kind (HTTP or P2P).
     * Returns false when there is nothing left to try.
     */
    suspend fun switchToNextStream(failed: PlaybackRequest): Boolean {
        triedStreams += StreamFailover.key(failed.stream)
        if (triedStreams.size >= StreamFailover.MAX_ATTEMPTS) return false
        var next = StreamFailover.next(failed.stream, failed.alternatives + foundAlternatives, triedStreams)
        if (next == null && !searchedForAlternatives) {
            // Resumed from Home, or picked before every add-on had answered: search again.
            searchedForAlternatives = true
            foundAlternatives = searchStreams(failed)
            next = StreamFailover.next(failed.stream, failed.alternatives + foundAlternatives, triedStreams)
        }
        val stream = next ?: return false
        if (activeRequest.value?.stream?.id != failed.stream.id) return false
        resetHttpPlayback()
        _preparedStreamId.value = null
        playbackSessionHolder.set(
            failed.copy(
                stream = stream,
                externalSubtitles = (stream.embeddedSubtitles + failed.externalSubtitles).distinctBy { it.url }
            )
        )
        // Continue Watching should reopen the stream that is being played, not the broken one.
        // Launched, not awaited: the new request cancels the caller's effect at its next suspension.
        viewModelScope.launch(Dispatchers.IO) {
            resumeStore.update(failed.mediaId, failed.episodeId) { it.copy(stream = stream) }
        }
        _resumeState.value = _resumeState.value?.copy(stream = stream)
        return true
    }

    private suspend fun searchStreams(request: PlaybackRequest): List<StreamSource> {
        var latest = emptyList<StreamSource>()
        withTimeoutOrNull(ALTERNATIVE_SEARCH_TIMEOUT_MS) {
            addonRepository.observeStreamsProgressive(
                type = request.mediaType,
                id = request.episodeId ?: request.mediaId,
                mediaHint = StreamMediaHint(
                    title = request.title,
                    year = null,
                    seasonNumber = request.seasonNumber,
                    episodeNumber = request.episodeNumber,
                    imdbId = request.imdbId
                )
            ).collect { latest = it.streams }
        }
        return latest
    }

    fun prepareStreamIfP2p(request: PlaybackRequest) {
        _preparedStreamId.value = request.stream.id
        resetHttpPlayback()
        if (!request.stream.isP2p) {
            _expectedTorrentRequestId.value = 0L
            prepareHttpStream(request)
            return
        }
        val reqId = runCatching { torrentEngine.beginRequest() }.getOrDefault(0L)
        _expectedTorrentRequestId.value = reqId
        lastRecordedStatsPosMs = request.startPositionMs.coerceAtLeast(0L)
        viewModelScope.launch(Dispatchers.IO) {
            if (!com.aritraflix.app.domain.usecase.StreamRanker.isPlayable(request.stream)) {
                return@launch
            }
            val s = preferencesStore.settingsFlow.first()
            if (!s.p2pEnabled) {
                torrentEngine.stop(clearCache = false)
                return@launch
            }
            TorrentEngineService.start(context)
            torrentEngine.startStream(
                source = request.stream,
                prebufferPercent = s.prebufferPercent,
                cacheLimitMb = s.cacheLimitMb,
                requestId = reqId,
                torrentProfile = s.torrentProfile
            )
        }
    }

    fun onDecoderModeChanged(mode: DecoderMode) {
        viewModelScope.launch { preferencesStore.setDecoderMode(mode) }
    }

    fun updateSubtitleStyle(transform: (SubtitleStyle) -> SubtitleStyle): SubtitleStyle {
        val updated = transform(_subtitleStyle.value)
        onSubtitleStyleChanged(updated)
        return updated
    }

    fun onSubtitleStyleChanged(style: SubtitleStyle) {
        hasUserEditedSubtitleStyle = true
        // Synchronously emit to the shared StateFlow for instant next-frame Compose updates
        _subtitleStyle.value = style
        _resumeState.value = _resumeState.value?.copy(subtitleStyle = style)
        val req = activeRequest.value
        subtitleStylePersistJob?.cancel()
        subtitleStylePersistJob = viewModelScope.launch(Dispatchers.IO) {
            delay(120L)
            persistSubtitleStyleNow(style, req)
        }
    }

    private suspend fun persistSubtitleStyleNow(style: SubtitleStyle, req: PlaybackRequest?) {
        runCatching { preferencesStore.setSubtitleStyle(style) }
        if (req != null) {
            runCatching {
                resumeStore.update(req.mediaId, req.episodeId) { it.copy(subtitleStyle = style) }
            }
        }
    }

    fun pickBestAvailableOnlineSubtitle(): SubtitleTrack? =
        SubtitleCueParser.pickBestExternalSubtitle(
            tracks = _availableExternalSubtitles.value,
            preferredLanguage = settings.value.preferredSubtitleLanguage
        )

    fun onNightModeChanged(mode: com.aritraflix.app.domain.model.NightMode) {
        viewModelScope.launch {
            preferencesStore.setNightMode(mode)
            val req = activeRequest.value ?: return@launch
            resumeStore.update(req.mediaId, req.episodeId) { it.copy(nightMode = mode) }
            _resumeState.value = _resumeState.value?.copy(nightMode = mode)
        }
    }

    fun onAudioAmplificationChanged(db: Int) {
        viewModelScope.launch {
            if (settings.value.keepAudioAmplification) {
                preferencesStore.setAudioAmplificationDb(db)
            }
            val req = activeRequest.value ?: return@launch
            resumeStore.update(req.mediaId, req.episodeId) { it.copy(audioAmplificationDb = db) }
            _resumeState.value = _resumeState.value?.copy(audioAmplificationDb = db)
        }
    }

    fun onAudioTrackSelected(id: Int, name: String?) {
        val req = activeRequest.value ?: return
        viewModelScope.launch {
            resumeStore.update(req.mediaId, req.episodeId) {
                it.copy(selectedAudioTrackId = id, selectedAudioTrackName = name)
            }
            _resumeState.value = _resumeState.value?.copy(
                selectedAudioTrackId = id,
                selectedAudioTrackName = name
            )
        }
    }

    fun onSubtitleTrackSelected(id: Int, name: String?) {
        userPickedTrackInSession = true
        subtitleLoadGeneration.incrementAndGet()
        // Switching to an embedded track or Off clears the styled external cue overlay
        _overlayCues.value = emptyList()
        _selectedExternalSubtitleUrl.value = null
        _resumeState.value = _resumeState.value?.copy(
            selectedSubtitleTrackId = id,
            selectedSubtitleTrackName = name,
            selectedExternalSubtitleUrl = null
        )
        val req = activeRequest.value ?: return
        viewModelScope.launch(Dispatchers.IO) {
            resumeStore.update(req.mediaId, req.episodeId) {
                it.copy(
                    selectedSubtitleTrackId = id,
                    selectedSubtitleTrackName = name,
                    selectedExternalSubtitleUrl = null
                )
            }
        }
    }

    fun onAudioDelayChanged(delayMs: Long) {
        val req = activeRequest.value ?: return
        viewModelScope.launch {
            resumeStore.update(req.mediaId, req.episodeId) { it.copy(audioDelayMs = delayMs) }
        }
    }

    /**
     * Loads and parses an external HTTP or local content:// SRT/WebVTT/ASS subtitle for the live
     * Compose [StyledSubtitleOverlay]. Guarded by a generation counter so stale fetches cannot
     * overwrite a newer user track selection. Invokes [onFallbackToNative] on Main when parsing
     * yields no cues so exotic/binary local tracks still play via libmpv.
     */
    fun loadExternalSubtitleCues(
        url: String,
        persistUrl: Boolean = true,
        request: PlaybackRequest? = activeRequest.value,
        onFallbackToNative: (() -> Unit)? = null
    ) {
        if (url.isBlank()) return
        val gen = subtitleLoadGeneration.incrementAndGet()
        if (persistUrl) {
            userPickedTrackInSession = true
        }
        viewModelScope.launch(Dispatchers.IO) {
            val bytes = runCatching {
                when {
                    url.startsWith("http://", true) || url.startsWith("https://", true) -> {
                        val httpReq = Request.Builder()
                            .url(url)
                            .header("User-Agent", "AritraFlix/1.6.2 (Android)")
                            .header("Accept", "*/*")
                            .build()
                        okHttpClient.newCall(httpReq).execute().use { resp ->
                            if (!resp.isSuccessful) ByteArray(0) else resp.body?.bytes() ?: ByteArray(0)
                        }
                    }
                    url.startsWith("content://", true) || url.startsWith("file://", true) -> {
                        context.contentResolver.openInputStream(Uri.parse(url))
                            ?.use { it.readBytes() }
                            ?: ByteArray(0)
                    }
                    else -> ByteArray(0)
                }
            }.getOrDefault(ByteArray(0))

            val parsed = withContext(Dispatchers.Default) {
                val raw = SubtitleCueParser.decodeSubtitleBytes(bytes)
                SubtitleCueParser.parse(raw)
            }
            if (subtitleLoadGeneration.get() != gen) return@launch

            if (parsed.isNotEmpty()) {
                _overlayCues.value = parsed
                _selectedExternalSubtitleUrl.value = url
                val prevSavedUrl = _resumeState.value?.selectedExternalSubtitleUrl
                _resumeState.value = _resumeState.value?.copy(
                    selectedExternalSubtitleUrl = url,
                    selectedSubtitleTrackId = null,
                    selectedSubtitleTrackName = null
                )
                if (request != null && (persistUrl || prevSavedUrl != url)) {
                    resumeStore.update(request.mediaId, request.episodeId) {
                        it.copy(
                            selectedExternalSubtitleUrl = url,
                            selectedSubtitleTrackId = null,
                            selectedSubtitleTrackName = null
                        )
                    }
                }
            } else if (onFallbackToNative != null) {
                withContext(Dispatchers.Main.immediate) { onFallbackToNative() }
            }
        }
    }

    fun onKeepAudioAmplificationChanged(keep: Boolean, currentDb: Int) {
        viewModelScope.launch {
            preferencesStore.setKeepAudioAmplification(keep)
            preferencesStore.setAudioAmplificationDb(if (keep) currentDb else 0)
        }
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

    fun setAudioPassthrough(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setAudioPassthrough(enabled) }
    }

    fun onVideoScaleModeChanged(mode: com.aritraflix.app.domain.model.VideoScaleMode) {
        viewModelScope.launch { preferencesStore.setVideoScaleMode(mode) }
    }

    fun updateVideoPicture(
        immediateDiskCommit: Boolean = false,
        transform: (VideoPictureConfig) -> VideoPictureConfig
    ) {
        val next = transform(_pictureConfig.value).clamped()
        hasUserEditedPicture = true
        _pictureConfig.value = next
        preferencesStore.writePictureCacheImmediate(next, commitSync = false)
        picturePersistJob?.cancel()
        picturePersistJob = viewModelScope.launch(Dispatchers.IO) {
            if (!immediateDiskCommit) delay(100L)
            preferencesStore.setVideoPictureConfig(next, commitCacheSync = immediateDiskCommit)
        }
    }

    fun setVideoPicturePreset(preset: VideoPicturePreset) {
        updateVideoPicture(immediateDiskCommit = true) {
            it.copy(
                preset = preset,
                customEffectId = if (preset == VideoPicturePreset.CUSTOM) it.customEffectId else null,
                customShaderBody = if (preset == VideoPicturePreset.CUSTOM) it.customShaderBody else null,
                customEffectUsesTime = if (preset == VideoPicturePreset.CUSTOM) it.customEffectUsesTime else false
            )
        }
    }

    fun selectCustomVideoEffect(effect: com.aritraflix.app.domain.model.CustomVideoEffect) {
        updateVideoPicture(immediateDiskCommit = true) {
            it.copy(
                preset = VideoPicturePreset.CUSTOM,
                customEffectId = effect.id,
                customShaderBody = effect.glslBody,
                customEffectUsesTime = effect.usesTime
            )
        }
    }

    fun setVideoEffectIntensity(intensity: Float) {
        updateVideoPicture(immediateDiskCommit = false) {
            it.copy(intensity = intensity.coerceIn(0f, 1f))
        }
    }

    fun resetVideoPicture() {
        updateVideoPicture(immediateDiskCommit = true) { VideoPictureConfig() }
    }

    fun onVideoPictureChanged(brightness: Float, contrast: Float, saturation: Float) {
        updateVideoPicture(immediateDiskCommit = false) {
            it.copy(brightness = brightness, contrast = contrast, saturation = saturation)
        }
    }

    fun onPlaybackProgress(request: PlaybackRequest, positionMs: Long, durationMs: Long, isPlaying: Boolean) {
        if (durationMs <= 0L) return
        if (isPlaying && !hasStartedScrobble) {
            hasStartedScrobble = true
            lastRecordedStatsPosMs = positionMs.coerceAtLeast(0L)
            scrobble(request, "start", positionMs, durationMs)
        }
        if (kotlin.math.abs(positionMs - lastSavedPosMs) >= 10_000L) {
            lastSavedPosMs = positionMs
            saveProgress(request, positionMs, durationMs)
        }
    }

    fun onPauseScrobble(request: PlaybackRequest, positionMs: Long, durationMs: Long) {
        saveProgress(request, positionMs, durationMs)
        scrobble(request, "pause", positionMs, durationMs)
    }

    fun onClosePlayer(request: PlaybackRequest?, positionMs: Long, durationMs: Long) {
        subtitleStylePersistJob?.cancel()
        picturePersistJob?.cancel()
        onlineSubFetchJob?.cancel()
        subtitleLoadGeneration.incrementAndGet()
        val styleToPersist = _subtitleStyle.value
        val pictureToPersist = _pictureConfig.value
        val shouldPersistPicture = settings.value.rememberLastVideoEffect || hasUserEditedPicture
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            persistSubtitleStyleNow(styleToPersist, request)
            if (shouldPersistPicture && settings.value.rememberLastVideoEffect) {
                preferencesStore.setVideoPictureConfig(pictureToPersist, commitCacheSync = true)
            }
        }
        if (request != null && durationMs > 0L) {
            saveProgress(request, positionMs, durationMs)
            scrobble(request, "stop", positionMs, durationMs)
        }
        if (request?.stream?.isP2p == true) {
            val clearOnClose = settings.value.clearCacheOnClose
            TorrentEngineService.stop(context, clearCache = clearOnClose)
            torrentEngine.stopAsync(clearCache = clearOnClose)
        }
        resetHttpPlayback()
        _overlayCues.value = emptyList()
        _selectedExternalSubtitleUrl.value = null
        _availableExternalSubtitles.value = emptyList()
        _isLoadingExternalSubtitles.value = false
        _expectedTorrentRequestId.value = 0L
        playbackSessionHolder.clear()
    }

    private fun saveProgress(request: PlaybackRequest, positionMs: Long, durationMs: Long) {
        val deltaMs = (positionMs - lastRecordedStatsPosMs).coerceIn(0L, 60_000L)
        if (positionMs > lastRecordedStatsPosMs || positionMs + 30_000L < lastRecordedStatsPosMs) {
            lastRecordedStatsPosMs = positionMs.coerceAtLeast(0L)
        }
        val quality = com.aritraflix.app.domain.usecase.LibraryStatsCalculator.normalizeQuality(
            request.stream.resolution,
            request.stream.tags
        )
        viewModelScope.launch {
            watchHistoryRepository.saveProgress(
                WatchProgress(
                    mediaId = request.mediaId,
                    episodeId = request.episodeId,
                    mediaType = request.mediaType,
                    title = request.title,
                    posterUrl = request.posterUrl,
                    positionMs = positionMs,
                    durationMs = durationMs
                )
            )
            val pct = (positionMs.toDouble() / durationMs.toDouble()) * 100.0
            val threshold = settings.value.watchedThresholdPercent.toDouble()
            val completed = pct >= threshold
            libraryRepository.recordPlaybackDelta(
                mediaId = request.mediaId,
                episodeId = request.episodeId,
                mediaType = request.mediaType,
                title = request.title,
                posterUrl = request.posterUrl,
                genres = request.genres,
                qualityLabel = quality,
                deltaMs = deltaMs,
                durationMs = durationMs,
                isCompleted = completed
            )
            if (completed) {
                watchHistoryRepository.setWatchedStatus(
                    WatchedStatus(
                        mediaId = request.mediaId,
                        episodeId = request.episodeId,
                        mediaType = request.mediaType,
                        isWatched = true
                    )
                )
            }
        }
    }

    private fun scrobble(request: PlaybackRequest, action: String, positionMs: Long, durationMs: Long) {
        val pct = if (durationMs > 0L) (positionMs.toDouble() / durationMs.toDouble()) * 100.0 else 0.0
        viewModelScope.launch {
            trackingRepository.scrobble(
                action = action,
                mediaType = request.mediaType,
                title = request.title,
                year = null,
                imdbId = request.imdbId,
                tmdbId = request.tmdbId,
                season = request.seasonNumber,
                episode = request.episodeNumber,
                progressPercent = pct
            )
        }
    }
}
