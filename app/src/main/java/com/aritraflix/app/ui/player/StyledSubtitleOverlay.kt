package com.aritraflix.app.ui.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritraflix.app.domain.model.CaptionBackgroundStyle
import com.aritraflix.app.domain.model.CaptionEdgeStyle
import com.aritraflix.app.domain.model.CaptionHorizontalAlign
import com.aritraflix.app.domain.model.CaptionVerticalPosition
import com.aritraflix.app.domain.model.SubtitleFont
import com.aritraflix.app.domain.model.SubtitleStyle
import com.aritraflix.app.engine.player.SubtitleCue

/**
 * Crash-free Compose overlay rendering active SRT/WebVTT subtitle cues above the LibVLC surface.
 *
 * Defaults to the **"Apple Glass"** translucent pill aesthetic:
 * - Soft translucent dark pill (`Color.Black.copy(alpha = 0.28f)`)
 * - Rounded `16.dp` pill corners
 * - Delicate `1.dp` hairline border (`Color.White.copy(alpha = 0.28f)`)
 * - Crisp white text with generous padding (`horizontal = 16.dp, vertical = 6.dp`)
 * - Zero ghosted/double-shadow artifacts
 * - Smooth fade transition between cues with ZERO native LibVLC mutation or stream reload!
 */
@Composable
fun StyledSubtitleOverlay(
    cue: SubtitleCue?,
    style: SubtitleStyle,
    controlsVisible: Boolean,
    modifier: Modifier = Modifier
) {
    val textColor = remember(style.fontColorHex) {
        val hex = style.fontColorHex.trim().removePrefix("#")
        hex.toLongOrNull(16)?.let { Color(0xFF000000 or (it and 0xFFFFFF)) } ?: Color.White
    }
    val fontFamily = when (style.fontFamily) {
        SubtitleFont.SERIF -> FontFamily.Serif
        SubtitleFont.MONO -> FontFamily.Monospace
        else -> FontFamily.SansSerif
    }
    // Avoid double/ghosted shadow artifacts when a pill/box background is active
    val hasPillBg = style.backgroundStyle != CaptionBackgroundStyle.NONE
    val shadow = when {
        hasPillBg -> null
        style.edgeStyle == CaptionEdgeStyle.NONE -> null
        style.edgeStyle == CaptionEdgeStyle.DROP_SHADOW -> Shadow(Color.Black.copy(alpha = 0.85f), Offset(0f, 2f), 6f)
        style.edgeStyle == CaptionEdgeStyle.CRISP_OUTLINE -> Shadow(Color.Black, Offset(1.2f, 1.2f), 2f)
        style.edgeStyle == CaptionEdgeStyle.SOFT_GLOW -> Shadow(Color.Black.copy(alpha = 0.9f), Offset.Zero, 12f)
        else -> null
    }
    val bgAlpha = (style.backgroundOpacityPercent.coerceIn(10, 95) / 100f)
    val boxShape = when (style.backgroundStyle) {
        CaptionBackgroundStyle.GLASS_PILL -> RoundedCornerShape(16.dp)
        CaptionBackgroundStyle.SOLID_BOX -> RoundedCornerShape(6.dp)
        else -> RoundedCornerShape(18.dp)
    }
    val boxColor = when (style.backgroundStyle) {
        CaptionBackgroundStyle.NONE -> Color.Transparent
        CaptionBackgroundStyle.GLASS_PILL -> Color.Black.copy(alpha = bgAlpha)
        CaptionBackgroundStyle.SOFT_PILL -> Color.Black.copy(alpha = bgAlpha.coerceAtLeast(0.45f))
        CaptionBackgroundStyle.SOLID_BOX -> Color.Black.copy(alpha = bgAlpha.coerceAtLeast(0.70f))
    }
    val boxBorder = when {
        style.backgroundStyle == CaptionBackgroundStyle.GLASS_PILL && style.showBackgroundBorder ->
            BorderStroke(1.dp, Color.White.copy(alpha = 0.28f))
        style.backgroundStyle == CaptionBackgroundStyle.SOFT_PILL && style.showBackgroundBorder ->
            BorderStroke(0.75.dp, Color.White.copy(alpha = 0.16f))
        else -> null
    }

    val alignment = when (style.verticalPosition) {
        CaptionVerticalPosition.TOP -> when (style.horizontalAlign) {
            CaptionHorizontalAlign.START -> Alignment.TopStart
            CaptionHorizontalAlign.CENTER -> Alignment.TopCenter
            CaptionHorizontalAlign.END -> Alignment.TopEnd
        }
        CaptionVerticalPosition.LOWER_THIRD,
        CaptionVerticalPosition.BOTTOM -> when (style.horizontalAlign) {
            CaptionHorizontalAlign.START -> Alignment.BottomStart
            CaptionHorizontalAlign.CENTER -> Alignment.BottomCenter
            CaptionHorizontalAlign.END -> Alignment.BottomEnd
        }
    }

    val textAlign = when (style.horizontalAlign) {
        CaptionHorizontalAlign.START -> TextAlign.Start
        CaptionHorizontalAlign.CENTER -> TextAlign.Center
        CaptionHorizontalAlign.END -> TextAlign.End
    }

    val bottomPadding = when {
        style.verticalPosition == CaptionVerticalPosition.TOP -> 0.dp
        controlsVisible -> 108.dp
        else -> style.verticalOffsetPx.coerceIn(12, 220).dp
    }
    val topPadding = if (style.verticalPosition == CaptionVerticalPosition.TOP) {
        if (controlsVisible) 84.dp else 28.dp
    } else 0.dp

    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(
                start = 28.dp,
                end = 28.dp,
                top = topPadding,
                bottom = bottomPadding
            )
    ) {
        AnimatedContent(
            targetState = cue?.text.orEmpty(),
            transitionSpec = {
                fadeIn(tween(160, easing = FastOutSlowInEasing)) togetherWith
                    fadeOut(tween(120, easing = FastOutSlowInEasing))
            },
            modifier = Modifier.align(alignment),
            label = "subtitleCueFade"
        ) { text ->
            if (text.isNotBlank()) {
                Surface(
                    color = boxColor,
                    shape = boxShape,
                    border = boxBorder,
                    modifier = Modifier.widthIn(max = 680.dp)
                ) {
                    Text(
                        text = text,
                        color = textColor,
                        textAlign = textAlign,
                        style = TextStyle(
                            fontFamily = fontFamily,
                            fontSize = style.fontSizeSp.coerceIn(12, 34).sp,
                            lineHeight = (style.fontSizeSp.coerceIn(12, 34) * 1.26f).sp,
                            fontWeight = if (style.isBold) FontWeight.Bold else FontWeight.Medium,
                            shadow = shadow
                        ),
                        modifier = Modifier.padding(
                            horizontal = if (hasPillBg) 16.dp else 4.dp,
                            vertical = if (hasPillBg) 6.dp else 2.dp
                        )
                    )
                }
            }
        }
    }
}
