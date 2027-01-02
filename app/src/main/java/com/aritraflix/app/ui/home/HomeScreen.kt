package com.aritraflix.app.ui.home

import dev.chrisbanes.haze.haze
import dev.chrisbanes.haze.HazeState
import com.aritraflix.app.ui.theme.liquidGlass
import androidx.compose.animation.scaleOut
import androidx.compose.animation.scaleIn
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.aritraflix.app.domain.model.CatalogItem
import com.aritraflix.app.domain.model.CatalogRow
import com.aritraflix.app.domain.model.MediaType
import com.aritraflix.app.domain.model.PlaybackRequest
import com.aritraflix.app.domain.model.WatchProgress
import com.aritraflix.app.ui.components.AritraPosterImage
import com.aritraflix.app.ui.components.BrandWordmark
import com.aritraflix.app.ui.components.PosterCard
import com.aritraflix.app.ui.profile.ProfileAvatar
import com.aritraflix.app.ui.theme.NetflixDesignSystem
import com.aritraflix.app.ui.theme.NetflixHomeSkeleton
import com.aritraflix.app.ui.theme.NetflixMonogramA
import com.aritraflix.app.ui.theme.NetflixTop10Number
import com.aritraflix.app.ui.theme.rememberAritraHaptics
import com.aritraflix.app.ui.theme.rememberNetflixAmbientColor

private enum class HomeFilterTab(val label: String) {
    ALL("For You"),
    SERIES("TV Shows"),
    MOVIES("Movies")
}

@Composable
fun HomeScreen(
    onOpenDetail: (MediaType, String, String?) -> Unit,
    onQuickPlay: (MediaType, String, String?) -> Unit,
    onOpenItem: ((CatalogItem) -> Unit)? = null,
    onOpenProfile: (() -> Unit)? = null,
    onDirectResume: ((PlaybackRequest) -> Unit)? = null,
    onOpenSearch: (() -> Unit)? = null,
    viewModel: HomeViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val progressList by viewModel.continueWatching.collectAsStateWithLifecycle()
    val watchlistIds by viewModel.watchlistIds.collectAsStateWithLifecycle()
    val profileSummary by viewModel.profileSummary.collectAsStateWithLifecycle()
    val haptics = rememberAritraHaptics()
    val context = LocalContext.current

    var selectedTab by remember { mutableStateOf(HomeFilterTab.ALL) }
    var selectedGenre by remember { mutableStateOf<String?>(null) }
    var showCategoriesOverlay by remember { mutableStateOf(false) }

    val listState = rememberLazyListState()
    var pillsVisible by remember { mutableStateOf(true) }

    val isScrolled by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 36 }
    }
    // Track scroll direction smoothly for collapsing filter pill bar
    // (collected, not read here: reading it here would recompose all of Home on every scrolled frame).
    LaunchedEffect(listState) {
        var prevIndex = listState.firstVisibleItemIndex
        var prevOffset = listState.firstVisibleItemScrollOffset
        snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }
            .collect { (idx, off) ->
                if (idx == 0 && off < 20) {
                    pillsVisible = true
                } else if (idx > prevIndex || (idx == prevIndex && off > prevOffset + 24)) {
                    pillsVisible = false
                } else if (idx < prevIndex || (idx == prevIndex && off < prevOffset - 24)) {
                    pillsVisible = true
                }
                prevIndex = idx
                prevOffset = off
            }
    }

    val allGenres = remember(state.rows) {
        state.rows.asSequence()
            .flatMap { it.items.asSequence() }
            .flatMap { it.genres.asSequence() }
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .sorted()
            .toList()
    }

    val filteredRows = remember(state.rows, selectedTab, selectedGenre) {
        state.rows.mapNotNull { row ->
            val items = row.items.filter { item ->
                val matchesTab = when (selectedTab) {
                    HomeFilterTab.ALL -> true
                    HomeFilterTab.SERIES -> item.type == MediaType.SERIES
                    HomeFilterTab.MOVIES -> item.type == MediaType.MOVIE
                }
                val matchesGenre = selectedGenre == null || item.genres.any { it.equals(selectedGenre, true) }
                matchesTab && matchesGenre
            }
            if (items.isNotEmpty()) row.copy(items = items) else null
        }
    }

    val activeHero = remember(state.heroItem, filteredRows, selectedTab, selectedGenre) {
        if (selectedTab == HomeFilterTab.ALL && selectedGenre == null) {
            state.heroItem ?: filteredRows.firstOrNull()?.items?.firstOrNull()
        } else {
            filteredRows.firstOrNull()?.items?.firstOrNull() ?: state.heroItem
        }
    }

    val top10Items = remember(filteredRows) {
        val explicit = filteredRows.firstOrNull {
            it.title.contains("trend", true) || it.title.contains("top", true) || it.title.contains("popular", true)
        }?.items
        (explicit ?: filteredRows.flatMap { it.items })
            .distinctBy { it.id }
            .take(10)
    }

    val heroArtwork = activeHero?.posterUrl ?: activeHero?.backdropUrl
    val targetAmbient = rememberNetflixAmbientColor(
        artworkUrl = heroArtwork,
        cacheKey = activeHero?.id,
        fallback = Color(0xFF1F0A0C)
    )
    val animatedAmbient = animateColorAsState(
        targetValue = targetAmbient,
        animationSpec = tween(durationMillis = 480, easing = FastOutSlowInEasing),
        label = "nfAmbientWash"
    )
    val topGlass = animateFloatAsState(
        targetValue = if (isScrolled) 1f else 0f,
        animationSpec = tween(260, easing = FastOutSlowInEasing),
        label = "nfTopGlass"
    )
    // Blurring costs GPU time, so the glass only exists while it can be seen.
    val showTopGlass by remember { derivedStateOf { topGlass.value > 0f } }

    val openItem: (CatalogItem) -> Unit = { item ->
        if (onOpenItem != null) onOpenItem(item)
        else onOpenDetail(item.type, item.id, item.addonUrl.ifBlank { null })
    }

    val glass = remember { HazeState() }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(NetflixDesignSystem.CanvasBlack)
    ) {
        // Everything the top bar and the categories overlay frost over.
        Box(Modifier.fillMaxSize().haze(glass)) {
        // Dynamic Ambient Top Gradient Wash fading smoothly into pure #000000
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(620.dp)
                .drawBehind {
                    val ambient = animatedAmbient.value
                    drawRect(
                        Brush.verticalGradient(
                            0.0f to ambient.copy(alpha = 0.92f),
                            0.46f to ambient.copy(alpha = 0.42f),
                            0.82f to NetflixDesignSystem.CanvasBlack.copy(alpha = 0.90f),
                            1.0f to NetflixDesignSystem.CanvasBlack
                        )
                    )
                }
        )

        when {
            state.isLoading && state.rows.isEmpty() -> {
                NetflixHomeSkeleton()
            }
            else -> {
                val resumable = remember(progressList) {
                    progressList.filter { it.progressFraction in 0.01f..0.96f }
                }

                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(top = 112.dp, bottom = 84.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                ) {
                    // 1. Modern Netflix Featured Billboard Poster Card (3:4, 14dp corners)
                    activeHero?.let { hero ->
                        item(key = "hero_billboard") {
                            NetflixFeaturedBillboard(
                                hero = hero,
                                inMyList = hero.id in watchlistIds,
                                onPlayClick = {
                                    haptics.confirm()
                                    if (onOpenItem != null) onOpenItem(hero)
                                    else onQuickPlay(hero.type, hero.id, hero.addonUrl.ifBlank { null })
                                },
                                onToggleMyList = {
                                    haptics.lightTick()
                                    viewModel.toggleMyList(hero)
                                },
                                onCardClick = {
                                    haptics.lightTick()
                                    openItem(hero)
                                },
                                modifier = Modifier
                                    .padding(horizontal = 20.dp)
                                    .padding(top = 4.dp, bottom = 20.dp)
                            )
                        }
                    }

                    // 2. Continue Watching for You
                    if (resumable.isNotEmpty()) {
                        item(key = "continue_watching") {
                            NetflixContinueWatchingRow(
                                items = resumable,
                                onResume = { entry ->
                                    haptics.confirm()
                                    val directReq = viewModel.buildDirectResumeRequest(entry)
                                    if (directReq != null && onDirectResume != null) {
                                        onDirectResume(directReq)
                                    } else {
                                        openItem(
                                            CatalogItem(
                                                id = entry.mediaId,
                                                type = entry.mediaType,
                                                title = entry.title,
                                                posterUrl = entry.posterUrl
                                            )
                                        )
                                    }
                                },
                                onInfo = { entry ->
                                    haptics.lightTick()
                                    openItem(
                                        CatalogItem(
                                            id = entry.mediaId,
                                            type = entry.mediaType,
                                            title = entry.title,
                                            posterUrl = entry.posterUrl
                                        )
                                    )
                                },
                                onRemove = { entry ->
                                    haptics.lightTick()
                                    viewModel.dismissContinueWatching(entry)
                                }
                            )
                        }
                    }

                    // 3. Top 10 Trending Today (Oversized hollow Canvas digits 1–10 + TOP 10 badge)
                    if (top10Items.size >= 3) {
                        item(key = "top_10_row") {
                            NetflixTop10Row(
                                title = "Top 10 Trending Today",
                                items = top10Items,
                                onItemClick = { item ->
                                    haptics.lightTick()
                                    openItem(item)
                                }
                            )
                        }
                    }

                    // 4. Standard Netflix Horizontal Content Rows (tight 8dp spacing, 2:3 posters)
                    itemsIndexed(
                        items = filteredRows,
                        key = { idx, row -> "${row.id}:$idx" }
                    ) { rowIndex, row ->
                        NetflixStandardCarouselRow(
                            row = row,
                            markFirstItemsRecent = rowIndex == 0,
                            onItemClick = { item ->
                                haptics.lightTick()
                                openItem(item)
                            }
                        )
                    }

                    // Empty state (zero built-in add-ons policy)
                    if (filteredRows.isEmpty() && !state.isLoading) {
                        item(key = "empty_state") {
                            Surface(
                                color = NetflixDesignSystem.SurfaceDark,
                                shape = NetflixDesignSystem.CardShape,
                                border = BorderStroke(0.75.dp, NetflixDesignSystem.Hairline),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 32.dp)
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.padding(28.dp)
                                ) {
                                    BrandWordmark()
                                    Spacer(Modifier.height(12.dp))
                                    Text(
                                        text = when {
                                            selectedGenre != null || selectedTab != HomeFilterTab.ALL ->
                                                "No titles match this filter yet."
                                            else -> state.errorMessage
                                                ?: "No catalogs yet. Open Add-ons to paste your own repository, add-on, or .cs3 URL."
                                        },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = NetflixDesignSystem.TextSecondary,
                                        textAlign = TextAlign.Center
                                    )
                                    Spacer(Modifier.height(18.dp))
                                    Button(
                                        onClick = {
                                            haptics.confirm()
                                            if (selectedGenre != null || selectedTab != HomeFilterTab.ALL) {
                                                selectedTab = HomeFilterTab.ALL
                                                selectedGenre = null
                                            } else {
                                                viewModel.refresh()
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = NetflixDesignSystem.Red,
                                            contentColor = Color.White
                                        ),
                                        shape = NetflixDesignSystem.ButtonShape,
                                        contentPadding = PaddingValues(horizontal = 26.dp, vertical = 10.dp)
                                    ) {
                                        Text(
                                            text = if (selectedGenre != null || selectedTab != HomeFilterTab.ALL) "Reset Filters" else "Retry",
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        }

        // Sticky Translucent Top Bar + Collapsing Filter Pill Row
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    // Clear over the billboard, frosted glass once content scrolls underneath.
                    if (showTopGlass) Modifier.liquidGlass(glass) { topGlass.value } else Modifier
                )
                .statusBarsPadding()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .padding(horizontal = 16.dp)
            ) {
                NetflixMonogramA(size = 26.dp)
                Spacer(Modifier.width(10.dp))
                Text(
                    text = if (selectedTab == HomeFilterTab.ALL) "For You" else selectedTab.label,
                    color = NetflixDesignSystem.TextPrimary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.4).sp,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = {
                        haptics.lightTick()
                        Toast.makeText(context, "Select a title & stream to play or cast externally", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(Icons.Rounded.Cast, "Cast", tint = Color.White, modifier = Modifier.size(22.dp))
                }
                IconButton(
                    onClick = {
                        haptics.lightTick()
                        onOpenSearch?.invoke()
                    },
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(Icons.Rounded.Search, "Search", tint = Color.White, modifier = Modifier.size(24.dp))
                }
                if (onOpenProfile != null) {
                    Spacer(Modifier.width(4.dp))
                    ProfileAvatar(
                        avatarId = profileSummary.second,
                        googlePhotoUrl = profileSummary.third,
                        size = 28.dp,
                        borderColor = Color.White.copy(alpha = 0.25f),
                        borderWidth = 1.dp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .clickable {
                                haptics.lightTick()
                                onOpenProfile()
                            }
                    )
                }
            }

            AnimatedVisibility(
                visible = pillsVisible,
                enter = expandVertically(tween(200, easing = FastOutSlowInEasing)) + fadeIn(tween(180)),
                exit = shrinkVertically(tween(180, easing = FastOutSlowInEasing)) + fadeOut(tween(140))
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 10.dp, top = 2.dp)
                ) {
                    NetflixFilterChip(
                        label = "TV Shows",
                        selected = selectedTab == HomeFilterTab.SERIES,
                        onClick = {
                            haptics.lightTick()
                            selectedTab = if (selectedTab == HomeFilterTab.SERIES) HomeFilterTab.ALL else HomeFilterTab.SERIES
                        }
                    )
                    NetflixFilterChip(
                        label = "Movies",
                        selected = selectedTab == HomeFilterTab.MOVIES,
                        onClick = {
                            haptics.lightTick()
                            selectedTab = if (selectedTab == HomeFilterTab.MOVIES) HomeFilterTab.ALL else HomeFilterTab.MOVIES
                        }
                    )
                    NetflixFilterChip(
                        label = selectedGenre ?: "Categories",
                        selected = selectedGenre != null,
                        showDropdown = true,
                        onClick = {
                            haptics.lightTick()
                            showCategoriesOverlay = true
                        }
                    )
                }
            }
        }

        // Full-Screen Dark Translucent Categories Overlay with Floating White X Button
        AnimatedVisibility(
            visible = showCategoriesOverlay,
            enter = fadeIn(tween(220, easing = FastOutSlowInEasing)) +
                scaleIn(spring(dampingRatio = 0.82f, stiffness = 300f), initialScale = 1.08f),
            exit = fadeOut(tween(180)) + scaleOut(tween(200), targetScale = 1.06f),
            modifier = Modifier.fillMaxSize().liquidGlass(glass)
        ) {
            NetflixCategoriesOverlay(
                genres = allGenres,
                selectedGenre = selectedGenre,
                onSelectGenre = { genre ->
                    haptics.lightTick()
                    selectedGenre = genre
                    showCategoriesOverlay = false
                },
                onClose = {
                    haptics.lightTick()
                    showCategoriesOverlay = false
                }
            )
        }
    }
}

@Composable
private fun NetflixFilterChip(
    label: String,
    selected: Boolean,
    showDropdown: Boolean = false,
    onClick: () -> Unit
) {
    Surface(
        color = if (selected) Color.White else Color.Transparent,
        contentColor = if (selected) Color.Black else Color.White,
        shape = RoundedCornerShape(50),
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) Color.White else NetflixDesignSystem.ChipBorder
        ),
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 6.dp)
        ) {
            Text(
                text = label,
                fontSize = 13.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                softWrap = false
            )
            if (showDropdown) {
                Spacer(Modifier.width(2.dp))
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun NetflixFeaturedBillboard(
    hero: CatalogItem,
    inMyList: Boolean,
    onPlayClick: () -> Unit,
    onToggleMyList: () -> Unit,
    onCardClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cardInteraction = remember { MutableInteractionSource() }
    val cardPressed by cardInteraction.collectIsPressedAsState()
    val cardScale by animateFloatAsState(
        targetValue = if (cardPressed) 0.98f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "billboardScale"
    )

    Surface(
        color = NetflixDesignSystem.SurfaceDark,
        shape = NetflixDesignSystem.BillboardShape,
        border = BorderStroke(1.dp, NetflixDesignSystem.BillboardBorder),
        shadowElevation = 14.dp,
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(3f / 4f)
            .graphicsLayer {
                scaleX = cardScale
                scaleY = cardScale
            }
            .clip(NetflixDesignSystem.BillboardShape)
            .clickable(interactionSource = cardInteraction, indication = null, onClick = onCardClick)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            AritraPosterImage(
                posterUrl = hero.posterUrl ?: hero.backdropUrl,
                backdropUrl = hero.backdropUrl,
                mediaId = hero.id,
                contentDescription = hero.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            // Bottom dark vignette for crisp title & buttons
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.0f to Color.Black.copy(alpha = 0.08f),
                            0.42f to Color.Transparent,
                            // Nearly solid from the title down: posters print their own title there.
                            0.64f to Color.Black.copy(alpha = 0.86f),
                            0.74f to Color.Black.copy(alpha = 0.97f),
                            1.0f to Color.Black
                        )
                    )
            )
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 16.dp)
            ) {
                if (!hero.logoUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = hero.logoUrl,
                        contentDescription = hero.title,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth(0.76f)
                            .height(64.dp)
                    )
                } else {
                    Text(
                        text = hero.title,
                        style = MaterialTheme.typography.displaySmall.copy(
                            fontSize = 28.sp,
                            lineHeight = 32.sp,
                            letterSpacing = (-0.6).sp
                        ),
                        color = Color.White,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.height(8.dp))
                val tags = hero.genres.take(3).ifEmpty {
                    listOfNotNull(hero.type.displayLabel, hero.year?.toString())
                }
                Text(
                    text = tags.joinToString("  •  "),
                    color = Color.White.copy(alpha = 0.90f),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(14.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    // Left: Solid White Play Button (4dp corners)
                    Button(
                        onClick = onPlayClick,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White,
                            contentColor = Color.Black
                        ),
                        shape = NetflixDesignSystem.ButtonShape,
                        contentPadding = PaddingValues(vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                    ) {
                        Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Play", fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                    // Right: Translucent #333333 My List Button with animated +/✓ morph
                    Button(
                        onClick = onToggleMyList,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = NetflixDesignSystem.SecondaryCta,
                            contentColor = Color.White
                        ),
                        shape = NetflixDesignSystem.ButtonShape,
                        contentPadding = PaddingValues(vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                    ) {
                        AnimatedContent(
                            targetState = inMyList,
                            transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(120)) },
                            label = "myListIconMorph"
                        ) { added ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = if (added) Icons.Rounded.Check else Icons.Rounded.Add,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(5.dp))
                                Text("My List", fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NetflixContinueWatchingRow(
    items: List<WatchProgress>,
    onResume: (WatchProgress) -> Unit,
    onInfo: (WatchProgress) -> Unit,
    onRemove: (WatchProgress) -> Unit
) {
    Column(modifier = Modifier.padding(top = 8.dp, bottom = 18.dp)) {
        Text(
            text = "Continue Watching for You",
            color = NetflixDesignSystem.TextPrimary,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.2).sp,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            itemsIndexed(
                items = items,
                key = { idx, e -> "cw:${e.mediaId}:${e.episodeId.orEmpty()}:$idx" }
            ) { _, entry ->
                var menuOpen by remember { mutableStateOf(false) }
                Column(
                    modifier = Modifier
                        .width(114.dp)
                        .clip(NetflixDesignSystem.PosterShape)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(2f / 3f)
                            .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                            .background(NetflixDesignSystem.SurfaceDark)
                            .clickable { onResume(entry) }
                    ) {
                        AritraPosterImage(
                            posterUrl = entry.posterUrl,
                            mediaId = entry.mediaId,
                            contentDescription = entry.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        // Subtle center play circle (1.5dp white ring)
                        Surface(
                            color = Color.Black.copy(alpha = 0.52f),
                            shape = CircleShape,
                            border = BorderStroke(1.5.dp, Color.White),
                            modifier = Modifier
                                .align(Alignment.Center)
                                .size(42.dp)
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
                        // Razor-thin #E50914 progress bar flush across bottom edge
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .fillMaxWidth()
                                .height(3.dp)
                                .background(Color.White.copy(alpha = 0.30f))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(entry.progressFraction.coerceIn(0.03f, 1f))
                                    .height(3.dp)
                                    .background(NetflixDesignSystem.Red)
                            )
                        }
                    }
                    // #181818 bottom strip with (i) Info and ⋮ Quick Options
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(34.dp)
                            .background(
                                NetflixDesignSystem.SurfaceElevated,
                                RoundedCornerShape(bottomStart = 4.dp, bottomEnd = 4.dp)
                            )
                            .padding(horizontal = 4.dp)
                    ) {
                        IconButton(
                            onClick = { onInfo(entry) },
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Info,
                                contentDescription = "Info",
                                tint = NetflixDesignSystem.TextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Box {
                            IconButton(
                                onClick = { menuOpen = true },
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.MoreVert,
                                    contentDescription = "More options",
                                    tint = NetflixDesignSystem.TextSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            DropdownMenu(
                                expanded = menuOpen,
                                onDismissRequest = { menuOpen = false },
                                containerColor = NetflixDesignSystem.ControlCharcoal
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Resume", color = Color.White) },
                                    onClick = {
                                        menuOpen = false
                                        onResume(entry)
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Details", color = Color.White) },
                                    onClick = {
                                        menuOpen = false
                                        onInfo(entry)
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Remove from Continue Watching", color = Color(0xFFFF8A80)) },
                                    onClick = {
                                        menuOpen = false
                                        onRemove(entry)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NetflixTop10Row(
    title: String,
    items: List<CatalogItem>,
    onItemClick: (CatalogItem) -> Unit
) {
    Column(modifier = Modifier.padding(top = 6.dp, bottom = 18.dp)) {
        Text(
            text = title,
            color = NetflixDesignSystem.TextPrimary,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.2).sp,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            itemsIndexed(
                items = items,
                key = { idx, item -> "top10:${item.id}:$idx" }
            ) { idx, item ->
                val rank = idx + 1
                val interaction = remember { MutableInteractionSource() }
                val pressed by interaction.collectIsPressedAsState()
                val scale by animateFloatAsState(
                    targetValue = if (pressed) 0.96f else 1f,
                    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
                    label = "top10Scale"
                )
                Box(
                    modifier = Modifier
                        .height(152.dp)
                        .width(if (rank >= 10) 168.dp else 148.dp)
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                        }
                        .clickable(interactionSource = interaction, indication = null) {
                            onItemClick(item)
                        }
                ) {
                    NetflixTop10Number(
                        rank = rank,
                        heightDp = 128.dp,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .offset(x = if (rank >= 10) (-2).dp else 0.dp, y = 4.dp)
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .width(102.dp)
                            .height(150.dp)
                            .clip(NetflixDesignSystem.PosterShape)
                            .background(NetflixDesignSystem.SurfaceDark)
                    ) {
                        AritraPosterImage(
                            posterUrl = item.posterUrl,
                            backdropUrl = item.backdropUrl,
                            mediaId = item.id,
                            contentDescription = item.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        // Crisp red TOP 10 corner badge
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .background(
                                    NetflixDesignSystem.Red,
                                    RoundedCornerShape(bottomStart = 4.dp)
                                )
                                .padding(horizontal = 4.dp, vertical = 2.dp)
                        ) {
                            Text("TOP", color = Color.White, fontSize = 7.sp, fontWeight = FontWeight.Black, lineHeight = 8.sp)
                            Text("10", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Black, lineHeight = 10.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NetflixStandardCarouselRow(
    row: CatalogRow,
    markFirstItemsRecent: Boolean,
    onItemClick: (CatalogItem) -> Unit
) {
    Column(modifier = Modifier.padding(top = 6.dp, bottom = 18.dp)) {
        Text(
            text = row.title,
            color = NetflixDesignSystem.TextPrimary,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.2).sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            itemsIndexed(
                items = row.items,
                key = { idx, item -> "${row.id}:${item.id}:$idx" }
            ) { idx, item ->
                PosterCard(
                    item = item,
                    recentlyAdded = markFirstItemsRecent && idx < 3,
                    showTitle = false,
                    showRatingBadge = false,
                    onClick = { onItemClick(item) }
                )
            }
        }
    }
}

@Composable
private fun NetflixCategoriesOverlay(
    genres: List<String>,
    selectedGenre: String?,
    onSelectGenre: (String?) -> Unit,
    onClose: () -> Unit
) {
    val entries = remember(genres) {
        if (genres.isNotEmpty()) genres else listOf(
            "Action", "Adventure", "Animation", "Comedy", "Crime", "Documentary",
            "Drama", "Family", "Fantasy", "Horror", "Mystery", "Romance", "Sci-Fi", "Thriller"
        )
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.35f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClose
            )
    ) {
        LazyColumn(
            horizontalAlignment = Alignment.CenterHorizontally,
            contentPadding = PaddingValues(top = 84.dp, bottom = 120.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            item(key = "cat_all") {
                Text(
                    text = "All Categories",
                    color = if (selectedGenre == null) Color.White else NetflixDesignSystem.TextSecondary,
                    fontSize = if (selectedGenre == null) 22.sp else 18.sp,
                    fontWeight = if (selectedGenre == null) FontWeight.Bold else FontWeight.Medium,
                    modifier = Modifier.clickable { onSelectGenre(null) }
                )
            }
            items(entries, key = { it }) { genre ->
                val isSelected = selectedGenre.equals(genre, true)
                Text(
                    text = genre,
                    color = if (isSelected) Color.White else NetflixDesignSystem.TextSecondary,
                    fontSize = if (isSelected) 22.sp else 18.sp,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                    modifier = Modifier.clickable { onSelectGenre(genre) }
                )
            }
        }

        // Floating white circular X close button at bottom center
        Surface(
            color = Color.White,
            shape = CircleShape,
            shadowElevation = 10.dp,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 26.dp)
                .size(52.dp)
                .clip(CircleShape)
                .clickable(onClick = onClose)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Close categories",
                    tint = Color.Black,
                    modifier = Modifier.size(26.dp)
                )
            }
        }
    }
}
