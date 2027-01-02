package com.aritraflix.app.ui.player

import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import android.media.AudioManager
import android.provider.Settings
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Speed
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
import androidx.compose.foundation.border
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.slideInVertically
import com.aritraflix.app.domain.usecase.StreamFailover
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.blur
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
import com.aritraflix.app.domain.model.HdrHandlingMode
import com.aritraflix.app.domain.model.NightMode
import com.aritraflix.app.domain.model.PlaybackMediaInfo
import com.aritraflix.app.domain.model.TorrentStats
import com.aritraflix.app.domain.model.VideoScaleMode
import com.aritraflix.app.engine.player.MpvOptionsBuilder
import com.aritraflix.app.engine.player.MpvPlayerController
import com.aritraflix.app.engine.player.SubtitleCue
import com.aritraflix.app.engine.player.SubtitleCueParser
import com.aritraflix.app.ui.theme.NetflixDivider
import com.aritraflix.app.ui.theme.NetflixGreen
import com.aritraflix.app.ui.theme.NetflixRed
import com.aritraflix.app.ui.theme.NetflixSurface
import com.aritraflix.app.ui.theme.NetflixTextSecondary
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt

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
    val pictureConfig by viewModel.pictureConfig.collectAsStateWithLifecycle()
    val hasLoadedSettings by viewModel.hasLoadedSettings.collectAsStateWithLifecycle()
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

    val displaySupportsHdr = remember(activity) {
        runCatching {
            val caps = activity?.display?.hdrCapabilities
            caps != null && caps.supportedHdrTypes.isNotEmpty()
        }.getOrDefault(false)
    }

    val audiophileAudio = remember {
        com.aritraflix.app.engine.player.AudiophileAudioEngine(context)
    }
    val audioStatus by audiophileAudio.status.collectAsStateWithLifecycle()

    val controller = remember {
        MpvPlayerController(
            context = context,
            subtitleStyle = subtitleStyle,
            initialNightMode = settings.nightMode,
            initialAmplificationDb = if (settings.keepAudioAmplification) settings.audioAmplificationDb else 0,
            initialVideoScaleMode = settings.videoScaleMode,
            initialHdrMode = settings.hdrHandlingMode,
            displaySupportsHdr = displaySupportsHdr,
            videoBufferSizeMb = settings.videoBufferSizeMb,
            // Never enable audio-spdif at init before AudiophileAudioEngine verifies no wired IEM/USB/BT is connected.
            audioPassthrough = false,
            audioDecoderMode = settings.audioDecoderMode,
            preferredAudioLanguage = settings.preferredAudioLanguage,
            preferredSubtitleLanguage = settings.preferredSubtitleLanguage,
            initialIemStereoMode = settings.iemStereoMode,
            initialBitPerfectMode = settings.bitPerfectUsbEnabled,
            initialAllowVolumeBoost = settings.allowVolumeBoost,
            initialExperimentalGpuNext = settings.experimentalGpuNextEnabled
        )
    }
    val playerState by controller.state.collectAsStateWithLifecycle()

    LaunchedEffect(settings.experimentalGpuNextEnabled) {
        controller.setExperimentalGpuNext(settings.experimentalGpuNextEnabled)
    }

    LaunchedEffect(settings.bitPerfectUsbEnabled, settings.audioPassthrough, settings.iemStereoMode, settings.allowVolumeBoost) {
        audiophileAudio.start(
            bitPerfectUsbEnabled = settings.bitPerfectUsbEnabled,
            audioPassthroughRequested = settings.audioPassthrough,
            iemStereoMode = settings.iemStereoMode
        )
        controller.setBitPerfectMode(settings.bitPerfectUsbEnabled)
        controller.setIemStereoMode(settings.iemStereoMode)
        controller.setAllowVolumeBoost(settings.allowVolumeBoost)
    }

    LaunchedEffect(audioStatus.passthroughEffective) {
        controller.setPassthroughEffective(audioStatus.passthroughEffective)
    }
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

    // Suppress mpv native subtitle draw whenever Compose StyledSubtitleOverlay renders active SRT/VTT/ASS cues
    LaunchedEffect(overlayCues) {
        controller.setComposeOverlayActive(overlayCues.isNotEmpty())
    }

    // Sync persisted audio and aspect preferences once DataStore emits (never apply default placeholder values!)
    var hasSyncedInitialPrefs by remember { mutableStateOf(false) }
    LaunchedEffect(hasLoadedSettings) {
        if (hasLoadedSettings && !hasSyncedInitialPrefs) {
            if (resumeState?.nightMode == null) {
                controller.setNightMode(settings.nightMode)
            }
            if (resumeState?.audioAmplificationDb == null) {
                controller.setAudioAmplificationDb(
                    if (settings.keepAudioAmplification) settings.audioAmplificationDb else 0
                )
            }
            controller.setVideoScaleMode(settings.videoScaleMode)
            hasSyncedInitialPrefs = true
        }
    }

    var showControls by remember { mutableStateOf(true) }
    var controlsInteractionTick by remember { mutableIntStateOf(0) }
    var showAudioPanel by remember { mutableStateOf(false) }
    var showVideoEffectSheet by remember { mutableStateOf(false) }
    var isComparingOriginal by remember { mutableStateOf(false) }
    var activePanelTab by remember { mutableStateOf(PanelTab.AUDIO) }
    var showTracksDialog by remember { mutableStateOf(false) }
    var showSubtitleStyleDialog by remember { mutableStateOf(false) }
    var styleAdjustPreviewTick by remember { mutableIntStateOf(0) }
    var showStylePreviewCue by remember { mutableStateOf(false) }
    var showDecoderDialog by remember { mutableStateOf(false) }
    var showStreamInfoDialog by remember { mutableStateOf(false) }
    var liveMediaInfo by remember { mutableStateOf<PlaybackMediaInfo?>(null) }
    var gestureHudText by remember { mutableStateOf<String?>(null) }
    var isScreenLocked by remember { mutableStateOf(false) }
    var playbackSpeed by remember { mutableFloatStateOf(1.0f) }
    var showSpeedDialog by remember { mutableStateOf(false) }
    var doubleTapSide by remember { mutableIntStateOf(0) } // -1 left, +1 right, 0 none
    var doubleTapTick by remember { mutableIntStateOf(0) }
    var activeVerticalAxis by remember { mutableStateOf(DragAxis.NONE) }

    LaunchedEffect(doubleTapTick) {
        if (doubleTapTick > 0) {
            delay(650L)
            doubleTapSide = 0
        }
    }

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

    // Immersive fullscreen + landscape lock + guaranteed restore on exit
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
            audiophileAudio.dispose()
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
    val preparedStreamId by viewModel.preparedStreamId.collectAsStateWithLifecycle()
    var failoverNotice by remember { mutableStateOf<String?>(null) }
    var failoverExhausted by remember(req.stream.id) { mutableStateOf(false) }
    var failoverAttempt by remember { mutableIntStateOf(1) }
    var retryTick by remember { mutableIntStateOf(0) }

    val activeTorrentStats = if (expectedTorrentReqId > 0L && torrentStats.requestId == expectedTorrentReqId) {
        torrentStats
    } else {
        TorrentStats(
            requestId = expectedTorrentReqId,
            isActive = req.stream.isP2p,
            statusText = if (req.stream.isP2p) "Starting P2P engine…" else ""
        )
    }

    val httpTarget by viewModel.httpPlaybackTarget.collectAsStateWithLifecycle()
    val hasDirectUrl = !req.stream.isP2p &&
        req.stream.url?.let { it.startsWith("http://", true) || it.startsWith("https://", true) } == true
    val resolvedPlaybackUrl: String? = if (req.stream.isP2p) {
        activeTorrentStats.streamUrl
    } else {
        httpTarget?.takeIf { hasDirectUrl && it.streamId == req.stream.id }?.url
    }
    val isPreparingHttp = hasDirectUrl && resolvedPlaybackUrl == null

    var attachedUrl by remember { mutableStateOf<String?>(null) }
    var attachedStreamId by remember { mutableStateOf<String?>(null) }

    // Until the first moving frame, a stream that errors or stalls is replaced by the next of its kind.
    val latestTorrentStats by rememberUpdatedState(activeTorrentStats)
    val latestP2pEnabled by rememberUpdatedState(settings.p2pEnabled)
    LaunchedEffect(req.stream.id, retryTick) {
        var waitedMs = 0L
        while (true) {
            delay(500L)
            val isP2p = req.stream.isP2p
            if (viewModel.preparedStreamId.value != req.stream.id) continue
            // The previous stream's state is cleared by abandon() before this one is prepared.
            if (controller.state.value.playbackStarted) {
                failoverNotice = null
                return@LaunchedEffect
            }
            if (!isPlayerInForeground || (isP2p && !latestP2pEnabled)) continue
            waitedMs += 500L
            val player = controller.state.value
            val torrent = latestTorrentStats
            val failed = (if (isP2p) torrent.errorMessage else null) ?: player.errorMessage
            val progressing = if (isP2p) {
                torrent.downloadSpeedBps > 100_000L || player.durationMs > 0L
            } else {
                player.cacheSpeedBps > 150_000L || player.durationMs > 0L
            }
            if (failed == null && waitedMs < StreamFailover.startTimeoutMs(isP2p, progressing)) continue

            val kind = if (isP2p) "P2P" else "HTTPS"
            failoverNotice = "Stream not responding. Finding the next $kind stream…"
            controller.abandon()
            attachedUrl = null
            if (viewModel.switchToNextStream(req)) {
                failoverAttempt += 1
                failoverNotice = "Trying $kind stream $failoverAttempt…"
            } else {
                failoverNotice = null
                failoverExhausted = true
            }
            return@LaunchedEffect
        }
    }

    // Request native HDR window color mode on supported displays when HDR mode allows
    LaunchedEffect(activity, displaySupportsHdr, playerState.isHdrContent, settings.hdrHandlingMode) {
        val window = activity?.window ?: return@LaunchedEffect
        val wantsHdr = displaySupportsHdr && when (settings.hdrHandlingMode) {
            HdrHandlingMode.NATIVE_HDR_PASSTHROUGH -> true
            HdrHandlingMode.FILMIC_TONE_MAP -> false
            HdrHandlingMode.AUTO -> playerState.isHdrContent
        }
        val targetMode = if (wantsHdr) {
            android.content.pm.ActivityInfo.COLOR_MODE_HDR
        } else {
            android.content.pm.ActivityInfo.COLOR_MODE_DEFAULT
        }
        if (window.colorMode != targetMode) {
            runCatching { window.colorMode = targetMode }
        }
    }

    // Keep mpv picture sliders, native GLSL hook shaders, HDR mode, and subtitle styles synced live
    LaunchedEffect(pictureConfig, isComparingOriginal) {
        controller.setPictureConfig(pictureConfig, bypassOriginal = isComparingOriginal)
    }
    LaunchedEffect(settings.hdrHandlingMode, displaySupportsHdr) {
        controller.setHdrHandlingMode(settings.hdrHandlingMode, displaySupportsHdr)
    }
    LaunchedEffect(subtitleStyle) {
        controller.updateSubtitleStyle(subtitleStyle)
    }

    // Prepare media on libmpv once URL & resume preferences are ready
    LaunchedEffect(resolvedPlaybackUrl, httpTarget?.attempt, hasLoadedResume) {
        if (!hasLoadedResume) return@LaunchedEffect
        val url = resolvedPlaybackUrl ?: return@LaunchedEffect
        if (attachedUrl == url) return@LaunchedEffect
        attachedUrl = url
        // Retrying or leaving the accelerator reopens the same stream: continue where it stopped.
        val isReopen = attachedStreamId == req.stream.id
        attachedStreamId = req.stream.id
        val startPositionMs = if (isReopen && playerState.positionMs > 0L) playerState.positionMs else req.startPositionMs
        val saved = resumeState
        val useOverlay = saved?.selectedExternalSubtitleUrl != null
        controller.prepareMedia(
            url = url,
            headers = req.stream.requestHeaders,
            decoderMode = settings.decoderMode,
            startPositionMs = startPositionMs,
            externalSubtitles = availableExternalSubtitles,
            initialAudioTrackId = saved?.selectedAudioTrackId,
            initialAudioTrackName = saved?.selectedAudioTrackName,
            initialSubtitleTrackId = if (useOverlay) -1 else saved?.selectedSubtitleTrackId,
            initialSubtitleTrackName = if (useOverlay) null else saved?.selectedSubtitleTrackName,
            initialAudioDelayMs = saved?.audioDelayMs ?: 0L,
            titleHint = listOfNotNull(req.title, req.stream.title, req.stream.description, req.stream.tags.joinToString(" ")).joinToString(" ")
        )
    }

    val positionSec = playerState.positionMs / 1_000L
    LaunchedEffect(positionSec, playerState.durationMs, playerState.isPlaying, settings.autoSkipIntro, settings.skipIntroDurationSeconds) {
        if (settings.autoSkipIntro && !hasAutoSkippedIntro && req.episodeId != null) {
            val pos = playerState.positionMs
            val introMs = settings.skipIntroDurationSeconds.coerceIn(10, 180) * 1000L
            if (pos in 2_000L..12_000L && playerState.durationMs > introMs + 60_000L) {
                hasAutoSkippedIntro = true
                controller.seekTo(introMs)
            }
        }
        viewModel.onPlaybackProgress(req, playerState.positionMs, playerState.durationMs, playerState.isPlaying)
    }

    // Live polling of codec/bitrate/resolution/P2P stats ONLY while Stream Info dialog is open in foreground
    LaunchedEffect(showStreamInfoDialog, isPlayerInForeground, activeTorrentStats, playerState.activeDecoderIsHardware) {
        while (showStreamInfoDialog && isPlayerInForeground) {
            liveMediaInfo = controller.readMediaInfo(req, activeTorrentStats)
            delay(1_000L)
        }
    }

    // Auto-hide controls after 3 seconds of inactivity (never hide while panels/sheets are open)
    LaunchedEffect(showControls, playerState.isPlaying, showAudioPanel, showVideoEffectSheet, showSubtitleStyleDialog, showStreamInfoDialog, controlsInteractionTick) {
        if (showControls && playerState.isPlaying && !showAudioPanel && !showVideoEffectSheet && !showSubtitleStyleDialog && !showStreamInfoDialog) {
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
            activity?.window?.let { w ->
                runCatching { w.colorMode = android.content.pm.ActivityInfo.COLOR_MODE_DEFAULT }
            }
            viewModel.onClosePlayer(req, playerState.positionMs, playerState.durationMs)
            onExit()
        }
    }
    BackHandler {
        when {
            showStreamInfoDialog -> showStreamInfoDialog = false
            showVideoEffectSheet -> showVideoEffectSheet = false
            showSubtitleStyleDialog -> showSubtitleStyleDialog = false
            showAudioPanel -> showAudioPanel = false
            else -> exitPlayer()
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .clipToBounds()
    ) {
        // Isolated native libmpv SurfaceView — HUD timer ticks & subtitle updates NEVER recompose this
        MpvVideoSurface(surfaceCallback = controller.surfaceCallback)

        // Gesture overlay: tap = controls, double-tap = ±10s, horizontal drag = smooth seek, vertical left = brightness, vertical right = volume
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(showAudioPanel, playerState.durationMs, isScreenLocked) {
                    detectTapGestures(
                        onTap = {
                            if (isScreenLocked) {
                                showControls = true
                                controlsInteractionTick += 1
                            } else if (showAudioPanel) {
                                showAudioPanel = false
                            } else {
                                showControls = !showControls
                                if (showControls) controlsInteractionTick += 1
                            }
                        },
                        onDoubleTap = { offset ->
                            if (showAudioPanel || isScreenLocked) return@detectTapGestures
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            if (offset.x < size.width / 2f) {
                                controller.seekRelative(-10_000L)
                                doubleTapSide = -1
                                doubleTapTick += 1
                            } else {
                                controller.seekRelative(10_000L)
                                doubleTapSide = 1
                                doubleTapTick += 1
                            }
                        }
                    )
                }
                .pointerInput(showAudioPanel, playerState.durationMs, isScreenLocked) {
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
                            if (!isScreenLocked && startOffset.x < size.width / 2f) {
                                brightnessFraction = readInitialBrightness(activity, context)
                            }
                        },
                        onDrag = { change, dragAmount ->
                            if (showAudioPanel || isScreenLocked) return@detectDragGestures
                            change.consume()
                            accumX += dragAmount.x
                            accumY += dragAmount.y
                            if (axis == DragAxis.NONE && (abs(accumX) > 14f || abs(accumY) > 14f)) {
                                axis = when {
                                    abs(accumX) > abs(accumY) * 1.15f -> {
                                        isDragSeeking = true
                                        activeVerticalAxis = DragAxis.NONE
                                        DragAxis.HORIZONTAL_SEEK
                                    }
                                    change.position.x < size.width / 2f -> {
                                        isAdjustingVerticalGesture = true
                                        activeVerticalAxis = DragAxis.LEFT_BRIGHTNESS
                                        DragAxis.LEFT_BRIGHTNESS
                                    }
                                    else -> {
                                        isAdjustingVerticalGesture = true
                                        activeVerticalAxis = DragAxis.RIGHT_VOLUME
                                        DragAxis.RIGHT_VOLUME
                                    }
                                }
                            }
                            when (axis) {
                                DragAxis.HORIZONTAL_SEEK -> {
                                    val dur = playerState.durationMs.coerceAtLeast(1L)
                                    val msPerPx = 180_000f / size.width.coerceAtLeast(1)
                                    val delta = (accumX * msPerPx).toLong()
                                    val target = (dragSeekStartPosMs + delta).coerceIn(0L, dur)
                                    dragSeekTargetPosMs = target
                                    dragSeekDeltaMs = target - dragSeekStartPosMs
                                    gestureHudText = "${MpvOptionsBuilder.formatSeekDeltaMs(dragSeekDeltaMs)}  →  ${FormatUtils.formatDurationMs(target)}"
                                }
                                DragAxis.LEFT_BRIGHTNESS -> {
                                    brightnessFraction = MpvOptionsBuilder.computeNextBrightness(
                                        currentBrightness = brightnessFraction,
                                        dragDeltaY = dragAmount.y,
                                        screenHeightPx = size.height
                                    )
                                    activity?.window?.let { w ->
                                        val lp = w.attributes
                                        lp.screenBrightness = brightnessFraction
                                        w.attributes = lp
                                    }
                                    gestureHudText = null
                                }
                                DragAxis.RIGHT_VOLUME -> {
                                    val delta = -dragAmount.y / (size.height.coerceAtLeast(1) * 0.72f)
                                    volumeFraction = (volumeFraction + delta).coerceIn(0f, 1f)
                                    val targetVol = (volumeFraction * maxVolume).toInt().coerceIn(0, maxVolume)
                                    audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetVol, 0)
                                    gestureHudText = null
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
                            activeVerticalAxis = DragAxis.NONE
                            axis = DragAxis.NONE
                        },
                        onDragCancel = {
                            isDragSeeking = false
                            isAdjustingVerticalGesture = false
                            activeVerticalAxis = DragAxis.NONE
                            axis = DragAxis.NONE
                        }
                    )
                }
        )

        // Live Compose subtitle overlay collecting unified PlayerViewModel.subtitleStyle StateFlow
        val currentPositionMs by rememberUpdatedState(playerState.positionMs)
        val activeCue by remember(overlayCues, subtitleStyle.delayMs) {
            derivedStateOf {
                if (overlayCues.isEmpty()) null
                else SubtitleCueParser.findActiveCue(
                    cues = overlayCues,
                    positionMs = currentPositionMs,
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
                    .background(Color.Black)
            ) {
                FrostedLoadingArt(req.posterUrl)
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
        val invalidDirectErr = if (!req.stream.isP2p && !hasDirectUrl) {
            "Invalid stream URL. Please choose another stream."
        } else null
        val isP2pError = p2pDisabledErr != null || activeTorrentStats.errorMessage != null
        val streamErr = activeTorrentStats.errorMessage ?: playerState.errorMessage
        // While another stream can still be tried, the switch replaces the error screen.
        val err = p2pDisabledErr ?: invalidDirectErr ?: when {
            preparedStreamId != req.stream.id -> null
            failoverExhausted -> streamErr
                ?: "No ${if (req.stream.isP2p) "P2P" else "HTTPS"} stream could be started. Choose another stream."
            playerState.playbackStarted -> streamErr
            else -> null
        }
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
                        if ((isP2pError && settings.p2pEnabled) || (!isP2pError && hasDirectUrl)) {
                            TextButton(onClick = {
                                attachedUrl = null
                                failoverExhausted = false
                                retryTick += 1
                                controller.abandon()
                                viewModel.prepareStreamIfP2p(req)
                            }) {
                                Text("Retry Stream", color = NetflixRed, fontWeight = FontWeight.Bold)
                            }
                        }
                        if (!isP2pError) {
                            TextButton(onClick = {
                                controller.switchDecoderMode(DecoderMode.SOFTWARE)
                                viewModel.onDecoderModeChanged(DecoderMode.SOFTWARE)
                            }) {
                                Text("Try Software Decode", color = NetflixRed, fontWeight = FontWeight.Bold)
                            }
                        }
                        TextButton(onClick = exitPlayer) {
                            Text("Close", color = Color.White)
                        }
                    }
                }
            }
        }

        // Which stream is being tried after the chosen one failed to start
        var lastNotice by remember { mutableStateOf("") }
        failoverNotice?.let { lastNotice = it }
        AnimatedVisibility(
            visible = failoverNotice != null && err == null,
            enter = fadeIn(tween(220)) + slideInVertically(spring(dampingRatio = 0.75f, stiffness = 380f)) { -it },
            exit = fadeOut(tween(180)) + slideOutVertically(tween(220)) { -it },
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 76.dp)
        ) {
            // The video surface cannot be blurred from Compose, so this is a translucent glass tint.
            Text(
                text = lastNotice,
                color = Color.White,
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Color(0xB3202020))
                    .border(0.5.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(50))
                    .padding(horizontal = 18.dp, vertical = 10.dp)
            )
        }

        // Buffering spinner during active playback with live cache speed
        if ((isPreparingHttp || (resolvedPlaybackUrl != null && playerState.isBuffering)) && err == null && !showAudioPanel) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.align(Alignment.Center)
            ) {
                CircularProgressIndicator(color = NetflixRed, strokeWidth = 3.dp)
                val pct = playerState.bufferingPercent.toInt().coerceIn(0, 100)
                val speed = playerState.cacheSpeedBps
                if (pct > 0 || speed > 0L) {
                    Spacer(Modifier.height(10.dp))
                    val label = buildString {
                        append("Buffering")
                        if (pct > 0) append(" $pct%")
                        if (speed > 0L) append(" • ${FormatUtils.formatSpeed(speed)}")
                    }
                    Text(
                        text = label,
                        color = Color.White.copy(alpha = 0.90f),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .background(Color.Black.copy(alpha = 0.58f), RoundedCornerShape(50))
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                    )
                }
            }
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

        // Netflix Double-Tap Animated Rotating Arrow Ripple (-10s left / +10s right)
        AnimatedVisibility(
            visible = doubleTapSide != 0,
            enter = fadeIn(tween(120)),
            exit = fadeOut(tween(260)),
            modifier = Modifier
                .align(if (doubleTapSide < 0) Alignment.CenterStart else Alignment.CenterEnd)
                .padding(horizontal = 56.dp)
        ) {
            val isBack = doubleTapSide < 0
            val rot by animateFloatAsState(
                targetValue = if (isBack) -35f else 35f,
                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
                label = "doubleTapRot"
            )
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .background(Color.Black.copy(alpha = 0.42f), CircleShape)
                    .padding(horizontal = 24.dp, vertical = 18.dp)
            ) {
                Icon(
                    imageVector = if (isBack) Icons.Rounded.Replay10 else Icons.Rounded.Forward10,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier
                        .size(44.dp)
                        .graphicsLayer { rotationZ = rot }
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = if (isBack) "−10s" else "+10s",
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // Left-Side Vertical Translucent Brightness Bar (Netflix Style)
        AnimatedVisibility(
            visible = activeVerticalAxis == DragAxis.LEFT_BRIGHTNESS,
            enter = fadeIn(tween(100)),
            exit = fadeOut(tween(240)),
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 28.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .background(Color.Black.copy(alpha = 0.56f), RoundedCornerShape(24.dp))
                    .padding(horizontal = 10.dp, vertical = 14.dp)
            ) {
                Icon(Icons.Rounded.Brightness6, null, tint = Color.White, modifier = Modifier.size(18.dp))
                Box(
                    modifier = Modifier
                        .width(6.dp)
                        .height(126.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.25f))
                ) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height((126f * brightnessFraction.coerceIn(0.02f, 1f)).dp)
                            .clip(RoundedCornerShape(50))
                            .background(Color.White)
                    )
                }
            }
        }

        // Right-Side Vertical Translucent Volume Bar (Netflix Style)
        AnimatedVisibility(
            visible = activeVerticalAxis == DragAxis.RIGHT_VOLUME,
            enter = fadeIn(tween(100)),
            exit = fadeOut(tween(240)),
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 28.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .background(Color.Black.copy(alpha = 0.56f), RoundedCornerShape(24.dp))
                    .padding(horizontal = 10.dp, vertical = 14.dp)
            ) {
                Icon(Icons.AutoMirrored.Rounded.VolumeUp, null, tint = Color.White, modifier = Modifier.size(18.dp))
                Box(
                    modifier = Modifier
                        .width(6.dp)
                        .height(126.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.25f))
                ) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height((126f * volumeFraction.coerceIn(0f, 1f)).dp)
                            .clip(RoundedCornerShape(50))
                            .background(Color.White)
                    )
                }
            }
        }

        // Screen Locked Pill (tapping unlocks cleanly)
        AnimatedVisibility(
            visible = isScreenLocked && showControls && resolvedPlaybackUrl != null && err == null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 32.dp)
        ) {
            Surface(
                color = Color.Black.copy(alpha = 0.78f),
                shape = RoundedCornerShape(50),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        isScreenLocked = false
                        controlsInteractionTick += 1
                    }
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 11.dp)
                ) {
                    Icon(Icons.Rounded.LockOpen, null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Screen Locked — Tap to Unlock",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        // 1:1 Netflix Player Controls HUD (auto-hides in 3 seconds!)
        AnimatedVisibility(
            visible = showControls && !isScreenLocked && !showAudioPanel && !showSubtitleStyleDialog && resolvedPlaybackUrl != null && err == null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Black.copy(alpha = 0.80f),
                            0.30f to Color.Transparent,
                            0.65f to Color.Transparent,
                            1f to Color.Black.copy(alpha = 0.90f)
                        )
                    )
            ) {
                // Top Bar: Back | Centered Title & Episode | Aspect Ratio + Direct/HW Badge + Cast
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                        .align(Alignment.TopCenter)
                ) {
                    IconButton(onClick = exitPlayer) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = Color.White)
                    }
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = req.title,
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val metaLine = buildString {
                            req.subtitle?.let { append(it).append(" · ") }
                            append(
                                when {
                                    settings.decoderMode == DecoderMode.SOFTWARE || playerState.fellBackToSoftware -> "SW"
                                    settings.decoderMode == DecoderMode.HARDWARE -> "Copy"
                                    playerState.activeVideoOutput == "mediacodec_embed" -> "Direct"
                                    else -> "HW"
                                }
                            )
                            if (playerState.nightMode != NightMode.OFF) append(" · Night")
                            if (playerState.audioAmplificationDb != 0) append(" · ${MpvOptionsBuilder.formatAmplificationDb(playerState.audioAmplificationDb)}")
                            if (req.stream.isP2p && activeTorrentStats.isActive && !settings.hideTorrentStats) {
                                append(" · ${FormatUtils.formatSpeed(activeTorrentStats.downloadSpeedBps)} · ${activeTorrentStats.seeds}s")
                            }
                        }
                        Text(
                            text = metaLine,
                            color = Color.White.copy(alpha = 0.72f),
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    // Aspect Ratio Toggle (Fit / Fill)
                    Surface(
                        color = Color.White.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(4.dp),
                        modifier = Modifier
                            .padding(end = 6.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                controlsInteractionTick += 1
                                val next = controller.cycleVideoScaleMode()
                                viewModel.onVideoScaleModeChanged(next)
                                gestureHudText = MpvOptionsBuilder.formatAspectToastLabel(
                                    requested = next,
                                    effective = controller.state.value.effectiveScaleMode
                                )
                            }
                    ) {
                        Text(
                            text = playerState.videoScaleMode.label.uppercase(),
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                        )
                    }
                    // Decoder Toggle Badge (Direct / HW / Copy / SW)
                    Surface(
                        color = Color.White.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(4.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                controlsInteractionTick += 1
                                showDecoderDialog = true
                            }
                    ) {
                        Text(
                            text = when {
                                settings.decoderMode == DecoderMode.SOFTWARE || playerState.fellBackToSoftware -> "SW"
                                settings.decoderMode == DecoderMode.HARDWARE -> "Copy"
                                playerState.activeVideoOutput == "mediacodec_embed" -> "Direct"
                                else -> "HW"
                            },
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                        )
                    }
                    IconButton(onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        controlsInteractionTick += 1
                        liveMediaInfo = controller.readMediaInfo(req, activeTorrentStats)
                        showStreamInfoDialog = true
                    }) {
                        Icon(Icons.Rounded.Cast, "Stream Info / Cast", tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                }

                // Center Transport: Replay 10 | Large Play/Pause | Forward 10
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(54.dp),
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
                        Icon(Icons.Rounded.Replay10, "Rewind ${settings.seekIntervalSeconds}s", tint = Color.White, modifier = Modifier.size(40.dp))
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
                        modifier = Modifier.size(72.dp)
                    ) {
                        Icon(
                            imageVector = if (playerState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = "Play/Pause",
                            tint = Color.White,
                            modifier = Modifier.size(58.dp)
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
                        Icon(Icons.Rounded.Forward10, "Forward ${settings.seekIntervalSeconds}s", tint = Color.White, modifier = Modifier.size(40.dp))
                    }
                }

                // Bottom Netflix Red Scrubber + Utility Icon/Label Row
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 10.dp)
                ) {
                    NetflixSeekBar(
                        positionMs = playerState.positionMs,
                        durationMs = playerState.durationMs,
                        bufferedFraction = if (req.stream.isP2p) {
                            (activeTorrentStats.progressPercent / 100f).coerceIn(0f, 1f)
                        } else if (playerState.durationMs > 0L) {
                            (playerState.bufferedPositionMs.toFloat() / playerState.durationMs.toFloat()).coerceIn(0f, 1f)
                        } else 0f,
                        onUserInteraction = { controlsInteractionTick += 1 },
                        onSeekCommit = { targetMs ->
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            controller.seekTo(targetMs)
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(6.dp))
                    val effectActive = pictureConfig.preset != com.aritraflix.app.domain.model.VideoPicturePreset.OFF
                    val audioActive = playerState.nightMode != NightMode.OFF || playerState.audioAmplificationDb != 0
                    val speedLabel = if (abs(playbackSpeed - 1.0f) < 0.01f) "Speed (1x)" else "Speed (${playbackSpeed}x)"
                    Row(
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 4.dp)
                    ) {
                        NetflixPlayerUtilAction(
                            icon = Icons.Rounded.Speed,
                            label = speedLabel,
                            active = abs(playbackSpeed - 1.0f) > 0.01f,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                controlsInteractionTick += 1
                                showSpeedDialog = true
                            }
                        )
                        NetflixPlayerUtilAction(
                            icon = Icons.Rounded.Lock,
                            label = "Lock",
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                isScreenLocked = true
                                showControls = true
                                controlsInteractionTick += 1
                            }
                        )
                        NetflixPlayerUtilAction(
                            icon = Icons.Rounded.GraphicEq,
                            label = "Audio",
                            active = audioActive,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                controlsInteractionTick += 1
                                activePanelTab = PanelTab.AUDIO
                                showAudioPanel = true
                            }
                        )
                        NetflixPlayerUtilAction(
                            icon = Icons.Rounded.Subtitles,
                            label = "Subtitles",
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                controlsInteractionTick += 1
                                showTracksDialog = true
                            }
                        )
                        NetflixPlayerUtilAction(
                            icon = Icons.Rounded.AutoFixHigh,
                            label = "Video Effect",
                            active = effectActive,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                controlsInteractionTick += 1
                                showAudioPanel = false
                                showVideoEffectSheet = true
                            }
                        )
                        NetflixPlayerUtilAction(
                            icon = Icons.Rounded.Info,
                            label = "Streams",
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                controlsInteractionTick += 1
                                liveMediaInfo = controller.readMediaInfo(req, activeTorrentStats)
                                showStreamInfoDialog = true
                            }
                        )
                    }
                }
            }
        }

        // Unified Right-Side Tabbed Sheet: Audio & Night Mode | Audio/Subtitle Sync | Picture (Morphe Presets + Fine-Tune)
        AnimatedVisibility(
            visible = showAudioPanel && resolvedPlaybackUrl != null && err == null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = if (activePanelTab == PanelTab.PICTURE) 0.06f else 0.44f))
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
                    audioStatus = audioStatus,
                    bitPerfectUsbEnabled = settings.bitPerfectUsbEnabled,
                    iemStereoMode = settings.iemStereoMode,
                    allowVolumeBoost = settings.allowVolumeBoost,
                    pictureConfig = pictureConfig,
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
                        val clamped = MpvOptionsBuilder.computeEffectiveAmplificationDb(
                            requestedDb = newDb,
                            bitPerfectMode = settings.bitPerfectUsbEnabled,
                            allowVolumeBoost = settings.allowVolumeBoost
                        )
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
                    onToggleBitPerfectUsb = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        viewModel.setBitPerfectUsbEnabled(!settings.bitPerfectUsbEnabled)
                    },
                    onIemStereoModeSelect = { mode ->
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        controller.setIemStereoMode(mode)
                        viewModel.setIemStereoMode(mode)
                    },
                    onToggleAllowVolumeBoost = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        viewModel.setAllowVolumeBoost(!settings.allowVolumeBoost)
                    },
                    onSelectPicturePreset = { preset ->
                        viewModel.setVideoPicturePreset(preset)
                    },
                    onPictureSlidersChange = { b, c, s ->
                        viewModel.onVideoPictureChanged(b, c, s)
                    },
                    onResetPicture = {
                        viewModel.resetVideoPicture()
                    },
                    onDismiss = { showAudioPanel = false },
                    modifier = Modifier.align(Alignment.CenterEnd)
                )
            }
        }

        VideoEffectSheet(
            visible = showVideoEffectSheet && resolvedPlaybackUrl != null && err == null,
            pictureConfig = pictureConfig,
            customEffects = settings.customVideoEffects,
            isHdrContent = playerState.isHdrContent,
            isComparingOriginal = isComparingOriginal,
            onCompareOriginalChange = { isComparingOriginal = it },
            onSelectPreset = { preset -> viewModel.setVideoPicturePreset(preset) },
            onSelectCustomEffect = { custom -> viewModel.selectCustomVideoEffect(custom) },
            onIntensityChange = { value -> viewModel.setVideoEffectIntensity(value) },
            onSlidersChange = { b, c, s -> viewModel.onVideoPictureChanged(b, c, s) },
            onReset = { viewModel.resetVideoPicture() },
            onDismiss = {
                isComparingOriginal = false
                showVideoEffectSheet = false
            }
        )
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
                    InfoRow("Audio Output", "${audioStatus.badgeLabel} (${audioStatus.deviceName})")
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
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = NetflixDivider)
                    Text(
                        "Video Renderer",
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(bottom = 6.dp)
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.horizontalScroll(rememberScrollState())
                    ) {
                        listOf(
                            "auto" to "Auto (Eco)",
                            "mediacodec_embed" to "Direct HW",
                            "gpu" to "GPU (Cool)",
                            "gpu-next" to "GPU-Next"
                        ).forEach { (vo, label) ->
                            val selected = if (vo == "auto") {
                                playerState.autoVideoOutputEnabled
                            } else {
                                !playerState.autoVideoOutputEnabled && playerState.activeVideoOutput == vo
                            }
                            Surface(
                                color = if (selected) tokens.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                                shape = RoundedCornerShape(50),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        if (vo == "auto") {
                                            controller.setAutoVideoOutput()
                                        } else {
                                            controller.switchVideoOutput(vo)
                                        }
                                        showDecoderDialog = false
                                    }
                            ) {
                                Text(
                                    text = label,
                                    color = if (selected) tokens.onPrimary else MaterialTheme.colorScheme.onSurface,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Active: ${playerState.activeVideoOutput}. Auto (Eco) uses Direct HW (zero OpenGL, coolest battery like VLC) and switches seamlessly to GPU for embedded subs, FX shaders, sliders, or Zoom.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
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
            dismissButton = {
                TextButton(
                    onClick = {
                        showTracksDialog = false
                        showSubtitleStyleDialog = true
                    }
                ) {
                    Text("Style (Glass)", color = NetflixRed, fontWeight = FontWeight.Bold)
                }
            },
            confirmButton = {
                TextButton(onClick = { showTracksDialog = false }) { Text("Close", color = Color.White) }
            }
        )
    }

    if (showSpeedDialog) {
        val speeds = listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
        com.aritraflix.app.ui.components.AritraAlertDialog(
            onDismissRequest = { showSpeedDialog = false },
            title = { Text("Playback Speed", color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    speeds.forEach { sp ->
                        val selected = abs(playbackSpeed - sp) < 0.01f
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    playbackSpeed = sp
                                    controller.setPlaybackSpeed(sp)
                                    showSpeedDialog = false
                                }
                                .padding(vertical = 8.dp)
                        ) {
                            RadioButton(
                                selected = selected,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    playbackSpeed = sp
                                    controller.setPlaybackSpeed(sp)
                                    showSpeedDialog = false
                                },
                                colors = RadioButtonDefaults.colors(selectedColor = NetflixRed)
                            )
                            Text(
                                text = if (sp == 1.0f) "1.0x (Normal)" else "${sp}x",
                                color = if (selected) Color.White else Color.White.copy(alpha = 0.80f),
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                fontSize = 15.sp
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSpeedDialog = false }) {
                    Text("Close", color = Color.White)
                }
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
                // STRICTLY decoupled from libmpv playback teardown: updates ONLY immutable Compose StateFlow + DataStore!
                // Never releases, recreates, or reloads libmpv when changing subtitle style.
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

/** The title's artwork as soft frosted glass behind the loading spinner. */
@Composable
private fun FrostedLoadingArt(artworkUrl: String?) {
    if (artworkUrl.isNullOrBlank()) return
    val context = LocalContext.current
    // Decoded tiny: it is blurred anyway, and memory and GPU time matter while a stream starts.
    val request = remember(artworkUrl) {
        coil.request.ImageRequest.Builder(context).data(artworkUrl).size(160).crossfade(400).build()
    }
    coil.compose.AsyncImage(
        model = request,
        contentDescription = null,
        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
        modifier = Modifier.fillMaxSize().blur(36.dp)
    )
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.66f)))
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
                                text = MpvOptionsBuilder.formatSeekDeltaMs(deltaMs),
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
private fun MpvVideoSurface(surfaceCallback: SurfaceHolder.Callback) {
    AndroidView(
        factory = { ctx ->
            SurfaceView(ctx).apply {
                holder.addCallback(surfaceCallback)
            }
        },
        modifier = Modifier.fillMaxSize()
    )
}

private fun readInitialBrightness(activity: Activity?, context: Context): Float {
    val overrideVal = activity?.window?.attributes?.screenBrightness ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
    if (overrideVal >= 0f) {
        return overrideVal.coerceIn(0.01f, 1.0f)
    }
    return runCatching {
        val raw = Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS)
        MpvOptionsBuilder.normalizeSystemBrightness(raw)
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

@Composable
private fun NetflixPlayerUtilAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean = false,
    onClick: () -> Unit
) {
    val fg = if (active) NetflixRed else Color.White
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        Icon(imageVector = icon, contentDescription = label, tint = fg, modifier = Modifier.size(20.dp))
        Spacer(Modifier.height(3.dp))
        Text(
            text = label,
            color = fg,
            fontSize = 11.sp,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            softWrap = false
        )
    }
}
