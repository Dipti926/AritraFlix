package com.aritraflix.app.ui.theme

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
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

/** Frosts whatever is drawn behind this element by the `haze(state)` source. */
fun Modifier.liquidGlass(state: HazeState): Modifier = hazeChild(state = state, style = GlassStyle)

/** The thin bright edge that separates a sheet of glass from the content under it. */
fun Modifier.glassEdge(atTop: Boolean): Modifier = drawWithContent {
    drawContent()
    val y = if (atTop) 0f else size.height
    drawLine(Color.White.copy(alpha = 0.12f), Offset(0f, y), Offset(size.width, y), 1f)
}
