package com.aritraflix.app.ui.splash

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.decode.ImageDecoderDecoder
import coil.request.ImageRequest
import com.aritraflix.app.R
import kotlinx.coroutines.delay

/**
 * Pure audio safeguard helper: returns true only when ringer is normal AND media volume > 0,
 * so the intro chime strictly respects silent/vibrate mode and muted devices.
 */
internal fun shouldPlayIntroChime(ringerMode: Int, mediaVolume: Int): Boolean =
    ringerMode == AudioManager.RINGER_MODE_NORMAL && mediaVolume > 0

/**
 * Netflix-inspired cinematic intro splash overlay for AritraFlix.
 *
 * - Plays the animated AritraFlix ribbon-A GIF via Coil's hardware-backed [ImageDecoderDecoder].
 * - Triggers the original synthesized intro chime ([R.raw.aritraflix_intro]) synchronized with
 *   the animation start, respecting silent/vibrate mode and zero media volume.
 * - Strictly capped at [MAX_SPLASH_DURATION_MS] (~2.6s) with instant tap-to-skip so startup is
 *   never delayed.
 * - Releases [MediaPlayer] immediately on completion, skip, error, or dispose (zero leaks).
 */
@Composable
fun SplashIntroOverlay(
    onFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    val imageLoader = remember(context) {
        ImageLoader.Builder(context)
            .components {
                add(ImageDecoderDecoder.Factory())
            }
            .build()
    }

    val logoAlpha = remember { Animatable(0f) }
    val logoScale = remember { Animatable(0.90f) }
    val bgProgress = remember { Animatable(0f) }

    // Manage intro MediaPlayer lifecycle with strict cleanup
    DisposableEffect(context) {
        val player = createSafeIntroPlayer(context)
        runCatching { player?.start() }
        onDispose {
            releaseSafely(player)
            runCatching { imageLoader.shutdown() }
        }
    }

    // Drive single-shot fade/scale & auto-dismiss cap (2.6s)
    LaunchedEffect(Unit) {
        bgProgress.animateTo(1f, animationSpec = tween(durationMillis = 1200, easing = FastOutSlowInEasing))
    }
    LaunchedEffect(Unit) {
        logoAlpha.animateTo(1f, animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing))
    }
    LaunchedEffect(Unit) {
        logoScale.animateTo(1f, animationSpec = tween(durationMillis = 2000, easing = FastOutSlowInEasing))
    }
    LaunchedEffect(Unit) {
        delay(MAX_SPLASH_DURATION_MS)
        onFinished()
    }

    val topBg = Color(0xFF000000)
    val bottomBg = Color(
        red = 0x14 / 255f * bgProgress.value,
        green = 0x14 / 255f * bgProgress.value,
        blue = 0x14 / 255f * bgProgress.value,
        alpha = 1f
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(topBg, bottomBg)))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onFinished
            )
    ) {
        AsyncImage(
            model = ImageRequest.Builder(context)
                .data(R.drawable.aritraflix_logo_anim)
                .crossfade(false)
                .build(),
            imageLoader = imageLoader,
            contentDescription = "AritraFlix",
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .size(280.dp)
                .graphicsLayer {
                    alpha = logoAlpha.value
                    scaleX = logoScale.value
                    scaleY = logoScale.value
                }
        )
    }
}

private const val MAX_SPLASH_DURATION_MS = 2_600L

private fun createSafeIntroPlayer(context: Context): MediaPlayer? {
    return runCatching {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return@runCatching null
        val mediaVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        if (!shouldPlayIntroChime(audioManager.ringerMode, mediaVol)) {
            return@runCatching null
        }

        val afd = context.resources.openRawResourceFd(R.raw.aritraflix_intro)
            ?: return@runCatching null
        MediaPlayer().apply {
            setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
            afd.close()
            setOnCompletionListener { mp -> releaseSafely(mp) }
            setOnErrorListener { mp, _, _ ->
                releaseSafely(mp)
                true
            }
            prepare()
        }
    }.getOrNull()
}

private fun releaseSafely(player: MediaPlayer?) {
    if (player == null) return
    runCatching {
        if (player.isPlaying) player.stop()
    }
    runCatching {
        player.release()
    }
}
