package com.aritraflix.app.ui.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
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
 * Real-time subtitle overlay rendered directly in Jetpack Compose above the LibVLC surface.
 * - Clean Netflix-style default (transparent background, crisp centered black outline, zero box/border/clone).
 * - Applies font family, size, color, vertical/horizontal offset, presets, opacity, border, and edge styles
 *   instantaneously on the next Compose frame with zero LibVLC reload or stutter.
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

    val hasBackground = style.backgroundStyle != CaptionBackgroundStyle.NONE || style.backgroundOpacityPercent > 0
    val isGlass = style.backgroundStyle == CaptionBackgroundStyle.GLASS_PILL
    val rawOpacity = style.backgroundOpacityPercent.coerceIn(0, 100) / 100f
    val bgAlpha = when {
        !hasBackground -> 0f
        isGlass -> (rawOpacity * 0.65f).coerceIn(0.18f, 0.72f)
        style.backgroundStyle == CaptionBackgroundStyle.SOLID_BOX -> rawOpacity.coerceIn(0.25f, 0.96f)
        else -> (rawOpacity * 0.85f).coerceIn(0.2f, 0.9f)
    }
    val containerShape = when (style.backgroundStyle) {
        CaptionBackgroundStyle.SOLID_BOX -> RoundedCornerShape(6.dp)
        else -> RoundedCornerShape(16.dp)
    }
    val containerBorder = if (hasBackground && (style.showBackgroundBorder || isGlass)) {
        BorderStroke(1.dp, Color.White.copy(alpha = 0.28f))
    } else {
        null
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
                if (hasBackground) {
                    Surface(
                        color = Color.Black.copy(alpha = bgAlpha),
                        shape = containerShape,
                        border = containerBorder,
                        modifier = Modifier.widthIn(max = 740.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                        ) {
                            SubtitleCueText(
                                text = text,
                                textColor = textColor,
                                fontFamily = fontFamily,
                                sizeSp = sizeSp,
                                lineH = lineH,
                                weight = weight,
                                edgeStyle = style.edgeStyle,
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
                            edgeStyle = style.edgeStyle,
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
