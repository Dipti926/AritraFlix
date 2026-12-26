package com.aritraflix.app.data.local

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.aritraflix.app.BuildConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Hardware-backed encrypted credential store for TMDB API key and Trakt/Simkl OAuth tokens.
 */
@Singleton
class SecureCredentialStore @Inject constructor(
    @ApplicationContext context: Context
) {
    private val prefs: SharedPreferences by lazy {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context,
            "aritraflix_secure_prefs",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    private val _authChangeTick = MutableStateFlow(0L)
    val authChangeTick: StateFlow<Long> = _authChangeTick.asStateFlow()

    var tmdbApiKey: String
        get() = prefs.getString(KEY_TMDB_API_KEY, null)?.takeIf { it.isNotBlank() } ?: BuildConfig.TMDB_API_KEY
        set(value) {
            prefs.edit().putString(KEY_TMDB_API_KEY, value.trim()).apply()
            notifyChange()
        }

    var traktClientId: String
        get() = prefs.getString(KEY_TRAKT_CLIENT_ID, null)?.takeIf { it.isNotBlank() } ?: BuildConfig.TRAKT_CLIENT_ID
        set(value) {
            prefs.edit().putString(KEY_TRAKT_CLIENT_ID, value.trim()).apply()
            notifyChange()
        }

    var traktClientSecret: String
        get() = prefs.getString(KEY_TRAKT_CLIENT_SECRET, null)?.takeIf { it.isNotBlank() } ?: BuildConfig.TRAKT_CLIENT_SECRET
        set(value) {
            prefs.edit().putString(KEY_TRAKT_CLIENT_SECRET, value.trim()).apply()
            notifyChange()
        }

    var traktAccessToken: String?
        get() = prefs.getString(KEY_TRAKT_ACCESS_TOKEN, null)?.takeIf { it.isNotBlank() }
        set(value) {
            prefs.edit().putString(KEY_TRAKT_ACCESS_TOKEN, value).apply()
            notifyChange()
        }

    var traktRefreshToken: String?
        get() = prefs.getString(KEY_TRAKT_REFRESH_TOKEN, null)?.takeIf { it.isNotBlank() }
        set(value) {
            prefs.edit().putString(KEY_TRAKT_REFRESH_TOKEN, value).apply()
            notifyChange()
        }

    var traktUsername: String?
        get() = prefs.getString(KEY_TRAKT_USERNAME, null)?.takeIf { it.isNotBlank() }
        set(value) {
            prefs.edit().putString(KEY_TRAKT_USERNAME, value).apply()
            notifyChange()
        }

    var traktTokenExpiresAtMs: Long
        get() = prefs.getLong(KEY_TRAKT_EXPIRES_AT_MS, 0L)
        set(value) {
            prefs.edit().putLong(KEY_TRAKT_EXPIRES_AT_MS, value).apply()
        }

    var traktLastSyncedAtMs: Long?
        get() = prefs.getLong(KEY_TRAKT_LAST_SYNCED_MS, 0L).takeIf { it > 0L }
        set(value) {
            if (value == null) prefs.edit().remove(KEY_TRAKT_LAST_SYNCED_MS).apply()
            else prefs.edit().putLong(KEY_TRAKT_LAST_SYNCED_MS, value).apply()
            notifyChange()
        }

    var simklClientId: String
        get() = prefs.getString(KEY_SIMKL_CLIENT_ID, null)?.takeIf { it.isNotBlank() } ?: BuildConfig.SIMKL_CLIENT_ID
        set(value) {
            prefs.edit().putString(KEY_SIMKL_CLIENT_ID, value.trim()).apply()
            notifyChange()
        }

    var simklAccessToken: String?
        get() = prefs.getString(KEY_SIMKL_ACCESS_TOKEN, null)?.takeIf { it.isNotBlank() }
        set(value) {
            prefs.edit().putString(KEY_SIMKL_ACCESS_TOKEN, value).apply()
            notifyChange()
        }

    var simklRefreshToken: String?
        get() = prefs.getString(KEY_SIMKL_REFRESH_TOKEN, null)?.takeIf { it.isNotBlank() }
        set(value) {
            prefs.edit().putString(KEY_SIMKL_REFRESH_TOKEN, value).apply()
        }

    var simklTokenExpiresAtMs: Long
        get() = prefs.getLong(KEY_SIMKL_EXPIRES_AT_MS, 0L)
        set(value) {
            prefs.edit().putLong(KEY_SIMKL_EXPIRES_AT_MS, value).apply()
        }

    var simklAuthIsV2: Boolean
        get() = prefs.getBoolean(KEY_SIMKL_AUTH_IS_V2, false)
        set(value) {
            prefs.edit().putBoolean(KEY_SIMKL_AUTH_IS_V2, value).apply()
        }

    var simklUsername: String?
        get() = prefs.getString(KEY_SIMKL_USERNAME, null)?.takeIf { it.isNotBlank() }
        set(value) {
            prefs.edit().putString(KEY_SIMKL_USERNAME, value).apply()
            notifyChange()
        }

    var simklLastSyncedAtMs: Long?
        get() = prefs.getLong(KEY_SIMKL_LAST_SYNCED_MS, 0L).takeIf { it > 0L }
        set(value) {
            if (value == null) prefs.edit().remove(KEY_SIMKL_LAST_SYNCED_MS).apply()
            else prefs.edit().putLong(KEY_SIMKL_LAST_SYNCED_MS, value).apply()
            notifyChange()
        }

    fun clearTrakt() {
        prefs.edit()
            .remove(KEY_TRAKT_ACCESS_TOKEN)
            .remove(KEY_TRAKT_REFRESH_TOKEN)
            .remove(KEY_TRAKT_EXPIRES_AT_MS)
            .remove(KEY_TRAKT_USERNAME)
            .remove(KEY_TRAKT_LAST_SYNCED_MS)
            .apply()
        notifyChange()
    }

    fun clearSimkl() {
        prefs.edit()
            .remove(KEY_SIMKL_ACCESS_TOKEN)
            .remove(KEY_SIMKL_REFRESH_TOKEN)
            .remove(KEY_SIMKL_EXPIRES_AT_MS)
            .remove(KEY_SIMKL_AUTH_IS_V2)
            .remove(KEY_SIMKL_USERNAME)
            .remove(KEY_SIMKL_LAST_SYNCED_MS)
            .apply()
        notifyChange()
    }

    private fun notifyChange() {
        _authChangeTick.value += 1L
    }

    companion object {
        private const val KEY_TMDB_API_KEY = "tmdb_api_key"
        private const val KEY_TRAKT_CLIENT_ID = "trakt_client_id"
        private const val KEY_TRAKT_CLIENT_SECRET = "trakt_client_secret"
        private const val KEY_TRAKT_ACCESS_TOKEN = "trakt_access_token"
        private const val KEY_TRAKT_REFRESH_TOKEN = "trakt_refresh_token"
        private const val KEY_TRAKT_EXPIRES_AT_MS = "trakt_expires_at_ms"
        private const val KEY_TRAKT_USERNAME = "trakt_username"
        private const val KEY_TRAKT_LAST_SYNCED_MS = "trakt_last_synced_ms"
        private const val KEY_SIMKL_CLIENT_ID = "simkl_client_id"
        private const val KEY_SIMKL_ACCESS_TOKEN = "simkl_access_token"
        private const val KEY_SIMKL_REFRESH_TOKEN = "simkl_refresh_token"
        private const val KEY_SIMKL_EXPIRES_AT_MS = "simkl_expires_at_ms"
        private const val KEY_SIMKL_AUTH_IS_V2 = "simkl_auth_is_v2"
        private const val KEY_SIMKL_USERNAME = "simkl_username"
        private const val KEY_SIMKL_LAST_SYNCED_MS = "simkl_last_synced_ms"
    }
}
