package com.aritraflix.app.ui.splash

import android.animation.ValueAnimator
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import com.aritraflix.app.ui.theme.NetflixDesignSystem
import kotlinx.coroutines.withTimeoutOrNull

private const val INTRO_MS = 2_000
private const val CHIME_PREPARE_LIMIT_MS = 250L

private val Emphasized = CubicBezierEasing(0.2f, 0f, 0f, 1f)
private val Accelerate = CubicBezierEasing(0.5f, 0f, 0.9f, 0.4f)

/** Progress of a phase that runs from [from] to [to] of the whole intro. */
private fun phase(t: Float, from: Float, to: Float): Float = ((t - from) / (to - from)).coerceIn(0f, 1f)

/**
 * Cold-start intro: the ribbon **A** is folded stroke by stroke, lands with the chime, then the
 * camera flies through it into streaks of light and Home appears. Home loads underneath meanwhile.
 * A tap skips it, and it is left out entirely when system animations are turned off.
 */
@Composable
fun IntroSplash(
    soundEnabled: Boolean,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val time = remember { Animatable(0f) }
    val currentOnFinished by rememberUpdatedState(onFinished)

    LaunchedEffect(Unit) {
        if (!ValueAnimator.areAnimatorsEnabled()) {
            currentOnFinished()
            return@LaunchedEffect
        }
        // A slow device must not hold up the app for the sake of a sound.
        if (soundEnabled) {
            withTimeoutOrNull(CHIME_PREPARE_LIMIT_MS) { IntroChime.prepare(context.applicationContext) }?.start()
        }
        time.animateTo(1f, tween(INTRO_MS, easing = LinearEasing))
        currentOnFinished()
    }

    // Everything animated is read in the draw phase only, so no frame recomposes anything.
    Canvas(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(Unit) { detectTapGestures { currentOnFinished() } }
            .graphicsLayer { alpha = 1f - phase(time.value, 0.86f, 1f) }
    ) {
        drawIntroFrame(time.value)
    }
}

internal fun DrawScope.drawIntroFrame(t: Float) {
    drawRect(NetflixDesignSystem.CanvasBlack)

    val left = Emphasized.transform(phase(t, 0.04f, 0.20f))
    val right = Emphasized.transform(phase(t, 0.10f, 0.27f))
    val bar = Emphasized.transform(phase(t, 0.19f, 0.34f))
    val fly = Accelerate.transform(phase(t, 0.60f, 0.94f))
    val glow = phase(t, 0.17f, 0.30f) * (1f - phase(t, 0.62f, 0.85f))

    val side = size.minDimension * 0.42f
    val breathe = 1f + 0.05f * phase(t, 0.20f, 0.60f)
    val scale = breathe * (1f + fly * 16f)

    if (glow > 0f) {
        val radius = side * 1.25f
        drawCircle(
            brush = Brush.radialGradient(
                listOf(NetflixDesignSystem.Red.copy(alpha = 0.34f * glow), Color.Transparent),
                center = center,
                radius = radius
            ),
            radius = radius
        )
    }

    if (fly > 0f) drawLightStreaks(fly)

    val monogramAlpha = 1f - phase(t, 0.76f, 0.90f)
    if (monogramAlpha > 0f) {
        withTransform({
            // Fly through the opening of the A rather than its solid centre.
            scale(scale, scale, pivot = Offset(center.x, center.y - side * 0.06f))
            translate(center.x - side / 2f, center.y - side / 2f)
        }) {
            drawRibbonA(side, left, right, bar, monogramAlpha)
        }
    }
}

/** The folded-ribbon A. Each part is revealed by its own 0..1 progress. */
private fun DrawScope.drawRibbonA(side: Float, left: Float, right: Float, bar: Float, alpha: Float) {
    fun quad(vararg p: Float) = Path().apply {
        moveTo(side * p[0], side * p[1])
        lineTo(side * p[2], side * p[3])
        lineTo(side * p[4], side * p[5])
        lineTo(side * p[6], side * p[7])
        close()
    }
    // Right leg falls from the apex.
    clipRect(0f, 0f, side, side * (0.06f + 0.9f * right)) {
        drawPath(
            quad(0.86f, 0.94f, 0.58f, 0.08f, 0.42f, 0.08f, 0.70f, 0.94f),
            Brush.verticalGradient(
                listOf(Color(0xFF7A0410), NetflixDesignSystem.RedDark),
                startY = side * 0.08f,
                endY = side * 0.94f
            ),
            alpha = alpha
        )
    }
    clipRect(0f, 0f, side * (0.28f + 0.46f * bar), side) {
        drawPath(quad(0.28f, 0.66f, 0.72f, 0.66f, 0.67f, 0.51f, 0.33f, 0.51f), Color(0xFF99050D), alpha = alpha * bar)
    }
    // Left leg sweeps up last in depth order, so it folds over the other two.
    clipRect(0f, side * (0.96f - 0.9f * left), side, side) {
        drawPath(
            quad(0.14f, 0.94f, 0.42f, 0.08f, 0.58f, 0.08f, 0.30f, 0.94f),
            Brush.linearGradient(
                listOf(Color(0xFFFF2B38), NetflixDesignSystem.Red, NetflixDesignSystem.RedDark),
                start = Offset(side * 0.5f, 0f),
                end = Offset(side * 0.2f, side)
            ),
            alpha = alpha
        )
        drawLine(
            Color.White.copy(alpha = 0.22f * alpha),
            Offset(side * 0.435f, side * 0.10f),
            Offset(side * 0.165f, side * 0.92f),
            strokeWidth = side * 0.006f
        )
    }
}

private const val STREAKS = 34

/** Beams of light that rush past as the camera passes through the A. */
private fun DrawScope.drawLightStreaks(fly: Float) {
    val strength = phase(fly, 0.02f, 0.35f) * (1f - phase(fly, 0.72f, 1f))
    if (strength <= 0f) return
    for (i in 0 until STREAKS) {
        // Evenly spread, but irregular: golden-ratio steps need no random state.
        val seed = (i * 0.618034f) % 1f
        val other = (i * 0.381966f + 0.17f) % 1f
        val offset = (seed - 0.5f) * 2f
        val x = center.x + offset * size.width * (0.12f + fly * 1.5f)
        val width = size.width * (0.003f + 0.026f * other) * (0.4f + fly * 1.6f)
        if (x < -width || x > size.width + width) continue
        val tint = when {
            other < 0.45f -> lerp(NetflixDesignSystem.Red, Color(0xFFFF6A3D), seed)
            other < 0.8f -> lerp(Color(0xFF8E0B3A), NetflixDesignSystem.Red, seed)
            else -> lerp(Color(0xFFFFB36B), Color(0xFFFF3D5A), seed)
        }
        drawRect(
            brush = Brush.verticalGradient(
                0f to Color.Transparent,
                0.25f + 0.2f * seed to tint.copy(alpha = strength * (0.35f + 0.55f * other)),
                1f to Color.Transparent
            ),
            topLeft = Offset(x - width / 2f, 0f),
            size = Size(width, size.height),
            blendMode = BlendMode.Plus
        )
    }
}
