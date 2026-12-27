package com.aritraflix.app.data.remote

import android.app.Activity
import android.content.Context
import android.content.Intent
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.aritraflix.app.core.Constants
import com.aritraflix.app.data.local.SecureCredentialStore
import com.google.android.gms.auth.GoogleAuthException
import com.google.android.gms.auth.GoogleAuthUtil
import com.google.android.gms.auth.UserRecoverableAuthException
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInAccount
import com.google.android.gms.auth.api.signin.GoogleSignInClient
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.auth.api.signin.GoogleSignInStatusCodes
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.Scope
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.security.MessageDigest
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

data class GoogleSignInResult(
    val email: String,
    val displayName: String,
    val photoUrl: String?,
    val idToken: String? = null
)

sealed class DriveTokenResult {
    data class Success(val accessToken: String) : DriveTokenResult()
    data class ConsentRequired(val intent: Intent) : DriveTokenResult()
    data class Error(val message: String, val cause: Throwable? = null) : DriveTokenResult()
}

/**
 * Multi-tier normal Google Sign-In flow modeled directly after Euthopiar:
 *  1. Android Credential Manager explicit Google bottom sheet ([GetSignInWithGoogleOption]) when Web Client ID is set.
 *  2. Credential Manager One-Tap ([GetGoogleIdOption]) fallback if Tier 1 fails non-cancelled.
 *  3. Legacy Google Play Services [GoogleSignInClient] intent requesting email, profile, and Drive AppData scope
 *     (works cleanly on Samsung One UI / Android 14+ and unlocks private Drive AppData cloud sync).
 */
@Suppress("DEPRECATION")
@Singleton
class GoogleAuthManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val credentials: SecureCredentialStore
) {
    fun buildLegacySignInClient(): GoogleSignInClient {
        val webClientId = credentials.googleWebClientId.trim()
        val builder = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestEmail()
            .requestProfile()
            .requestScopes(Scope(Constants.GOOGLE_DRIVE_APPDATA_SCOPE))
        if (webClientId.isNotBlank()) {
            builder.requestIdToken(webClientId)
        }
        return GoogleSignIn.getClient(context, builder.build())
    }

    fun getLegacySignInIntent(): Intent = buildLegacySignInClient().signInIntent

    fun getLastSignedInAccount(): GoogleSignInAccount? = runCatching {
        GoogleSignIn.getLastSignedInAccount(context)
    }.getOrNull()

    fun isPlayServicesAvailable(): Boolean = runCatching {
        GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(context) == ConnectionResult.SUCCESS
    }.getOrDefault(false)

    /**
     * Attempts Euthopiar's Tier 1 & Tier 2 Credential Manager sign-in when a Web Client ID is configured.
     * Returns `null` if the caller should fall through to Tier 3 ([getLegacySignInIntent]).
     */
    suspend fun tryCredentialManagerSignIn(activity: Activity): Result<GoogleSignInResult?> {
        val webClientId = credentials.googleWebClientId.trim()
        if (webClientId.isBlank()) {
            // Fall through directly to Play Services GoogleSignIn intent (with Drive AppData scope)
            return Result.success(null)
        }

        val credentialManager = CredentialManager.create(activity)
        val hashedNonce = sha256Hex(UUID.randomUUID().toString())

        val options = listOf(
            GetSignInWithGoogleOption.Builder(webClientId)
                .setNonce(hashedNonce)
                .build(),
            GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(false)
                .setServerClientId(webClientId)
                .setNonce(hashedNonce)
                .build()
        )

        var lastError: Throwable? = null
        for (option in options) {
            try {
                val request = GetCredentialRequest.Builder()
                    .addCredentialOption(option)
                    .build()
                val response = withContext(Dispatchers.Main) {
                    credentialManager.getCredential(activity, request)
                }
                val credential = response.credential
                if (credential is CustomCredential &&
                    credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
                ) {
                    val tokenCred = GoogleIdTokenCredential.createFrom(credential.data)
                    val email = tokenCred.id
                    val name = tokenCred.displayName?.takeIf { it.isNotBlank() } ?: email.substringBefore('@')
                    val photo = tokenCred.profilePictureUri?.toString()
                    persistSession(email, name, photo)
                    return Result.success(GoogleSignInResult(email, name, photo, tokenCred.idToken))
                }
            } catch (_: GetCredentialCancellationException) {
                return Result.failure(IllegalStateException("Google Sign-In cancelled."))
            } catch (e: NoCredentialException) {
                lastError = e
            } catch (e: GetCredentialException) {
                lastError = e
            } catch (t: Throwable) {
                lastError = t
            }
        }
        // Let caller try Tier 3 Play Services fallback before surfacing lastError
        return if (isPlayServicesAvailable()) Result.success(null) else Result.failure(lastError ?: IllegalStateException("Google Sign-In unavailable on this device."))
    }

    /** Parses the ActivityResult intent from Tier 3 legacy GoogleSignInClient. */
    fun handleLegacySignInResult(data: Intent?): Result<GoogleSignInResult> = runCatching {
        val task = GoogleSignIn.getSignedInAccountFromIntent(data)
        val account = task.getResult(ApiException::class.java)
        val email = account.email?.takeIf { it.isNotBlank() }
            ?: error("Google did not return an email address.")
        val displayName = account.displayName?.takeIf { it.isNotBlank() }
            ?: email.substringBefore('@')
        val photoUrl = account.photoUrl?.toString()
        persistSession(email, displayName, photoUrl)
        GoogleSignInResult(email, displayName, photoUrl, account.idToken)
    }.recoverCatching { err ->
        val apiEx = err as? ApiException
        val msg = when (apiEx?.statusCode) {
            GoogleSignInStatusCodes.SIGN_IN_CANCELLED -> "Google Sign-In cancelled."
            GoogleSignInStatusCodes.SIGN_IN_CURRENTLY_IN_PROGRESS -> "Google Sign-In is already in progress."
            GoogleSignInStatusCodes.NETWORK_ERROR -> "Network error during Google Sign-In. Check your internet connection."
            10 /* DEVELOPER_ERROR */ ->
                "Google Cloud OAuth is not configured for this build's SHA-1 yet. Open 'Cloud Setup Guide' below to add package com.aritraflix.app and SHA-1 ${Constants.APP_CERT_SHA1}."
            else -> err.message ?: "Google Sign-In failed."
        }
        throw IllegalStateException(msg, err)
    }

    /**
     * Fetches a real OAuth2 access token for Google Drive AppData sync on IO dispatcher.
     * When Play Services requires remote consent (e.g. `NeedRemoteConsent`), returns
     * [DriveTokenResult.ConsentRequired] carrying the recoverable [Intent] to launch.
     */
    suspend fun getDriveAccessToken(): DriveTokenResult = withContext(Dispatchers.IO) {
        val account = getLastSignedInAccount()?.account
            ?: credentials.googleEmail?.let { android.accounts.Account(it, "com.google") }
            ?: return@withContext DriveTokenResult.Error("Sign in with Google to sync with the cloud.")

        try {
            val token = GoogleAuthUtil.getToken(
                context,
                account,
                "oauth2:${Constants.GOOGLE_DRIVE_APPDATA_SCOPE}"
            )
            DriveTokenResult.Success(token)
        } catch (e: UserRecoverableAuthException) {
            val consentIntent = e.intent
            if (consentIntent != null) {
                DriveTokenResult.ConsentRequired(consentIntent)
            } else {
                DriveTokenResult.Error(
                    "Google Drive permission requires consent (${e.message ?: "no consent screen returned"}). Please sign out and sign in again.",
                    e
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: GoogleAuthException) {
            DriveTokenResult.Error(e.message ?: "Google Drive authorization failed.", e)
        } catch (e: IOException) {
            DriveTokenResult.Error(
                "Network error while authorizing Google Drive sync. Check your internet connection.",
                e
            )
        } catch (t: Throwable) {
            DriveTokenResult.Error(t.message ?: "Google Drive authorization failed.", t)
        }
    }

    /** Invalidates a cached OAuth2 access token so the next fetch requests a fresh token from Play Services. */
    suspend fun clearDriveToken(token: String) = withContext(Dispatchers.IO) {
        runCatching { GoogleAuthUtil.clearToken(context, token) }
    }

    suspend fun signOut() = withContext(Dispatchers.IO) {
        runCatching { buildLegacySignInClient().signOut() }
        credentials.clearGoogleAccount()
    }

    private fun persistSession(email: String, displayName: String, photoUrl: String?) {
        credentials.googleEmail = email
        credentials.googleDisplayName = displayName
        credentials.googlePhotoUrl = photoUrl
    }

    private fun sha256Hex(raw: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(raw.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
}
