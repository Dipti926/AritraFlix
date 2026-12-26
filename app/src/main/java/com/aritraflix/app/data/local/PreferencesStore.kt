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
import com.aritraflix.app.domain.model.StreamSelectionMode
import com.aritraflix.app.domain.model.SubtitleStyle
import com.aritraflix.app.domain.model.TorrentProfile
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
            tmdbEnrichmentEnabled = prefs[tmdbEnabledKey] ?: false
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
}
