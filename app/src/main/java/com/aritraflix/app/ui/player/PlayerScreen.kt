package com.aritraflix.app.ui.player

import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import android.media.AudioManager
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aritraflix.app.core.FormatUtils
import com.aritraflix.app.domain.model.DecoderMode
import com.aritraflix.app.engine.player.VlcPlayerController
import com.aritraflix.app.ui.components.SubtitleCustomizationDialog
import com.aritraflix.app.ui.theme.NetflixGreen
import com.aritraflix.app.ui.theme.NetflixRed
import com.aritraflix.app.ui.theme.NetflixSurface
import kotlinx.coroutines.delay
import org.videolan.libvlc.util.VLCVideoLayout

@Composable
fun PlayerScreen(
    onExit: () -> Unit,
    viewModel: PlayerViewModel = hiltViewModel()
) {
    val request by viewModel.activeRequest.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val torrentStats by viewModel.torrentStats.collectAsStateWithLifecycle()
    val expectedTorrentReqId by viewModel.expectedTorrentRequestId.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activity = context as? Activity
    val view = LocalView.current

    val req = request ?: run {
        LaunchedEffect(Unit) { onExit() }
        return
    }

    val controller = remember { VlcPlayerController(context, settings.subtitleStyle) }
    val playerState by controller.state.collectAsStateWithLifecycle()

    var showControls by remember { mutableStateOf(true) }
    var showTracksDialog by remember { mutableStateOf(false) }
    var showSubtitleStyleDialog by remember { mutableStateOf(false) }
    var showDecoderDialog by remember { mutableStateOf(false) }
    var gestureHudText by remember { mutableStateOf<String?>(null) }

    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val maxVolume = remember { audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }
    var volumeFraction by remember {
        mutableFloatStateOf(audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVolume.toFloat())
    }
    var brightnessFraction by remember {
        mutableFloatStateOf(activity?.window?.attributes?.screenBrightness?.takeIf { it >= 0f } ?: 0.55f)
    }

    val localSubtitlePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            controller.addExternalSubtitle(uri.toString(), selectNow = true)
        }
    }

    // Immersive fullscreen + landscape lock
    DisposableEffect(Unit) {
        val prevOrientation = activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        val window = activity?.window
        if (window != null) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            val insetsController = WindowCompat.getInsetsController(window, view)
            insetsController.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            insetsController.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            controller.release()
            activity?.requestedOrientation = prevOrientation
            if (window != null) {
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                WindowCompat.getInsetsController(window, view).show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    LaunchedEffect(req.stream.id) {
        viewModel.prepareStreamIfP2p(req)
    }

    val activeTorrentStats = if (expectedTorrentReqId > 0L && torrentStats.requestId == expectedTorrentReqId) {
        torrentStats
    } else {
        com.aritraflix.app.domain.model.TorrentStats(
            requestId = expectedTorrentReqId,
            isActive = req.stream.isP2p,
            statusText = if (req.stream.isP2p) "Starting P2P engine…" else ""
        )
    }

    val resolvedPlaybackUrl: String? = if (req.stream.isP2p) {
        activeTorrentStats.streamUrl
    } else {
        req.stream.url?.takeIf { it.startsWith("http://", true) || it.startsWith("https://", true) }
    }

    var videoLayoutRef by remember { mutableStateOf<VLCVideoLayout?>(null) }
    var attachedUrl by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(resolvedPlaybackUrl, videoLayoutRef) {
        val layout = videoLayoutRef ?: return@LaunchedEffect
        val url = resolvedPlaybackUrl ?: return@LaunchedEffect
        if (attachedUrl == url) return@LaunchedEffect
        attachedUrl = url
        controller.attachAndPrepare(
            layout = layout,
            url = url,
            headers = req.stream.requestHeaders,
            decoderMode = settings.decoderMode,
            startPositionMs = req.startPositionMs,
            externalSubtitles = req.externalSubtitles
        )
    }

    LaunchedEffect(playerState.positionMs, playerState.durationMs, playerState.isPlaying) {
        viewModel.onPlaybackProgress(req, playerState.positionMs, playerState.durationMs, playerState.isPlaying)
    }

    // Auto-hide controls & gesture badge
    LaunchedEffect(showControls, playerState.isPlaying) {
        if (showControls && playerState.isPlaying) {
            delay(4_500L)
            showControls = false
        }
    }
    LaunchedEffect(gestureHudText) {
        if (gestureHudText != null) {
            delay(1_100L)
            gestureHudText = null
        }
    }

    var hasExited by remember { mutableStateOf(false) }
    val exitPlayer: () -> Unit = {
        if (!hasExited) {
            hasExited = true
            viewModel.onClosePlayer(req, playerState.positionMs, playerState.durationMs)
            onExit()
        }
    }
    BackHandler(onBack = exitPlayer)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        // LibVLC video surface wrapped in lifecycle-safe Compose AndroidView
        AndroidView(
            factory = { ctx ->
                VLCVideoLayout(ctx).also { videoLayoutRef = it }
            },
            modifier = Modifier.fillMaxSize()
        )

        // Gesture overlay: tap toggles controls, double-tap seeks ±10s, vertical drag adjusts brightness (left) / volume (right)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = { showControls = !showControls },
                        onDoubleTap = { offset ->
                            if (offset.x < size.width / 2f) {
                                controller.seekRelative(-10_000L)
                                gestureHudText = "⏪ -10s"
                            } else {
                                controller.seekRelative(10_000L)
                                gestureHudText = "⏩ +10s"
                            }
                        }
                    )
                }
                .pointerInput(Unit) {
                    detectVerticalDragGestures { change, dragAmount ->
                        change.consume()
                        val delta = -dragAmount / (size.height.coerceAtLeast(1) * 0.75f)
                        if (change.position.x < size.width / 2f) {
                            brightnessFraction = (brightnessFraction + delta).coerceIn(0.05f, 1f)
                            activity?.window?.let { w ->
                                val lp = w.attributes
                                lp.screenBrightness = brightnessFraction
                                w.attributes = lp
                            }
                            gestureHudText = "Brightness ${(brightnessFraction * 100).toInt()}%"
                        } else {
                            volumeFraction = (volumeFraction + delta).coerceIn(0f, 1f)
                            val targetVol = (volumeFraction * maxVolume).toInt().coerceIn(0, maxVolume)
                            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetVol, 0)
                            gestureHudText = "Volume ${(volumeFraction * 100).toInt()}%"
                        }
                    }
                }
        )

        // P2P Pre-buffering Overlay (until local HTTP Range proxy hits threshold)
        if (req.stream.isP2p && resolvedPlaybackUrl == null && activeTorrentStats.errorMessage == null) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.85f))
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(32.dp)
                ) {
                    CircularProgressIndicator(color = NetflixRed, strokeWidth = 3.dp)
                    Spacer(Modifier.height(16.dp))
                    Text(req.title, style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(6.dp))
                    Text(activeTorrentStats.statusText.ifBlank { "Starting P2P engine…" }, color = Color.White.copy(alpha = 0.85f))
                    if (!settings.hideTorrentStats) {
                        Spacer(Modifier.height(10.dp))
                        LinearProgressIndicator(
                            progress = { (activeTorrentStats.bufferPercent / 100f).coerceIn(0f, 1f) },
                            color = NetflixRed,
                            trackColor = Color.White.copy(alpha = 0.2f),
                            modifier = Modifier.fillMaxWidth(0.5f)
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "${FormatUtils.formatSpeed(activeTorrentStats.downloadSpeedBps)} · ${activeTorrentStats.seeds} seeds · ${activeTorrentStats.peers} peers",
                            style = MaterialTheme.typography.bodyMedium,
                            color = NetflixGreen
                        )
                    }
                    Spacer(Modifier.height(18.dp))
                    TextButton(onClick = exitPlayer) {
                        Text("Cancel", color = Color.White)
                    }
                }
            }
        }

        // Error overlay
        val p2pDisabledErr = if (req.stream.isP2p && !settings.p2pEnabled) {
            "P2P streaming is turned off in Settings."
        } else null
        val invalidDirectErr = if (!req.stream.isP2p && resolvedPlaybackUrl == null) {
            "Invalid stream URL. Please choose another stream."
        } else null
        val err = p2pDisabledErr ?: activeTorrentStats.errorMessage ?: invalidDirectErr ?: playerState.errorMessage
        if (err != null) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.85f))
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(32.dp)) {
                    Text(err, color = Color.White, style = MaterialTheme.typography.bodyLarge)
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        TextButton(onClick = {
                            controller.switchDecoderMode(DecoderMode.SOFTWARE)
                            viewModel.onDecoderModeChanged(DecoderMode.SOFTWARE)
                        }) {
                            Text("Try Software Decode", color = NetflixRed, fontWeight = FontWeight.Bold)
                        }
                        TextButton(onClick = exitPlayer) {
                            Text("Close", color = Color.White)
                        }
                    }
                }
            }
        }

        // Buffering spinner during active playback
        if (resolvedPlaybackUrl != null && playerState.isBuffering && err == null) {
            CircularProgressIndicator(color = NetflixRed, modifier = Modifier.align(Alignment.Center))
        }

        // Gesture HUD badge (brightness / volume / seek)
        gestureHudText?.let { hud ->
            Surface(
                color = Color.Black.copy(alpha = 0.72f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(bottom = 110.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    if (hud.startsWith("Brightness")) Icon(Icons.Rounded.Brightness6, null, tint = Color.White, modifier = Modifier.size(16.dp))
                    if (hud.startsWith("Volume")) Icon(Icons.AutoMirrored.Rounded.VolumeUp, null, tint = Color.White, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(hud, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                }
            }
        }

        // Player Controls HUD
        AnimatedVisibility(
            visible = showControls && resolvedPlaybackUrl != null && err == null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Black.copy(alpha = 0.75f),
                            0.35f to Color.Transparent,
                            0.65f to Color.Transparent,
                            1f to Color.Black.copy(alpha = 0.85f)
                        )
                    )
            ) {
                // Top Bar
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                        .align(Alignment.TopCenter)
                ) {
                    IconButton(onClick = exitPlayer) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = Color.White)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(req.title, color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val metaLine = buildString {
                            req.subtitle?.let { append(it).append(" · ") }
                            append(if (playerState.activeDecoderIsHardware) "HW" else "SW")
                            if (playerState.fellBackToSoftware) append(" (auto fallback)")
                            if (req.stream.isP2p && activeTorrentStats.isActive && !settings.hideTorrentStats) {
                                append(" · ${FormatUtils.formatSpeed(activeTorrentStats.downloadSpeedBps)} · ${activeTorrentStats.seeds}s")
                            }
                        }
                        Text(metaLine, color = Color.White.copy(alpha = 0.78f), fontSize = 12.sp, maxLines = 1)
                    }
                    // In-player Decoder Toggle
                    Surface(
                        color = Color.White.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier.clickable { showDecoderDialog = true }
                    ) {
                        Text(
                            text = when (settings.decoderMode) {
                                DecoderMode.AUTO -> "AUTO"
                                DecoderMode.HARDWARE -> "HW"
                                DecoderMode.SOFTWARE -> "SW"
                            },
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                    IconButton(onClick = { showTracksDialog = true }) {
                        Icon(Icons.Rounded.Subtitles, "Tracks", tint = Color.White)
                    }
                    IconButton(onClick = { showSubtitleStyleDialog = true }) {
                        Icon(Icons.Rounded.Tune, "Subtitle Style", tint = Color.White)
                    }
                }

                // Center Play/Pause & Seek Buttons
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(32.dp),
                    modifier = Modifier.align(Alignment.Center)
                ) {
                    IconButton(onClick = { controller.seekRelative(-10_000L) }, modifier = Modifier.size(56.dp)) {
                        Icon(Icons.Rounded.FastRewind, "Rewind 10s", tint = Color.White, modifier = Modifier.size(36.dp))
                    }
                    IconButton(
                        onClick = {
                            if (playerState.isPlaying) {
                                viewModel.onPauseScrobble(req, playerState.positionMs, playerState.durationMs)
                            }
                            controller.togglePlayPause()
                        },
                        modifier = Modifier.size(68.dp)
                    ) {
                        Icon(
                            imageVector = if (playerState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = "Play/Pause",
                            tint = Color.White,
                            modifier = Modifier.size(52.dp)
                        )
                    }
                    IconButton(onClick = { controller.seekRelative(10_000L) }, modifier = Modifier.size(56.dp)) {
                        Icon(Icons.Rounded.FastForward, "Forward 10s", tint = Color.White, modifier = Modifier.size(36.dp))
                    }
                }

                // Bottom Seekbar
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp)
                ) {
                    val dur = playerState.durationMs.coerceAtLeast(1L)
                    Slider(
                        value = (playerState.positionMs.toFloat() / dur.toFloat()).coerceIn(0f, 1f),
                        onValueChange = { frac ->
                            controller.seekTo((frac * dur).toLong())
                        },
                        colors = SliderDefaults.colors(
                            thumbColor = NetflixRed,
                            activeTrackColor = NetflixRed,
                            inactiveTrackColor = Color.White.copy(alpha = 0.25f)
                        )
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(FormatUtils.formatDurationMs(playerState.positionMs), color = Color.White, fontSize = 12.sp)
                        Text(FormatUtils.formatDurationMs(playerState.durationMs), color = Color.White.copy(alpha = 0.78f), fontSize = 12.sp)
                    }
                }
            }
        }
    }

    // Decoder Mode Dialog
    if (showDecoderDialog) {
        AlertDialog(
            onDismissRequest = { showDecoderDialog = false },
            containerColor = NetflixSurface,
            title = { Text("Decoder Mode", color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    DecoderMode.entries.forEach { mode ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    viewModel.onDecoderModeChanged(mode)
                                    controller.switchDecoderMode(mode)
                                    showDecoderDialog = false
                                }
                                .padding(vertical = 6.dp)
                        ) {
                            RadioButton(
                                selected = settings.decoderMode == mode,
                                onClick = {
                                    viewModel.onDecoderModeChanged(mode)
                                    controller.switchDecoderMode(mode)
                                    showDecoderDialog = false
                                },
                                colors = RadioButtonDefaults.colors(selectedColor = NetflixRed)
                            )
                            Column {
                                Text(mode.label, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                Text(mode.description, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showDecoderDialog = false }) { Text("Close", color = Color.White) }
            }
        )
    }

    // Audio & Subtitle Tracks Dialog (embedded + external add-on + local .srt/.vtt picker)
    if (showTracksDialog) {
        AlertDialog(
            onDismissRequest = { showTracksDialog = false },
            containerColor = NetflixSurface,
            title = { Text("Audio & Subtitles", color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                LazyColumn(modifier = Modifier.height(300.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Audiotrack, null, tint = NetflixRed, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Audio Tracks", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                    itemsIndexed(
                        playerState.audioTracks,
                        key = { idx, t -> "a:${t.id}:$idx" }
                    ) { _, track ->
                        Text(
                            text = (if (track.isSelected) "● " else "○ ") + track.name,
                            color = if (track.isSelected) NetflixRed else Color.White,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    controller.selectAudioTrack(track.id)
                                    showTracksDialog = false
                                }
                                .padding(vertical = 6.dp, horizontal = 8.dp)
                        )
                    }
                    item {
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.ClosedCaption, null, tint = NetflixRed, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Embedded Subtitles", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                    itemsIndexed(
                        playerState.subtitleTracks,
                        key = { idx, t -> "s:${t.id}:$idx" }
                    ) { _, track ->
                        Text(
                            text = (if (track.isSelected) "● " else "○ ") + track.name,
                            color = if (track.isSelected) NetflixRed else Color.White,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    controller.selectSubtitleTrack(track.id)
                                    showTracksDialog = false
                                }
                                .padding(vertical = 6.dp, horizontal = 8.dp)
                        )
                    }
                    if (req.externalSubtitles.isNotEmpty()) {
                        item {
                            Spacer(Modifier.height(8.dp))
                            Text("Add-on Subtitles", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                        itemsIndexed(
                            req.externalSubtitles,
                            key = { idx, sub -> "ext:${sub.url}:$idx" }
                        ) { _, sub ->
                            Text(
                                text = "${sub.label} (${sub.language})",
                                color = Color.White.copy(alpha = 0.9f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        controller.addExternalSubtitle(sub.url, selectNow = true)
                                        showTracksDialog = false
                                    }
                                    .padding(vertical = 6.dp, horizontal = 8.dp)
                            )
                        }
                    }
                    item {
                        Spacer(Modifier.height(10.dp))
                        TextButton(onClick = { localSubtitlePicker.launch(arrayOf("*/*")) }) {
                            Text("Load Local .srt / .vtt File", color = NetflixRed, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showTracksDialog = false }) { Text("Close", color = Color.White) }
            }
        )
    }

    // In-player Subtitle Customization Overlay
    if (showSubtitleStyleDialog) {
        SubtitleCustomizationDialog(
            style = settings.subtitleStyle,
            onUpdate = { updated ->
                viewModel.onSubtitleStyleChanged(updated)
                controller.updateSubtitleStyle(updated, reloadStream = true)
            },
            onDismiss = { showSubtitleStyleDialog = false }
        )
    }
}
