package com.aritraflix.app.ui.player

import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect
import android.media.AudioManager
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aritraflix.app.core.Constants
import com.aritraflix.app.core.FormatUtils
import com.aritraflix.app.domain.model.DecoderMode
import com.aritraflix.app.domain.model.NightMode
import com.aritraflix.app.domain.model.PlaybackMediaInfo
import com.aritraflix.app.domain.model.TorrentStats
import com.aritraflix.app.domain.model.VideoScaleMode
import com.aritraflix.app.engine.player.SubtitleCue
import com.aritraflix.app.engine.player.SubtitleCueParser
import com.aritraflix.app.engine.player.VlcOptionsBuilder
import com.aritraflix.app.engine.player.VlcPlayerController
import com.aritraflix.app.ui.theme.NetflixDivider
import com.aritraflix.app.ui.theme.NetflixGreen
import com.aritraflix.app.ui.theme.NetflixRed
import com.aritraflix.app.ui.theme.NetflixSurface
import com.aritraflix.app.ui.theme.NetflixTextSecondary
import kotlinx.coroutines.delay
import org.videolan.libvlc.util.VLCVideoLayout
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class PanelTab(val label: String) {
    AUDIO("Audio"),
    SYNC("Sync"),
    PICTURE("Picture")
}

private enum class DragAxis { NONE, HORIZONTAL_SEEK, LEFT_BRIGHTNESS, RIGHT_VOLUME }

@Composable
fun PlayerScreen(
    onExit: () -> Unit,
    viewModel: PlayerViewModel = hiltViewModel()
) {
    val request by viewModel.activeRequest.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val torrentStats by viewModel.torrentStats.collectAsStateWithLifecycle()
    val expectedTorrentReqId by viewModel.expectedTorrentRequestId.collectAsStateWithLifecycle()
    val resumeState by viewModel.resumeState.collectAsStateWithLifecycle()
    val subtitleStyle by viewModel.subtitleStyle.collectAsStateWithLifecycle()
    val overlayCues by viewModel.overlayCues.collectAsStateWithLifecycle()
    val availableExternalSubtitles by viewModel.availableExternalSubtitles.collectAsStateWithLifecycle()
    val selectedExternalSubtitleUrl by viewModel.selectedExternalSubtitleUrl.collectAsStateWithLifecycle()
    val isLoadingExternalSubtitles by viewModel.isLoadingExternalSubtitles.collectAsStateWithLifecycle()
    val hasLoadedResume by viewModel.hasLoadedResume.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activity = context as? Activity
    val view = LocalView.current
    val haptic = LocalHapticFeedback.current

    val req = request ?: run {
        LaunchedEffect(Unit) { onExit() }
        return
    }

    LaunchedEffect(req.mediaId, req.episodeId) {
        viewModel.loadResumeStateFor(req)
    }

    val controller = remember {
        VlcPlayerController(
            context = context,
            subtitleStyle = subtitleStyle,
            initialNightMode = settings.nightMode,
            initialAmplificationDb = if (settings.keepAudioAmplification) settings.audioAmplificationDb else 0,
            initialVideoScaleMode = settings.videoScaleMode,
            videoBufferSizeMb = settings.videoBufferSizeMb,
            audioPassthrough = settings.audioPassthrough,
            audioDecoderMode = settings.audioDecoderMode,
            preferredAudioLanguage = settings.preferredAudioLanguage,
            preferredSubtitleLanguage = settings.preferredSubtitleLanguage
        )
    }
    val playerState by controller.state.collectAsStateWithLifecycle()
    val seekStepMs = (settings.seekIntervalSeconds.coerceIn(5, 30) * 1000L)
    var hasAutoSkippedIntro by remember(req.mediaId, req.episodeId) { mutableStateOf(false) }

    // Apply restored per-title Night Mode, Dialogue Amplification & subtitle delay once loaded (never reloads stream)
    LaunchedEffect(hasLoadedResume) {
        if (hasLoadedResume) {
            resumeState?.nightMode?.let { controller.setNightMode(it) }
            resumeState?.audioAmplificationDb?.let { controller.setAudioAmplificationDb(it) }
            controller.setSubtitleDelayMs(subtitleStyle.delayMs)
        }
    }

    // Suppress LibVLC flat SPU draw whenever Compose StyledSubtitleOverlay renders active SRT/VTT/ASS cues
    LaunchedEffect(overlayCues) {
        controller.setComposeOverlayActive(overlayCues.isNotEmpty())
    }

    // Event-driven Auto-Skip Intro (piggybacks on existing LibVLC position updates, zero timers)
    LaunchedEffect(playerState.positionMs, settings.autoSkipIntro, settings.skipIntroDurationSeconds) {
        if (settings.autoSkipIntro && !hasAutoSkippedIntro && req.episodeId != null) {
            val pos = playerState.positionMs
            val introMs = settings.skipIntroDurationSeconds.coerceIn(10, 180) * 1000L
            if (pos in 2_000L..12_000L && playerState.durationMs > introMs + 60_000L) {
                hasAutoSkippedIntro = true
                controller.seekTo(introMs)
            }
        }
    }

    // Live GPU picture settings (brightness, contrast, saturation — applied instantly on TextureView!)
    var pictureBrightness by remember { mutableFloatStateOf(settings.videoBrightness) }
    var pictureContrast by remember { mutableFloatStateOf(settings.videoContrast) }
    var pictureSaturation by remember { mutableFloatStateOf(settings.videoSaturation) }

    // Sync persisted audio, aspect, and picture preferences once DataStore emits
    var hasSyncedInitialPrefs by remember { mutableStateOf(false) }
    LaunchedEffect(
        settings.nightMode,
        settings.audioAmplificationDb,
        settings.keepAudioAmplification,
        settings.videoScaleMode,
        settings.videoBrightness,
        settings.videoContrast,
        settings.videoSaturation
    ) {
        if (!hasSyncedInitialPrefs) {
            controller.setNightMode(settings.nightMode)
            controller.setAudioAmplificationDb(
                if (settings.keepAudioAmplification) settings.audioAmplificationDb else 0
            )
            controller.setVideoScaleMode(settings.videoScaleMode)
            pictureBrightness = settings.videoBrightness
            pictureContrast = settings.videoContrast
            pictureSaturation = settings.videoSaturation
            hasSyncedInitialPrefs = true
        }
    }

    var showControls by remember { mutableStateOf(true) }
    var controlsInteractionTick by remember { mutableIntStateOf(0) }
    var showAudioPanel by remember { mutableStateOf(false) }
    var activePanelTab by remember { mutableStateOf(PanelTab.AUDIO) }
    var showTracksDialog by remember { mutableStateOf(false) }
    var showSubtitleStyleDialog by remember { mutableStateOf(false) }
    var styleAdjustPreviewTick by remember { mutableIntStateOf(0) }
    var showStylePreviewCue by remember { mutableStateOf(false) }
    var showDecoderDialog by remember { mutableStateOf(false) }
    var showStreamInfoDialog by remember { mutableStateOf(false) }
    var liveMediaInfo by remember { mutableStateOf<PlaybackMediaInfo?>(null) }
    var gestureHudText by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(styleAdjustPreviewTick) {
        if (styleAdjustPreviewTick > 0) {
            showStylePreviewCue = true
            delay(2_200L)
            showStylePreviewCue = false
        }
    }

    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val maxVolume = remember { audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }
    var volumeFraction by remember {
        mutableFloatStateOf(audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVolume.toFloat())
    }
    var brightnessFraction by remember {
        mutableFloatStateOf(activity?.window?.attributes?.screenBrightness?.takeIf { it >= 0f } ?: 0.55f)
    }

    // Horizontal drag-seek live preview state
    var isDragSeeking by remember { mutableStateOf(false) }
    var dragSeekStartPosMs by remember { mutableLongStateOf(0L) }
    var dragSeekTargetPosMs by remember { mutableLongStateOf(0L) }
    var dragSeekDeltaMs by remember { mutableLongStateOf(0L) }

    val localSubtitlePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            val uriStr = uri.toString()
            viewModel.loadExternalSubtitleCues(
                url = uriStr,
                persistUrl = true,
                request = req,
                onFallbackToNative = {
                    controller.setComposeOverlayActive(false)
                    controller.addExternalSubtitle(uriStr, selectNow = true)
                }
            )
        }
    }

    // Observe lifecycle so player pauses, clears WakeLock, and restores system brightness on ON_STOP/ON_DESTROY
    val lifecycleOwner = LocalLifecycleOwner.current
    var isPlayerInForeground by remember { mutableStateOf(true) }
    var isAdjustingVerticalGesture by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner, activity) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START, Lifecycle.Event.ON_RESUME -> {
                    isPlayerInForeground = true
                }
                Lifecycle.Event.ON_STOP -> {
                    isPlayerInForeground = false
                    controller.pause()
                    activity?.window?.let { w ->
                        w.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                        restoreSystemBrightness(activity)
                    }
                }
                Lifecycle.Event.ON_DESTROY -> {
                    restoreSystemBrightness(activity)
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Immersive fullscreen + landscape lock + guaranteed system brightness restore on exit
    DisposableEffect(Unit) {
        val prevOrientation = activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        val window = activity?.window
        if (window != null) {
            val insetsController = WindowCompat.getInsetsController(window, view)
            insetsController.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            insetsController.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            controller.release()
            restoreSystemBrightness(activity)
            activity?.requestedOrientation = prevOrientation
            if (window != null) {
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                WindowCompat.getInsetsController(window, view).show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    // Keep screen on ONLY while actively playing in the foreground (battery-safe!)
    LaunchedEffect(playerState.isPlaying, isPlayerInForeground) {
        val window = activity?.window ?: return@LaunchedEffect
        if (playerState.isPlaying && isPlayerInForeground) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    LaunchedEffect(showControls) {
        controller.setControlsVisible(showControls)
    }

    LaunchedEffect(req.stream.id) {
        viewModel.prepareStreamIfP2p(req)
    }

    val activeTorrentStats = if (expectedTorrentReqId > 0L && torrentStats.requestId == expectedTorrentReqId) {
        torrentStats
    } else {
        TorrentStats(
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

    LaunchedEffect(resolvedPlaybackUrl, videoLayoutRef, hasLoadedResume) {
        if (!hasLoadedResume) return@LaunchedEffect
        val layout = videoLayoutRef ?: return@LaunchedEffect
        val url = resolvedPlaybackUrl ?: return@LaunchedEffect
        if (attachedUrl == url) return@LaunchedEffect
        attachedUrl = url
        val saved = resumeState
        val useOverlay = saved?.selectedExternalSubtitleUrl != null
        controller.attachAndPrepare(
            layout = layout,
            url = url,
            headers = req.stream.requestHeaders,
            decoderMode = settings.decoderMode,
            startPositionMs = req.startPositionMs,
            externalSubtitles = availableExternalSubtitles,
            initialAudioTrackId = saved?.selectedAudioTrackId,
            initialAudioTrackName = saved?.selectedAudioTrackName,
            initialSubtitleTrackId = if (useOverlay) -1 else saved?.selectedSubtitleTrackId,
            initialSubtitleTrackName = if (useOverlay) null else saved?.selectedSubtitleTrackName,
            initialAudioDelayMs = saved?.audioDelayMs ?: 0L
        )
    }

    LaunchedEffect(playerState.positionMs, playerState.durationMs, playerState.isPlaying) {
        viewModel.onPlaybackProgress(req, playerState.positionMs, playerState.durationMs, playerState.isPlaying)
    }

    // Live polling of codec/bitrate/resolution/P2P stats ONLY while Stream Info dialog is open in foreground
    LaunchedEffect(showStreamInfoDialog, isPlayerInForeground, activeTorrentStats, playerState.activeDecoderIsHardware) {
        while (showStreamInfoDialog && isPlayerInForeground) {
            liveMediaInfo = controller.readMediaInfo(req, activeTorrentStats)
            delay(1_000L)
        }
    }

    // Auto-hide controls after 3 seconds of inactivity (never hide while Audio/Sync/Picture panel, Subtitle drawer, or Info is open)
    LaunchedEffect(showControls, playerState.isPlaying, showAudioPanel, showSubtitleStyleDialog, showStreamInfoDialog, controlsInteractionTick) {
        if (showControls && playerState.isPlaying && !showAudioPanel && !showSubtitleStyleDialog && !showStreamInfoDialog) {
            delay(Constants.PLAYER_CONTROLS_AUTOHIDE_MS)
            showControls = false
        }
    }
    LaunchedEffect(gestureHudText, isDragSeeking, isAdjustingVerticalGesture) {
        if (gestureHudText != null && !isDragSeeking && !isAdjustingVerticalGesture) {
            delay(1_100L)
            gestureHudText = null
        }
    }

    var hasExited by remember { mutableStateOf(false) }
    val exitPlayer: () -> Unit = {
        if (!hasExited) {
            hasExited = true
            restoreSystemBrightness(activity)
            viewModel.onClosePlayer(req, playerState.positionMs, playerState.durationMs)
            onExit()
        }
    }
    BackHandler {
        when {
            showStreamInfoDialog -> showStreamInfoDialog = false
            showSubtitleStyleDialog -> showSubtitleStyleDialog = false
            showAudioPanel -> showAudioPanel = false
            else -> exitPlayer()
        }
    }

    // Build real-time GPU RenderEffect for Brightness / Contrast / Saturation (applied directly on VLCVideoLayout TextureView!)
    val isNeutralPicture by remember(pictureBrightness, pictureContrast, pictureSaturation) {
        derivedStateOf {
            abs(pictureBrightness - 1f) < 0.01f &&
                abs(pictureContrast - 1f) < 0.01f &&
                abs(pictureSaturation - 1f) < 0.01f
        }
    }
    val nativeColorMatrixEffect: RenderEffect? = remember(pictureBrightness, pictureContrast, pictureSaturation, isNeutralPicture) {
        if (isNeutralPicture) null
        else {
            val mat = ColorMatrix(VlcOptionsBuilder.buildVideoColorMatrix(pictureBrightness, pictureContrast, pictureSaturation))
            RenderEffect.createColorFilterEffect(ColorMatrixColorFilter(mat))
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .clipToBounds()
    ) {
        val density = LocalDensity.current
        val screenWPx = with(density) { maxWidth.toPx().toInt() }.coerceAtLeast(1)
        val screenHPx = with(density) { maxHeight.toPx().toInt() }.coerceAtLeast(1)

        // Guaranteed proportional (scaleX == scaleY, zero stretch!) viewport scale for Fit/Fill/Zoom/Auto
        val targetScale = VlcOptionsBuilder.computeViewportScaleMultiplier(
            requested = playerState.videoScaleMode,
            videoWidth = playerState.videoWidth,
            videoHeight = playerState.videoHeight,
            screenWidth = screenWPx,
            screenHeight = screenHPx
        )
        val animatedScale by animateFloatAsState(
            targetValue = targetScale,
            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
            label = "videoAspectScale"
        )

        // LibVLC TextureView video surface isolated so subtitle style edits never recompose it
        VlcVideoSurface(
            onLayoutCreated = { videoLayoutRef = it },
            animatedScale = animatedScale,
            nativeColorMatrixEffect = nativeColorMatrixEffect
        )

        // Gesture overlay: tap = controls, double-tap = ±10s, horizontal drag = smooth seek, vertical left = brightness, vertical right = volume
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(showAudioPanel, playerState.durationMs) {
                    detectTapGestures(
                        onTap = {
                            if (showAudioPanel) showAudioPanel = false
                            else {
                                showControls = !showControls
                                if (showControls) controlsInteractionTick += 1
                            }
                        },
                        onDoubleTap = { offset ->
                            if (showAudioPanel) return@detectTapGestures
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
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
                .pointerInput(showAudioPanel, playerState.durationMs) {
                    var axis = DragAxis.NONE
                    var accumX = 0f
                    var accumY = 0f
                    detectDragGestures(
                        onDragStart = { startOffset ->
                            axis = DragAxis.NONE
                            accumX = 0f
                            accumY = 0f
                            dragSeekStartPosMs = playerState.positionMs
                            dragSeekTargetPosMs = playerState.positionMs
                            dragSeekDeltaMs = 0L
                            if (startOffset.x < size.width / 2f) {
                                brightnessFraction = readInitialBrightness(activity, context)
                            }
                        },
                        onDrag = { change, dragAmount ->
                            if (showAudioPanel) return@detectDragGestures
                            change.consume()
                            accumX += dragAmount.x
                            accumY += dragAmount.y
                            if (axis == DragAxis.NONE && (abs(accumX) > 14f || abs(accumY) > 14f)) {
                                axis = when {
                                    abs(accumX) > abs(accumY) * 1.15f -> {
                                        isDragSeeking = true
                                        DragAxis.HORIZONTAL_SEEK
                                    }
                                    change.position.x < size.width / 2f -> {
                                        isAdjustingVerticalGesture = true
                                        DragAxis.LEFT_BRIGHTNESS
                                    }
                                    else -> {
                                        isAdjustingVerticalGesture = true
                                        DragAxis.RIGHT_VOLUME
                                    }
                                }
                            }
                            when (axis) {
                                DragAxis.HORIZONTAL_SEEK -> {
                                    val dur = playerState.durationMs.coerceAtLeast(1L)
                                    // Full screen width drag = 180 seconds (3 minutes) proportional smooth scrubbing
                                    val msPerPx = 180_000f / size.width.coerceAtLeast(1)
                                    val delta = (accumX * msPerPx).toLong()
                                    val target = (dragSeekStartPosMs + delta).coerceIn(0L, dur)
                                    dragSeekTargetPosMs = target
                                    dragSeekDeltaMs = target - dragSeekStartPosMs
                                    gestureHudText = "${VlcOptionsBuilder.formatSeekDeltaMs(dragSeekDeltaMs)}  →  ${FormatUtils.formatDurationMs(target)}"
                                }
                                DragAxis.LEFT_BRIGHTNESS -> {
                                    brightnessFraction = VlcOptionsBuilder.computeNextBrightness(
                                        currentBrightness = brightnessFraction,
                                        dragDeltaY = dragAmount.y,
                                        screenHeightPx = size.height
                                    )
                                    activity?.window?.let { w ->
                                        val lp = w.attributes
                                        lp.screenBrightness = brightnessFraction
                                        w.attributes = lp
                                    }
                                    gestureHudText = "Brightness ${(brightnessFraction * 100f).roundToInt().coerceIn(0, 100)}%"
                                }
                                DragAxis.RIGHT_VOLUME -> {
                                    val delta = -dragAmount.y / (size.height.coerceAtLeast(1) * 0.72f)
                                    volumeFraction = (volumeFraction + delta).coerceIn(0f, 1f)
                                    val targetVol = (volumeFraction * maxVolume).toInt().coerceIn(0, maxVolume)
                                    audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetVol, 0)
                                    gestureHudText = "Volume ${(volumeFraction * 100).toInt()}%"
                                }
                                DragAxis.NONE -> Unit
                            }
                        },
                        onDragEnd = {
                            if (axis == DragAxis.HORIZONTAL_SEEK && abs(dragSeekDeltaMs) >= 500L) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                controller.seekTo(dragSeekTargetPosMs)
                            }
                            isDragSeeking = false
                            isAdjustingVerticalGesture = false
                            axis = DragAxis.NONE
                        },
                        onDragCancel = {
                            isDragSeeking = false
                            isAdjustingVerticalGesture = false
                            axis = DragAxis.NONE
                        }
                    )
                }
        )

        // Live Compose subtitle overlay collecting unified PlayerViewModel.subtitleStyle StateFlow
        val activeCue by remember(overlayCues, playerState.positionMs, subtitleStyle.delayMs) {
            derivedStateOf {
                if (overlayCues.isEmpty()) null
                else SubtitleCueParser.findActiveCue(
                    cues = overlayCues,
                    positionMs = playerState.positionMs,
                    delayMs = subtitleStyle.delayMs
                )
            }
        }
        val displayCue = activeCue ?: if (showSubtitleStyleDialog && showStylePreviewCue) {
            remember { SubtitleCue(0L, 1L, "We'll always have Paris.") }
        } else {
            null
        }
        if (overlayCues.isNotEmpty() || displayCue != null) {
            StyledSubtitleOverlay(
                cue = displayCue,
                style = subtitleStyle,
                controlsVisible = showControls && !showAudioPanel && !showSubtitleStyleDialog
            )
        }

        // P2P Pre-buffering Overlay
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
                    Text(req.title, style = MaterialTheme.typography.titleLarge, color = Color.White)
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
        if (resolvedPlaybackUrl != null && playerState.isBuffering && err == null && !showAudioPanel) {
            CircularProgressIndicator(color = NetflixRed, modifier = Modifier.align(Alignment.Center))
        }

        // Gesture HUD badge (drag seek / brightness / volume / aspect)
        gestureHudText?.let { hud ->
            Surface(
                color = Color.Black.copy(alpha = 0.82f),
                shape = RoundedCornerShape(50),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(bottom = 110.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
                ) {
                    if (hud.startsWith("Brightness")) Icon(Icons.Rounded.Brightness6, null, tint = Color.White, modifier = Modifier.size(16.dp))
                    if (hud.startsWith("Volume")) Icon(Icons.AutoMirrored.Rounded.VolumeUp, null, tint = Color.White, modifier = Modifier.size(16.dp))
                    if (hud.startsWith("Aspect")) Icon(Icons.Rounded.AspectRatio, null, tint = Color.White, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(hud, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
            }
        }

        // Player Controls HUD (auto-hides in 3 seconds!)
        AnimatedVisibility(
            visible = showControls && !showAudioPanel && !showSubtitleStyleDialog && resolvedPlaybackUrl != null && err == null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Black.copy(alpha = 0.78f),
                            0.35f to Color.Transparent,
                            0.65f to Color.Transparent,
                            1f to Color.Black.copy(alpha = 0.88f)
                        )
                    )
            ) {
                // Top Bar
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp)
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
                            if (playerState.fellBackToSoftware) append(" (auto)")
                            if (playerState.nightMode != NightMode.OFF) append(" · Night: ${playerState.nightMode.label}")
                            if (playerState.audioAmplificationDb != 0) append(" · ${VlcOptionsBuilder.formatAmplificationDb(playerState.audioAmplificationDb)}")
                            if (req.stream.isP2p && activeTorrentStats.isActive && !settings.hideTorrentStats) {
                                append(" · ${FormatUtils.formatSpeed(activeTorrentStats.downloadSpeedBps)} · ${activeTorrentStats.seeds}s")
                            }
                        }
                        Text(metaLine, color = Color.White.copy(alpha = 0.78f), fontSize = 12.sp, maxLines = 1)
                    }

                    // Stream Info ("Stats") Button
                    IconButton(onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        controlsInteractionTick += 1
                        liveMediaInfo = controller.readMediaInfo(req, activeTorrentStats)
                        showStreamInfoDialog = true
                    }) {
                        Icon(Icons.Rounded.Info, "Stream Info", tint = Color.White)
                    }

                    // Aspect / Scale toggle pill (instant proportional Fit / Fill / Zoom / Auto!)
                    Surface(
                        color = Color.White.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .padding(end = 6.dp)
                            .clip(RoundedCornerShape(50))
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                controlsInteractionTick += 1
                                val next = controller.cycleVideoScaleMode()
                                viewModel.onVideoScaleModeChanged(next)
                                gestureHudText = if (next == VideoScaleMode.AUTO) {
                                    "Aspect: Auto (${controller.state.value.effectiveScaleMode.label})"
                                } else {
                                    "Aspect: ${next.label}"
                                }
                            }
                    ) {
                        Text(
                            text = playerState.videoScaleMode.label.uppercase(),
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }

                    // Dedicated Picture pill (1-tap Brightness / Contrast / Saturation!)
                    val pictureActive = !isNeutralPicture
                    Surface(
                        color = if (pictureActive) Color.White else Color.White.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .padding(end = 6.dp)
                            .clip(RoundedCornerShape(50))
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                controlsInteractionTick += 1
                                activePanelTab = PanelTab.PICTURE
                                showAudioPanel = true
                            }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Brightness6,
                                contentDescription = "Picture (Brightness, Contrast, Saturation)",
                                tint = if (pictureActive) Color.Black else Color.White,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "Picture",
                                color = if (pictureActive) Color.Black else Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    // Audio / Sync Panel pill
                    val audioActive = playerState.nightMode != NightMode.OFF || playerState.audioAmplificationDb != 0
                    Surface(
                        color = if (audioActive) Color.White else Color.White.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .padding(end = 6.dp)
                            .clip(RoundedCornerShape(50))
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                controlsInteractionTick += 1
                                activePanelTab = PanelTab.AUDIO
                                showAudioPanel = true
                            }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                Icons.Rounded.GraphicEq,
                                contentDescription = "Audio & Sync",
                                tint = if (audioActive) Color.Black else Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "Audio",
                                color = if (audioActive) Color.Black else Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    // Decoder Toggle
                    Surface(
                        color = Color.White.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                controlsInteractionTick += 1
                                showDecoderDialog = true
                            }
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
                    IconButton(onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        controlsInteractionTick += 1
                        showTracksDialog = true
                    }) {
                        Icon(Icons.Rounded.Subtitles, "Tracks", tint = Color.White)
                    }
                    IconButton(onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        controlsInteractionTick += 1
                        showSubtitleStyleDialog = true
                    }) {
                        Icon(Icons.Rounded.Tune, "Subtitle Style", tint = Color.White)
                    }
                }

                // Center Play/Pause & Seek Buttons
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(32.dp),
                    modifier = Modifier.align(Alignment.Center)
                ) {
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            controlsInteractionTick += 1
                            controller.seekRelative(-seekStepMs)
                        },
                        modifier = Modifier.size(56.dp)
                    ) {
                        Icon(Icons.Rounded.FastRewind, "Rewind ${settings.seekIntervalSeconds}s", tint = Color.White, modifier = Modifier.size(36.dp))
                    }
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            controlsInteractionTick += 1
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
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            controlsInteractionTick += 1
                            controller.seekRelative(seekStepMs)
                        },
                        modifier = Modifier.size(56.dp)
                    ) {
                        Icon(Icons.Rounded.FastForward, "Forward ${settings.seekIntervalSeconds}s", tint = Color.White, modifier = Modifier.size(36.dp))
                    }
                }

                // Bottom Netflix-Style Seekbar
                NetflixSeekBar(
                    positionMs = playerState.positionMs,
                    durationMs = playerState.durationMs,
                    bufferedFraction = if (req.stream.isP2p) {
                        (activeTorrentStats.progressPercent / 100f).coerceIn(0f, 1f)
                    } else 0f,
                    onUserInteraction = { controlsInteractionTick += 1 },
                    onSeekCommit = { targetMs ->
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        controller.seekTo(targetMs)
                    },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 18.dp)
                )
            }
        }

        // Unified Tabbed Overlay: Audio & Night Mode | Audio/Subtitle Sync | Picture (Brightness, Contrast, Saturation)
        AnimatedVisibility(
            visible = showAudioPanel && resolvedPlaybackUrl != null && err == null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = if (activePanelTab == PanelTab.PICTURE) 0.12f else 0.56f))
                    .clickable { showAudioPanel = false }
            ) {
                PlayerTuneOverlay(
                    activeTab = activePanelTab,
                    onTabSelect = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        activePanelTab = it
                    },
                    activeAudioTrackName = playerState.audioTracks.firstOrNull { it.isSelected }?.name
                        ?: playerState.audioTracks.firstOrNull()?.name
                        ?: "Default Audio Track",
                    audioDelayMs = playerState.audioDelayMs,
                    subtitleDelayMs = playerState.subtitleDelayMs,
                    amplificationDb = playerState.audioAmplificationDb,
                    keepAmplification = settings.keepAudioAmplification,
                    nightMode = playerState.nightMode,
                    brightness = pictureBrightness,
                    contrast = pictureContrast,
                    saturation = pictureSaturation,
                    onOpenAudioTracks = {
                        showAudioPanel = false
                        showTracksDialog = true
                    },
                    onAudioDelayChange = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        controller.setAudioDelayMs(it)
                    },
                    onSubtitleDelayChange = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        controller.setSubtitleDelayMs(it)
                        viewModel.updateSubtitleStyle { current -> current.copy(delayMs = it) }
                    },
                    onAmplificationChange = { newDb ->
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        val clamped = newDb.coerceIn(Constants.AUDIO_AMP_MIN_DB, Constants.AUDIO_AMP_MAX_DB)
                        controller.setAudioAmplificationDb(clamped)
                        viewModel.onAudioAmplificationChanged(clamped)
                    },
                    onToggleKeepAmplification = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        val next = !settings.keepAudioAmplification
                        viewModel.onKeepAudioAmplificationChanged(next, playerState.audioAmplificationDb)
                    },
                    onNightModeSelect = { mode ->
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        controller.setNightMode(mode)
                        viewModel.onNightModeChanged(mode)
                    },
                    onPictureChange = { b, c, s ->
                        pictureBrightness = b
                        pictureContrast = c
                        pictureSaturation = s
                        viewModel.onVideoPictureChanged(b, c, s)
                    },
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(horizontal = 24.dp, vertical = 16.dp)
                        .clickable(enabled = false) {}
                )
            }
        }
    }

    // Stream Info ("Stats") Dialog
    if (showStreamInfoDialog) {
        val info = liveMediaInfo ?: controller.readMediaInfo(req, activeTorrentStats)
        val tokens = com.aritraflix.app.ui.theme.LocalAritraTheme.current
        com.aritraflix.app.ui.components.AritraAlertDialog(
            onDismissRequest = { showStreamInfoDialog = false },
            title = { Text("Stream Info", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.verticalScroll(rememberScrollState())
                ) {
                    InfoRow("Title", info.title)
                    InfoRow("Source", info.sourceName)
                    if (info.containerOrFileName.isNotBlank()) InfoRow("File", info.containerOrFileName)
                    HorizontalDivider(color = tokens.outlineVariant, modifier = Modifier.padding(vertical = 4.dp))
                    InfoRow("Resolution", info.resolutionLabel)
                    InfoRow("Frame Rate", info.fpsLabel)
                    InfoRow("Video Codec", info.videoCodec)
                    InfoRow("Video Bitrate", info.videoBitrateLabel)
                    InfoRow("Live Input Bitrate", info.inputBitrateLabel)
                    InfoRow("Dropped Frames", "${info.lostFrames}")
                    HorizontalDivider(color = tokens.outlineVariant, modifier = Modifier.padding(vertical = 4.dp))
                    InfoRow("Audio Codec", info.audioCodec)
                    InfoRow("Channels", info.audioChannelsLabel)
                    InfoRow("Sample Rate", info.audioSampleRateLabel)
                    InfoRow("Audio Bitrate", info.audioBitrateLabel)
                    HorizontalDivider(color = tokens.outlineVariant, modifier = Modifier.padding(vertical = 4.dp))
                    InfoRow("Stream Size", info.streamSizeLabel)
                    InfoRow("Decoder", info.decoderLabel)
                    InfoRow("Aspect Mode", "${playerState.videoScaleMode.label} (${playerState.effectiveScaleMode.label})")
                    if (info.isP2p) {
                        InfoRow("P2P Speed", info.downloadSpeedLabel)
                        InfoRow("Swarm", "${info.seeds} seeds · ${info.peers} peers")
                    } else {
                        InfoRow("Transport", "Direct HTTPS")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showStreamInfoDialog = false }) {
                    Text("Close", color = tokens.primary, fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    // Decoder Mode Dialog
    if (showDecoderDialog) {
        val tokens = com.aritraflix.app.ui.theme.LocalAritraTheme.current
        com.aritraflix.app.ui.components.AritraAlertDialog(
            onDismissRequest = { showDecoderDialog = false },
            title = { Text("Decoder Mode", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold) },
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
                                colors = RadioButtonDefaults.colors(selectedColor = tokens.primary)
                            )
                            Column {
                                Text(mode.label, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                Text(mode.description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showDecoderDialog = false }) { Text("Close", color = MaterialTheme.colorScheme.onSurface) }
            }
        )
    }

    // Audio & Subtitle Tracks Dialog
    if (showTracksDialog) {
        val tokens = com.aritraflix.app.ui.theme.LocalAritraTheme.current
        com.aritraflix.app.ui.components.AritraAlertDialog(
            onDismissRequest = { showTracksDialog = false },
            title = { Text("Audio & Subtitles", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold) },
            text = {
                LazyColumn(modifier = Modifier.height(300.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Audiotrack, null, tint = tokens.primary, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Audio Tracks", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
                        }
                    }
                    itemsIndexed(
                        playerState.audioTracks,
                        key = { idx, t -> "a:${t.id}:$idx" }
                    ) { _, track ->
                        Text(
                            text = (if (track.isSelected) "● " else "○ ") + track.name,
                            color = if (track.isSelected) tokens.primary else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    controller.selectAudioTrack(track.id)
                                    viewModel.onAudioTrackSelected(track.id, track.name)
                                    showTracksDialog = false
                                }
                                .padding(vertical = 6.dp, horizontal = 8.dp)
                        )
                    }
                    item {
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.ClosedCaption, null, tint = tokens.primary, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Embedded Subtitles", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
                        }
                    }
                    itemsIndexed(
                        playerState.subtitleTracks,
                        key = { idx, t -> "s:${t.id}:$idx" }
                    ) { _, track ->
                        Text(
                            text = (if (track.isSelected && overlayCues.isEmpty()) "● " else "○ ") + track.name,
                            color = if (track.isSelected && overlayCues.isEmpty()) tokens.primary else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    controller.setComposeOverlayActive(false)
                                    controller.selectSubtitleTrack(track.id)
                                    viewModel.onSubtitleTrackSelected(track.id, track.name)
                                    showTracksDialog = false
                                }
                                .padding(vertical = 6.dp, horizontal = 8.dp)
                        )
                    }
                    if (availableExternalSubtitles.isNotEmpty()) {
                        item {
                            Spacer(Modifier.height(8.dp))
                            Text("Online Subtitles (Live Style)", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                        itemsIndexed(
                            availableExternalSubtitles,
                            key = { idx, sub -> "ext:${sub.url}:$idx" }
                        ) { _, sub ->
                            val isSelectedExt = selectedExternalSubtitleUrl == sub.url
                            Text(
                                text = (if (isSelectedExt) "● " else "○ ") + "${sub.label} (${sub.language})",
                                color = if (isSelectedExt) NetflixRed else Color.White.copy(alpha = 0.9f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        viewModel.loadExternalSubtitleCues(
                                            url = sub.url,
                                            persistUrl = true,
                                            request = req,
                                            onFallbackToNative = {
                                                controller.setComposeOverlayActive(false)
                                                controller.addExternalSubtitle(sub.url, selectNow = true)
                                            }
                                        )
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

    if (showSubtitleStyleDialog) {
        SubtitlesGlassDrawer(
            subtitleTracks = playerState.subtitleTracks,
            externalSubtitles = availableExternalSubtitles,
            selectedExternalUrl = selectedExternalSubtitleUrl,
            isUsingOverlay = overlayCues.isNotEmpty(),
            isLoadingExternalSubtitles = isLoadingExternalSubtitles,
            style = subtitleStyle,
            onSelectEmbeddedTrack = { track ->
                controller.setComposeOverlayActive(false)
                controller.selectSubtitleTrack(track.id)
                viewModel.onSubtitleTrackSelected(track.id, track.name)
            },
            onSelectExternalSubtitle = { sub ->
                viewModel.loadExternalSubtitleCues(
                    url = sub.url,
                    persistUrl = true,
                    request = req,
                    onFallbackToNative = {
                        controller.setComposeOverlayActive(false)
                        controller.addExternalSubtitle(sub.url, selectNow = true)
                    }
                )
            },
            onSwitchToBestOnlineSubtitle = {
                viewModel.pickBestAvailableOnlineSubtitle()?.let { best ->
                    viewModel.loadExternalSubtitleCues(
                        url = best.url,
                        persistUrl = true,
                        request = req,
                        onFallbackToNative = {
                            controller.setComposeOverlayActive(false)
                            controller.addExternalSubtitle(best.url, selectNow = true)
                        }
                    )
                }
            },
            onPickLocalSubtitle = {
                localSubtitlePicker.launch(arrayOf("*/*"))
            },
            onUpdateStyle = { transform ->
                // STRICTLY decoupled from LibVLC: updates ONLY immutable Compose StateFlow + DataStore!
                // Never releases, recreates, or mutates MediaPlayer/LibVLC when changing subtitle style.
                val prevDelay = viewModel.subtitleStyle.value.delayMs
                val updated = viewModel.updateSubtitleStyle(transform)
                styleAdjustPreviewTick += 1
                if (updated.delayMs != prevDelay) {
                    runCatching { controller.setSubtitleDelayMs(updated.delayMs) }
                }
            },
            onDismiss = { showSubtitleStyleDialog = false }
        )
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(label, fontSize = 12.sp, color = NetflixTextSecondary, modifier = Modifier.weight(0.45f))
        Text(
            value,
            fontSize = 12.sp,
            color = Color.White,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(0.55f)
        )
    }
}

@Composable
private fun PlayerTuneOverlay(
    activeTab: PanelTab,
    onTabSelect: (PanelTab) -> Unit,
    activeAudioTrackName: String,
    audioDelayMs: Long,
    subtitleDelayMs: Long,
    amplificationDb: Int,
    keepAmplification: Boolean,
    nightMode: NightMode,
    brightness: Float,
    contrast: Float,
    saturation: Float,
    onOpenAudioTracks: () -> Unit,
    onAudioDelayChange: (Long) -> Unit,
    onSubtitleDelayChange: (Long) -> Unit,
    onAmplificationChange: (Int) -> Unit,
    onToggleKeepAmplification: () -> Unit,
    onNightModeSelect: (NightMode) -> Unit,
    onPictureChange: (Float, Float, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = modifier
            .widthIn(max = 470.dp)
            .verticalScroll(rememberScrollState())
    ) {
        // Segmented Tabs: Audio | Sync | Picture
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PanelTab.entries.forEach { tab ->
                val selected = activeTab == tab
                Surface(
                    color = if (selected) Color.White else Color(0xFF1A1A20).copy(alpha = 0.88f),
                    shape = RoundedCornerShape(50),
                    border = if (selected) null else BorderStroke(1.dp, Color.White.copy(alpha = 0.1f)),
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable { onTabSelect(tab) }
                ) {
                    Text(
                        text = tab.label,
                        color = if (selected) Color.Black else Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp)
                    )
                }
            }
        }

        when (activeTab) {
            PanelTab.AUDIO -> {
                // Active Audio Track Pill
                Surface(
                    color = Color.White,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable(onClick = onOpenAudioTracks)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = activeAudioTrackName,
                                color = Color.Black,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text("Tap to switch audio track", color = Color(0xFF4A4A52), fontSize = 11.sp)
                        }
                        Spacer(Modifier.width(12.dp))
                        Icon(Icons.Rounded.Check, contentDescription = "Selected", tint = Color.Black, modifier = Modifier.size(20.dp))
                    }
                }

                // Amplification (+dB)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Amplification", color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OverlayStepButton(Icons.Rounded.Remove, "Decrease boost") { onAmplificationChange(amplificationDb - 1) }
                        OverlayReadoutPill(VlcOptionsBuilder.formatAmplificationDb(amplificationDb))
                        OverlayStepButton(Icons.Rounded.Add, "Increase boost") { onAmplificationChange(amplificationDb + 1) }
                        Surface(
                            color = if (keepAmplification) Color.White else Color(0xFF1A1A20).copy(alpha = 0.9f),
                            shape = RoundedCornerShape(14.dp),
                            border = if (keepAmplification) null else BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
                            modifier = Modifier
                                .height(42.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable(onClick = onToggleKeepAmplification)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 14.dp)) {
                                if (keepAmplification) {
                                    Icon(Icons.Rounded.Check, null, tint = Color.Black, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                }
                                Text(
                                    "Keep",
                                    color = if (keepAmplification) Color.Black else Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }

                // Night Mode
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Night Mode", color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NightMode.entries.forEach { mode ->
                            val selected = nightMode == mode
                            Surface(
                                color = if (selected) Color.White else Color(0xFF1A1A20).copy(alpha = 0.9f),
                                shape = RoundedCornerShape(14.dp),
                                border = if (selected) null else BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                                modifier = Modifier
                                    .height(42.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { onNightModeSelect(mode) }
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 14.dp)) {
                                    if (selected) {
                                        Icon(Icons.Rounded.Check, null, tint = Color.Black, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(5.dp))
                                    }
                                    Text(
                                        text = mode.label,
                                        color = if (selected) Color.Black else Color.White,
                                        fontSize = 13.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }
            }

            PanelTab.SYNC -> {
                SyncControlRow("Audio Delay", audioDelayMs, onAudioDelayChange)
                SyncControlRow("Subtitle Delay", subtitleDelayMs, onSubtitleDelayChange)
            }

            PanelTab.PICTURE -> {
                Surface(
                    color = Color(0xFF141418).copy(alpha = 0.92f),
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.1f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(16.dp)
                    ) {
                        PictureSliderRow("Brightness", brightness, 0.5f..1.5f) { onPictureChange(it, contrast, saturation) }
                        PictureSliderRow("Contrast", contrast, 0.5f..1.8f) { onPictureChange(brightness, it, saturation) }
                        PictureSliderRow("Saturation", saturation, 0.0f..2.0f) { onPictureChange(brightness, contrast, it) }
                        Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                            TextButton(onClick = { onPictureChange(1.0f, 1.0f, 1.0f) }) {
                                Text("Reset Picture", color = NetflixRed, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SyncControlRow(label: String, delayMs: Long, onChange: (Long) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp, fontWeight = FontWeight.Medium)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OverlayStepButton(Icons.Rounded.Remove, "Earlier") { onChange(delayMs - Constants.AUDIO_DELAY_STEP_MS) }
            OverlayReadoutPill(VlcOptionsBuilder.formatAudioDelaySeconds(delayMs))
            OverlayStepButton(Icons.Rounded.Add, "Later") { onChange(delayMs + Constants.AUDIO_DELAY_STEP_MS) }
            Surface(
                color = Color(0xFF1A1A20).copy(alpha = 0.9f),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                modifier = Modifier
                    .height(42.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onChange(0L) }
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 16.dp)) {
                    Text(
                        text = "Reset",
                        color = if (delayMs == 0L) Color.White.copy(alpha = 0.45f) else Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun PictureSliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column {
        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Text(label, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Text("${(value * 100).toInt()}%", color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp)
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = NetflixRed,
                inactiveTrackColor = Color.White.copy(alpha = 0.2f)
            )
        )
    }
}

@Composable
private fun OverlayStepButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    onClick: () -> Unit
) {
    Surface(
        color = Color(0xFF1A1A20).copy(alpha = 0.92f),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
        modifier = Modifier
            .size(42.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = contentDescription, tint = Color.White, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun OverlayReadoutPill(text: String) {
    Surface(
        color = Color(0xFF1A1A20).copy(alpha = 0.92f),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
        modifier = Modifier
            .height(42.dp)
            .widthIn(min = 90.dp)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 16.dp)) {
            Text(text = text, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun NetflixSeekBar(
    positionMs: Long,
    durationMs: Long,
    bufferedFraction: Float,
    onUserInteraction: () -> Unit,
    onSeekCommit: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val safeDuration = durationMs.coerceAtLeast(1L)
    val liveFraction = (positionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)

    var isScrubbing by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableFloatStateOf(liveFraction) }
    var showRemaining by remember { mutableStateOf(true) }

    val activeFraction = if (isScrubbing) scrubFraction else liveFraction
    val displayPosMs = (activeFraction * safeDuration).toLong().coerceIn(0L, safeDuration)
    val remainingMs = (safeDuration - displayPosMs).coerceAtLeast(0L)
    val deltaMs = displayPosMs - positionMs

    val trackHeight by animateDpAsState(
        targetValue = if (isScrubbing) 6.dp else 3.5.dp,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "seekTrackHeight"
    )
    val thumbRadius by animateDpAsState(
        targetValue = if (isScrubbing) 9.5.dp else 6.5.dp,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "seekThumbRadius"
    )
    val haloRadius by animateDpAsState(
        targetValue = if (isScrubbing) 17.dp else 0.dp,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "seekHaloRadius"
    )

    Column(modifier = modifier) {
        // Floating Netflix-style timestamp tooltip above the scrubbing thumb
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(30.dp)
        ) {
            val density = LocalDensity.current
            val barWidthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
            if (isScrubbing) {
                val pillHalfPx = with(density) { 56.dp.toPx() }
                val rawCenterPx = activeFraction * barWidthPx
                val clampedX = (rawCenterPx - pillHalfPx).coerceIn(0f, (barWidthPx - pillHalfPx * 2f).coerceAtLeast(0f))
                Surface(
                    color = Color(0xFF141418).copy(alpha = 0.94f),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                    modifier = Modifier.offset { androidx.compose.ui.unit.IntOffset(clampedX.toInt(), 0) }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = FormatUtils.formatDurationMs(displayPosMs),
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                        if (abs(deltaMs) >= 1_000L) {
                            Text(
                                text = VlcOptionsBuilder.formatSeekDeltaMs(deltaMs),
                                color = NetflixRed,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }

        // Sleek slim track + elapsed/remaining labels in a single Netflix row
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = FormatUtils.formatDurationMs(displayPosMs),
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .height(34.dp)
                    .pointerInput(safeDuration) {
                        detectTapGestures { offset ->
                            val frac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                            onUserInteraction()
                            onSeekCommit((frac * safeDuration).toLong())
                        }
                    }
                    .pointerInput(safeDuration) {
                        detectHorizontalDragGestures(
                            onDragStart = { offset ->
                                isScrubbing = true
                                scrubFraction = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                onUserInteraction()
                            },
                            onHorizontalDrag = { change, _ ->
                                change.consume()
                                scrubFraction = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                onUserInteraction()
                            },
                            onDragEnd = {
                                val targetMs = (scrubFraction * safeDuration).toLong()
                                isScrubbing = false
                                onSeekCommit(targetMs)
                            },
                            onDragCancel = {
                                isScrubbing = false
                            }
                        )
                    }
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val cy = size.height / 2f
                    val trackH = trackHeight.toPx()
                    val strokeCap = androidx.compose.ui.graphics.StrokeCap.Round
                    val w = size.width

                    // Base unfilled track
                    drawLine(
                        color = Color.White.copy(alpha = 0.28f),
                        start = androidx.compose.ui.geometry.Offset(0f, cy),
                        end = androidx.compose.ui.geometry.Offset(w, cy),
                        strokeWidth = trackH,
                        cap = strokeCap
                    )

                    // Optional subtle buffered progress (P2P / ahead cache)
                    val bufFrac = bufferedFraction.coerceIn(0f, 1f)
                    if (bufFrac > activeFraction && bufFrac > 0.01f) {
                        drawLine(
                            color = Color.White.copy(alpha = 0.42f),
                            start = androidx.compose.ui.geometry.Offset(0f, cy),
                            end = androidx.compose.ui.geometry.Offset(w * bufFrac, cy),
                            strokeWidth = trackH,
                            cap = strokeCap
                        )
                    }

                    // Active Netflix crimson played bar
                    val thumbX = (w * activeFraction).coerceIn(0f, w)
                    drawLine(
                        color = NetflixRed,
                        start = androidx.compose.ui.geometry.Offset(0f, cy),
                        end = androidx.compose.ui.geometry.Offset(thumbX, cy),
                        strokeWidth = trackH,
                        cap = strokeCap
                    )

                    // Outer soft halo while dragging
                    val haloPx = haloRadius.toPx()
                    if (haloPx > 0f) {
                        drawCircle(
                            color = NetflixRed.copy(alpha = 0.28f),
                            radius = haloPx,
                            center = androidx.compose.ui.geometry.Offset(thumbX, cy)
                        )
                    }

                    // Crisp circular Netflix red thumb
                    drawCircle(
                        color = NetflixRed,
                        radius = thumbRadius.toPx(),
                        center = androidx.compose.ui.geometry.Offset(thumbX, cy)
                    )
                }
            }

            // Remaining time (Netflix style) — tap to toggle with total duration
            Text(
                text = if (showRemaining && durationMs > 0L) {
                    "-${FormatUtils.formatDurationMs(remainingMs)}"
                } else {
                    FormatUtils.formatDurationMs(durationMs)
                },
                color = Color.White.copy(alpha = 0.88f),
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable {
                        onUserInteraction()
                        showRemaining = !showRemaining
                    }
                    .padding(horizontal = 4.dp, vertical = 2.dp)
            )
        }
    }
}

@Composable
private fun VlcVideoSurface(
    onLayoutCreated: (VLCVideoLayout) -> Unit,
    animatedScale: Float,
    nativeColorMatrixEffect: RenderEffect?
) {
    AndroidView(
        factory = { ctx ->
            VLCVideoLayout(ctx).also(onLayoutCreated)
        },
        update = { layout ->
            layout.setRenderEffect(nativeColorMatrixEffect)
        },
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                scaleX = animatedScale
                scaleY = animatedScale
            }
    )
}

private fun readInitialBrightness(activity: Activity?, context: Context): Float {
    val overrideVal = activity?.window?.attributes?.screenBrightness ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
    if (overrideVal >= 0f) {
        return overrideVal.coerceIn(0.01f, 1.0f)
    }
    return runCatching {
        val raw = Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS)
        VlcOptionsBuilder.normalizeSystemBrightness(raw)
    }.getOrDefault(0.5f)
}

private fun restoreSystemBrightness(activity: Activity?) {
    val window = activity?.window ?: return
    val lp = window.attributes
    if (lp.screenBrightness >= 0f) {
        lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        window.attributes = lp
    }
}
