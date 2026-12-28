package com.aritraflix.app.ui.search

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aritraflix.app.domain.model.MediaType
import com.aritraflix.app.ui.components.PosterCard
import com.aritraflix.app.ui.theme.NetflixBg
import com.aritraflix.app.ui.theme.NetflixDivider
import com.aritraflix.app.ui.theme.NetflixRed
import com.aritraflix.app.ui.theme.NetflixSurface
import com.aritraflix.app.ui.theme.rememberAritraHaptics

@Composable
fun SearchScreen(
    onOpenDetail: (MediaType, String, String?) -> Unit,
    onOpenItem: ((com.aritraflix.app.domain.model.CatalogItem) -> Unit)? = null,
    viewModel: SearchViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val haptics = rememberAritraHaptics()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NetflixBg)
            .statusBarsPadding()
    ) {
        Text(
            text = "Search",
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
        )

        OutlinedTextField(
            value = state.query,
            onValueChange = viewModel::onQueryChanged,
            placeholder = { Text("Search movies & TV shows…") },
            leadingIcon = { Icon(Icons.Rounded.Search, null, tint = Color.White) },
            trailingIcon = {
                if (state.query.isNotEmpty()) {
                    IconButton(
                        onClick = {
                            haptics.lightTick()
                            viewModel.onQueryChanged("")
                        }
                    ) {
                        Icon(Icons.Rounded.Clear, "Clear", tint = Color.White)
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(50),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = NetflixSurface,
                unfocusedContainerColor = NetflixSurface,
                focusedBorderColor = NetflixRed,
                unfocusedBorderColor = NetflixDivider,
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
        )

        if (state.isSearching) {
            LinearProgressIndicator(
                color = NetflixRed,
                trackColor = Color.Transparent,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 6.dp)
            )
        } else {
            Spacer(Modifier.height(10.dp))
        }

        when {
            state.results.isEmpty() && state.isSearching -> {
                SearchShimmerGrid()
            }
            state.results.isEmpty() && !state.isSearching -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = if (state.query.trim().length < 2) "Type at least 2 characters to search movies & shows."
                        else "No matches found for \"${state.query.trim()}\".",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
            else -> {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 146.dp),
                    contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 120.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    itemsIndexed(
                        state.results,
                        key = { index, item -> "${item.type.apiValue}:${item.id}:$index" }
                    ) { _, item ->
                        PosterCard(
                            item = item,
                            fillWidth = true,
                            onClick = {
                                if (onOpenItem != null) onOpenItem(item)
                                else onOpenDetail(item.type, item.id, item.addonUrl)
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchShimmerGrid() {
    val transition = rememberInfiniteTransition(label = "searchShimmer")
    val alpha by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.72f,
        animationSpec = infiniteRepeatable(
            animation = tween(750),
            repeatMode = RepeatMode.Reverse
        ),
        label = "searchShimmerAlpha"
    )
    val tileColor = Color(0xFF1A1A22).copy(alpha = alpha)

    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 146.dp),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 120.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
        userScrollEnabled = false,
        modifier = Modifier.fillMaxSize()
    ) {
        items(6) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(2f / 3f)
                        .background(tileColor, RoundedCornerShape(24.dp))
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.76f)
                        .height(14.dp)
                        .background(tileColor, RoundedCornerShape(8.dp))
                )
            }
        }
    }
}
