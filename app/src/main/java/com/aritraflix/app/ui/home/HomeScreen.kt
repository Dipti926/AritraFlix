package com.aritraflix.app.ui.home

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
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = NetflixRed)
                }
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
                                    items(resumable, key = { "${it.mediaId}:${it.episodeId.orEmpty()}" }) { entry ->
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
                    items(state.rows, key = { it.id }) { row ->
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
                                items(row.items, key = { "${row.id}:${it.id}" }) { item ->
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
