package com.aritraflix.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.aritraflix.app.core.PosterUrlResolver
import com.aritraflix.app.ui.theme.NetflixSurfaceElevated
import com.aritraflix.app.ui.theme.NetflixTextSecondary

/**
 * Resilient poster/artwork composable that normalizes URLs and automatically steps through
 * [PosterUrlResolver]'s fallback candidates (normalized poster -> TMDB poster -> backdrop ->
 * Metahub/Cinemeta by IMDb ID) on Coil load error before showing a clean placeholder.
 */
@Composable
fun AritraPosterImage(
    posterUrl: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    backdropUrl: String? = null,
    imdbId: String? = null,
    tmdbId: Int? = null,
    tmdbPosterPath: String? = null,
    mediaId: String? = null,
    contentScale: ContentScale = ContentScale.Crop,
    alignment: Alignment = Alignment.Center,
    placeholderIcon: ImageVector = Icons.Rounded.Movie,
    placeholderIconSize: Dp = 30.dp,
    placeholderText: String? = null,
    placeholderBackground: Color = NetflixSurfaceElevated,
    showPlaceholderOnEmpty: Boolean = true
) {
    val context = LocalContext.current
    val candidates = remember(posterUrl, backdropUrl, imdbId, tmdbId, tmdbPosterPath, mediaId) {
        PosterUrlResolver.resolveCandidates(
            rawUrl = posterUrl,
            imdbId = imdbId,
            tmdbId = tmdbId,
            backdropUrl = backdropUrl,
            tmdbPosterPath = tmdbPosterPath,
            mediaId = mediaId
        )
    }
    var candidateIndex by remember(candidates) { mutableIntStateOf(0) }
    var allFailed by remember(candidates) { mutableStateOf(candidates.isEmpty()) }

    val activeUrl = if (!allFailed && candidateIndex in candidates.indices) {
        candidates[candidateIndex]
    } else {
        null
    }

    if (activeUrl != null) {
        val request = remember(activeUrl) {
            ImageRequest.Builder(context)
                .data(activeUrl)
                .crossfade(true)
                .build()
        }
        AsyncImage(
            model = request,
            contentDescription = contentDescription,
            contentScale = contentScale,
            alignment = alignment,
            onError = {
                val next = candidateIndex + 1
                if (next < candidates.size) {
                    candidateIndex = next
                } else {
                    allFailed = true
                }
            },
            modifier = modifier
        )
    } else if (showPlaceholderOnEmpty) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = modifier.background(placeholderBackground)
        ) {
            if (!placeholderText.isNullOrBlank()) {
                Text(
                    text = placeholderText,
                    color = Color.White.copy(alpha = 0.72f),
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp
                )
            } else {
                Icon(
                    imageVector = placeholderIcon,
                    contentDescription = contentDescription,
                    tint = NetflixTextSecondary,
                    modifier = Modifier.size(placeholderIconSize)
                )
            }
        }
    } else {
        Box(modifier = modifier.fillMaxSize())
    }
}
