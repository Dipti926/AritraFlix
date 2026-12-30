package com.aritraflix.app.ui.player

import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritraflix.app.domain.model.CaptionBackgroundStyle
import com.aritraflix.app.domain.model.CaptionEdgeStyle
import com.aritraflix.app.domain.model.SubtitleFont
import com.aritraflix.app.domain.model.SubtitleStyle
import com.aritraflix.app.engine.player.SubtitleCue

/**
 * Real-time subtitle overlay rendered directly in Jetpack Compose above the libmpv SurfaceView.
 * - When `style.showBackground` is false, renders ONLY crisp floating text (zero pill/bar/border/blur).
 * - When `style.showBackground` is true, renders a separate background layer behind the text so
 *   blur (`RenderEffect.createBlurEffect` on API 31+, frosted gradient fallback on older APIs)
 *   never blurs the foreground subtitle text.
 */
@Composable
fun StyledSubtitleOverlay(
    cue: SubtitleCue?,
    style: SubtitleStyle,
    controlsVisible: Boolean,
    modifier: Modifier = Modifier
) {
    val textColor = Color(style.fontColorArgb)
    val fontFamily = when (style.fontFamily) {
        SubtitleFont.DEFAULT -> FontFamily.Default
        SubtitleFont.SANS -> FontFamily.SansSerif
        SubtitleFont.SERIF -> FontFamily.Serif
        SubtitleFont.MONO -> FontFamily.Monospace
    }
    val clampedSizeSp = style.fontSizeSp.coerceIn(12, 34)
    val sizeSp = clampedSizeSp.sp
    val lineH = (clampedSizeSp * 1.24f).sp
    val weight = if (style.isBold) FontWeight.Bold else FontWeight.SemiBold
    val desiredBottom = style.verticalOffsetDp.coerceIn(8, 220)
    val baseBottom = if (controlsVisible) maxOf(desiredBottom, 104).dp else desiredBottom.dp
    val xOffset = style.horizontalOffsetDp.coerceIn(-140, 140).dp

    val showBg = style.showBackground
    val bgAlpha = style.backgroundAlpha.coerceIn(0f, 0.85f)
    val blurDp = style.backgroundBlurDp.coerceIn(0f, 25f)
    val blurFactor = blurDp / 25f
    val containerShape = when (style.backgroundStyle) {
        CaptionBackgroundStyle.SOLID_BOX -> RoundedCornerShape(6.dp)
        else -> RoundedCornerShape(16.dp)
    }
    val effectiveEdge = if (!showBg && style.edgeStyle == CaptionEdgeStyle.NONE) {
        CaptionEdgeStyle.DROP_SHADOW
    } else {
        style.edgeStyle
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(start = 24.dp, end = 24.dp, bottom = baseBottom)
    ) {
        AnimatedContent(
            targetState = cue?.text.orEmpty(),
            transitionSpec = { fadeIn(tween(80)) togetherWith fadeOut(tween(60)) },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .offset(x = xOffset),
            label = "netflixSubFade"
        ) { text ->
            if (text.isNotBlank()) {
                if (showBg) {
                    val useNativeBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && blurDp > 0.5f
                    val bgBrush = if (useNativeBlur) {
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0xFF1E2026).copy(alpha = (bgAlpha * 0.90f).coerceIn(0f, 0.85f)),
                                Color.Black.copy(alpha = bgAlpha)
                            )
                        )
                    } else {
                        // Graceful frosted opacity gradient fallback for older Android versions or 0dp blur
                        val frostLift = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) blurFactor * 0.14f else 0f
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0xFF22242C).copy(alpha = (bgAlpha + frostLift * 0.8f).coerceIn(0f, 0.85f)),
                                Color.Black.copy(alpha = (bgAlpha + frostLift).coerceIn(0f, 0.85f))
                            )
                        )
                    }

                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.widthIn(max = 740.dp)
                    ) {
                        // Separate background layer — blur NEVER touches foreground text!
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .then(
                                    if (useNativeBlur) {
                                        Modifier.graphicsLayer {
                                            val r = blurDp.dp.toPx().coerceAtLeast(1f)
                                            renderEffect = RenderEffect.createBlurEffect(
                                                r,
                                                r,
                                                Shader.TileMode.DECAL
                                            ).asComposeRenderEffect()
                                        }
                                    } else {
                                        Modifier
                                    }
                                )
                                .background(brush = bgBrush, shape = containerShape)
                        )

                        // Crisp unblurred hairline rim when background bar has visible tint or blur
                        if (bgAlpha > 0.04f || blurDp > 0.5f) {
                            val rimAlpha = ((0.10f + blurFactor * 0.20f) * if (bgAlpha > 0.04f) 1f else 0.7f)
                                .coerceIn(0.08f, 0.30f)
                            Box(
                                modifier = Modifier
                                    .matchParentSize()
                                    .border(
                                        width = 1.dp,
                                        color = Color.White.copy(alpha = rimAlpha),
                                        shape = containerShape
                                    )
                            )
                        }

                        // Foreground crisp subtitle text
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp)
                        ) {
                            SubtitleCueText(
                                text = text,
                                textColor = textColor,
                                fontFamily = fontFamily,
                                sizeSp = sizeSp,
                                lineH = lineH,
                                weight = weight,
                                edgeStyle = effectiveEdge,
                                outlineThickness = style.outlineThickness
                            )
                        }
                    }
                } else {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.widthIn(max = 720.dp)
                    ) {
                        SubtitleCueText(
                            text = text,
                            textColor = textColor,
                            fontFamily = fontFamily,
                            sizeSp = sizeSp,
                            lineH = lineH,
                            weight = weight,
                            edgeStyle = effectiveEdge,
                            outlineThickness = style.outlineThickness
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SubtitleCueText(
    text: String,
    textColor: Color,
    fontFamily: FontFamily,
    sizeSp: TextUnit,
    lineH: TextUnit,
    weight: FontWeight,
    edgeStyle: CaptionEdgeStyle,
    outlineThickness: Int
) {
    when (edgeStyle) {
        CaptionEdgeStyle.CRISP_OUTLINE -> {
            val strokeWidth = (outlineThickness.coerceIn(1, 3) * 2.5f).coerceAtLeast(3.5f)
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = text,
                    textAlign = TextAlign.Center,
                    style = TextStyle(
                        fontFamily = fontFamily,
                        fontSize = sizeSp,
                        lineHeight = lineH,
                        fontWeight = weight,
                        color = Color.Black.copy(alpha = 0.92f),
                        drawStyle = Stroke(
                            miter = 4f,
                            width = strokeWidth,
                            join = StrokeJoin.Round
                        )
                    )
                )
                Text(
                    text = text,
                    color = textColor,
                    textAlign = TextAlign.Center,
                    style = TextStyle(
                        fontFamily = fontFamily,
                        fontSize = sizeSp,
                        lineHeight = lineH,
                        fontWeight = weight
                    )
                )
            }
        }
        CaptionEdgeStyle.DROP_SHADOW -> {
            Text(
                text = text,
                color = textColor,
                textAlign = TextAlign.Center,
                style = TextStyle(
                    fontFamily = fontFamily,
                    fontSize = sizeSp,
                    lineHeight = lineH,
                    fontWeight = weight,
                    shadow = Shadow(
                        color = Color.Black.copy(alpha = 0.85f),
                        offset = Offset(0f, 3f),
                        blurRadius = 6f
                    )
                )
            )
        }
        CaptionEdgeStyle.SOFT_GLOW -> {
            Text(
                text = text,
                color = textColor,
                textAlign = TextAlign.Center,
                style = TextStyle(
                    fontFamily = fontFamily,
                    fontSize = sizeSp,
                    lineHeight = lineH,
                    fontWeight = weight,
                    shadow = Shadow(
                        color = textColor.copy(alpha = 0.45f),
                        offset = Offset.Zero,
                        blurRadius = 12f
                    )
                )
            )
        }
        CaptionEdgeStyle.NONE -> {
            Text(
                text = text,
                color = textColor,
                textAlign = TextAlign.Center,
                style = TextStyle(
                    fontFamily = fontFamily,
                    fontSize = sizeSp,
                    lineHeight = lineH,
                    fontWeight = weight
                )
            )
        }
    }
}
