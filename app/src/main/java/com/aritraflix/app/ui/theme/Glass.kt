package com.aritraflix.app.ui.theme

import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindowProvider
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeChild

/** iOS-style "dark material": strong soft blur, a black tint and a little grain. */
private val GlassStyle = HazeStyle(
    backgroundColor = Color.Black,
    tint = HazeTint(Color(0xFF0B0B0B).copy(alpha = 0.62f)),
    blurRadius = 30.dp,
    noiseFactor = 0.06f
)

/**
 * Frosts whatever is drawn behind this element by the `haze(state)` source. [alpha] is read while
 * drawing, so it can be animated without recomposing.
 */
fun Modifier.liquidGlass(state: HazeState, alpha: () -> Float = { 1f }): Modifier =
    hazeChild(state = state, style = GlassStyle) { this.alpha = alpha() }

/** Whether this device can currently blur what is behind a separate window (off in battery saver). */
@Composable
fun rememberCanFrostWindows(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        context.getSystemService(WindowManager::class.java)?.isCrossWindowBlurEnabled == true
    }
}

/** Call inside a dialog or bottom sheet: softly blurs the app behind that window while it is open. */
@Composable
fun FrostBehindWindow(radius: Dp = 22.dp) {
    val view = LocalView.current
    val radiusPx = with(LocalDensity.current) { radius.roundToPx() }
    LaunchedEffect(view, radiusPx) {
        val window = generateSequence(view.parent) { it.parent }
            .filterIsInstance<DialogWindowProvider>()
            .firstOrNull()
            ?.window ?: return@LaunchedEffect
        window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
        window.attributes = window.attributes.apply { blurBehindRadius = radiusPx }
    }
}

/** The thin bright edge that separates a sheet of glass from the content under it. */
fun Modifier.glassEdge(atTop: Boolean): Modifier = drawWithContent {
    drawContent()
    val y = if (atTop) 0f else size.height
    drawLine(Color.White.copy(alpha = 0.12f), Offset(0f, y), Offset(size.width, y), 1f)
}
