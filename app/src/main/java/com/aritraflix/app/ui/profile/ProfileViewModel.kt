package com.aritraflix.app.ui.profile

import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aritraflix.app.data.local.PreferencesStore
import com.aritraflix.app.data.local.SecureCredentialStore
import com.aritraflix.app.data.profile.PresetAvatar
import com.aritraflix.app.data.profile.ProfileAvatarRepository
import com.aritraflix.app.data.remote.GoogleAuthManager
import com.aritraflix.app.data.repository.CloudSyncRepository
import com.aritraflix.app.data.repository.CloudSyncResult
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ProfileUiState(
    val displayName: String = "Guest",
    val avatarId: String = ProfileAvatarRepository.DEFAULT_AVATAR_ID,
    val googleEmail: String? = null,
    val googleDisplayName: String? = null,
    val googlePhotoUrl: String? = null,
    val googleWebClientId: String = "",
    val lastCloudSyncMs: Long? = null,
    val syncAddons: Boolean = true,
    val syncPlaylists: Boolean = true,
    val syncHistory: Boolean = true,
    val recentCustomAvatars: List<String> = emptyList(),
    val isSigningIn: Boolean = false,
    val isSyncing: Boolean = false,
    val statusMessage: String? = null,
    val isErrorStatus: Boolean = false
) {
    val isGoogleSignedIn: Boolean get() = !googleEmail.isNullOrBlank()
}

@HiltViewModel
class ProfileViewModel @Inject constructor(
    private val preferencesStore: PreferencesStore,
    private val credentials: SecureCredentialStore,
    private val avatarRepository: ProfileAvatarRepository,
    private val googleAuthManager: GoogleAuthManager,
    private val cloudSyncRepository: CloudSyncRepository
) : ViewModel() {

    val presetAvatars: List<PresetAvatar> = avatarRepository.presets

    private val isSigningInFlow = MutableStateFlow(false)
    private val isSyncingFlow = MutableStateFlow(false)
    private val statusMessageFlow = MutableStateFlow<String?>(null)
    private val isErrorFlow = MutableStateFlow(false)

    private val _launchLegacySignInIntent = MutableStateFlow<Intent?>(null)
    val launchLegacySignInIntent: StateFlow<Intent?> = _launchLegacySignInIntent.asStateFlow()

    private val _launchDriveConsentIntent = MutableStateFlow<Intent?>(null)
    val launchDriveConsentIntent: StateFlow<Intent?> = _launchDriveConsentIntent.asStateFlow()

    val uiState: StateFlow<ProfileUiState> = combine(
        preferencesStore.profileFlow,
        credentials.authChangeTick,
        avatarRepository.recentCustomAvatars,
        isSigningInFlow,
        isSyncingFlow,
        statusMessageFlow,
        isErrorFlow
    ) { arr ->
        @Suppress("UNCHECKED_CAST")
        val profile = arr[0] as Triple<String, String, Long>
        @Suppress("UNCHECKED_CAST")
        val recents = arr[2] as List<String>
        ProfileUiState(
            displayName = profile.first,
            avatarId = profile.second,
            googleEmail = credentials.googleEmail,
            googleDisplayName = credentials.googleDisplayName,
            googlePhotoUrl = credentials.googlePhotoUrl,
            googleWebClientId = credentials.googleWebClientId,
            lastCloudSyncMs = credentials.googleLastCloudSyncMs,
            syncAddons = credentials.cloudSyncAddons,
            syncPlaylists = credentials.cloudSyncPlaylists,
            syncHistory = credentials.cloudSyncHistory,
            recentCustomAvatars = recents,
            isSigningIn = arr[3] as Boolean,
            isSyncing = arr[4] as Boolean,
            statusMessage = arr[5] as String?,
            isErrorStatus = arr[6] as Boolean
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ProfileUiState())

    fun saveDisplayName(rawName: String) {
        val trimmed = rawName.trim()
        if (trimmed.isBlank()) {
            showStatus("Display name cannot be empty.", error = true)
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            preferencesStore.setProfile(trimmed, uiState.value.avatarId)
            showStatus("Profile name saved.", error = false)
        }
    }

    fun selectAvatar(avatarId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            preferencesStore.setProfile(uiState.value.displayName, avatarId)
            showStatus("Avatar updated.", error = false)
        }
    }

    fun importGalleryAvatar(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            avatarRepository.saveCustomAvatarFromUri(uri)
                .onSuccess { customId ->
                    preferencesStore.setProfile(uiState.value.displayName, customId)
                    showStatus("Custom gallery avatar saved!", error = false)
                }
                .onFailure { err ->
                    showStatus(err.message ?: "Could not load selected image.", error = true)
                }
        }
    }

    fun saveGoogleWebClientId(clientId: String) {
        credentials.googleWebClientId = clientId.trim()
        showStatus(
            if (clientId.isBlank()) "Cleared custom Google Web Client ID."
            else "Saved Google Web Client ID.",
            error = false
        )
    }

    fun setSyncAddons(enabled: Boolean) {
        credentials.cloudSyncAddons = enabled
    }

    fun setSyncPlaylists(enabled: Boolean) {
        credentials.cloudSyncPlaylists = enabled
    }

    fun setSyncHistory(enabled: Boolean) {
        credentials.cloudSyncHistory = enabled
    }

    /** Starts Euthopiar's multi-tier Google Sign-In flow (Credential Manager -> Play Services fallback). */
    fun startGoogleSignIn(activity: Activity?) {
        if (isSigningInFlow.value) return
        if (activity == null) {
            showStatus("Could not launch Google Sign-In from this context.", error = true)
            return
        }
        isSigningInFlow.value = true
        clearStatus()
        viewModelScope.launch {
            val result = googleAuthManager.tryCredentialManagerSignIn(activity)
            result.onSuccess { signedIn ->
                if (signedIn != null) {
                    isSigningInFlow.value = false
                    onGoogleSignedInSuccess(signedIn.displayName, signedIn.email)
                } else {
                    // Fall through to Tier 3 Play Services GoogleSignIn intent (also grants Drive AppData scope)
                    _launchLegacySignInIntent.value = googleAuthManager.getLegacySignInIntent()
                }
            }.onFailure { err ->
                isSigningInFlow.value = false
                showStatus(err.message ?: "Google Sign-In cancelled.", error = true)
            }
        }
    }

    fun consumeLegacySignInIntent() {
        _launchLegacySignInIntent.value = null
    }

    fun onLegacySignInResult(data: Intent?) {
        viewModelScope.launch(Dispatchers.IO) {
            googleAuthManager.handleLegacySignInResult(data)
                .onSuccess { account ->
                    isSigningInFlow.value = false
                    onGoogleSignedInSuccess(account.displayName, account.email)
                }
                .onFailure { err ->
                    isSigningInFlow.value = false
                    showStatus(err.message ?: "Google Sign-In failed.", error = true)
                }
        }
    }

    private suspend fun onGoogleSignedInSuccess(googleName: String, email: String) {
        // Seed profile name if still default "Guest"
        if (uiState.value.displayName.equals("Guest", ignoreCase = true) && googleName.isNotBlank()) {
            preferencesStore.setProfile(googleName, uiState.value.avatarId)
        }
        showStatus("Signed in as $email. Syncing your cloud library…", error = false)
        syncCloudNowInternal()
    }

    fun consumeDriveConsentIntent() {
        _launchDriveConsentIntent.value = null
    }

    fun onDriveConsentResult(resultCode: Int) {
        if (resultCode == Activity.RESULT_OK) {
            showStatus("Google Drive authorized. Syncing your cloud library…", error = false)
            viewModelScope.launch(Dispatchers.IO) {
                // Retry sync once immediately after consent without looping the prompt
                syncCloudNowInternal(allowConsentPrompt = false)
            }
        } else {
            isSyncingFlow.value = false
            showStatus(
                "Google Drive permission cancelled. Tap Sync Now anytime to authorize.",
                error = true
            )
        }
    }

    fun onDriveConsentLaunchFailed(errorMessage: String?) {
        isSyncingFlow.value = false
        showStatus(
            errorMessage ?: "Could not open Google Drive consent prompt.",
            error = true
        )
    }

    fun syncCloudNow() {
        if (isSyncingFlow.value) return
        viewModelScope.launch(Dispatchers.IO) {
            syncCloudNowInternal(allowConsentPrompt = true)
        }
    }

    private suspend fun syncCloudNowInternal(allowConsentPrompt: Boolean = true) {
        isSyncingFlow.value = true
        val res = cloudSyncRepository.syncNow()
        isSyncingFlow.value = false
        when (res) {
            is CloudSyncResult.Success -> {
                showStatus(res.summary, error = false)
            }
            is CloudSyncResult.ConsentRequired -> {
                if (allowConsentPrompt) {
                    // Do NOT show a red NeedRemoteConsent error banner while launching consent
                    clearStatus()
                    _launchDriveConsentIntent.value = res.intent
                } else {
                    showStatus(
                        "Google Drive permission was not granted yet. Tap Sync Now to try again.",
                        error = true
                    )
                }
            }
            is CloudSyncResult.Failure -> {
                showStatus(res.message, error = true)
            }
        }
    }

    fun signOutGoogle() {
        viewModelScope.launch(Dispatchers.IO) {
            _launchDriveConsentIntent.value = null
            googleAuthManager.signOut()
            showStatus("Signed out of Google Cloud Sync.", error = false)
        }
    }

    fun clearStatus() {
        statusMessageFlow.value = null
        isErrorFlow.value = false
    }

    private fun showStatus(message: String, error: Boolean) {
        statusMessageFlow.value = message
        isErrorFlow.value = error
    }
}
