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
import com.aritraflix.app.domain.model.DecoderMode
import com.aritraflix.app.domain.model.NightMode
import com.aritraflix.app.domain.model.StreamSelectionMode
import com.aritraflix.app.domain.model.SubtitleStyle
import com.aritraflix.app.domain.model.TorrentProfile
import com.aritraflix.app.domain.model.VideoScaleMode
import com.aritraflix.app.domain.model.WatchProgressSource
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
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
    private val nightModeKey = stringPreferencesKey("night_mode")
    private val audioAmpDbKey = intPreferencesKey("audio_amplification_db")
    private val keepAudioAmpKey = booleanPreferencesKey("keep_audio_amplification")
    private val watchedThresholdKey = intPreferencesKey("watched_threshold_percent")
    private val watchProgressSourceKey = stringPreferencesKey("watch_progress_source")
    private val videoScaleModeKey = stringPreferencesKey("video_scale_mode")
    private val videoBrightnessKey = floatPreferencesKey("video_brightness")
    private val videoContrastKey = floatPreferencesKey("video_contrast")
    private val videoSaturationKey = floatPreferencesKey("video_saturation")
    private val profileNameKey = stringPreferencesKey("profile_display_name")
    private val profileAvatarIdKey = stringPreferencesKey("profile_avatar_id")
    private val profileUpdatedAtKey = androidx.datastore.preferences.core.longPreferencesKey("profile_updated_at_ms")

    val profileFlow: Flow<Triple<String, String, Long>> = context.aritraSettingsStore.data.map { prefs ->
        Triple(
            prefs[profileNameKey]?.takeIf { it.isNotBlank() } ?: "Guest",
            prefs[profileAvatarIdKey]?.takeIf { it.isNotBlank() } ?: "preset:1",
            prefs[profileUpdatedAtKey] ?: 0L
        )
    }

    val settingsFlow: Flow<AppSettings> = context.aritraSettingsStore.data.map { prefs ->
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

        val subStyle = prefs[subtitleStyleKey]?.let { raw ->
            runCatching { json.decodeFromString<SubtitleStyle>(raw) }.getOrNull()
        } ?: SubtitleStyle()

        AppSettings(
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
            nightMode = nightMode,
            audioAmplificationDb = (prefs[audioAmpDbKey] ?: 0).coerceIn(Constants.AUDIO_AMP_MIN_DB, Constants.AUDIO_AMP_MAX_DB),
            keepAudioAmplification = prefs[keepAudioAmpKey] ?: true,
            watchedThresholdPercent = (prefs[watchedThresholdKey] ?: Constants.WATCHED_THRESHOLD_PERCENT.toInt())
                .coerceIn(Constants.WATCHED_THRESHOLD_MIN, Constants.WATCHED_THRESHOLD_MAX),
            watchProgressSource = progressSource,
            videoScaleMode = scaleMode,
            videoBrightness = (prefs[videoBrightnessKey] ?: 1.0f).coerceIn(0.5f, 1.5f),
            videoContrast = (prefs[videoContrastKey] ?: 1.0f).coerceIn(0.5f, 1.8f),
            videoSaturation = (prefs[videoSaturationKey] ?: 1.0f).coerceIn(0.0f, 2.0f)
        )
    }

    suspend fun setDecoderMode(mode: DecoderMode) {
        context.aritraSettingsStore.edit { it[decoderModeKey] = mode.name }
    }

    suspend fun setStreamSelectionMode(mode: StreamSelectionMode) {
        context.aritraSettingsStore.edit { it[streamSelectionModeKey] = mode.name }
    }

    suspend fun setSubtitleStyle(style: SubtitleStyle) {
        context.aritraSettingsStore.edit { it[subtitleStyleKey] = json.encodeToString(style) }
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
        context.aritraSettingsStore.edit { it[tmdbEnabledKey] = enabled }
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

    suspend fun setVideoPicture(brightness: Float, contrast: Float, saturation: Float) {
        context.aritraSettingsStore.edit {
            it[videoBrightnessKey] = brightness.coerceIn(0.5f, 1.5f)
            it[videoContrastKey] = contrast.coerceIn(0.5f, 1.8f)
            it[videoSaturationKey] = saturation.coerceIn(0.0f, 2.0f)
        }
    }

    suspend fun setProfile(displayName: String, avatarId: String, updatedAtMs: Long = System.currentTimeMillis()) {
        context.aritraSettingsStore.edit {
            it[profileNameKey] = displayName.trim().ifBlank { "Guest" }
            it[profileAvatarIdKey] = avatarId.trim().ifBlank { "preset:1" }
            it[profileUpdatedAtKey] = updatedAtMs
        }
    }
}
