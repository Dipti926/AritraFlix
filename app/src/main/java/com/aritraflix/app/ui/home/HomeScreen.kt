package com.aritraflix.app.ui.home

import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
    viewModel: HomeViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val progressList by viewModel.continueWatching.collectAsStateWithLifecycle()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(NetflixBg)
    ) {
        when {
            state.isLoading && state.rows.isEmpty() -> {
                HomeSkeleton()
            }
            else -> {
                LazyColumn(
                    contentPadding = PaddingValues(bottom = 100.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    // Full-bleed Netflix-style Hero Billboard Banner
                    state.heroItem?.let { hero ->
                        item(key = "hero") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(470.dp)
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
                                        .padding(horizontal = 16.dp, vertical = 10.dp)
                                ) {
                                    BrandWordmark()
                                    IconButton(onClick = viewModel::refresh) {
                                        Icon(Icons.Rounded.Refresh, "Refresh", tint = Color.White)
                                    }
                                }

                                Column(
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .fillMaxWidth()
                                        .padding(horizontal = 18.dp, vertical = 18.dp)
                                ) {
                                    if (!hero.logoUrl.isNullOrBlank()) {
                                        AsyncImage(
                                            model = hero.logoUrl,
                                            contentDescription = hero.title,
                                            contentScale = ContentScale.Fit,
                                            modifier = Modifier
                                                .fillMaxWidth(0.68f)
                                                .height(64.dp)
                                        )
                                    } else {
                                        Text(
                                            text = hero.title,
                                            style = MaterialTheme.typography.displaySmall,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(Modifier.height(8.dp))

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
                                        Spacer(Modifier.height(8.dp))
                                        Text(
                                            text = hero.description,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = Color.White.copy(alpha = 0.86f),
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    Spacer(Modifier.height(14.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        Button(
                                            onClick = { onQuickPlay(hero.type, hero.id, hero.addonUrl) },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = Color.White,
                                                contentColor = Color.Black
                                            ),
                                            shape = RoundedCornerShape(6.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(Icons.Rounded.PlayArrow, null)
                                            Spacer(Modifier.width(6.dp))
                                            Text("Play", fontWeight = FontWeight.Bold)
                                        }
                                        OutlinedButton(
                                            onClick = { onOpenDetail(hero.type, hero.id, hero.addonUrl) },
                                            colors = ButtonDefaults.outlinedButtonColors(
                                                containerColor = Color.White.copy(alpha = 0.16f),
                                                contentColor = Color.White
                                            ),
                                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.28f)),
                                            shape = RoundedCornerShape(6.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(Icons.Rounded.Info, null)
                                            Spacer(Modifier.width(6.dp))
                                            Text("More Info", fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Continue Watching row (backed by Room watch progress)
                    val resumable = progressList.filter { it.progressFraction in 0.02f..0.95f }
                    if (resumable.isNotEmpty()) {
                        item(key = "continue") {
                            Column(modifier = Modifier.padding(top = 12.dp)) {
                                Text(
                                    text = "Continue Watching",
                                    style = MaterialTheme.typography.titleLarge,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                                )
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    itemsIndexed(
                                        resumable,
                                        key = { idx, entry -> "${entry.mediaId}:${entry.episodeId.orEmpty()}:$idx" }
                                    ) { _, entry ->
                                        PosterCard(
                                            item = CatalogItem(
                                                id = entry.mediaId,
                                                type = entry.mediaType,
                                                title = entry.title,
                                                posterUrl = entry.posterUrl
                                            ),
                                            progressFraction = entry.progressFraction,
                                            onClick = { onOpenDetail(entry.mediaType, entry.mediaId, null) }
                                        )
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
                        Column(modifier = Modifier.padding(top = 18.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = row.title,
                                    style = MaterialTheme.typography.titleLarge,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = row.addonName,
                                    fontSize = 11.sp,
                                    color = NetflixTextSecondary
                                )
                            }
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                itemsIndexed(
                                    row.items,
                                    key = { iIdx, item -> "${row.id}:${item.id}:$iIdx" }
                                ) { _, item ->
                                    PosterCard(
                                        item = item,
                                        onClick = { onOpenDetail(item.type, item.id, item.addonUrl) }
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
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Spacer(Modifier.height(16.dp))
                                Button(
                                    onClick = viewModel::refresh,
                                    colors = ButtonDefaults.buttonColors(containerColor = NetflixRed)
                                ) {
                                    Text("Retry")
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
private fun MetadataTag(label: String) {
    Surface(
        color = Color.White.copy(alpha = 0.14f),
        shape = RoundedCornerShape(4.dp)
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = Color.White,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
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
    val shimmer = Color(0xFF242424).copy(alpha = alpha)

    Column(modifier = Modifier.fillMaxSize().background(NetflixBg)) {
        // Hero placeholder
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(440.dp)
                .background(shimmer)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                BrandWordmark()
            }
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(18.dp)
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(0.58f)
                        .height(28.dp)
                        .background(Color.White.copy(alpha = 0.08f * alpha), RoundedCornerShape(6.dp))
                )
                Box(
                    Modifier
                        .fillMaxWidth(0.82f)
                        .height(14.dp)
                        .background(Color.White.copy(alpha = 0.06f * alpha), RoundedCornerShape(4.dp))
                )
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(
                        Modifier
                            .weight(1f)
                            .height(40.dp)
                            .background(Color.White.copy(alpha = 0.12f * alpha), RoundedCornerShape(6.dp))
                    )
                    Box(
                        Modifier
                            .weight(1f)
                            .height(40.dp)
                            .background(Color.White.copy(alpha = 0.08f * alpha), RoundedCornerShape(6.dp))
                    )
                }
            }
        }

        // Poster carousel placeholders
        repeat(2) {
            Column(modifier = Modifier.padding(top = 20.dp)) {
                Box(
                    Modifier
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .width(160.dp)
                        .height(18.dp)
                        .background(shimmer, RoundedCornerShape(4.dp))
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(horizontal = 16.dp)
                ) {
                    repeat(4) {
                        Box(
                            Modifier
                                .width(122.dp)
                                .height(183.dp)
                                .background(shimmer, RoundedCornerShape(8.dp))
                        )
                    }
                }
            }
        }
    }
}
