package com.aritraflix.app.data.remote

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

sealed class PollDecision {
    data object Pending : PollDecision()
    data object SlowDown : PollDecision()
    data class Error(val message: String) : PollDecision()
}

/**
 * Pure Kotlin parser for Trakt and Simkl (AUTH V2 + V1) HTTP error responses and polling states.
 * Produces concise, actionable messages instead of opaque Retrofit "HTTP 4xx" strings.
 */
object TrackingErrorParser {

    private val lenientJson = Json { ignoreUnknownKeys = true; isLenient = true }

    fun extractErrorCode(errorBody: String?): String? {
        val raw = errorBody?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return runCatching {
            lenientJson.parseToJsonElement(raw).jsonObject["error"]?.jsonPrimitive?.content
        }.getOrNull()?.lowercase()?.takeIf { it.isNotBlank() }
    }

    fun isSimklV1OnlyClientError(httpCode: Int, errorBody: String?): Boolean {
        val code = extractErrorCode(errorBody)
        return (httpCode == 401 && code == "invalid_client") ||
            (errorBody?.contains("not enabled for OAuth 2.0", ignoreCase = true) == true)
    }

    fun parseTraktStartError(httpCode: Int, errorBody: String?): String {
        val detail = extractMessage(errorBody)
        return when (httpCode) {
            401, 403 -> "Invalid Trakt Client ID or unauthorized app (HTTP $httpCode). Verify your Trakt API app credentials."
            429 -> "Trakt rate limit reached (HTTP 429). Wait a moment and try again."
            in 500..599 -> "Trakt servers are temporarily unavailable (HTTP $httpCode)."
            else -> detail?.let { "Trakt error (HTTP $httpCode): $it" }
                ?: "Trakt rejected the login request (HTTP $httpCode)."
        }
    }

    fun parseTraktPollStatus(httpCode: Int, errorBody: String?): PollDecision = when (httpCode) {
        400 -> {
            val code = extractErrorCode(errorBody)
            if (code == null || code == "authorization_pending") PollDecision.Pending
            else PollDecision.Error(extractMessage(errorBody) ?: "Trakt authorization error ($code).")
        }
        429 -> PollDecision.SlowDown
        401, 403 -> PollDecision.Error("Invalid Trakt Client ID or Secret (HTTP $httpCode). Check your Trakt API app.")
        404 -> PollDecision.Error("Trakt login code was not found. Please start a new login.")
        409 -> PollDecision.Error("This Trakt code was already used. Please start a new login.")
        410 -> PollDecision.Error("Trakt login code expired. Please try again.")
        418 -> PollDecision.Error("Authorization was denied on Trakt.")
        in 500..599 -> PollDecision.Pending
        else -> {
            val detail = extractMessage(errorBody)
            PollDecision.Error(
                detail?.let { "Trakt auth failed (HTTP $httpCode): $it" }
                    ?: "Trakt auth error (HTTP $httpCode)."
            )
        }
    }

    fun parseSimklStartError(httpCode: Int, errorBody: String?): String {
        val detail = extractMessage(errorBody)
        return when (httpCode) {
            412 -> "Invalid Simkl Client ID (HTTP 412). Double-check your Client ID in Simkl Developer Settings."
            401, 403 -> "Simkl rejected your Client ID (HTTP $httpCode). Make sure you chose 'TV, devices & command line' app type."
            429 -> "Simkl rate limit reached (HTTP 429). Please wait and retry."
            in 500..599 -> "Simkl servers are temporarily unavailable (HTTP $httpCode)."
            else -> detail?.let { "Simkl error (HTTP $httpCode): $it" }
                ?: "Simkl rejected the login request (HTTP $httpCode)."
        }
    }

    /** Parses RFC 8628 responses from Simkl AUTH V2 `POST /oauth2/token`. */
    fun parseSimklOAuth2PollStatus(httpCode: Int, errorBody: String?): PollDecision {
        val errCode = extractErrorCode(errorBody)
        return when {
            errCode == "authorization_pending" -> PollDecision.Pending
            errCode == "slow_down" || httpCode == 429 -> PollDecision.SlowDown
            errCode == "expired_token" -> PollDecision.Error("Simkl login code expired. Please start again.")
            errCode == "access_denied" -> PollDecision.Error("Authorization was denied on Simkl.")
            errCode == "invalid_client" || httpCode == 401 -> PollDecision.Error("Invalid Simkl Client ID (HTTP $httpCode).")
            httpCode in 500..599 -> PollDecision.Pending
            errCode != null -> {
                val detail = extractMessage(errorBody)
                PollDecision.Error(detail?.let { "Simkl: $it" } ?: "Simkl auth error ($errCode).")
            }
            httpCode == 400 -> PollDecision.Pending
            else -> {
                val detail = extractMessage(errorBody)
                PollDecision.Error(
                    detail?.let { "Simkl auth error (HTTP $httpCode): $it" }
                        ?: "Simkl auth error (HTTP $httpCode)."
                )
            }
        }
    }

    /** Parses legacy Simkl AUTH V1 `GET /oauth/pin/{code}` polling responses. */
    fun parseSimklPollStatus(httpCode: Int, resultField: String?, messageField: String?, errorBody: String?): PollDecision {
        if (httpCode in 200..299) {
            val msg = (messageField ?: "").lowercase()
            val res = (resultField ?: "").lowercase()
            if (res == "ko" && (msg.contains("pending") || msg.contains("authorization") || msg.isBlank())) {
                return PollDecision.Pending
            }
            if (res == "ko" && msg.isNotBlank()) {
                return PollDecision.Error("Simkl: $messageField")
            }
            return PollDecision.Pending
        }
        return when (httpCode) {
            400, 404 -> PollDecision.Pending
            429 -> PollDecision.SlowDown
            412 -> PollDecision.Error("Invalid Simkl Client ID (HTTP 412).")
            401, 403 -> PollDecision.Error("Simkl denied authorization (HTTP $httpCode).")
            in 500..599 -> PollDecision.Pending
            else -> {
                val detail = extractMessage(errorBody)
                PollDecision.Error(
                    detail?.let { "Simkl auth error (HTTP $httpCode): $it" }
                        ?: "Simkl auth error (HTTP $httpCode)."
                )
            }
        }
    }

    fun parseSyncError(providerName: String, httpCode: Int, errorBody: String?): String {
        val detail = extractMessage(errorBody)
        return when (httpCode) {
            401, 403 -> "$providerName session expired or invalid (HTTP $httpCode). Please reconnect."
            412 -> "$providerName Client ID is invalid (HTTP 412)."
            429 -> "$providerName rate limit reached. Try syncing again shortly."
            in 500..599 -> "$providerName is temporarily unavailable (HTTP $httpCode)."
            else -> detail?.let { "$providerName sync failed (HTTP $httpCode): $it" }
                ?: "$providerName sync failed (HTTP $httpCode)."
        }
    }

    private fun extractMessage(errorBody: String?): String? {
        val raw = errorBody?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return runCatching {
            val obj = lenientJson.parseToJsonElement(raw).jsonObject
            obj["error_description"]?.jsonPrimitive?.content
                ?: obj["message"]?.jsonPrimitive?.content
                ?: obj["error"]?.jsonPrimitive?.content
        }.getOrNull()?.takeIf { it.isNotBlank() }
            ?: raw.takeIf { !it.startsWith("<") }?.take(140)
    }
}
