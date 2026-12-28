package com.aritraflix.app.core

/**
 * Pure-Kotlin helper that normalizes artwork URLs (relative TMDB paths, protocol-relative URLs,
 * and cleartext HTTP URLs) and constructs an ordered fallback chain ending with Metahub/Cinemeta
 * whenever an IMDb ID is available.
 *
 * Avoids Android framework classes (`android.net.Uri`) so JVM unit tests run reliably.
 */
object PosterUrlResolver {
    private val imdbIdRegex = Regex("""^tt\d{5,12}$""", RegexOption.IGNORE_CASE)
    private val tmdbIdPrefixRegex = Regex("""^tmdb[:\-](\d+)(?::.*)?$""", RegexOption.IGNORE_CASE)

    fun normalizeUrl(
        rawUrl: String?,
        relativeBase: String = Constants.TMDB_IMAGE_BASE_W500
    ): String? {
        val trimmed = rawUrl?.trim()?.takeIf { it.isNotBlank() } ?: return null
        if (trimmed.equals("null", ignoreCase = true) || trimmed.equals("n/a", ignoreCase = true)) {
            return null
        }
        return when {
            trimmed.startsWith("//") -> "https:$trimmed"
            trimmed.startsWith("/") -> "$relativeBase$trimmed"
            trimmed.startsWith("http://", ignoreCase = true) -> {
                val lower = trimmed.lowercase()
                if (lower.startsWith("http://127.0.0.1") || lower.startsWith("http://localhost")) {
                    trimmed
                } else {
                    "https://" + trimmed.substring(7)
                }
            }
            trimmed.startsWith("https://", ignoreCase = true) -> trimmed
            else -> null
        }
    }

    fun normalizeBackdropUrl(rawUrl: String?): String? =
        normalizeUrl(rawUrl, relativeBase = Constants.TMDB_IMAGE_BASE_W780)

    fun extractImdbId(rawId: String?): String? {
        val prefix = rawId?.trim()?.substringBefore(':')?.trim().orEmpty()
        return if (imdbIdRegex.matches(prefix)) prefix.lowercase() else null
    }

    fun extractTmdbId(rawId: String?): Int? {
        val clean = rawId?.trim()?.substringBefore(':')?.let { prefix ->
            if (prefix.equals("tmdb", ignoreCase = true)) rawId.trim() else prefix
        }.orEmpty()
        val match = tmdbIdPrefixRegex.find(clean) ?: return null
        return match.groupValues[1].toIntOrNull()?.takeIf { it > 0 }
    }

    fun metahubPosterUrl(imdbId: String?): String? {
        val clean = extractImdbId(imdbId) ?: return null
        return "${Constants.METAHUB_POSTER_BASE}/$clean/img"
    }

    fun resolveCandidates(
        rawUrl: String?,
        imdbId: String? = null,
        @Suppress("UNUSED_PARAMETER") tmdbId: Int? = null,
        backdropUrl: String? = null,
        tmdbPosterPath: String? = null,
        mediaId: String? = null
    ): List<String> {
        val out = LinkedHashSet<String>()
        normalizeUrl(rawUrl)?.let { out.add(it) }
        normalizeUrl(tmdbPosterPath)?.let { out.add(it) }
        normalizeBackdropUrl(backdropUrl)?.let { out.add(it) }
        val resolvedImdb = extractImdbId(imdbId) ?: extractImdbId(mediaId)
        metahubPosterUrl(resolvedImdb)?.let { out.add(it) }
        return out.toList()
    }

    fun resolve(
        rawUrl: String?,
        imdbId: String? = null,
        tmdbId: Int? = null,
        backdropUrl: String? = null,
        tmdbPosterPath: String? = null,
        mediaId: String? = null
    ): String? = resolveCandidates(
        rawUrl = rawUrl,
        imdbId = imdbId,
        tmdbId = tmdbId,
        backdropUrl = backdropUrl,
        tmdbPosterPath = tmdbPosterPath,
        mediaId = mediaId
    ).firstOrNull()
}
