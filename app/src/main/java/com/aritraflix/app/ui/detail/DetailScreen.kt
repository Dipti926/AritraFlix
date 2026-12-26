package com.aritraflix.app.ui.detail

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.PlaylistAddCheck
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.aritraflix.app.domain.model.MediaType
import com.aritraflix.app.domain.model.PlaybackRequest
import com.aritraflix.app.domain.model.StreamSelectionMode
import com.aritraflix.app.ui.components.HeroGradientOverlay
import com.aritraflix.app.ui.components.StreamSelectionBottomSheet
import com.aritraflix.app.ui.theme.NetflixBg
import com.aritraflix.app.ui.theme.NetflixDivider
import com.aritraflix.app.ui.theme.NetflixGreen
import com.aritraflix.app.ui.theme.NetflixRed
import com.aritraflix.app.ui.theme.NetflixSurface
import com.aritraflix.app.ui.theme.NetflixSurfaceElevated
import com.aritraflix.app.ui.theme.NetflixTextSecondary

@Composable
fun DetailScreen(
    mediaType: MediaType,
    mediaId: String,
    preferredAddonUrl: String?,
    onBack: () -> Unit,
    onPlay: (PlaybackRequest) -> Unit,
    viewModel: DetailViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()

    LaunchedEffect(mediaType, mediaId) {
        viewModel.load(mediaType, mediaId, preferredAddonUrl)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(NetflixBg)
    ) {
        when {
            state.isLoading -> {
                CircularProgressIndicator(color = NetflixRed, modifier = Modifier.align(Alignment.Center))
            }
            state.details == null -> {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.align(Alignment.Center).padding(32.dp)
                ) {
                    Text(state.errorMessage ?: "Title unavailable.", style = MaterialTheme.typography.bodyLarge)
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = onBack, colors = ButtonDefaults.buttonColors(containerColor = NetflixRed)) {
                        Text("Go Back")
                    }
                }
            }
            else -> {
                val details = state.details!!
                val activeSeasonObj = details.seasons.firstOrNull { it.seasonNumber == state.selectedSeason }
                    ?: details.seasons.firstOrNull()

                LazyColumn(
                    contentPadding = PaddingValues(bottom = 48.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    item(key = "header") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(300.dp)
                        ) {
                            AsyncImage(
                                model = details.backdropUrl ?: details.posterUrl,
                                contentDescription = details.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            HeroGradientOverlay(modifier = Modifier.fillMaxSize())
                            IconButton(
                                onClick = onBack,
                                modifier = Modifier
                                    .statusBarsPadding()
                                    .padding(10.dp)
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.55f))
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = Color.White)
                            }
                            if (!details.logoUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = details.logoUrl,
                                    contentDescription = details.title,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .padding(horizontal = 16.dp, vertical = 14.dp)
                                        .fillMaxWidth(0.65f)
                                        .height(60.dp)
                                )
                            } else {
                                Text(
                                    text = details.title,
                                    style = MaterialTheme.typography.displaySmall,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .padding(horizontal = 16.dp, vertical = 14.dp)
                                )
                            }
                        }
                    }

                    item(key = "meta") {
                        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                details.year?.let {
                                    Text("$it", fontSize = 13.sp, color = NetflixTextSecondary)
                                }
                                details.runtimeMinutes?.let {
                                    Text("${it}m", fontSize = 13.sp, color = NetflixTextSecondary)
                                }
                                details.rating?.takeIf { it > 0.0 }?.let {
                                    Text(
                                        String.format("%.1f ★", it),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = NetflixGreen
                                    )
                                }
                                if (details.isTmdbEnriched) {
                                    Surface(color = Color(0xFF01B4E4).copy(alpha = 0.2f), shape = RoundedCornerShape(4.dp)) {
                                        Text(
                                            "TMDB",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF01B4E4),
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                            }

                            Spacer(Modifier.height(14.dp))

                            // Play + Watched toggle
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    onClick = {
                                        val firstEp = if (details.type == MediaType.SERIES) activeSeasonObj?.episodes?.firstOrNull() else null
                                        viewModel.requestPlay(firstEp, onPlay)
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                                    shape = RoundedCornerShape(6.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, null)
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (details.type == MediaType.SERIES) "Play Ep 1" else "Play", fontWeight = FontWeight.Bold)
                                }

                                OutlinedButton(
                                    onClick = viewModel::toggleWatched,
                                    border = BorderStroke(1.dp, if (state.isWatched) NetflixGreen else NetflixDivider),
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Icon(
                                        imageVector = if (state.isWatched) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                        contentDescription = "Watched",
                                        tint = if (state.isWatched) NetflixGreen else Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (state.isWatched) "Watched" else "Watched?", color = Color.White)
                                }

                                val inAnyList = state.mediaPlaylistIds.isNotEmpty()
                                OutlinedButton(
                                    onClick = viewModel::openPlaylistSheet,
                                    border = BorderStroke(1.dp, if (inAnyList) NetflixRed else NetflixDivider),
                                    shape = RoundedCornerShape(6.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                                ) {
                                    Icon(
                                        imageVector = if (inAnyList) Icons.Rounded.PlaylistAddCheck else Icons.Rounded.PlaylistAdd,
                                        contentDescription = "Save to Playlist",
                                        tint = if (inAnyList) NetflixRed else Color.White,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }

                            Spacer(Modifier.height(10.dp))

                            // Direct Auto (Best Seed) vs Manual toggle on Detail Screen
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text("Stream mode:", style = MaterialTheme.typography.bodyMedium)
                                StreamSelectionMode.entries.forEach { mode ->
                                    val selected = settings.streamSelectionMode == mode
                                    FilterChip(
                                        selected = selected,
                                        onClick = { viewModel.setStreamSelectionMode(mode) },
                                        label = {
                                            Text(
                                                if (mode == StreamSelectionMode.AUTO_BEST_SEED) "Auto (Best Seed)" else "Manual",
                                                fontSize = 12.sp
                                            )
                                        },
                                        leadingIcon = if (selected) {
                                            { Icon(Icons.Rounded.Check, null, modifier = Modifier.size(14.dp)) }
                                        } else null,
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = NetflixRed,
                                            selectedLabelColor = Color.White,
                                            selectedLeadingIconColor = Color.White,
                                            containerColor = NetflixSurfaceElevated,
                                            labelColor = NetflixTextSecondary
                                        )
                                    )
                                }
                            }

                            state.toastMessage?.let { msg ->
                                Spacer(Modifier.height(6.dp))
                                Text(msg, fontSize = 12.sp, color = NetflixGreen)
                            }

                            if (details.description.isNotBlank()) {
                                Spacer(Modifier.height(12.dp))
                                Text(details.description, style = MaterialTheme.typography.bodyLarge, color = Color.White.copy(alpha = 0.9f))
                            }

                            if (details.genres.isNotEmpty()) {
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    "Genres: ${details.genres.joinToString(" · ")}",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }

                            if (details.director.isNotEmpty()) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "Director: ${details.director.joinToString(", ")}",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }

                            if (details.cast.isNotEmpty()) {
                                Spacer(Modifier.height(14.dp))
                                Text("Cast", style = MaterialTheme.typography.titleMedium)
                                Spacer(Modifier.height(8.dp))
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    itemsIndexed(
                                        details.cast,
                                        key = { idx, member -> "${member.name}:${member.role}:$idx" }
                                    ) { _, member ->
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            modifier = Modifier.width(82.dp)
                                        ) {
                                            Surface(
                                                color = NetflixSurfaceElevated,
                                                shape = CircleShape,
                                                modifier = Modifier.size(56.dp)
                                            ) {
                                                if (!member.profileUrl.isNullOrBlank()) {
                                                    AsyncImage(
                                                        model = member.profileUrl,
                                                        contentDescription = member.name,
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier.fillMaxSize()
                                                    )
                                                } else {
                                                    Box(contentAlignment = Alignment.Center) {
                                                        Text(
                                                            member.name.take(1).uppercase(),
                                                            color = Color.White,
                                                            fontWeight = FontWeight.Bold
                                                        )
                                                    }
                                                }
                                            }
                                            Spacer(Modifier.height(4.dp))
                                            Text(
                                                member.name,
                                                fontSize = 11.sp,
                                                color = Color.White,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (member.role.isNotBlank()) {
                                                Text(
                                                    member.role,
                                                    fontSize = 10.sp,
                                                    color = NetflixTextSecondary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Season & Episode picker for TV series
                    if (details.type == MediaType.SERIES && details.seasons.isNotEmpty()) {
                        item(key = "seasons") {
                            Column(modifier = Modifier.padding(top = 18.dp)) {
                                Text(
                                    "Episodes",
                                    style = MaterialTheme.typography.titleLarge,
                                    modifier = Modifier.padding(horizontal = 16.dp)
                                )
                                Spacer(Modifier.height(8.dp))
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    itemsIndexed(
                                        details.seasons,
                                        key = { idx, s -> "${s.seasonNumber}:$idx" }
                                    ) { _, s ->
                                        val selected = s.seasonNumber == (activeSeasonObj?.seasonNumber ?: 1)
                                        FilterChip(
                                            selected = selected,
                                            onClick = { viewModel.selectSeason(s.seasonNumber) },
                                            label = { Text("Season ${s.seasonNumber}") },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = Color.White,
                                                selectedLabelColor = Color.Black,
                                                containerColor = NetflixSurfaceElevated,
                                                labelColor = Color.White
                                            )
                                        )
                                    }
                                }
                                Spacer(Modifier.height(8.dp))
                            }
                        }

                        itemsIndexed(
                            activeSeasonObj?.episodes.orEmpty(),
                            key = { idx, ep -> "${ep.id}:$idx" }
                        ) { _, ep ->
                            Surface(
                                color = NetflixSurface,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 5.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { viewModel.requestPlay(ep, onPlay) }
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(120.dp)
                                            .height(68.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(NetflixSurfaceElevated)
                                    ) {
                                        AsyncImage(
                                            model = ep.thumbnailUrl ?: details.backdropUrl ?: details.posterUrl,
                                            contentDescription = ep.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                        Icon(
                                            Icons.Rounded.PlayArrow,
                                            null,
                                            tint = Color.White,
                                            modifier = Modifier
                                                .align(Alignment.Center)
                                                .size(28.dp)
                                                .background(Color.Black.copy(alpha = 0.55f), CircleShape)
                                                .padding(4.dp)
                                        )
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            "${ep.episodeNumber}. ${ep.title}",
                                            style = MaterialTheme.typography.titleMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (ep.overview.isNotBlank()) {
                                            Spacer(Modifier.height(3.dp))
                                            Text(
                                                ep.overview,
                                                style = MaterialTheme.typography.bodyMedium,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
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

        if (state.showStreamSheet) {
            val titleLabel = state.activeEpisodeForStreams?.let {
                "${state.details?.title.orEmpty()} · ${it.codeLabel}"
            } ?: state.details?.title.orEmpty()
            StreamSelectionBottomSheet(
                title = titleLabel,
                streams = state.streams,
                addonStatuses = state.addonStreamStatuses,
                isLoading = state.isLoadingStreams,
                onSelectStream = { stream -> viewModel.selectManualStream(stream, onPlay) },
                onDismiss = viewModel::dismissStreamSheet
            )
        }

        if (state.showPlaylistSheet) {
            var newPlaylistName by remember { mutableStateOf("") }
            AlertDialog(
                onDismissRequest = viewModel::dismissPlaylistSheet,
                containerColor = NetflixSurfaceElevated,
                shape = RoundedCornerShape(24.dp),
                title = { Text("Save to Playlist", color = Color.White, fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "Playlists sync locally with Nuvio Library and push to connected Trakt & Simkl profiles.",
                            fontSize = 12.sp,
                            color = NetflixTextSecondary
                        )
                        state.playlists.forEach { playlist ->
                            val checked = playlist.id in state.mediaPlaylistIds
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { viewModel.toggleInPlaylist(playlist.id) }
                                    .padding(vertical = 4.dp)
                            ) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = { viewModel.toggleInPlaylist(playlist.id) },
                                    colors = CheckboxDefaults.colors(checkedColor = NetflixRed)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(playlist.name, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                    Text("${playlist.items.size} items", color = NetflixTextSecondary, fontSize = 11.sp)
                                }
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedTextField(
                                value = newPlaylistName,
                                onValueChange = { newPlaylistName = it },
                                placeholder = { Text("New playlist…", fontSize = 13.sp) },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                onClick = {
                                    val trimmed = newPlaylistName.trim()
                                    if (trimmed.isNotBlank()) {
                                        viewModel.createPlaylistAndAdd(trimmed)
                                        newPlaylistName = ""
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = NetflixRed, contentColor = Color.White),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("Add", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = viewModel::dismissPlaylistSheet) {
                        Text("Done", color = NetflixRed, fontWeight = FontWeight.Bold)
                    }
                }
            )
        }
    }
}
