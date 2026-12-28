package com.aritraflix.app.ui.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritraflix.app.domain.model.SubtitleFont
import com.aritraflix.app.domain.model.SubtitleStyle
import com.aritraflix.app.engine.player.SubtitleCue

/**
 * Clean Netflix-style subtitle overlay rendered directly in Compose above the LibVLC surface.
 * - Pure transparent background (zero boxes, zero pills, zero borders, zero ghosted shadow clones).
 * - Crisp centered black outline behind colored text for instant readability over any scene.
 * - Honors ONLY font style, font size, font color, vertical offset, and horizontal offset.
 * - Strictly decoupled from LibVLC native state for zero reloads and zero crashes.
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
    val sizeSp = style.fontSizeSp.coerceIn(12, 34).sp
    val lineH = (style.fontSizeSp.coerceIn(12, 34) * 1.24f).sp
    val weight = if (style.isBold) FontWeight.Bold else FontWeight.SemiBold
    val baseBottom = if (controlsVisible) 104.dp else style.verticalOffsetPx.coerceIn(8, 220).dp
    val xOffset = style.horizontalOffsetDp.coerceIn(-140, 140).dp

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
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.widthIn(max = 720.dp)
                ) {
                    // Clean centered outline stroke (zero offset clone!)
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
                                width = 5f,
                                join = StrokeJoin.Round
                            )
                        )
                    )
                    // Crisp foreground text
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
    }
}
