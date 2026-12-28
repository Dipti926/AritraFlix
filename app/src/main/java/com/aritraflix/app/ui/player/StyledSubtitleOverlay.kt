package com.aritraflix.app.ui.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritraflix.app.domain.model.CaptionAnimationStyle
import com.aritraflix.app.domain.model.CaptionBackgroundStyle
import com.aritraflix.app.domain.model.CaptionEdgeStyle
import com.aritraflix.app.domain.model.CaptionHorizontalAlign
import com.aritraflix.app.domain.model.CaptionVerticalPosition
import com.aritraflix.app.domain.model.SubtitleFont
import com.aritraflix.app.domain.model.SubtitleStyle
import com.aritraflix.app.engine.player.SubtitleCue

/**
 * Renders an active [SubtitleCue] inside the Player UI with full fidelity to every
 * **Subtitle Studio** setting: Glass Pill, Dark Pill, Solid Box, background opacity,
 * font family/size/bold/color, edge shadow/outline/glow, vertical position, horizontal
 * alignment, and single-shot enter animation (zero idle animation loops).
 */
@Composable
fun StyledSubtitleOverlay(
    cue: SubtitleCue?,
    style: SubtitleStyle,
    controlsVisible: Boolean,
    modifier: Modifier = Modifier
) {
    if (cue == null || cue.text.isBlank()) return

    val enterProgress = remember { Animatable(1f) }
    LaunchedEffect(cue.startMs, cue.text, style.animationStyle) {
        if (style.animationStyle == CaptionAnimationStyle.NONE) {
            enterProgress.snapTo(1f)
        } else {
            enterProgress.snapTo(0f)
            enterProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)
            )
        }
    }

    val p = enterProgress.value
    val textColor = remember(style.fontColorHex) {
        val hex = style.fontColorHex.trim().removePrefix("#")
        hex.toLongOrNull(16)?.let { Color(0xFF000000 or (it and 0xFFFFFF)) } ?: Color.White
    }
    val fontFamily = when (style.fontFamily) {
        SubtitleFont.SERIF -> FontFamily.Serif
        SubtitleFont.MONO -> FontFamily.Monospace
        else -> FontFamily.SansSerif
    }
    val shadow = when (style.edgeStyle) {
        CaptionEdgeStyle.NONE -> null
        CaptionEdgeStyle.DROP_SHADOW -> Shadow(Color.Black.copy(alpha = 0.9f), Offset(0f, 2f), 8f)
        CaptionEdgeStyle.CRISP_OUTLINE -> Shadow(Color.Black, Offset(1.5f, 1.5f), 2.5f)
        CaptionEdgeStyle.SOFT_GLOW -> Shadow(Color.Black.copy(alpha = 0.95f), Offset.Zero, 16f)
    }
    val bgAlpha = (style.backgroundOpacityPercent.coerceIn(15, 95) / 100f)
    val boxShape = when (style.backgroundStyle) {
        CaptionBackgroundStyle.SOLID_BOX -> RoundedCornerShape(8.dp)
        else -> RoundedCornerShape(50)
    }
    val boxColor = when (style.backgroundStyle) {
        CaptionBackgroundStyle.NONE -> Color.Transparent
        CaptionBackgroundStyle.SOFT_PILL -> Color(0xFF000000).copy(alpha = bgAlpha)
        CaptionBackgroundStyle.GLASS_PILL -> Color(0xFF1A1C22).copy(alpha = bgAlpha * 0.85f)
        CaptionBackgroundStyle.SOLID_BOX -> Color(0xFF000000).copy(alpha = bgAlpha)
    }
    val boxBorder = if (style.backgroundStyle == CaptionBackgroundStyle.GLASS_PILL) {
        BorderStroke(1.dp, Color.White.copy(alpha = 0.25f))
    } else null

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
        style.verticalPosition == CaptionVerticalPosition.LOWER_THIRD -> 92.dp
        else -> (style.verticalOffsetPx.coerceIn(16, 180) * 0.65f).dp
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
        Surface(
            color = boxColor,
            shape = boxShape,
            border = boxBorder,
            modifier = Modifier
                .align(alignment)
                .widthIn(max = 680.dp)
                .graphicsLayer {
                    alpha = if (style.animationStyle == CaptionAnimationStyle.NONE) 1f else p
                    translationY = if (style.animationStyle == CaptionAnimationStyle.SLIDE_UP) (1f - p) * 20f else 0f
                    val scale = when (style.animationStyle) {
                        CaptionAnimationStyle.SCALE_POP -> 0.90f + (0.10f * p)
                        CaptionAnimationStyle.OPTICAL_FOCUS -> 1.06f - (0.06f * p)
                        else -> 1f
                    }
                    scaleX = scale
                    scaleY = scale
                }
        ) {
            Text(
                text = cue.text,
                color = textColor,
                textAlign = textAlign,
                style = TextStyle(
                    fontFamily = fontFamily,
                    fontSize = style.fontSizeSp.coerceIn(12, 34).sp,
                    lineHeight = (style.fontSizeSp.coerceIn(12, 34) * 1.28f).sp,
                    fontWeight = if (style.isBold) FontWeight.Bold else FontWeight.Medium,
                    shadow = shadow
                ),
                modifier = Modifier.padding(
                    horizontal = if (style.backgroundStyle == CaptionBackgroundStyle.NONE) 4.dp else 18.dp,
                    vertical = if (style.backgroundStyle == CaptionBackgroundStyle.NONE) 2.dp else 8.dp
                )
            )
        }
    }
}
