package com.aritraflix.app.ui.home

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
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
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.aritraflix.app.data.local.PlaybackResumeStore
import com.aritraflix.app.domain.model.CatalogItem
import com.aritraflix.app.domain.model.MediaType
import com.aritraflix.app.domain.model.PlaybackRequest
import com.aritraflix.app.domain.model.WatchProgress
import com.aritraflix.app.ui.components.BrandWordmark
import com.aritraflix.app.ui.components.PosterCard
import com.aritraflix.app.ui.profile.ProfileAvatar
import com.aritraflix.app.ui.theme.ExpressiveColorPalette
import com.aritraflix.app.ui.theme.ExpressiveDynamicTheme
import com.aritraflix.app.ui.theme.LocalExpressiveColors
import com.aritraflix.app.ui.theme.NetflixBg
import com.aritraflix.app.ui.theme.NetflixTextSecondary
import com.aritraflix.app.ui.theme.WarmGold
import com.aritraflix.app.ui.theme.rememberAritraHaptics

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
    val haptics = rememberAritraHaptics()

    val heroArtwork = state.heroItem?.backdropUrl ?: state.heroItem?.posterUrl
    ExpressiveDynamicTheme(
        artworkUrl = heroArtwork,
        cacheKey = state.heroItem?.id
    ) {
        val expressive = LocalExpressiveColors.current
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
                    val resumable = remember(progressList) {
                        progressList.filter { it.progressFraction in 0.01f..0.96f }
                    }
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = 128.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        // 1. Immersive Full-Bleed Hero Banner + Transparent Top Bar
                        state.heroItem?.let { hero ->
                            item(key = "hero") {
                                ExpressiveHeroBanner(
                                    hero = hero,
                                    expressive = expressive,
                                    profileAvatarId = profileSummary.second,
                                    googlePhotoUrl = profileSummary.third,
                                    onRefresh = {
                                        haptics.lightTick()
                                        viewModel.refresh()
                                    },
                                    onOpenProfile = onOpenProfile?.let { open ->
                                        {
                                            haptics.lightTick()
                                            open()
                                        }
                                    },
                                    onChipClick = { haptics.lightTick() },
                                    onPlayClick = {
                                        haptics.confirm()
                                        if (onOpenItem != null) onOpenItem(hero)
                                        else onQuickPlay(hero.type, hero.id, hero.addonUrl)
                                    },
                                    onMoreInfoClick = {
                                        haptics.lightTick()
                                        if (onOpenItem != null) onOpenItem(hero)
                                        else onOpenDetail(hero.type, hero.id, hero.addonUrl)
                                    }
                                )
                            }
                        }

                        // 2. Now Watching Section (direct 1-tap resume with glowing progress tracks)
                        if (resumable.isNotEmpty()) {
                            item(key = "continue") {
                                NowWatchingSection(
                                    items = resumable,
                                    resumeStates = resumeStates,
                                    expressive = expressive,
                                    onResume = { entry ->
                                        haptics.confirm()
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

                        // 3. Dynamic Catalog Carousels
                        itemsIndexed(
                            items = state.rows,
                            key = { rIdx, row -> "${row.id}:$rIdx" }
                        ) { _, row ->
                            Column(modifier = Modifier.padding(top = 26.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 20.dp, vertical = 10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(expressive.primary.copy(alpha = 0.85f))
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Text(
                                        text = row.title,
                                        style = MaterialTheme.typography.titleLarge,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Surface(
                                        color = expressive.surfaceContainerHigh,
                                        shape = RoundedCornerShape(24.dp),
                                        border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.08f))
                                    ) {
                                        Text(
                                            text = row.addonName,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = NetflixTextSecondary,
                                            maxLines = 1,
                                            softWrap = false,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 20.dp),
                                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    itemsIndexed(
                                        items = row.items,
                                        key = { iIdx, item -> "${row.id}:${item.id}:$iIdx" }
                                    ) { _, item ->
                                        PosterCard(
                                            item = item,
                                            onClick = {
                                                haptics.lightTick()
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
                                Surface(
                                    color = expressive.surfaceContainer,
                                    shape = RoundedCornerShape(30.dp),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.07f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 20.dp, vertical = 40.dp)
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier.padding(32.dp)
                                    ) {
                                        BrandWordmark()
                                        Spacer(Modifier.height(14.dp))
                                        Text(
                                            text = state.errorMessage ?: "No catalogs available yet.",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = NetflixTextSecondary
                                        )
                                        Spacer(Modifier.height(18.dp))
                                        Button(
                                            onClick = {
                                                haptics.confirm()
                                                viewModel.refresh()
                                            },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = expressive.primary,
                                                contentColor = expressive.onPrimary
                                            ),
                                            shape = RoundedCornerShape(28.dp),
                                            contentPadding = PaddingValues(horizontal = 28.dp, vertical = 12.dp)
                                        ) {
                                            Text("Retry", fontWeight = FontWeight.Bold)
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
}

@Composable
private fun ExpressiveHeroBanner(
    hero: CatalogItem,
    expressive: ExpressiveColorPalette,
    profileAvatarId: String,
    googlePhotoUrl: String?,
    onRefresh: () -> Unit,
    onOpenProfile: (() -> Unit)?,
    onChipClick: () -> Unit,
    onPlayClick: () -> Unit,
    onMoreInfoClick: () -> Unit
) {
    val playInteraction = remember { MutableInteractionSource() }
    val playPressed by playInteraction.collectIsPressedAsState()
    val playScale by animateFloatAsState(
        targetValue = if (playPressed) 0.95f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "heroPlayScale"
    )

    val infoInteraction = remember { MutableInteractionSource() }
    val infoPressed by infoInteraction.collectIsPressedAsState()
    val infoScale by animateFloatAsState(
        targetValue = if (infoPressed) 0.95f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "heroInfoScale"
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(540.dp)
    ) {
        // Full-bleed hero artwork
        com.aritraflix.app.ui.components.AritraPosterImage(
            posterUrl = hero.backdropUrl ?: hero.posterUrl,
            backdropUrl = hero.posterUrl,
            mediaId = hero.id,
            contentDescription = hero.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )

        // Multi-stop vertical fade into dynamic deep cinematic surface (#0C0C0F base)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Black.copy(alpha = 0.50f),
                        0.28f to Color.Transparent,
                        0.58f to expressive.background.copy(alpha = 0.38f),
                        0.82f to expressive.background.copy(alpha = 0.86f),
                        1.0f to expressive.background
                    )
                )
        )

        // GPU-friendly soft ambient radial glow behind the lower-center title & Play button
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colorStops = arrayOf(
                            0.0f to expressive.primary.copy(alpha = 0.20f),
                            0.45f to expressive.primary.copy(alpha = 0.08f),
                            1.0f to Color.Transparent
                        ),
                        center = Offset(x = 420f, y = 1120f),
                        radius = 780f
                    )
                )
        )

        // Transparent top bar over hero
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 20.dp, vertical = 14.dp)
        ) {
            BrandWordmark()
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    color = Color.Black.copy(alpha = 0.38f),
                    shape = CircleShape,
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                    modifier = Modifier.size(42.dp)
                ) {
                    IconButton(onClick = onRefresh) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Refresh",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                if (onOpenProfile != null) {
                    Box(contentAlignment = Alignment.Center) {
                        // Subtle tonal ambient ring glow around avatar
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .background(
                                    Brush.radialGradient(
                                        listOf(
                                            expressive.primary.copy(alpha = 0.18f),
                                            Color.Transparent
                                        )
                                    ),
                                    shape = CircleShape
                                )
                        )
                        ProfileAvatar(
                            avatarId = profileAvatarId,
                            googlePhotoUrl = googlePhotoUrl,
                            size = 42.dp,
                            borderColor = expressive.primary.copy(alpha = 0.42f),
                            borderWidth = 1.5.dp,
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable(onClick = onOpenProfile)
                        )
                    }
                }
            }
        }

        // Bottom hero content block
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 22.dp)
        ) {
            // Title logo with soft ambient glow behind it
            Box(contentAlignment = Alignment.CenterStart) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .offset(y = 6.dp)
                        .background(
                            Brush.radialGradient(
                                listOf(
                                    expressive.primary.copy(alpha = 0.16f),
                                    Color.Transparent
                                )
                            )
                        )
                )
                if (!hero.logoUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = hero.logoUrl,
                        contentDescription = hero.title,
                        contentScale = ContentScale.Fit,
                        alignment = Alignment.CenterStart,
                        modifier = Modifier
                            .fillMaxWidth(0.76f)
                            .height(74.dp)
                    )
                } else {
                    Text(
                        text = hero.title,
                        style = MaterialTheme.typography.displaySmall.copy(
                            fontSize = 34.sp,
                            lineHeight = 38.sp,
                            letterSpacing = (-1.0).sp
                        ),
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            // Horizontal scrollable pill metadata chips
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                hero.year?.let { year ->
                    item(key = "meta_year") {
                        ExpressiveMetadataChip(
                            label = "$year",
                            containerColor = expressive.surfaceContainerHigh.copy(alpha = 0.80f),
                            onClick = onChipClick
                        )
                    }
                }
                item(key = "meta_type") {
                    ExpressiveMetadataChip(
                        label = hero.type.displayLabel,
                        containerColor = expressive.surfaceContainerHigh.copy(alpha = 0.80f),
                        onClick = onChipClick
                    )
                }
                hero.rating?.takeIf { it > 0 }?.let { rating ->
                    item(key = "meta_rating") {
                        ExpressiveMetadataChip(
                            label = String.format("%.1f", rating),
                            containerColor = expressive.ratingGold.copy(alpha = 0.16f),
                            borderColor = expressive.ratingGold.copy(alpha = 0.40f),
                            contentColor = expressive.ratingGold,
                            showStar = true,
                            onClick = onChipClick
                        )
                    }
                }
                hero.genres.take(3).forEachIndexed { idx, genre ->
                    item(key = "meta_genre_$idx") {
                        ExpressiveMetadataChip(
                            label = genre,
                            containerColor = expressive.surfaceContainer.copy(alpha = 0.78f),
                            onClick = onChipClick
                        )
                    }
                }
            }

            if (hero.description.isNotBlank()) {
                Spacer(Modifier.height(12.dp))
                Text(
                    text = hero.description,
                    style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 19.sp),
                    color = Color.White.copy(alpha = 0.84f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(Modifier.height(18.dp))

            // Prominent side-by-side Play (with soft radial glow) & More Info buttons
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    // GPU-friendly soft outer glow behind primary Play button
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(62.dp)
                            .background(
                                Brush.radialGradient(
                                    listOf(
                                        expressive.primary.copy(alpha = if (playPressed) 0.28f else 0.20f),
                                        Color.Transparent
                                    )
                                ),
                                shape = RoundedCornerShape(32.dp)
                            )
                    )
                    Button(
                        onClick = onPlayClick,
                        interactionSource = playInteraction,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = expressive.primary,
                            contentColor = expressive.onPrimary
                        ),
                        shape = RoundedCornerShape(28.dp),
                        elevation = ButtonDefaults.buttonElevation(
                            defaultElevation = 4.dp,
                            pressedElevation = 1.dp
                        ),
                        contentPadding = PaddingValues(vertical = 14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer {
                                scaleX = playScale
                                scaleY = playScale
                            }
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Play",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 15.sp,
                            letterSpacing = 0.2.sp
                        )
                    }
                }

                OutlinedButton(
                    onClick = onMoreInfoClick,
                    interactionSource = infoInteraction,
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = expressive.surfaceContainerHigh.copy(alpha = 0.68f),
                        contentColor = Color.White
                    ),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                    shape = RoundedCornerShape(28.dp),
                    contentPadding = PaddingValues(vertical = 14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .graphicsLayer {
                            scaleX = infoScale
                            scaleY = infoScale
                        }
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "More Info",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        letterSpacing = 0.1.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun NowWatchingSection(
    items: List<WatchProgress>,
    resumeStates: Map<String, com.aritraflix.app.domain.model.PlaybackResumeState>,
    expressive: ExpressiveColorPalette,
    onResume: (WatchProgress) -> Unit
) {
    Surface(
        color = expressive.surfaceContainer,
        shape = RoundedCornerShape(30.dp),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
        shadowElevation = 8.dp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(top = 12.dp)
    ) {
        Box(
            modifier = Modifier.background(
                Brush.radialGradient(
                    colorStops = arrayOf(
                        0.0f to expressive.primary.copy(alpha = 0.12f),
                        0.65f to Color.Transparent
                    ),
                    center = Offset(120f, 60f),
                    radius = 540f
                )
            )
        ) {
            Column(modifier = Modifier.padding(vertical = 18.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 14.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        // Small glowing vertical primary-colored accent bar
                        Box(contentAlignment = Alignment.Center) {
                            Box(
                                modifier = Modifier
                                    .width(16.dp)
                                    .height(30.dp)
                                    .background(
                                        Brush.radialGradient(
                                            listOf(
                                                expressive.primary.copy(alpha = 0.22f),
                                                Color.Transparent
                                            )
                                        ),
                                        shape = RoundedCornerShape(50)
                                    )
                            )
                            Box(
                                modifier = Modifier
                                    .width(4.5.dp)
                                    .height(22.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(expressive.primary)
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Now Watching",
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White
                        )
                    }
                    Surface(
                        color = expressive.primary.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(24.dp),
                        border = BorderStroke(1.dp, expressive.primary.copy(alpha = 0.34f))
                    ) {
                        Text(
                            text = "Tap to resume",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp)
                        )
                    }
                }

                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    itemsIndexed(
                        items = items,
                        key = { idx, entry -> "${entry.mediaId}:${entry.episodeId.orEmpty()}:$idx" }
                    ) { _, entry ->
                        val savedState = resumeStates[
                            PlaybackResumeStore.keyFor(entry.mediaId, entry.episodeId)
                        ]
                        NowWatchingCard(
                            entry = entry,
                            episodeLabel = savedState?.subtitle?.substringBefore("·")?.trim(),
                            hasSavedStream = savedState?.stream != null,
                            expressive = expressive,
                            onClick = { onResume(entry) }
                        )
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
    expressive: ExpressiveColorPalette,
    onClick: () -> Unit
) {
    val pct = (entry.progressFraction * 100f).toInt().coerceIn(1, 99)
    val animatedProgress by animateFloatAsState(
        targetValue = entry.progressFraction.coerceIn(0.03f, 1f),
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "watchProgress"
    )
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "resumeCardScale"
    )

    Column(
        modifier = Modifier
            .width(158.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(28.dp))
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick
            )
    ) {
        Surface(
            color = expressive.surfaceContainerHigh,
            shape = RoundedCornerShape(28.dp),
            shadowElevation = if (pressed) 2.dp else 8.dp,
            border = BorderStroke(
                width = 1.dp,
                color = if (pressed) expressive.primary.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.09f)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(222.dp)
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                com.aritraflix.app.ui.components.AritraPosterImage(
                    posterUrl = entry.posterUrl,
                    mediaId = entry.mediaId,
                    contentDescription = entry.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                // Soft vignette for contrast
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0.0f to Color.Black.copy(alpha = 0.28f),
                                0.52f to Color.Transparent,
                                1.0f to Color.Black.copy(alpha = 0.78f)
                            )
                        )
                )
                // Top-left % watched tonal pill
                Surface(
                    color = Color.Black.copy(alpha = 0.72f),
                    shape = RoundedCornerShape(24.dp),
                    border = BorderStroke(1.dp, expressive.primary.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp)
                ) {
                    Text(
                        text = "$pct%",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                    )
                }
                // Centered play icon with subtle ambient glow
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.align(Alignment.Center)
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .background(
                                Brush.radialGradient(
                                    listOf(
                                        expressive.primary.copy(alpha = 0.20f),
                                        Color.Transparent
                                    )
                                ),
                                shape = CircleShape
                            )
                    )
                    Surface(
                        color = Color.Black.copy(alpha = 0.56f),
                        shape = CircleShape,
                        border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.85f)),
                        modifier = Modifier.size(46.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = "Resume",
                                tint = Color.White,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    }
                }
                // Dynamic progress indicator with gentle glowing track along the bottom
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .height(14.dp)
                ) {
                    // Subtle glow halo along the active progress portion
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth(animatedProgress)
                            .height(12.dp)
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        Color.Transparent,
                                        expressive.primary.copy(alpha = 0.22f)
                                    )
                                )
                            )
                    )
                    // Base track
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .height(4.5.dp)
                            .background(Color.White.copy(alpha = 0.22f))
                    ) {
                        // Active dynamic accent progress bar
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(animatedProgress)
                                .height(4.5.dp)
                                .clip(RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp))
                                .background(expressive.primary)
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(9.dp))
        Text(
            text = entry.title,
            color = Color.White,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 4.dp)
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
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
    }
}

@Composable
private fun ExpressiveMetadataChip(
    label: String,
    containerColor: Color,
    borderColor: Color = Color.White.copy(alpha = 0.14f),
    contentColor: Color = Color.White,
    showStar: Boolean = false,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "chipScale"
    )
    Surface(
        color = containerColor,
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(0.75.dp, borderColor),
        modifier = Modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(24.dp))
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick
            )
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp)
        ) {
            if (showStar) {
                Icon(
                    imageVector = Icons.Rounded.Star,
                    contentDescription = null,
                    tint = WarmGold,
                    modifier = Modifier.size(13.dp)
                )
            }
            Text(
                text = label,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = contentColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun HomeSkeleton() {
    val transition = rememberInfiniteTransition(label = "skeleton")
    val alpha by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.85f,
        animationSpec = infiniteRepeatable(
            animation = tween(900),
            repeatMode = RepeatMode.Reverse
        ),
        label = "skeletonAlpha"
    )
    val shimmer = Color(0xFF1A1A22).copy(alpha = alpha)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NetflixBg)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(500.dp)
                .background(shimmer)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .statusBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 14.dp)
            ) {
                BrandWordmark()
            }
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(20.dp)
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(0.62f)
                        .height(34.dp)
                        .background(Color.White.copy(alpha = 0.08f * alpha), RoundedCornerShape(14.dp))
                )
                Box(
                    Modifier
                        .fillMaxWidth(0.84f)
                        .height(14.dp)
                        .background(Color.White.copy(alpha = 0.06f * alpha), RoundedCornerShape(8.dp))
                )
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(
                        Modifier
                            .weight(1f)
                            .height(50.dp)
                            .background(Color.White.copy(alpha = 0.12f * alpha), RoundedCornerShape(28.dp))
                    )
                    Box(
                        Modifier
                            .weight(1f)
                            .height(50.dp)
                            .background(Color.White.copy(alpha = 0.08f * alpha), RoundedCornerShape(28.dp))
                    )
                }
            }
        }

        repeat(2) {
            Column(modifier = Modifier.padding(top = 26.dp)) {
                Box(
                    Modifier
                        .padding(horizontal = 20.dp, vertical = 10.dp)
                        .width(170.dp)
                        .height(22.dp)
                        .background(shimmer, RoundedCornerShape(10.dp))
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.padding(horizontal = 20.dp)
                ) {
                    repeat(3) {
                        Box(
                            Modifier
                                .width(152.dp)
                                .height(228.dp)
                                .background(shimmer, RoundedCornerShape(28.dp))
                        )
                    }
                }
            }
        }
    }
}
