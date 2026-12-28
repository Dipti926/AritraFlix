package com.aritraflix.app.ui.home

import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.aritraflix.app.domain.model.CatalogItem
import com.aritraflix.app.domain.model.MediaType
import com.aritraflix.app.domain.model.PlaybackRequest
import com.aritraflix.app.domain.model.WatchProgress
import com.aritraflix.app.ui.components.BrandWordmark
import com.aritraflix.app.ui.components.HeroGradientOverlay
import com.aritraflix.app.ui.components.PosterCard
import com.aritraflix.app.ui.theme.NetflixBg
import com.aritraflix.app.ui.theme.NetflixRed
import com.aritraflix.app.ui.theme.NetflixTextSecondary

@Composable
fun HomeScreen(
    onOpenDetail: (MediaType, String, String?) -> Unit,
    onQuickPlay: (MediaType, String, String?) -> Unit,
    onOpenItem: ((CatalogItem) -> Unit)? = null,
    onOpenProfile: (() -> Unit)? = null,
    onDirectResume: ((PlaybackRequest) -> Unit)? = null,
    viewModel: HomeViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val progressList by viewModel.continueWatching.collectAsStateWithLifecycle()
    val resumeStates by viewModel.resumeStates.collectAsStateWithLifecycle()
    val profileSummary by viewModel.profileSummary.collectAsStateWithLifecycle()
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current

    val heroArtwork = state.heroItem?.backdropUrl ?: state.heroItem?.posterUrl
    com.aritraflix.app.ui.theme.ExpressiveDynamicTheme(
        artworkUrl = heroArtwork,
        cacheKey = state.heroItem?.id
    ) {
        val expressive = com.aritraflix.app.ui.theme.LocalExpressiveColors.current
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(expressive.background)
        ) {
        when {
            state.isLoading && state.rows.isEmpty() -> {
                HomeSkeleton()
            }
            else -> {
                LazyColumn(
                    contentPadding = PaddingValues(bottom = 124.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    // Full-bleed expressive Hero Billboard Banner
                    state.heroItem?.let { hero ->
                        item(key = "hero") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(500.dp)
                            ) {
                                AsyncImage(
                                    model = hero.backdropUrl ?: hero.posterUrl,
                                    contentDescription = hero.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                HeroGradientOverlay(modifier = Modifier.fillMaxSize())

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .statusBarsPadding()
                                        .padding(horizontal = 18.dp, vertical = 12.dp)
                                ) {
                                    BrandWordmark()
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Surface(
                                            color = Color.Black.copy(alpha = 0.42f),
                                            shape = RoundedCornerShape(50),
                                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
                                        ) {
                                            IconButton(onClick = {
                                                haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                                                viewModel.refresh()
                                            }) {
                                                Icon(Icons.Rounded.Refresh, "Refresh", tint = Color.White)
                                            }
                                        }
                                        if (onOpenProfile != null) {
                                            com.aritraflix.app.ui.profile.ProfileAvatar(
                                                avatarId = profileSummary.second,
                                                googlePhotoUrl = profileSummary.third,
                                                size = 42.dp,
                                                borderColor = Color.White.copy(alpha = 0.28f),
                                                borderWidth = 1.5.dp,
                                                modifier = Modifier
                                                    .clip(androidx.compose.foundation.shape.CircleShape)
                                                    .clickable {
                                                        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                                                        onOpenProfile()
                                                    }
                                            )
                                        }
                                    }
                                }

                                Column(
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .fillMaxWidth()
                                        .padding(horizontal = 18.dp, vertical = 20.dp)
                                ) {
                                    if (!hero.logoUrl.isNullOrBlank()) {
                                        AsyncImage(
                                            model = hero.logoUrl,
                                            contentDescription = hero.title,
                                            contentScale = ContentScale.Fit,
                                            modifier = Modifier
                                                .fillMaxWidth(0.72f)
                                                .height(68.dp)
                                        )
                                    } else {
                                        Text(
                                            text = hero.title,
                                            style = MaterialTheme.typography.displaySmall,
                                            color = Color.White,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(Modifier.height(10.dp))

                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        hero.year?.let { MetadataTag("$it") }
                                        MetadataTag(hero.type.displayLabel)
                                        hero.rating?.takeIf { it > 0 }?.let {
                                            MetadataTag(String.format("%.1f ★", it))
                                        }
                                        hero.genres.take(2).forEach { MetadataTag(it) }
                                    }

                                    if (hero.description.isNotBlank()) {
                                        Spacer(Modifier.height(10.dp))
                                        Text(
                                            text = hero.description,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = Color.White.copy(alpha = 0.86f),
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    Spacer(Modifier.height(16.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        Button(
                                            onClick = {
                                                haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                                                if (onOpenItem != null) onOpenItem(hero) else onQuickPlay(hero.type, hero.id, hero.addonUrl)
                                            },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = Color.White,
                                                contentColor = Color.Black
                                            ),
                                            shape = RoundedCornerShape(50),
                                            contentPadding = PaddingValues(vertical = 13.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(Icons.Rounded.PlayArrow, null, tint = Color.Black)
                                            Spacer(Modifier.width(6.dp))
                                            Text("Play", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                                                if (onOpenItem != null) onOpenItem(hero) else onOpenDetail(hero.type, hero.id, hero.addonUrl)
                                            },
                                            colors = ButtonDefaults.outlinedButtonColors(
                                                containerColor = Color.White.copy(alpha = 0.14f),
                                                contentColor = Color.White
                                            ),
                                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                                            shape = RoundedCornerShape(50),
                                            contentPadding = PaddingValues(vertical = 13.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(Icons.Rounded.Info, null, tint = Color.White)
                                            Spacer(Modifier.width(6.dp))
                                            Text("More Info", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Clearly demarcated Now Watching section (direct 1-tap resume with all saved selections!)
                    val resumable = progressList.filter { it.progressFraction in 0.01f..0.96f }
                    if (resumable.isNotEmpty()) {
                        item(key = "continue") {
                            Surface(
                                color = Color(0xFF121318),
                                shape = RoundedCornerShape(22.dp),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp)
                                    .padding(top = 18.dp)
                            ) {
                                Column(modifier = Modifier.padding(vertical = 14.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp)
                                            .padding(bottom = 12.dp)
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Box(
                                                modifier = Modifier
                                                    .width(4.dp)
                                                    .height(22.dp)
                                                    .clip(RoundedCornerShape(50))
                                                    .background(NetflixRed)
                                            )
                                            Spacer(Modifier.width(10.dp))
                                            Text(
                                                text = "Now Watching",
                                                style = MaterialTheme.typography.titleLarge,
                                                color = Color.White
                                            )
                                        }
                                        Surface(
                                            color = NetflixRed.copy(alpha = 0.16f),
                                            shape = RoundedCornerShape(50),
                                            border = BorderStroke(1.dp, NetflixRed.copy(alpha = 0.35f))
                                        ) {
                                            Text(
                                                text = "Tap to resume",
                                                color = Color.White,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 14.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        itemsIndexed(
                                            resumable,
                                            key = { idx, entry -> "${entry.mediaId}:${entry.episodeId.orEmpty()}:$idx" }
                                        ) { _, entry ->
                                            val savedState = resumeStates[
                                                com.aritraflix.app.data.local.PlaybackResumeStore.keyFor(
                                                    entry.mediaId,
                                                    entry.episodeId
                                                )
                                            ]
                                            NowWatchingCard(
                                                entry = entry,
                                                episodeLabel = savedState?.subtitle?.substringBefore("·")?.trim(),
                                                hasSavedStream = savedState?.stream != null,
                                                onClick = {
                                                    haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                                                    val directReq = viewModel.buildDirectResumeRequest(entry)
                                                    if (directReq != null && onDirectResume != null) {
                                                        onDirectResume(directReq)
                                                    } else {
                                                        val cardItem = CatalogItem(
                                                            id = entry.mediaId,
                                                            type = entry.mediaType,
                                                            title = entry.title,
                                                            posterUrl = entry.posterUrl
                                                        )
                                                        if (onOpenItem != null) onOpenItem(cardItem)
                                                        else onOpenDetail(entry.mediaType, entry.mediaId, null)
                                                    }
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Catalog carousels from Nuvio Catalog & user-configured add-ons
                    itemsIndexed(
                        state.rows,
                        key = { rIdx, row -> "${row.id}:$rIdx" }
                    ) { _, row ->
                        Column(modifier = Modifier.padding(top = 24.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 18.dp, vertical = 10.dp)
                            ) {
                                Text(
                                    text = row.title,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = Color.White,
                                    modifier = Modifier.weight(1f)
                                )
                                Surface(
                                    color = Color.White.copy(alpha = 0.08f),
                                    shape = RoundedCornerShape(50)
                                ) {
                                    Text(
                                        text = row.addonName,
                                        fontSize = 11.sp,
                                        color = NetflixTextSecondary,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                    )
                                }
                            }
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 18.dp),
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                itemsIndexed(
                                    row.items,
                                    key = { iIdx, item -> "${row.id}:${item.id}:$iIdx" }
                                ) { _, item ->
                                    PosterCard(
                                        item = item,
                                        onClick = {
                                            if (onOpenItem != null) onOpenItem(item)
                                            else onOpenDetail(item.type, item.id, item.addonUrl)
                                        }
                                    )
                                }
                            }
                        }
                    }

                    if (state.rows.isEmpty() && !state.isLoading) {
                        item(key = "empty") {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(32.dp)
                            ) {
                                BrandWordmark()
                                Spacer(Modifier.height(14.dp))
                                Text(
                                    text = state.errorMessage ?: "No catalogs available yet.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = NetflixTextSecondary
                                )
                                Spacer(Modifier.height(16.dp))
                                Button(
                                    onClick = viewModel::refresh,
                                    colors = ButtonDefaults.buttonColors(containerColor = NetflixRed),
                                    shape = RoundedCornerShape(50)
                                ) {
                                    Text("Retry", color = Color.White, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun NowWatchingCard(
    entry: WatchProgress,
    episodeLabel: String?,
    hasSavedStream: Boolean,
    onClick: () -> Unit
) {
    val pct = (entry.progressFraction * 100f).toInt().coerceIn(1, 99)
    Column(
        modifier = Modifier
            .width(152.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(216.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xFF1A1B22))
        ) {
            AsyncImage(
                model = entry.posterUrl,
                contentDescription = entry.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            // Subtle dark vignette for badge/icon readability
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        androidx.compose.ui.graphics.Brush.verticalGradient(
                            0f to Color.Black.copy(alpha = 0.25f),
                            0.55f to Color.Transparent,
                            1f to Color.Black.copy(alpha = 0.72f)
                        )
                    )
            )
            // Top-left % watched badge
            Surface(
                color = Color.Black.copy(alpha = 0.78f),
                shape = RoundedCornerShape(50),
                border = BorderStroke(1.dp, NetflixRed.copy(alpha = 0.65f)),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
            ) {
                Text(
                    text = "$pct%",
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
            // Centered frosted play circle
            Surface(
                color = Color.Black.copy(alpha = 0.62f),
                shape = androidx.compose.foundation.shape.CircleShape,
                border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.85f)),
                modifier = Modifier
                    .align(Alignment.Center)
                    .height(44.dp)
                    .width(44.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = "Resume",
                        tint = Color.White,
                        modifier = Modifier.height(26.dp).width(26.dp)
                    )
                }
            }
            // Bottom crimson progress bar
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .height(4.dp)
                    .background(Color.White.copy(alpha = 0.25f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(entry.progressFraction.coerceIn(0.02f, 1f))
                        .height(4.dp)
                        .background(NetflixRed)
                )
            }
        }
        Spacer(Modifier.height(7.dp))
        Text(
            text = entry.title,
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = buildString {
                if (!episodeLabel.isNullOrBlank()) append(episodeLabel).append(" · ")
                append("$pct% watched")
                if (hasSavedStream) append(" · Instant")
            },
            color = NetflixTextSecondary,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun MetadataTag(label: String) {
    Surface(
        color = Color.White.copy(alpha = 0.14f),
        shape = RoundedCornerShape(50),
        border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.12f))
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun HomeSkeleton() {
    val transition = androidx.compose.animation.core.rememberInfiniteTransition(label = "skeleton")
    val alpha by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.85f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            animation = androidx.compose.animation.core.tween(900),
            repeatMode = androidx.compose.animation.core.RepeatMode.Reverse
        ),
        label = "skeletonAlpha"
    )
    val shimmer = Color(0xFF1D1D24).copy(alpha = alpha)

    Column(modifier = Modifier.fillMaxSize().background(NetflixBg)) {
        // Hero placeholder
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(470.dp)
                .background(shimmer)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .statusBarsPadding()
                    .padding(horizontal = 18.dp, vertical = 14.dp)
            ) {
                BrandWordmark()
            }
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(18.dp)
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(0.62f)
                        .height(30.dp)
                        .background(Color.White.copy(alpha = 0.08f * alpha), RoundedCornerShape(10.dp))
                )
                Box(
                    Modifier
                        .fillMaxWidth(0.84f)
                        .height(14.dp)
                        .background(Color.White.copy(alpha = 0.06f * alpha), RoundedCornerShape(6.dp))
                )
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(
                        Modifier
                            .weight(1f)
                            .height(46.dp)
                            .background(Color.White.copy(alpha = 0.12f * alpha), RoundedCornerShape(50))
                    )
                    Box(
                        Modifier
                            .weight(1f)
                            .height(46.dp)
                            .background(Color.White.copy(alpha = 0.08f * alpha), RoundedCornerShape(50))
                    )
                }
            }
        }

        // Big poster carousel placeholders
        repeat(2) {
            Column(modifier = Modifier.padding(top = 24.dp)) {
                Box(
                    Modifier
                        .padding(horizontal = 18.dp, vertical = 10.dp)
                        .width(170.dp)
                        .height(20.dp)
                        .background(shimmer, RoundedCornerShape(8.dp))
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.padding(horizontal = 18.dp)
                ) {
                    repeat(3) {
                        Box(
                            Modifier
                                .width(152.dp)
                                .height(228.dp)
                                .background(shimmer, RoundedCornerShape(16.dp))
                        )
                    }
                }
            }
        }
    }
}
