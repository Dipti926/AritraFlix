package com.aritraflix.app.data.remote

/**
 * Pure-Kotlin helper detecting whether a TMDB credential is a v3 API Key (`?api_key=...`)
 * or a v4 Read Access Token (`Authorization: Bearer ...`), and classifying verification responses.
 */
enum class TmdbKeyType(val displayLabel: String) {
    NONE("None"),
    V3_API_KEY("v3 API Key"),
    V4_BEARER_TOKEN("v4 Bearer Token")
}

sealed class TmdbVerificationResult {
    data class Valid(val keyType: TmdbKeyType) : TmdbVerificationResult()
    data class Invalid(
        val message: String = "Invalid TMDB key or token. Check your API settings."
    ) : TmdbVerificationResult()
    data class NetworkError(
        val message: String = "Could not reach TMDB. Check your connection."
    ) : TmdbVerificationResult()
}

object TmdbAuthHelper {
    private val successFalseRegex = Regex(""""success"\s*:\s*false""", RegexOption.IGNORE_CASE)

    fun normalizeCredential(raw: String?): String {
        var clean = raw?.trim().orEmpty()
        if (clean.startsWith("Bearer ", ignoreCase = true)) {
            clean = clean.substring(7).trim()
        }
        return clean
    }

    fun detectKeyType(raw: String?): TmdbKeyType {
        val clean = normalizeCredential(raw)
        if (clean.isBlank()) return TmdbKeyType.NONE
        return if (clean.contains('.') || clean.startsWith("eyJ") || clean.length > 40) {
            TmdbKeyType.V4_BEARER_TOKEN
        } else {
            TmdbKeyType.V3_API_KEY
        }
    }

    fun queryApiKey(raw: String?): String? {
        val clean = normalizeCredential(raw)
        return if (detectKeyType(clean) == TmdbKeyType.V3_API_KEY) clean else null
    }

    fun bearerHeader(raw: String?): String? {
        val clean = normalizeCredential(raw)
        return if (detectKeyType(clean) == TmdbKeyType.V4_BEARER_TOKEN) "Bearer $clean" else null
    }

    fun classifyVerificationResponse(
        httpCode: Int,
        responseBody: String?,
        keyType: TmdbKeyType
    ): TmdbVerificationResult = when {
        httpCode in 200..299 -> {
            val body = responseBody.orEmpty()
            if (successFalseRegex.containsMatchIn(body)) {
                TmdbVerificationResult.Invalid()
            } else {
                TmdbVerificationResult.Valid(keyType)
            }
        }
        httpCode == 401 || httpCode == 403 -> TmdbVerificationResult.Invalid()
        else -> TmdbVerificationResult.NetworkError(
            "Could not reach TMDB (HTTP $httpCode). Check your connection."
        )
    }
}
