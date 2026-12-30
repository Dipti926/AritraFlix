package com.aritraflix.app.ui.search

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aritraflix.app.domain.model.CatalogItem
import com.aritraflix.app.domain.model.MediaType
import com.aritraflix.app.ui.components.AritraPosterImage
import com.aritraflix.app.ui.components.PosterCard
import com.aritraflix.app.ui.theme.NetflixDesignSystem
import com.aritraflix.app.ui.theme.rememberAritraHaptics
import com.aritraflix.app.ui.theme.rememberNetflixShimmerBrush

@Composable
fun SearchScreen(
    onOpenDetail: (MediaType, String, String?) -> Unit,
    onOpenItem: ((CatalogItem) -> Unit)? = null,
    viewModel: SearchViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val haptics = rememberAritraHaptics()
    val openItem: (CatalogItem) -> Unit = { item ->
        haptics.lightTick()
        if (onOpenItem != null) onOpenItem(item)
        else onOpenDetail(item.type, item.id, item.addonUrl.ifBlank { null })
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NetflixDesignSystem.CanvasBlack)
            .statusBarsPadding()
    ) {
        // Full-width #262626 Netflix search bar with instant clear (X)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .background(NetflixDesignSystem.ControlCharcoal)
                .padding(horizontal = 14.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                tint = NetflixDesignSystem.TextSecondary,
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.width(10.dp))
            Box(
                contentAlignment = Alignment.CenterStart,
                modifier = Modifier.weight(1f)
            ) {
                if (state.query.isEmpty()) {
                    Text(
                        text = "Search games, shows, movies...",
                        color = NetflixDesignSystem.TextSecondary,
                        fontSize = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = state.query,
                    onValueChange = viewModel::onQueryChanged,
                    singleLine = true,
                    textStyle = TextStyle(
                        color = NetflixDesignSystem.TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Normal
                    ),
                    cursorBrush = SolidColor(NetflixDesignSystem.Red),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (state.query.isNotEmpty()) {
                IconButton(
                    onClick = {
                        haptics.lightTick()
                        viewModel.onQueryChanged("")
                    },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Clear,
                        contentDescription = "Clear search",
                        tint = NetflixDesignSystem.TextPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        if (state.isSearching) {
            LinearProgressIndicator(
                color = NetflixDesignSystem.Red,
                trackColor = Color.Transparent,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
            )
        } else {
            Spacer(Modifier.height(2.dp))
        }

        val trimmed = state.query.trim()
        when {
            trimmed.length < 2 -> {
                // Idle State: "Recommended TV Shows & Movies" vertical list with 16:9 thumbs & white play circles
                LazyColumn(
                    contentPadding = PaddingValues(top = 14.dp, bottom = 92.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    item(key = "rec_header") {
                        Text(
                            text = "Recommended TV Shows & Movies",
                            color = NetflixDesignSystem.TextPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.2).sp,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                        )
                    }
                    if (state.recommended.isEmpty()) {
                        item(key = "rec_empty") {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 24.dp, vertical = 48.dp)
                            ) {
                                Text(
                                    text = "Start typing to search across your enabled add-ons.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = NetflixDesignSystem.TextSecondary
                                )
                            }
                        }
                    } else {
                        itemsIndexed(
                            items = state.recommended,
                            key = { idx, item -> "rec:${item.type.apiValue}:${item.id}:$idx" }
                        ) { _, item ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { openItem(item) }
                                    .padding(horizontal = 12.dp, vertical = 2.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(128.dp)
                                        .aspectRatio(16f / 9f)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(NetflixDesignSystem.SurfaceDark)
                                ) {
                                    AritraPosterImage(
                                        posterUrl = item.backdropUrl ?: item.posterUrl,
                                        backdropUrl = item.posterUrl,
                                        mediaId = item.id,
                                        contentDescription = item.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.title,
                                        color = NetflixDesignSystem.TextPrimary,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val sub = listOfNotNull(
                                        item.type.displayLabel,
                                        item.year?.toString()
                                    ).joinToString(" • ")
                                    if (sub.isNotBlank()) {
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            text = sub,
                                            color = NetflixDesignSystem.TextMuted,
                                            fontSize = 11.sp,
                                            maxLines = 1
                                        )
                                    }
                                }
                                Spacer(Modifier.width(8.dp))
                                Surface(
                                    color = Color.Transparent,
                                    shape = CircleShape,
                                    border = BorderStroke(1.5.dp, Color.White),
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.PlayArrow,
                                            contentDescription = "Open",
                                            tint = Color.White,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            state.results.isEmpty() && state.isSearching -> {
                SearchShimmerGrid()
            }
            state.results.isEmpty() && !state.isSearching -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "No matches found for \"$trimmed\".",
                        style = MaterialTheme.typography.bodyMedium,
                        color = NetflixDesignSystem.TextSecondary
                    )
                }
            }
            else -> {
                // Active typing state: instant 3-column Netflix poster grid ("Top Results")
                Column(modifier = Modifier.fillMaxSize()) {
                    Text(
                        text = "Top Results",
                        color = NetflixDesignSystem.TextPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.2).sp,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                    )
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 2.dp, bottom = 92.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        itemsIndexed(
                            items = state.results,
                            key = { index, item -> "${item.type.apiValue}:${item.id}:$index" }
                        ) { _, item ->
                            PosterCard(
                                item = item,
                                fillWidth = true,
                                showTitle = false,
                                showRatingBadge = false,
                                onClick = { openItem(item) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchShimmerGrid() {
    val brush = rememberNetflixShimmerBrush()
    Column(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .width(120.dp)
                .height(18.dp)
                .background(brush, RoundedCornerShape(4.dp))
        )
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 92.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            userScrollEnabled = false,
            modifier = Modifier.fillMaxSize()
        ) {
            items(12) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(2f / 3f)
                        .background(brush, NetflixDesignSystem.PosterShape)
                )
            }
        }
    }
}
