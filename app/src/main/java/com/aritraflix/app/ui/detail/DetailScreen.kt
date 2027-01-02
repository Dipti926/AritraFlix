package com.aritraflix.app.ui.detail

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Theaters
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aritraflix.app.core.FormatUtils
import com.aritraflix.app.domain.model.CatalogItem
import com.aritraflix.app.domain.model.MediaType
import com.aritraflix.app.domain.model.PlaybackRequest
import com.aritraflix.app.ui.components.AritraAlertDialog
import com.aritraflix.app.ui.components.AritraPosterImage
import com.aritraflix.app.ui.components.PosterCard
import com.aritraflix.app.ui.components.StreamSelectionBottomSheet
import com.aritraflix.app.ui.components.aritraOutlinedTextFieldColors
import com.aritraflix.app.ui.theme.NetflixDesignSystem
import com.aritraflix.app.ui.theme.rememberAritraHaptics
import com.aritraflix.app.ui.theme.rememberNetflixShimmerBrush

private enum class DetailTab(val label: String) {
    EPISODES("Episodes"),
    MORE_LIKE_THIS("More Like This"),
    TRAILERS("Trailers & More")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DetailScreen(
    mediaType: MediaType,
    mediaId: String,
    preferredAddonUrl: String?,
    onBack: () -> Unit,
    onPlay: (PlaybackRequest) -> Unit,
    onOpenItem: ((CatalogItem) -> Unit)? = null,
    viewModel: DetailViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val haptics = rememberAritraHaptics()
    var synopsisExpanded by remember { mutableStateOf(false) }
    var showSeasonMenu by remember { mutableStateOf(false) }
    var preferredTab by remember(mediaType, mediaId) {
        mutableStateOf(if (mediaType == MediaType.SERIES) DetailTab.EPISODES else DetailTab.MORE_LIKE_THIS)
    }

    LaunchedEffect(mediaType, mediaId) {
        viewModel.load(mediaType, mediaId, preferredAddonUrl)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(NetflixDesignSystem.CanvasBlack)
    ) {
        when {
            state.isLoading -> {
                NetflixDetailSkeleton()
            }
            state.details == null -> {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(32.dp)
                ) {
                    Text(
                        text = state.errorMessage ?: "Title unavailable.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = NetflixDesignSystem.TextPrimary
                    )
                    Spacer(Modifier.height(14.dp))
                    Button(
                        onClick = onBack,
                        shape = NetflixDesignSystem.ButtonShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White,
                            contentColor = Color.Black
                        )
                    ) {
                        Text("Go Back", fontWeight = FontWeight.Bold)
                    }
                }
            }
            else -> {
                val details = state.details!!
                val activeSeasonObj = details.seasons.firstOrNull { it.seasonNumber == state.selectedSeason }
                    ?: details.seasons.firstOrNull()
                val progress = state.watchProgress
                val hasResume = progress != null && progress.progressFraction in 0.01f..0.97f
                val remainingMin = if (progress != null && progress.durationMs > progress.positionMs) {
                    ((progress.durationMs - progress.positionMs) / 60_000L).toInt().coerceAtLeast(1)
                } else null
                val tabs = remember(details.type, details.seasons) {
                    if (details.type == MediaType.SERIES && details.seasons.isNotEmpty()) {
                        listOf(DetailTab.EPISODES, DetailTab.MORE_LIKE_THIS, DetailTab.TRAILERS)
                    } else {
                        listOf(DetailTab.MORE_LIKE_THIS, DetailTab.TRAILERS)
                    }
                }
                // The instant preview has no episodes yet; the preference survives until they arrive.
                val selectedTab = preferredTab.takeIf { it in tabs } ?: tabs.first()
                val firstTrailer = state.trailers.firstOrNull()
                val inMyList = state.mediaPlaylistIds.isNotEmpty()

                LazyColumn(
                    contentPadding = PaddingValues(bottom = 52.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                ) {
                    // 1. Top 16:9 Media Header with Cast + Circular Close (X) & Trailer Play Trigger
                    item(key = "media_header") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(16f / 9f)
                                .background(NetflixDesignSystem.SurfaceDark)
                        ) {
                            AritraPosterImage(
                                posterUrl = details.backdropUrl ?: details.posterUrl,
                                backdropUrl = details.posterUrl,
                                imdbId = details.imdbId,
                                tmdbId = details.tmdbId,
                                mediaId = details.id,
                                contentDescription = details.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.verticalGradient(
                                            0.0f to Color.Black.copy(alpha = 0.42f),
                                            0.45f to Color.Transparent,
                                            1.0f to NetflixDesignSystem.CanvasBlack.copy(alpha = 0.52f)
                                        )
                                    )
                            )
                            if (firstTrailer != null) {
                                Surface(
                                    color = Color.Black.copy(alpha = 0.58f),
                                    shape = CircleShape,
                                    border = BorderStroke(1.5.dp, Color.White),
                                    modifier = Modifier
                                        .align(Alignment.Center)
                                        .size(54.dp)
                                        .clip(CircleShape)
                                        .clickable {
                                            haptics.lightTick()
                                            val yt = Intent(
                                                Intent.ACTION_VIEW,
                                                Uri.parse("https://www.youtube.com/watch?v=${firstTrailer.youtubeKey}")
                                            )
                                            runCatching { context.startActivity(yt) }
                                        }
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.PlayArrow,
                                            contentDescription = "Play trailer",
                                            tint = Color.White,
                                            modifier = Modifier.size(32.dp)
                                        )
                                    }
                                }
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(12.dp)
                            ) {
                                Surface(
                                    color = Color.Black.copy(alpha = 0.62f),
                                    shape = CircleShape,
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .clickable {
                                            haptics.lightTick()
                                            Toast.makeText(context, "Select stream to play or cast externally", Toast.LENGTH_SHORT).show()
                                        }
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Rounded.Cast, "Cast", tint = Color.White, modifier = Modifier.size(18.dp))
                                    }
                                }
                                Surface(
                                    color = Color.Black.copy(alpha = 0.72f),
                                    shape = CircleShape,
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .clickable {
                                            haptics.lightTick()
                                            onBack()
                                        }
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Rounded.Close, "Close", tint = Color.White, modifier = Modifier.size(20.dp))
                                    }
                                }
                            }
                        }
                    }

                    // 2. Title + Compact Netflix Metadata Line + Spec Badges
                    item(key = "title_meta") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .padding(top = 12.dp)
                        ) {
                            Text(
                                text = details.title,
                                color = NetflixDesignSystem.TextPrimary,
                                fontSize = 23.sp,
                                lineHeight = 27.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-0.4).sp
                            )
                            Spacer(Modifier.height(6.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                details.rating?.takeIf { it > 0.0 }?.let { score ->
                                    Text(
                                        text = "IMDb ${String.format("%.1f", score)}",
                                        color = Color(0xFF46D369),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                details.year?.let { year ->
                                    Text(
                                        text = "$year",
                                        color = NetflixDesignSystem.TextSecondary,
                                        fontSize = 12.sp
                                    )
                                }
                                val ageCert = details.contentRating?.takeIf { it.isNotBlank() } ?: "NR"
                                Box(
                                    modifier = Modifier
                                        .background(Color(0xFF333333), RoundedCornerShape(3.dp))
                                        .padding(horizontal = 5.dp, vertical = 1.dp)
                                ) {
                                    Text(
                                        text = ageCert,
                                        color = NetflixDesignSystem.TextPrimary,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                val runtimeStr = FormatUtils.formatRuntimeMinutes(details.runtimeMinutes)
                                if (runtimeStr != null) {
                                    Text(
                                        text = runtimeStr,
                                        color = NetflixDesignSystem.TextSecondary,
                                        fontSize = 12.sp
                                    )
                                } else if (details.type == MediaType.SERIES && details.seasons.isNotEmpty()) {
                                    Text(
                                        text = "${details.seasons.size} Seasons",
                                        color = NetflixDesignSystem.TextSecondary,
                                        fontSize = 12.sp
                                    )
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                listOf("4K", "HDR", "Spatial", "CC").forEach { badge ->
                                    Box(
                                        modifier = Modifier
                                            .background(Color.Transparent, RoundedCornerShape(2.dp))
                                            .clip(RoundedCornerShape(2.dp))
                                    ) {
                                        Surface(
                                            color = Color.Transparent,
                                            shape = RoundedCornerShape(2.dp),
                                            border = BorderStroke(0.8.dp, NetflixDesignSystem.TextMuted)
                                        ) {
                                            Text(
                                                text = badge,
                                                color = NetflixDesignSystem.TextSecondary,
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 3. Stacked Full-Width Action Buttons (4dp Corners)
                    item(key = "actions") {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                        ) {
                            val firstEp = if (details.type == MediaType.SERIES) {
                                activeSeasonObj?.episodes?.firstOrNull()
                            } else null

                            Button(
                                onClick = {
                                    haptics.confirm()
                                    viewModel.requestPlay(firstEp, onPlay)
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color.White,
                                    contentColor = Color.Black
                                ),
                                shape = NetflixDesignSystem.ButtonShape,
                                contentPadding = PaddingValues(vertical = 11.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(44.dp)
                            ) {
                                Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(24.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (hasResume) "Resume" else "Play",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            if (hasResume && progress != null) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(3.dp)
                                            .background(Color.White.copy(alpha = 0.24f))
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(progress.progressFraction.coerceIn(0.03f, 1f))
                                                .height(3.dp)
                                                .background(NetflixDesignSystem.Red)
                                        )
                                    }
                                    Text(
                                        text = if (remainingMin != null) "$remainingMin min left" else "${(progress.progressFraction * 100).toInt()}%",
                                        color = NetflixDesignSystem.TextSecondary,
                                        fontSize = 11.sp
                                    )
                                }
                            }

                            Button(
                                onClick = {
                                    haptics.lightTick()
                                    viewModel.requestPlay(firstEp, onPlay, forceManual = true)
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = NetflixDesignSystem.ControlCharcoal,
                                    contentColor = Color.White
                                ),
                                shape = NetflixDesignSystem.ButtonShape,
                                contentPadding = PaddingValues(vertical = 11.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(44.dp)
                            ) {
                                Icon(Icons.Rounded.Bolt, null, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Select Stream / Sources", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    // 4. Expandable Synopsis + Starring / Director Credits
                    item(key = "synopsis_credits") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                        ) {
                            if (details.description.isNotBlank()) {
                                Text(
                                    text = details.description,
                                    color = NetflixDesignSystem.TextPrimary,
                                    fontSize = 13.sp,
                                    lineHeight = 19.sp,
                                    maxLines = if (synopsisExpanded) Int.MAX_VALUE else 3,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .animateContentSize()
                                        .clickable { synopsisExpanded = !synopsisExpanded }
                                )
                            }
                            if (details.cast.isNotEmpty()) {
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = buildAnnotatedString {
                                        withStyle(SpanStyle(color = NetflixDesignSystem.TextMuted, fontWeight = FontWeight.Medium)) {
                                            append("Starring: ")
                                        }
                                        withStyle(SpanStyle(color = NetflixDesignSystem.TextSecondary)) {
                                            append(details.cast.take(4).joinToString(", ") { it.name })
                                        }
                                    },
                                    fontSize = 12.sp,
                                    lineHeight = 16.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (details.director.isNotEmpty()) {
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    text = buildAnnotatedString {
                                        withStyle(SpanStyle(color = NetflixDesignSystem.TextMuted, fontWeight = FontWeight.Medium)) {
                                            append(if (details.type == MediaType.SERIES) "Creators: " else "Director: ")
                                        }
                                        withStyle(SpanStyle(color = NetflixDesignSystem.TextSecondary)) {
                                            append(details.director.joinToString(", "))
                                        }
                                    },
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    // 5. Flat Action Icon Row (My List, Watching, Share, Trailers)
                    item(key = "flat_actions") {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(26.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 18.dp)
                        ) {
                            NetflixDetailAction(
                                icon = if (inMyList) Icons.Rounded.Check else Icons.Rounded.Add,
                                label = "My List",
                                tint = if (inMyList) Color.White else NetflixDesignSystem.TextPrimary,
                                onClick = {
                                    haptics.lightTick()
                                    viewModel.openPlaylistSheet()
                                }
                            )
                            NetflixDetailAction(
                                icon = if (state.isWatched) Icons.Rounded.CheckCircle else Icons.Outlined.Visibility,
                                label = if (state.isWatched) "Watched" else "Watching",
                                tint = if (state.isWatched) NetflixDesignSystem.Red else NetflixDesignSystem.TextPrimary,
                                onClick = {
                                    haptics.lightTick()
                                    viewModel.toggleWatched()
                                }
                            )
                            NetflixDetailAction(
                                icon = Icons.Outlined.Share,
                                label = "Share",
                                onClick = {
                                    haptics.lightTick()
                                    val share = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, "Watching ${details.title} on AritraFlix")
                                    }
                                    runCatching { context.startActivity(Intent.createChooser(share, "Share title")) }
                                }
                            )
                            NetflixDetailAction(
                                icon = Icons.Rounded.Theaters,
                                label = "Trailers",
                                onClick = {
                                    haptics.lightTick()
                                    if (firstTrailer != null) {
                                        val yt = Intent(
                                            Intent.ACTION_VIEW,
                                            Uri.parse("https://www.youtube.com/watch?v=${firstTrailer.youtubeKey}")
                                        )
                                        runCatching { context.startActivity(yt) }
                                    } else {
                                        preferredTab = DetailTab.TRAILERS
                                    }
                                }
                            )
                        }
                    }

                    // 6. Netflix Red Top-Indicator Tabs
                    item(key = "red_tabs") {
                        HorizontalDivider(thickness = 0.5.dp, color = NetflixDesignSystem.Hairline)
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(24.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                        ) {
                            tabs.forEach { tab ->
                                val active = selectedTab == tab
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .clickable {
                                            haptics.lightTick()
                                            preferredTab = tab
                                        }
                                        .padding(bottom = 12.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(72.dp)
                                            .height(4.dp)
                                            .background(if (active) NetflixDesignSystem.Red else Color.Transparent)
                                    )
                                    Spacer(Modifier.height(10.dp))
                                    Text(
                                        text = tab.label.uppercase(),
                                        color = if (active) Color.White else NetflixDesignSystem.TextMuted,
                                        fontSize = 12.sp,
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
                                        letterSpacing = 0.5.sp
                                    )
                                }
                            }
                        }
                    }

                    // 7. Active Tab Content
                    when (selectedTab) {
                        DetailTab.EPISODES -> {
                            activeSeasonObj?.let { season ->
                                item(key = "season_dropdown") {
                                    Box(
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                                    ) {
                                        Surface(
                                            color = NetflixDesignSystem.ControlCharcoal,
                                            shape = RoundedCornerShape(4.dp),
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(4.dp))
                                                .clickable { showSeasonMenu = true }
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                            ) {
                                                Text(
                                                    text = "Season ${season.seasonNumber}",
                                                    color = Color.White,
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                                Spacer(Modifier.width(4.dp))
                                                Icon(Icons.Rounded.KeyboardArrowDown, null, tint = Color.White, modifier = Modifier.size(18.dp))
                                            }
                                        }
                                        DropdownMenu(
                                            expanded = showSeasonMenu,
                                            onDismissRequest = { showSeasonMenu = false },
                                            containerColor = NetflixDesignSystem.ControlCharcoal
                                        ) {
                                            details.seasons.forEach { s ->
                                                DropdownMenuItem(
                                                    text = {
                                                        Text(
                                                            "Season ${s.seasonNumber}",
                                                            color = if (s.seasonNumber == season.seasonNumber) NetflixDesignSystem.Red else Color.White,
                                                            fontWeight = if (s.seasonNumber == season.seasonNumber) FontWeight.Bold else FontWeight.Normal
                                                        )
                                                    },
                                                    onClick = {
                                                        showSeasonMenu = false
                                                        viewModel.selectSeason(s.seasonNumber)
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                                itemsIndexed(
                                    items = season.episodes,
                                    key = { idx, ep -> "ep:${ep.id}:$idx" }
                                ) { _, ep ->
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                haptics.confirm()
                                                viewModel.requestPlay(ep, onPlay)
                                            }
                                            .padding(horizontal = 16.dp, vertical = 8.dp)
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Box(
                                                modifier = Modifier
                                                    .width(128.dp)
                                                    .aspectRatio(16f / 9f)
                                                    .clip(RoundedCornerShape(4.dp))
                                                    .background(NetflixDesignSystem.SurfaceDark)
                                            ) {
                                                AritraPosterImage(
                                                    posterUrl = ep.thumbnailUrl ?: details.backdropUrl,
                                                    backdropUrl = details.posterUrl,
                                                    imdbId = details.imdbId,
                                                    mediaId = details.id,
                                                    contentDescription = ep.title,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                                Surface(
                                                    color = Color.Black.copy(alpha = 0.52f),
                                                    shape = CircleShape,
                                                    border = BorderStroke(1.2.dp, Color.White),
                                                    modifier = Modifier
                                                        .align(Alignment.Center)
                                                        .size(34.dp)
                                                ) {
                                                    Box(contentAlignment = Alignment.Center) {
                                                        Icon(Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.size(20.dp))
                                                    }
                                                }
                                            }
                                            Spacer(Modifier.width(12.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "${ep.episodeNumber}. ${ep.title}",
                                                    color = Color.White,
                                                    fontSize = 14.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Spacer(Modifier.height(2.dp))
                                                Text(
                                                    text = ep.codeLabel,
                                                    color = NetflixDesignSystem.TextMuted,
                                                    fontSize = 11.sp
                                                )
                                            }
                                        }
                                        if (ep.overview.isNotBlank()) {
                                            Spacer(Modifier.height(6.dp))
                                            Text(
                                                text = ep.overview,
                                                color = NetflixDesignSystem.TextSecondary,
                                                fontSize = 12.sp,
                                                lineHeight = 17.sp,
                                                maxLines = 3,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        DetailTab.MORE_LIKE_THIS -> {
                            item(key = "similar_grid") {
                                if (state.similarItems.isEmpty()) {
                                    Text(
                                        text = "No similar titles available yet.",
                                        color = NetflixDesignSystem.TextSecondary,
                                        fontSize = 13.sp,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 20.dp)
                                    )
                                } else {
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                    ) {
                                        state.similarItems.chunked(3).forEach { rowItems ->
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                rowItems.forEach { sim ->
                                                    PosterCard(
                                                        item = sim,
                                                        fillWidth = true,
                                                        showTitle = false,
                                                        showRatingBadge = false,
                                                        onClick = {
                                                            if (onOpenItem != null) {
                                                                onOpenItem(sim)
                                                            } else {
                                                                viewModel.preparePreview(sim)
                                                                viewModel.load(sim.type, sim.id, sim.addonUrl.ifBlank { null })
                                                            }
                                                        },
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                }
                                                repeat(3 - rowItems.size) {
                                                    Spacer(Modifier.weight(1f))
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        DetailTab.TRAILERS -> {
                            if (state.trailers.isNotEmpty()) {
                                itemsIndexed(state.trailers, key = { idx, t -> "tr:${t.id}:$idx" }) { _, trailer ->
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                val yt = Intent(
                                                    Intent.ACTION_VIEW,
                                                    Uri.parse("https://www.youtube.com/watch?v=${trailer.youtubeKey}")
                                                )
                                                runCatching { context.startActivity(yt) }
                                            }
                                            .padding(horizontal = 16.dp, vertical = 8.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .aspectRatio(16f / 9f)
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(NetflixDesignSystem.SurfaceDark)
                                        ) {
                                            AritraPosterImage(
                                                posterUrl = trailer.thumbnailUrl,
                                                contentDescription = trailer.title,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                            Surface(
                                                color = Color.Black.copy(alpha = 0.60f),
                                                shape = CircleShape,
                                                border = BorderStroke(1.5.dp, Color.White),
                                                modifier = Modifier
                                                    .align(Alignment.Center)
                                                    .size(48.dp)
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.size(28.dp))
                                                }
                                            }
                                        }
                                        Spacer(Modifier.height(6.dp))
                                        Text(
                                            text = trailer.title,
                                            color = Color.White,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                            if (details.cast.isNotEmpty()) {
                                item(key = "cast_row") {
                                    Column(modifier = Modifier.padding(top = 14.dp)) {
                                        Text(
                                            text = "Cast & Crew",
                                            color = Color.White,
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                                        )
                                        LazyRow(
                                            contentPadding = PaddingValues(horizontal = 16.dp),
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            itemsIndexed(details.cast.take(18), key = { idx, c -> "${c.name}:$idx" }) { _, member ->
                                                Column(
                                                    horizontalAlignment = Alignment.CenterHorizontally,
                                                    modifier = Modifier.width(74.dp)
                                                ) {
                                                    Box(
                                                        contentAlignment = Alignment.Center,
                                                        modifier = Modifier
                                                            .size(62.dp)
                                                            .clip(CircleShape)
                                                            .background(NetflixDesignSystem.SurfaceElevated)
                                                    ) {
                                                        AritraPosterImage(
                                                            posterUrl = member.profileUrl,
                                                            contentDescription = member.name,
                                                            contentScale = ContentScale.Crop,
                                                            placeholderText = member.name.take(1).uppercase(),
                                                            placeholderBackground = NetflixDesignSystem.SurfaceElevated,
                                                            modifier = Modifier.fillMaxSize()
                                                        )
                                                    }
                                                    Spacer(Modifier.height(4.dp))
                                                    Text(
                                                        text = member.name,
                                                        color = Color.White,
                                                        fontSize = 11.sp,
                                                        maxLines = 1,
                                                        textAlign = TextAlign.Center,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    if (member.role.isNotBlank()) {
                                                        Text(
                                                            text = member.role,
                                                            color = NetflixDesignSystem.TextMuted,
                                                            fontSize = 10.sp,
                                                            maxLines = 1,
                                                            textAlign = TextAlign.Center,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            item(key = "info_card") {
                                Surface(
                                    color = NetflixDesignSystem.SurfaceDark,
                                    shape = NetflixDesignSystem.CardShape,
                                    border = BorderStroke(0.75.dp, NetflixDesignSystem.Hairline),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp)
                                ) {
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.padding(14.dp)
                                    ) {
                                        Text("Information", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                        if (details.genres.isNotEmpty()) {
                                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                details.genres.forEach { genre ->
                                                    Surface(
                                                        color = NetflixDesignSystem.ControlCharcoal,
                                                        shape = RoundedCornerShape(4.dp)
                                                    ) {
                                                        Text(
                                                            text = genre,
                                                            color = NetflixDesignSystem.TextPrimary,
                                                            fontSize = 11.sp,
                                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                        if (details.studios.isNotEmpty()) {
                                            Text(
                                                text = "Studios: ${details.studios.joinToString(", ")}",
                                                color = NetflixDesignSystem.TextSecondary,
                                                fontSize = 12.sp
                                            )
                                        }
                                        Text(
                                            text = "Source Provider: ${state.sourceProviderName}",
                                            color = NetflixDesignSystem.TextMuted,
                                            fontSize = 11.sp
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // High-contrast Stream Selection Sheet (untouched!)
        if (state.showStreamSheet) {
            val sheetTitle = state.activeEpisodeForStreams?.let {
                "${state.details?.title.orEmpty()} · ${it.codeLabel}"
            } ?: state.details?.title.orEmpty()
            StreamSelectionBottomSheet(
                title = sheetTitle,
                streams = state.streams,
                addonStatuses = state.addonStreamStatuses,
                isLoading = state.isLoadingStreams,
                onSelectStream = { stream -> viewModel.selectManualStream(stream, onPlay) },
                onDismiss = viewModel::dismissStreamSheet
            )
        }

        // Playlist Dialog (untouched!)
        if (state.showPlaylistSheet) {
            AritraAlertDialog(
                onDismissRequest = viewModel::dismissPlaylistSheet,
                title = { Text("Save to My List / Playlist", color = Color.White, fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        state.playlists.forEach { pl ->
                            val checked = pl.id in state.mediaPlaylistIds
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(4.dp))
                                    .clickable { viewModel.toggleInPlaylist(pl.id) }
                                    .padding(vertical = 4.dp)
                            ) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = { viewModel.toggleInPlaylist(pl.id) },
                                    colors = CheckboxDefaults.colors(checkedColor = NetflixDesignSystem.Red)
                                )
                                Text(pl.name, color = Color.White, fontWeight = FontWeight.Medium)
                            }
                        }
                        var newListName by remember { mutableStateOf("") }
                        OutlinedTextField(
                            value = newListName,
                            onValueChange = { newListName = it },
                            label = { Text("New playlist") },
                            singleLine = true,
                            colors = aritraOutlinedTextFieldColors(),
                            modifier = Modifier.fillMaxWidth()
                        )
                        TextButton(
                            onClick = {
                                if (newListName.isNotBlank()) {
                                    viewModel.createPlaylistAndAdd(newListName.trim())
                                    newListName = ""
                                }
                            }
                        ) {
                            Text("Create & Add", color = NetflixDesignSystem.Red, fontWeight = FontWeight.Bold)
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = viewModel::dismissPlaylistSheet) {
                        Text("Done", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            )
        }
    }
}

@Composable
private fun NetflixDetailAction(
    icon: ImageVector,
    label: String,
    tint: Color = NetflixDesignSystem.TextPrimary,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 4.dp)
    ) {
        AnimatedContent(
            targetState = icon,
            transitionSpec = { fadeIn(tween(140)) togetherWith fadeOut(tween(100)) },
            label = "detailActionIcon"
        ) { targetIcon ->
            Icon(imageVector = targetIcon, contentDescription = label, tint = tint, modifier = Modifier.size(24.dp))
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = label,
            color = NetflixDesignSystem.TextSecondary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun NetflixDetailSkeleton() {
    val brush = rememberNetflixShimmerBrush()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NetflixDesignSystem.CanvasBlack)
            .statusBarsPadding()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .background(brush)
        )
        Spacer(Modifier.height(14.dp))
        Box(
            modifier = Modifier
                .padding(horizontal = 16.dp)
                .fillMaxWidth(0.65f)
                .height(24.dp)
                .background(brush, RoundedCornerShape(4.dp))
        )
        Spacer(Modifier.height(10.dp))
        Box(
            modifier = Modifier
                .padding(horizontal = 16.dp)
                .fillMaxWidth(0.45f)
                .height(14.dp)
                .background(brush, RoundedCornerShape(4.dp))
        )
        Spacer(Modifier.height(16.dp))
        Box(
            modifier = Modifier
                .padding(horizontal = 16.dp)
                .fillMaxWidth()
                .height(44.dp)
                .background(brush, NetflixDesignSystem.ButtonShape)
        )
        Spacer(Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .padding(horizontal = 16.dp)
                .fillMaxWidth()
                .height(44.dp)
                .background(brush, NetflixDesignSystem.ButtonShape)
        )
    }
}
