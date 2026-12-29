package com.aritraflix.app.data.repository

import android.content.Context
import com.aritraflix.app.engine.netmirror.NetMirrorProviderType
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

data class NetMirrorSettings(
    val masterEnabled: Boolean = true,
    val enabledProviders: Set<NetMirrorProviderType> = NetMirrorProviderType.entries.toSet()
) {
    fun activeProviders(): List<NetMirrorProviderType> =
        if (!masterEnabled) emptyList() else NetMirrorProviderType.entries.filter { it in enabledProviders }
}

/**
 * Lightweight, synchronous persistence for built-in NetMirror master and per-provider toggles.
 */
@Singleton
class NetMirrorPreferences @Inject constructor(
    @ApplicationContext context: Context
) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _state = MutableStateFlow(readSnapshot())
    val state: StateFlow<NetMirrorSettings> = _state.asStateFlow()

    fun getEnabledProvidersNow(): List<NetMirrorProviderType> = _state.value.activeProviders()

    fun setMasterEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_MASTER, enabled).apply()
        _state.value = readSnapshot()
    }

    fun setProviderEnabled(provider: NetMirrorProviderType, enabled: Boolean) {
        prefs.edit().putBoolean(providerKey(provider), enabled).apply()
        _state.value = readSnapshot()
    }

    fun setAllProvidersEnabled(enabled: Boolean) {
        val editor = prefs.edit().putBoolean(KEY_MASTER, enabled)
        NetMirrorProviderType.entries.forEach { editor.putBoolean(providerKey(it), enabled) }
        editor.apply()
        _state.value = readSnapshot()
    }

    private fun readSnapshot(): NetMirrorSettings {
        val master = prefs.getBoolean(KEY_MASTER, true)
        val enabled = NetMirrorProviderType.entries
            .filter { prefs.getBoolean(providerKey(it), true) }
            .toSet()
        return NetMirrorSettings(masterEnabled = master, enabledProviders = enabled)
    }

    private fun providerKey(provider: NetMirrorProviderType): String = "provider_${provider.id}"

    companion object {
        private const val PREFS_NAME = "aritraflix_netmirror_prefs"
        private const val KEY_MASTER = "master_enabled"
    }
}
