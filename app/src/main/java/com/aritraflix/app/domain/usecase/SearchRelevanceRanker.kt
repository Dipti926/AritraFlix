package com.aritraflix.app.domain.usecase

import com.aritraflix.app.core.PosterUrlResolver
import com.aritraflix.app.domain.model.CatalogItem

/**
 * Pure-Kotlin strict relevance ranker and deduplicator for AritraFlix search results.
 * Filters out unrelated catalog/trending items, prioritizes exact and prefix matches,
 * and merges duplicate entries (e.g., TMDB `tmdb:603` + Cinemeta `tt0133093`) preferring
 * IMDb IDs for stream add-on compatibility while keeping the richest artwork and metadata.
 */
object SearchRelevanceRanker {
    private val nonAlnumRegex = Regex("""[^a-z0-9]+""")

    fun normalizeForSearch(raw: String): String =
        raw.lowercase()
            .replace(nonAlnumRegex, " ")
            .trim()

    fun relevanceScore(query: String, item: CatalogItem): Int {
        val q = normalizeForSearch(query)
        val t = normalizeForSearch(item.title)
        if (q.isEmpty() || t.isEmpty()) return -1

        val qTokens = q.split(' ').filter { it.isNotBlank() }
        val tTokens = t.split(' ').filter { it.isNotBlank() }
        if (qTokens.isEmpty() || tTokens.isEmpty()) return -1

        val base = when {
            t == q -> 10_000
            t.startsWith(q) -> 8_000 - (t.length - q.length).coerceAtMost(500)
            tTokens.any { it.startsWith(q) } -> 6_000
            t.contains(q) -> 4_500
            qTokens.all { qt -> tTokens.any { tt -> tt == qt || (qt.length >= 3 && tt.startsWith(qt)) } } -> 3_500
            qTokens.size >= 2 -> {
                val matched = qTokens.count { qt ->
                    tTokens.any { tt -> tt == qt || (qt.length >= 3 && tt.startsWith(qt)) }
                }
                val ratio = matched.toFloat() / qTokens.size.toFloat()
                if (ratio >= 0.6f) 1_500 + matched * 200 else return -1
            }
            else -> return -1
        }

        val ratingBonus = ((item.rating ?: 0.0).coerceIn(0.0, 10.0) * 20.0).toInt()
        val posterBonus = if (!item.posterUrl.isNullOrBlank()) 50 else 0
        val imdbBonus = if (PosterUrlResolver.extractImdbId(item.id) != null) 30 else 0
        return base + ratingBonus + posterBonus + imdbBonus
    }

    fun rankAndDeduplicate(query: String, items: List<CatalogItem>): List<CatalogItem> {
        val q = normalizeForSearch(query)
        if (q.length < 2) return emptyList()

        val scored = items.mapNotNull { item ->
            val score = relevanceScore(q, item)
            if (score >= 0) item to score else null
        }.sortedWith(
            compareByDescending<Pair<CatalogItem, Int>> { it.second }
                .thenByDescending { it.first.rating ?: 0.0 }
                .thenByDescending { it.first.year ?: 0 }
        )

        val result = ArrayList<CatalogItem>()
        val indexByImdb = HashMap<String, Int>()
        val indexByTmdb = HashMap<String, Int>()
        val indexByTitleYear = HashMap<String, Int>()

        for ((candidate, _) in scored) {
            val imdbKey = PosterUrlResolver.extractImdbId(candidate.id)?.let { "${candidate.type.apiValue}:$it" }
            val tmdbKey = PosterUrlResolver.extractTmdbId(candidate.id)?.let { "${candidate.type.apiValue}:tmdb:$it" }
            val normTitle = normalizeForSearch(candidate.title)
            val yearBucket = candidate.year?.let { it / 2 }
            val titleKey = if (yearBucket != null) {
                "${candidate.type.apiValue}:$normTitle:$yearBucket"
            } else {
                "${candidate.type.apiValue}:$normTitle:any"
            }
            val titleAnyKey = "${candidate.type.apiValue}:$normTitle:any"

            val existingIdx = (imdbKey?.let { indexByImdb[it] })
                ?: (tmdbKey?.let { indexByTmdb[it] })
                ?: indexByTitleYear[titleKey]
                ?: (if (yearBucket == null) indexByTitleYear[titleAnyKey] else null)

            if (existingIdx != null) {
                val merged = mergeDuplicate(result[existingIdx], candidate)
                result[existingIdx] = merged
                imdbKey?.let { indexByImdb[it] = existingIdx }
                tmdbKey?.let { indexByTmdb[it] = existingIdx }
                indexByTitleYear[titleKey] = existingIdx
                indexByTitleYear.putIfAbsent(titleAnyKey, existingIdx)
            } else {
                val idx = result.size
                result.add(candidate)
                imdbKey?.let { indexByImdb[it] = idx }
                tmdbKey?.let { indexByTmdb[it] = idx }
                indexByTitleYear[titleKey] = idx
                indexByTitleYear.putIfAbsent(titleAnyKey, idx)
            }
        }

        return result
    }

    private fun mergeDuplicate(primary: CatalogItem, secondary: CatalogItem): CatalogItem {
        val preferPrimaryId = PosterUrlResolver.extractImdbId(primary.id) != null ||
            PosterUrlResolver.extractImdbId(secondary.id) == null
        val chosenId = if (preferPrimaryId) primary.id else secondary.id
        val chosenAddonUrl = primary.addonUrl.ifBlank { secondary.addonUrl }
        return primary.copy(
            id = chosenId,
            posterUrl = PosterUrlResolver.normalizeUrl(primary.posterUrl)
                ?: PosterUrlResolver.normalizeUrl(secondary.posterUrl),
            backdropUrl = PosterUrlResolver.normalizeBackdropUrl(primary.backdropUrl)
                ?: PosterUrlResolver.normalizeBackdropUrl(secondary.backdropUrl),
            logoUrl = PosterUrlResolver.normalizeUrl(primary.logoUrl)
                ?: PosterUrlResolver.normalizeUrl(secondary.logoUrl),
            description = primary.description.ifBlank { secondary.description },
            year = primary.year ?: secondary.year,
            rating = primary.rating?.takeIf { it > 0.0 } ?: secondary.rating,
            genres = primary.genres.ifEmpty { secondary.genres },
            addonUrl = chosenAddonUrl
        )
    }
}
