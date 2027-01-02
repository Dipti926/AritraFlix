package com.aritraflix.app.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.aritraflix.app.core.Constants
import com.aritraflix.app.domain.model.AppSettings
import com.aritraflix.app.domain.model.AppThemeMode
import com.aritraflix.app.domain.model.AudioDecoderMode
import com.aritraflix.app.domain.model.CustomVideoEffect
import com.aritraflix.app.domain.model.DecoderMode
import com.aritraflix.app.domain.model.HdrHandlingMode
import com.aritraflix.app.domain.model.NightMode
import com.aritraflix.app.domain.model.StreamSelectionMode
import com.aritraflix.app.domain.model.SubtitleStyle
import com.aritraflix.app.domain.model.TorrentProfile
import com.aritraflix.app.domain.model.VideoPictureConfig
import com.aritraflix.app.domain.model.VideoPicturePreset
import com.aritraflix.app.domain.model.VideoScaleMode
import com.aritraflix.app.domain.model.WatchProgressSource
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

private val Context.aritraSettingsStore: DataStore<Preferences> by preferencesDataStore(name = "aritraflix_settings")

@Singleton
class PreferencesStore @Inject constructor(
    @ApplicationContext private val context: Context,
    private val json: Json
) {
    // Dedicated synchronous mirror so tuned picture settings apply on frame 0 across restarts & reboots
    private val introPrefs = context.getSharedPreferences("aritraflix_intro_prefs", Context.MODE_PRIVATE)
    private val _introSoundEnabled = MutableStateFlow(introPrefs.getBoolean("sound", true))

    /** Read synchronously at cold start, before DataStore has loaded. */
    val introSoundEnabled: StateFlow<Boolean> = _introSoundEnabled.asStateFlow()

    fun setIntroSoundEnabled(enabled: Boolean) {
        introPrefs.edit().putBoolean("sound", enabled).apply()
        _introSoundEnabled.value = enabled
    }

    private val picturePrefs = context.getSharedPreferences("aritraflix_picture_prefs", Context.MODE_PRIVATE)

    private val appThemeModeKey = stringPreferencesKey("app_theme_mode")
    private val decoderModeKey = stringPreferencesKey("decoder_mode")
    private val streamSelectionModeKey = stringPreferencesKey("stream_selection_mode")
    private val subtitleStyleKey = stringPreferencesKey("subtitle_style_json")
    private val p2pEnabledKey = booleanPreferencesKey("p2p_enabled")
    private val hideTorrentStatsKey = booleanPreferencesKey("hide_torrent_stats")
    private val torrentProfileKey = stringPreferencesKey("torrent_profile")
    private val prebufferPercentKey = floatPreferencesKey("prebuffer_percent")
    private val cacheLimitMbKey = intPreferencesKey("cache_limit_mb")
    private val clearCacheOnCloseKey = booleanPreferencesKey("clear_cache_on_close")
    private val tmdbEnabledKey = booleanPreferencesKey("tmdb_enrichment_enabled")
    private val tmdbKeyVerifiedKey = booleanPreferencesKey("tmdb_key_verified")
    private val lastTmdbCheckAtKey = androidx.datastore.preferences.core.longPreferencesKey("last_tmdb_check_at_ms")
    private val tmdbConfigVersionKey = androidx.datastore.preferences.core.longPreferencesKey("tmdb_config_version")
    private val nightModeKey = stringPreferencesKey("night_mode")
    private val audioAmpDbKey = intPreferencesKey("audio_amplification_db")
    private val keepAudioAmpKey = booleanPreferencesKey("keep_audio_amplification")
    private val watchedThresholdKey = intPreferencesKey("watched_threshold_percent")
    private val watchProgressSourceKey = stringPreferencesKey("watch_progress_source")
    private val videoScaleModeKey = stringPreferencesKey("video_scale_mode")
    private val videoPicturePresetKey = stringPreferencesKey("video_picture_preset")
    private val videoBrightnessKey = floatPreferencesKey("video_brightness")
    private val videoContrastKey = floatPreferencesKey("video_contrast")
    private val videoSaturationKey = floatPreferencesKey("video_saturation")
    private val videoEffectIntensityKey = floatPreferencesKey("video_effect_intensity")
    private val customEffectIdKey = stringPreferencesKey("video_custom_effect_id")
    private val hdrHandlingModeKey = stringPreferencesKey("hdr_handling_mode")
    private val rememberLastVideoEffectKey = booleanPreferencesKey("remember_last_video_effect")
    private val experimentalGpuNextEnabledKey = booleanPreferencesKey("experimental_gpu_next_enabled")
    private val httpAcceleratorEnabledKey = booleanPreferencesKey("http_accelerator_enabled")
    private val httpAcceleratorConnectionsKey = intPreferencesKey("http_accelerator_connections")
    private val customVideoEffectsKey = stringPreferencesKey("custom_video_effects_json")
    private val profileNameKey = stringPreferencesKey("profile_display_name")
    private val profileAvatarIdKey = stringPreferencesKey("profile_avatar_id")
    private val profileUpdatedAtKey = androidx.datastore.preferences.core.longPreferencesKey("profile_updated_at_ms")
    private val defaultStreamQualityKey = stringPreferencesKey("default_stream_quality")
    private val videoBufferSizeMbKey = intPreferencesKey("video_buffer_size_mb")
    private val smartStreamFailoverKey = booleanPreferencesKey("smart_stream_failover")
    private val audioPassthroughKey = booleanPreferencesKey("audio_passthrough")
    private val bitPerfectUsbEnabledKey = booleanPreferencesKey("bit_perfect_usb_enabled")
    private val iemStereoModeKey = stringPreferencesKey("iem_stereo_mode")
    private val allowVolumeBoostKey = booleanPreferencesKey("allow_volume_boost")
    private val audioDecoderModeKey = stringPreferencesKey("audio_decoder_mode")
    private val preferredAudioLanguageKey = stringPreferencesKey("preferred_audio_language")
    private val preferredSubtitleLanguageKey = stringPreferencesKey("preferred_subtitle_language")
    private val seekIntervalSecondsKey = intPreferencesKey("seek_interval_seconds")
    private val autoPlayNextEpisodeKey = booleanPreferencesKey("auto_play_next_episode")
    private val countdownDurationSecondsKey = intPreferencesKey("countdown_duration_seconds")
    private val autoSkipIntroKey = booleanPreferencesKey("auto_skip_intro")
    private val skipIntroDurationSecondsKey = intPreferencesKey("skip_intro_duration_seconds")
    private val skipOutroDurationSecondsKey = intPreferencesKey("skip_outro_duration_seconds")
    private val externalSubtitlesEnabledKey = booleanPreferencesKey("external_subtitles_enabled")
    private val settingsUpdatedAtKey = androidx.datastore.preferences.core.longPreferencesKey("settings_updated_at_ms")

    val videoPictureFlow: Flow<VideoPictureConfig> = context.aritraSettingsStore.data.map { prefs ->
        val preset = runCatching {
            VideoPicturePreset.valueOf(prefs[videoPicturePresetKey] ?: VideoPicturePreset.OFF.name)
        }.getOrDefault(VideoPicturePreset.OFF)
        val customId = prefs[customEffectIdKey]?.takeIf { it.isNotBlank() }
        val customEffects = decodeCustomEffects(prefs[customVideoEffectsKey])
        val customEffect = if (preset == VideoPicturePreset.CUSTOM && customId != null) {
            customEffects.firstOrNull { it.id == customId }
        } else {
            null
        }
        VideoPictureConfig(
            preset = preset,
            brightness = (prefs[videoBrightnessKey] ?: 1.0f).coerceIn(0.5f, 1.5f),
            contrast = (prefs[videoContrastKey] ?: 1.0f).coerceIn(0.5f, 1.8f),
            saturation = (prefs[videoSaturationKey] ?: 1.0f).coerceIn(0.0f, 2.0f),
            intensity = (prefs[videoEffectIntensityKey] ?: 1.0f).coerceIn(0.0f, 1.0f),
            customEffectId = customId,
            customShaderBody = customEffect?.glslBody,
            customEffectUsesTime = customEffect?.usesTime == true
        )
    }

    private fun decodeCustomEffects(raw: String?): List<CustomVideoEffect> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching { json.decodeFromString<List<CustomVideoEffect>>(raw) }.getOrDefault(emptyList())
    }

    fun getCachedVideoPictureConfig(): VideoPictureConfig {
        val preset = runCatching {
            VideoPicturePreset.valueOf(picturePrefs.getString("preset", VideoPicturePreset.OFF.name) ?: VideoPicturePreset.OFF.name)
        }.getOrDefault(VideoPicturePreset.OFF)
        return VideoPictureConfig(
            preset = preset,
            brightness = picturePrefs.getFloat("brightness", 1.0f),
            contrast = picturePrefs.getFloat("contrast", 1.0f),
            saturation = picturePrefs.getFloat("saturation", 1.0f),
            intensity = picturePrefs.getFloat("intensity", 1.0f),
            customEffectId = picturePrefs.getString("custom_effect_id", null)?.takeIf { it.isNotBlank() }
        ).clamped()
    }

    fun writePictureCacheImmediate(config: VideoPictureConfig, commitSync: Boolean = false) {
        val clamped = config.clamped()
        val editor = picturePrefs.edit()
            .putString("preset", clamped.preset.name)
            .putFloat("brightness", clamped.brightness)
            .putFloat("contrast", clamped.contrast)
            .putFloat("saturation", clamped.saturation)
            .putFloat("intensity", clamped.intensity)
            .putString("custom_effect_id", clamped.customEffectId ?: "")
        if (commitSync) editor.commit() else editor.apply()
    }

    val appThemeModeFlow: Flow<AppThemeMode> = context.aritraSettingsStore.data.map { prefs ->
        runCatching {
            AppThemeMode.valueOf(prefs[appThemeModeKey] ?: AppThemeMode.NETFLIX_CLASSIC.name)
        }.getOrDefault(AppThemeMode.NETFLIX_CLASSIC)
    }

    val settingsUpdatedAtFlow: Flow<Long> = context.aritraSettingsStore.data.map { prefs ->
        prefs[settingsUpdatedAtKey] ?: 0L
    }

    val tmdbConfigVersionFlow: Flow<Long> = context.aritraSettingsStore.data.map { prefs ->
        prefs[tmdbConfigVersionKey] ?: 0L
    }

    val profileFlow: Flow<Triple<String, String, Long>> = context.aritraSettingsStore.data.map { prefs ->
        Triple(
            prefs[profileNameKey]?.takeIf { it.isNotBlank() } ?: "Guest",
            prefs[profileAvatarIdKey]?.takeIf { it.isNotBlank() } ?: "preset:1",
            prefs[profileUpdatedAtKey] ?: 0L
        )
    }

    val settingsFlow: Flow<AppSettings> = context.aritraSettingsStore.data.map { prefs ->
        val appThemeMode = runCatching {
            AppThemeMode.valueOf(prefs[appThemeModeKey] ?: AppThemeMode.NETFLIX_CLASSIC.name)
        }.getOrDefault(AppThemeMode.NETFLIX_CLASSIC)

        val decoder = runCatching {
            DecoderMode.valueOf(prefs[decoderModeKey] ?: DecoderMode.AUTO.name)
        }.getOrDefault(DecoderMode.AUTO)

        val streamMode = runCatching {
            StreamSelectionMode.valueOf(prefs[streamSelectionModeKey] ?: StreamSelectionMode.MANUAL.name)
        }.getOrDefault(StreamSelectionMode.MANUAL)

        val profile = runCatching {
            TorrentProfile.valueOf(prefs[torrentProfileKey] ?: TorrentProfile.FAST.name)
        }.getOrDefault(TorrentProfile.FAST)

        val nightMode = runCatching {
            NightMode.valueOf(prefs[nightModeKey] ?: NightMode.OFF.name)
        }.getOrDefault(NightMode.OFF)

        val progressSource = runCatching {
            WatchProgressSource.valueOf(prefs[watchProgressSourceKey] ?: WatchProgressSource.NUVIO_SYNC.name)
        }.getOrDefault(WatchProgressSource.NUVIO_SYNC)

        val scaleMode = runCatching {
            VideoScaleMode.valueOf(prefs[videoScaleModeKey] ?: VideoScaleMode.AUTO.name)
        }.getOrDefault(VideoScaleMode.AUTO)

        val hdrMode = runCatching {
            HdrHandlingMode.valueOf(prefs[hdrHandlingModeKey] ?: HdrHandlingMode.AUTO.name)
        }.getOrDefault(HdrHandlingMode.AUTO)

        val audioDecoder = runCatching {
            AudioDecoderMode.valueOf(prefs[audioDecoderModeKey] ?: AudioDecoderMode.AUTO.name)
        }.getOrDefault(AudioDecoderMode.AUTO)

        val subStyle = prefs[subtitleStyleKey]?.let { raw ->
            runCatching { json.decodeFromString<SubtitleStyle>(raw) }.getOrNull()
        } ?: SubtitleStyle()

        AppSettings(
            appThemeMode = appThemeMode,
            decoderMode = decoder,
            streamSelectionMode = streamMode,
            subtitleStyle = subStyle,
            p2pEnabled = prefs[p2pEnabledKey] ?: true,
            hideTorrentStats = prefs[hideTorrentStatsKey] ?: false,
            torrentProfile = profile,
            prebufferPercent = (prefs[prebufferPercentKey] ?: Constants.DEFAULT_PREBUFFER_PERCENT).coerceIn(0.5f, 15f),
            cacheLimitMb = (prefs[cacheLimitMbKey] ?: Constants.DEFAULT_CACHE_LIMIT_MB).coerceIn(0, 16384),
            clearCacheOnClose = prefs[clearCacheOnCloseKey] ?: false,
            tmdbEnrichmentEnabled = prefs[tmdbEnabledKey] ?: false,
            tmdbKeyVerified = prefs[tmdbKeyVerifiedKey] ?: false,
            lastTmdbCheckAt = prefs[lastTmdbCheckAtKey] ?: 0L,
            tmdbConfigVersion = prefs[tmdbConfigVersionKey] ?: 0L,
            nightMode = nightMode,
            audioAmplificationDb = (prefs[audioAmpDbKey] ?: 0).coerceIn(Constants.AUDIO_AMP_MIN_DB, Constants.AUDIO_AMP_MAX_DB),
            keepAudioAmplification = prefs[keepAudioAmpKey] ?: true,
            watchedThresholdPercent = (prefs[watchedThresholdKey] ?: Constants.WATCHED_THRESHOLD_PERCENT.toInt())
                .coerceIn(Constants.WATCHED_THRESHOLD_MIN, Constants.WATCHED_THRESHOLD_MAX),
            watchProgressSource = progressSource,
            videoScaleMode = scaleMode,
            videoPicturePreset = runCatching {
                VideoPicturePreset.valueOf(prefs[videoPicturePresetKey] ?: VideoPicturePreset.OFF.name)
            }.getOrDefault(VideoPicturePreset.OFF),
            videoBrightness = (prefs[videoBrightnessKey] ?: 1.0f).coerceIn(0.5f, 1.5f),
            videoContrast = (prefs[videoContrastKey] ?: 1.0f).coerceIn(0.5f, 1.8f),
            videoSaturation = (prefs[videoSaturationKey] ?: 1.0f).coerceIn(0.0f, 2.0f),
            videoEffectIntensity = (prefs[videoEffectIntensityKey] ?: 1.0f).coerceIn(0.0f, 1.0f),
            customEffectId = prefs[customEffectIdKey]?.takeIf { it.isNotBlank() },
            hdrHandlingMode = hdrMode,
            rememberLastVideoEffect = prefs[rememberLastVideoEffectKey] ?: true,
            experimentalGpuNextEnabled = prefs[experimentalGpuNextEnabledKey] ?: false,
            httpAcceleratorEnabled = prefs[httpAcceleratorEnabledKey] ?: true,
            httpAcceleratorConnections = (prefs[httpAcceleratorConnectionsKey] ?: 4).coerceIn(2, 4),
            customVideoEffects = decodeCustomEffects(prefs[customVideoEffectsKey]),
            defaultStreamQuality = prefs[defaultStreamQualityKey] ?: "Auto",
            videoBufferSizeMb = (prefs[videoBufferSizeMbKey] ?: 50).coerceIn(25, 100),
            smartStreamFailover = prefs[smartStreamFailoverKey] ?: true,
            audioPassthrough = prefs[audioPassthroughKey] ?: false,
            bitPerfectUsbEnabled = prefs[bitPerfectUsbEnabledKey] ?: true,
            iemStereoMode = runCatching {
                com.aritraflix.app.domain.model.IemStereoMode.valueOf(
                    prefs[iemStereoModeKey] ?: com.aritraflix.app.domain.model.IemStereoMode.PURE_STEREO.name
                )
            }.getOrDefault(com.aritraflix.app.domain.model.IemStereoMode.PURE_STEREO),
            allowVolumeBoost = prefs[allowVolumeBoostKey] ?: false,
            audioDecoderMode = audioDecoder,
            preferredAudioLanguage = prefs[preferredAudioLanguageKey] ?: "auto",
            preferredSubtitleLanguage = prefs[preferredSubtitleLanguageKey] ?: "en",
            seekIntervalSeconds = (prefs[seekIntervalSecondsKey] ?: 10).coerceIn(5, 30),
            autoPlayNextEpisode = prefs[autoPlayNextEpisodeKey] ?: true,
            countdownDurationSeconds = (prefs[countdownDurationSecondsKey] ?: 10).coerceIn(3, 30),
            autoSkipIntro = prefs[autoSkipIntroKey] ?: false,
            skipIntroDurationSeconds = (prefs[skipIntroDurationSecondsKey] ?: 85).coerceIn(10, 180),
            skipOutroDurationSeconds = (prefs[skipOutroDurationSecondsKey] ?: 90).coerceIn(10, 180),
            externalSubtitlesEnabled = prefs[externalSubtitlesEnabledKey] ?: true
        )
    }

    suspend fun setAppThemeMode(mode: AppThemeMode) {
        context.aritraSettingsStore.edit {
            it[appThemeModeKey] = mode.name
            it[settingsUpdatedAtKey] = System.currentTimeMillis()
        }
    }

    suspend fun setDecoderMode(mode: DecoderMode) {
        context.aritraSettingsStore.edit { it[decoderModeKey] = mode.name }
    }

    suspend fun setStreamSelectionMode(mode: StreamSelectionMode) {
        context.aritraSettingsStore.edit { it[streamSelectionModeKey] = mode.name }
    }

    suspend fun setSubtitleStyle(style: SubtitleStyle) {
        context.aritraSettingsStore.edit {
            it[subtitleStyleKey] = json.encodeToString(style)
            it[settingsUpdatedAtKey] = System.currentTimeMillis()
        }
    }

    suspend fun setP2pEnabled(enabled: Boolean) {
        context.aritraSettingsStore.edit { it[p2pEnabledKey] = enabled }
    }

    suspend fun setHideTorrentStats(hide: Boolean) {
        context.aritraSettingsStore.edit { it[hideTorrentStatsKey] = hide }
    }

    suspend fun setTorrentProfile(profile: TorrentProfile) {
        context.aritraSettingsStore.edit { it[torrentProfileKey] = profile.name }
    }

    suspend fun setPrebufferPercent(percent: Float) {
        context.aritraSettingsStore.edit { it[prebufferPercentKey] = percent.coerceIn(0.5f, 15f) }
    }

    suspend fun setCacheLimitMb(limitMb: Int) {
        context.aritraSettingsStore.edit { it[cacheLimitMbKey] = limitMb.coerceIn(0, 16384) }
    }

    suspend fun setClearCacheOnClose(clear: Boolean) {
        context.aritraSettingsStore.edit { it[clearCacheOnCloseKey] = clear }
    }

    suspend fun setTmdbEnrichmentEnabled(enabled: Boolean) {
        context.aritraSettingsStore.edit {
            it[tmdbEnabledKey] = enabled
            it[tmdbConfigVersionKey] = (it[tmdbConfigVersionKey] ?: 0L) + 1L
        }
    }

    suspend fun setTmdbVerificationState(
        verified: Boolean,
        checkedAtMs: Long,
        bumpConfigVersion: Boolean = verified
    ) {
        context.aritraSettingsStore.edit {
            it[tmdbKeyVerifiedKey] = verified
            it[lastTmdbCheckAtKey] = checkedAtMs
            if (bumpConfigVersion) {
                it[tmdbConfigVersionKey] = (it[tmdbConfigVersionKey] ?: 0L) + 1L
            }
        }
    }

    suspend fun bumpTmdbConfigVersion() {
        context.aritraSettingsStore.edit {
            it[tmdbConfigVersionKey] = (it[tmdbConfigVersionKey] ?: 0L) + 1L
        }
    }

    suspend fun setNightMode(mode: NightMode) {
        context.aritraSettingsStore.edit { it[nightModeKey] = mode.name }
    }

    suspend fun setAudioAmplificationDb(db: Int) {
        context.aritraSettingsStore.edit {
            it[audioAmpDbKey] = db.coerceIn(Constants.AUDIO_AMP_MIN_DB, Constants.AUDIO_AMP_MAX_DB)
        }
    }

    suspend fun setKeepAudioAmplification(keep: Boolean) {
        context.aritraSettingsStore.edit { it[keepAudioAmpKey] = keep }
    }

    suspend fun setWatchedThresholdPercent(percent: Int) {
        context.aritraSettingsStore.edit {
            it[watchedThresholdKey] = percent.coerceIn(Constants.WATCHED_THRESHOLD_MIN, Constants.WATCHED_THRESHOLD_MAX)
        }
    }

    suspend fun setWatchProgressSource(source: WatchProgressSource) {
        context.aritraSettingsStore.edit { it[watchProgressSourceKey] = source.name }
    }

    suspend fun setVideoScaleMode(mode: VideoScaleMode) {
        context.aritraSettingsStore.edit { it[videoScaleModeKey] = mode.name }
    }

    suspend fun setVideoPictureConfig(config: VideoPictureConfig, commitCacheSync: Boolean = false) {
        val clamped = config.clamped()
        writePictureCacheImmediate(clamped, commitSync = commitCacheSync)
        context.aritraSettingsStore.edit {
            it[videoPicturePresetKey] = clamped.preset.name
            it[videoBrightnessKey] = clamped.brightness
            it[videoContrastKey] = clamped.contrast
            it[videoSaturationKey] = clamped.saturation
            it[videoEffectIntensityKey] = clamped.intensity
            it[customEffectIdKey] = clamped.customEffectId ?: ""
            it[settingsUpdatedAtKey] = System.currentTimeMillis()
        }
    }

    suspend fun setHdrHandlingMode(mode: HdrHandlingMode) {
        context.aritraSettingsStore.edit {
            it[hdrHandlingModeKey] = mode.name
            it[settingsUpdatedAtKey] = System.currentTimeMillis()
        }
    }

    suspend fun setRememberLastVideoEffect(remember: Boolean) {
        context.aritraSettingsStore.edit {
            it[rememberLastVideoEffectKey] = remember
            it[settingsUpdatedAtKey] = System.currentTimeMillis()
        }
    }

    suspend fun setExperimentalGpuNextEnabled(enabled: Boolean) {
        context.aritraSettingsStore.edit {
            it[experimentalGpuNextEnabledKey] = enabled
            it[settingsUpdatedAtKey] = System.currentTimeMillis()
        }
    }

    suspend fun setHttpAcceleratorEnabled(enabled: Boolean) {
        context.aritraSettingsStore.edit {
            it[httpAcceleratorEnabledKey] = enabled
            it[settingsUpdatedAtKey] = System.currentTimeMillis()
        }
    }

    suspend fun setHttpAcceleratorConnections(connections: Int) {
        context.aritraSettingsStore.edit {
            it[httpAcceleratorConnectionsKey] = connections.coerceIn(2, 4)
            it[settingsUpdatedAtKey] = System.currentTimeMillis()
        }
    }

    suspend fun setCustomVideoEffects(effects: List<CustomVideoEffect>) {
        context.aritraSettingsStore.edit {
            it[customVideoEffectsKey] = json.encodeToString(effects)
            it[settingsUpdatedAtKey] = System.currentTimeMillis()
        }
    }

    suspend fun setVideoPicture(brightness: Float, contrast: Float, saturation: Float) {
        val cached = getCachedVideoPictureConfig()
        setVideoPictureConfig(
            cached.copy(
                brightness = brightness,
                contrast = contrast,
                saturation = saturation
            )
        )
    }

    suspend fun setProfile(displayName: String, avatarId: String, updatedAtMs: Long = System.currentTimeMillis()) {
        context.aritraSettingsStore.edit {
            it[profileNameKey] = displayName.trim().ifBlank { "Guest" }
            it[profileAvatarIdKey] = avatarId.trim().ifBlank { "preset:1" }
            it[profileUpdatedAtKey] = updatedAtMs
        }
    }

    suspend fun setDefaultStreamQuality(quality: String) {
        context.aritraSettingsStore.edit { it[defaultStreamQualityKey] = quality }
    }

    suspend fun setVideoBufferSizeMb(sizeMb: Int) {
        context.aritraSettingsStore.edit { it[videoBufferSizeMbKey] = sizeMb.coerceIn(25, 100) }
    }

    suspend fun setSmartStreamFailover(enabled: Boolean) {
        context.aritraSettingsStore.edit { it[smartStreamFailoverKey] = enabled }
    }

    suspend fun setAudioPassthrough(enabled: Boolean) {
        context.aritraSettingsStore.edit { it[audioPassthroughKey] = enabled }
    }

    suspend fun setBitPerfectUsbEnabled(enabled: Boolean) {
        context.aritraSettingsStore.edit { it[bitPerfectUsbEnabledKey] = enabled }
    }

    suspend fun setIemStereoMode(mode: com.aritraflix.app.domain.model.IemStereoMode) {
        context.aritraSettingsStore.edit { it[iemStereoModeKey] = mode.name }
    }

    suspend fun setAllowVolumeBoost(enabled: Boolean) {
        context.aritraSettingsStore.edit { it[allowVolumeBoostKey] = enabled }
    }

    suspend fun setAudioDecoderMode(mode: AudioDecoderMode) {
        context.aritraSettingsStore.edit { it[audioDecoderModeKey] = mode.name }
    }

    suspend fun setPreferredAudioLanguage(code: String) {
        context.aritraSettingsStore.edit { it[preferredAudioLanguageKey] = code.trim().lowercase().ifBlank { "auto" } }
    }

    suspend fun setPreferredSubtitleLanguage(code: String) {
        context.aritraSettingsStore.edit { it[preferredSubtitleLanguageKey] = code.trim().lowercase().ifBlank { "en" } }
    }

    suspend fun setSeekIntervalSeconds(seconds: Int) {
        context.aritraSettingsStore.edit { it[seekIntervalSecondsKey] = seconds.coerceIn(5, 30) }
    }

    suspend fun setAutoPlayNextEpisode(enabled: Boolean) {
        context.aritraSettingsStore.edit { it[autoPlayNextEpisodeKey] = enabled }
    }

    suspend fun setCountdownDurationSeconds(seconds: Int) {
        context.aritraSettingsStore.edit { it[countdownDurationSecondsKey] = seconds.coerceIn(3, 30) }
    }

    suspend fun setAutoSkipIntro(enabled: Boolean) {
        context.aritraSettingsStore.edit { it[autoSkipIntroKey] = enabled }
    }

    suspend fun setSkipIntroDurationSeconds(seconds: Int) {
        context.aritraSettingsStore.edit { it[skipIntroDurationSecondsKey] = seconds.coerceIn(10, 180) }
    }

    suspend fun setSkipOutroDurationSeconds(seconds: Int) {
        context.aritraSettingsStore.edit { it[skipOutroDurationSecondsKey] = seconds.coerceIn(10, 180) }
    }

    suspend fun setExternalSubtitlesEnabled(enabled: Boolean) {
        context.aritraSettingsStore.edit { it[externalSubtitlesEnabledKey] = enabled }
    }

    suspend fun applyCloudAppSettings(payload: com.aritraflix.app.domain.usecase.CloudAppSettingsPayload) {
        context.aritraSettingsStore.edit {
            it[subtitleStyleKey] = json.encodeToString(payload.subtitleStyle)
            it[preferredAudioLanguageKey] = payload.preferredAudioLanguage.trim().lowercase().ifBlank { "auto" }
            it[preferredSubtitleLanguageKey] = payload.preferredSubtitleLanguage.trim().lowercase().ifBlank { "en" }
            it[defaultStreamQualityKey] = payload.defaultStreamQuality.ifBlank { "Auto" }
            it[videoBufferSizeMbKey] = payload.videoBufferSizeMb.coerceIn(25, 100)
            it[seekIntervalSecondsKey] = payload.seekIntervalSeconds.coerceIn(5, 30)
            it[autoPlayNextEpisodeKey] = payload.autoPlayNextEpisode
            it[countdownDurationSecondsKey] = payload.countdownDurationSeconds.coerceIn(3, 30)
            it[autoSkipIntroKey] = payload.autoSkipIntro
            it[skipIntroDurationSecondsKey] = payload.skipIntroDurationSeconds.coerceIn(10, 180)
            it[skipOutroDurationSecondsKey] = payload.skipOutroDurationSeconds.coerceIn(10, 180)
            it[externalSubtitlesEnabledKey] = payload.externalSubtitlesEnabled
            runCatching { NightMode.valueOf(payload.nightModeName) }.getOrNull()?.let { nm ->
                it[nightModeKey] = nm.name
            }
            runCatching { VideoScaleMode.valueOf(payload.videoScaleModeName) }.getOrNull()?.let { vm ->
                it[videoScaleModeKey] = vm.name
            }
            runCatching { AppThemeMode.valueOf(payload.appThemeModeName) }.getOrNull()?.let { tm ->
                it[appThemeModeKey] = tm.name
            }
            val syncedPreset = runCatching {
                VideoPicturePreset.valueOf(payload.videoPicturePresetName)
            }.getOrDefault(VideoPicturePreset.OFF)
            val syncedPic = VideoPictureConfig(
                preset = syncedPreset,
                brightness = payload.videoBrightness,
                contrast = payload.videoContrast,
                saturation = payload.videoSaturation
            ).clamped()
            it[videoPicturePresetKey] = syncedPic.preset.name
            it[videoBrightnessKey] = syncedPic.brightness
            it[videoContrastKey] = syncedPic.contrast
            it[videoSaturationKey] = syncedPic.saturation
            writePictureCacheImmediate(syncedPic, commitSync = false)
            it[settingsUpdatedAtKey] = payload.updatedAtMs
        }
    }

    suspend fun resetPlaybackDefaults() {
        val defaults = AppSettings()
        context.aritraSettingsStore.edit {
            it[decoderModeKey] = defaults.decoderMode.name
            it[defaultStreamQualityKey] = defaults.defaultStreamQuality
            it[videoBufferSizeMbKey] = defaults.videoBufferSizeMb
            it[smartStreamFailoverKey] = defaults.smartStreamFailover
            it[p2pEnabledKey] = defaults.p2pEnabled
            it[audioPassthroughKey] = defaults.audioPassthrough
            it[bitPerfectUsbEnabledKey] = defaults.bitPerfectUsbEnabled
            it[iemStereoModeKey] = defaults.iemStereoMode.name
            it[allowVolumeBoostKey] = defaults.allowVolumeBoost
            it[audioDecoderModeKey] = defaults.audioDecoderMode.name
            it[preferredAudioLanguageKey] = defaults.preferredAudioLanguage
            it[preferredSubtitleLanguageKey] = defaults.preferredSubtitleLanguage
            it[seekIntervalSecondsKey] = defaults.seekIntervalSeconds
            it[autoPlayNextEpisodeKey] = defaults.autoPlayNextEpisode
            it[countdownDurationSecondsKey] = defaults.countdownDurationSeconds
            it[autoSkipIntroKey] = defaults.autoSkipIntro
            it[skipIntroDurationSecondsKey] = defaults.skipIntroDurationSeconds
            it[skipOutroDurationSecondsKey] = defaults.skipOutroDurationSeconds
            it[externalSubtitlesEnabledKey] = defaults.externalSubtitlesEnabled
            it[subtitleStyleKey] = json.encodeToString(defaults.subtitleStyle)
            it[nightModeKey] = defaults.nightMode.name
            it[audioAmpDbKey] = defaults.audioAmplificationDb
            it[videoScaleModeKey] = defaults.videoScaleMode.name
            it[experimentalGpuNextEnabledKey] = defaults.experimentalGpuNextEnabled
            it[httpAcceleratorEnabledKey] = defaults.httpAcceleratorEnabled
            it[httpAcceleratorConnectionsKey] = defaults.httpAcceleratorConnections
        }
    }
}
