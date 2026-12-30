package com.aritraflix.app.ui.theme

import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.util.LruCache
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.palette.graphics.Palette
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * 1:1 Netflix Mobile design tokens — exact pitch-black surfaces, signature red accent,
 * sharp 4–6dp card/button geometry, and high-contrast typography colors.
 */
object NetflixDesignSystem {
    val CanvasBlack = Color(0xFF000000)
    val SurfaceDark = Color(0xFF141414)
    val SurfaceElevated = Color(0xFF181818)
    val ControlCharcoal = Color(0xFF262626)
    val SecondaryCta = Color(0xC7333333) // #333333 @ alpha 0.78f
    val NavBarSurface = Color(0xFF121212)
    val TopBarScrolled = Color(0xCC000000)
    val Hairline = Color(0x1FFFFFFF)
    val ChipBorder = Color(0x59FFFFFF) // white @ alpha 0.35f
    val BillboardBorder = Color(0x28FFFFFF)

    val Red = Color(0xFFE50914)
    val RedDark = Color(0xFFB20710)
    val RedGlow = Color(0x66E50914)

    val TextPrimary = Color(0xFFFFFFFF)
    val TextSecondary = Color(0xFFB3B3B3)
    val TextMuted = Color(0xFF737373)
    val NavInactive = Color(0xFF808080)

    val ShimmerBase = Color(0xFF1A1A1A)
    val ShimmerHighlight = Color(0xFF2A2A2A)

    val PosterShape = RoundedCornerShape(4.dp)
    val ButtonShape = RoundedCornerShape(4.dp)
    val CardShape = RoundedCornerShape(6.dp)
    val BillboardShape = RoundedCornerShape(14.dp)
    val CategoryOverlayBg = Color(0xE8000000)

    const val DEFAULT_POSTER_RADIUS_DP = 4f
    const val DEFAULT_BUTTON_RADIUS_DP = 4f
    const val BILLBOARD_RADIUS_DP = 14f
    const val SCRIM_BUFFERED_ALPHA = 0.30f
}

private object DominantColorCache {
    private val cache = LruCache<String, Int>(48)
    fun get(key: String): Int? = cache.get(key)
    fun put(key: String, argb: Int) { cache.put(key, argb) }
}

/**
 * Extracts a deep, atmospheric ambient swatch from [artworkUrl] via `androidx.palette.graphics.Palette`
 * (cached in memory so scrolling never re-decodes bitmaps).
 */
@Composable
fun rememberNetflixAmbientColor(
    artworkUrl: String?,
    cacheKey: String?,
    fallback: Color = Color(0xFF1E0A0C)
): Color {
    val context = LocalContext.current
    val key = remember(artworkUrl, cacheKey) { cacheKey ?: artworkUrl.orEmpty() }
    var extractedArgb by remember(key) { mutableStateOf(if (key.isNotEmpty()) DominantColorCache.get(key) else null) }

    LaunchedEffect(artworkUrl, key) {
        if (artworkUrl.isNullOrBlank() || key.isEmpty()) return@LaunchedEffect
        DominantColorCache.get(key)?.let {
            extractedArgb = it
            return@LaunchedEffect
        }
        val argb = withContext(Dispatchers.IO) {
            runCatching {
                val request = ImageRequest.Builder(context)
                    .data(artworkUrl)
                    .allowHardware(false)
                    .size(128)
                    .build()
                val result = context.imageLoader.execute(request)
                val bitmap = (result as? SuccessResult)?.drawable?.let { (it as? BitmapDrawable)?.bitmap }
                    ?: return@runCatching null
                val palette = Palette.from(bitmap).maximumColorCount(12).generate()
                val raw = palette.getVibrantColor(0).takeIf { it != 0 }
                    ?: palette.getDarkVibrantColor(0).takeIf { it != 0 }
                    ?: palette.getMutedColor(0).takeIf { it != 0 }
                    ?: palette.getDominantColor(0).takeIf { it != 0 }
                    ?: return@runCatching null
                // Darken nicely so white monogram/chips/billboard border always stay high-contrast.
                val hsv = FloatArray(3)
                android.graphics.Color.colorToHSV(raw, hsv)
                hsv[1] = (hsv[1] * 0.85f).coerceIn(0.18f, 0.72f)
                hsv[2] = hsv[2].coerceIn(0.20f, 0.42f)
                android.graphics.Color.HSVToColor(hsv)
            }.getOrNull()
        }
        if (argb != null) {
            DominantColorCache.put(key, argb)
            extractedArgb = argb
        }
    }

    return remember(extractedArgb, fallback) {
        extractedArgb?.let { Color(it) } ?: fallback
    }
}

/**
 * Stylized Netflix-inspired red ribbon **A** monogram drawn purely in Compose `Canvas`.
 */
@Composable
fun NetflixMonogramA(
    size: Dp = 28.dp,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val strokeW = w * 0.22f

        val leftLeg = Path().apply {
            moveTo(w * 0.14f, h * 0.94f)
            lineTo(w * 0.42f, h * 0.08f)
            lineTo(w * 0.58f, h * 0.08f)
            lineTo(w * 0.30f, h * 0.94f)
            close()
        }
        val rightLeg = Path().apply {
            moveTo(w * 0.86f, h * 0.94f)
            lineTo(w * 0.58f, h * 0.08f)
            lineTo(w * 0.42f, h * 0.08f)
            lineTo(w * 0.70f, h * 0.94f)
            close()
        }
        val crossbar = Path().apply {
            moveTo(w * 0.28f, h * 0.64f)
            lineTo(w * 0.72f, h * 0.64f)
            lineTo(w * 0.66f, h * 0.48f)
            lineTo(w * 0.34f, h * 0.48f)
            close()
        }

        // Back darker legs for ribbon depth
        drawPath(path = rightLeg, color = NetflixDesignSystem.RedDark)
        drawPath(path = crossbar, color = Color(0xFF99050D))
        // Front glowing crimson diagonal ribbon
        drawPath(
            path = leftLeg,
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFFFF2430), NetflixDesignSystem.Red, NetflixDesignSystem.RedDark),
                start = Offset(w * 0.45f, 0f),
                end = Offset(w * 0.20f, h)
            )
        )
        // Subtle inner highlight along apex
        drawLine(
            color = Color.White.copy(alpha = 0.20f),
            start = Offset(w * 0.44f, h * 0.09f),
            end = Offset(w * 0.24f, h * 0.72f),
            strokeWidth = (strokeW * 0.14f).coerceAtLeast(1f),
            cap = StrokeCap.Round
        )
    }
}

/**
 * Iconic ~850ms pure Compose `Canvas` cold-start ribbon-zoom **`A`** reveal on `#000000`.
 * Completely non-blocking: sits over Home while catalogs load underneath, then fades out cleanly.
 */
@Composable
fun AritraNetflixSplashOverlay(
    onFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val progress = remember { Animatable(0f) }
    val overlayAlpha = remember { Animatable(1f) }

    LaunchedEffect(Unit) {
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 660, easing = FastOutSlowInEasing)
        )
        delay(60L)
        overlayAlpha.animateTo(
            targetValue = 0f,
            animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing)
        )
        onFinished()
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer { alpha = overlayAlpha.value }
            .background(NetflixDesignSystem.CanvasBlack)
    ) {
        val p = progress.value
        val zoomScale = if (p < 0.72f) {
            0.78f + (p / 0.72f) * 0.28f
        } else {
            1.06f + ((p - 0.72f) / 0.28f) * 2.2f
        }
        val glowAlpha = (1f - (p - 0.5f).coerceAtLeast(0f) * 1.4f).coerceIn(0f, 0.85f)

        Canvas(
            modifier = Modifier
                .size(160.dp)
                .graphicsLayer {
                    scaleX = zoomScale
                    scaleY = zoomScale
                    alpha = (1f - ((p - 0.75f) / 0.25f).coerceIn(0f, 1f))
                }
        ) {
            val w = size.width
            val h = size.height

            // Soft crimson radial bloom behind the A ribbon
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        NetflixDesignSystem.Red.copy(alpha = glowAlpha * 0.55f),
                        Color.Transparent
                    ),
                    center = Offset(w * 0.5f, h * 0.5f),
                    radius = w * 0.72f
                ),
                radius = w * 0.72f
            )

            // Stylized ribbon bars sweeping out during zoom
            val leftLeg = Path().apply {
                moveTo(w * 0.14f, h * 0.92f)
                lineTo(w * 0.42f, h * 0.08f)
                lineTo(w * 0.58f, h * 0.08f)
                lineTo(w * 0.30f, h * 0.92f)
                close()
            }
            val rightLeg = Path().apply {
                moveTo(w * 0.86f, h * 0.92f)
                lineTo(w * 0.58f, h * 0.08f)
                lineTo(w * 0.42f, h * 0.08f)
                lineTo(w * 0.70f, h * 0.92f)
                close()
            }
            val crossbar = Path().apply {
                moveTo(w * 0.28f, h * 0.64f)
                lineTo(w * 0.72f, h * 0.64f)
                lineTo(w * 0.65f, h * 0.48f)
                lineTo(w * 0.35f, h * 0.48f)
                close()
            }
            drawPath(rightLeg, NetflixDesignSystem.RedDark)
            drawPath(crossbar, Color(0xFF9E060E))
            drawPath(
                path = leftLeg,
                brush = Brush.linearGradient(
                    colors = listOf(Color(0xFFFF2A36), NetflixDesignSystem.Red, NetflixDesignSystem.RedDark),
                    start = Offset(w * 0.45f, 0f),
                    end = Offset(w * 0.18f, h)
                )
            )
            // Subtle white edge sheen matching Netflix's ribbon light flash
            drawPath(
                path = leftLeg,
                color = Color.White.copy(alpha = 0.22f * glowAlpha),
                style = Stroke(width = 2.5f, join = StrokeJoin.Round)
            )
        }
    }
}

/**
 * Oversized hollow/stroked Top 10 digit (`1`–`10`) drawn crisply via Canvas for Netflix-exact styling.
 */
@Composable
fun NetflixTop10Number(
    rank: Int,
    modifier: Modifier = Modifier,
    heightDp: Dp = 128.dp
) {
    val label = rank.coerceIn(1, 10).toString()
    val density = LocalDensity.current
    val textSizePx = with(density) { (heightDp * 1.02f).toPx() }
    val strokePx = with(density) { 2.2.dp.toPx() }
    val widthDp = if (label.length >= 2) heightDp * 0.86f else heightDp * 0.56f

    Canvas(
        modifier = modifier
            .width(widthDp)
            .height(heightDp)
    ) {
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = NetflixDesignSystem.CanvasBlack.toArgb()
            style = Paint.Style.FILL
            textSize = textSizePx
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            letterSpacing = if (label.length >= 2) -0.10f else -0.02f
            textAlign = Paint.Align.LEFT
        }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color(0xFFB8B8B8).toArgb()
            style = Paint.Style.STROKE
            strokeWidth = strokePx
            strokeJoin = Paint.Join.ROUND
            strokeCap = Paint.Cap.ROUND
            textSize = textSizePx
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            letterSpacing = if (label.length >= 2) -0.10f else -0.02f
            textAlign = Paint.Align.LEFT
        }
        val fm = fillPaint.fontMetrics
        val baseline = size.height - (fm.descent * 0.25f)
        val x = if (label.length >= 2) -size.width * 0.04f else size.width * 0.02f
        drawContext.canvas.nativeCanvas.drawText(label, x, baseline, fillPaint)
        drawContext.canvas.nativeCanvas.drawText(label, x, baseline, strokePaint)
    }
}

/**
 * Shared dark Netflix shimmer brush (`#1A1A1A` → `#2A2A2A` sweep).
 */
@Composable
fun rememberNetflixShimmerBrush(): Brush {
    val transition = rememberInfiniteTransition(label = "netflixShimmer")
    val xShift by transition.animateFloat(
        initialValue = -320f,
        targetValue = 960f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1_100, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "netflixShimmerShift"
    )
    return Brush.linearGradient(
        colors = listOf(
            NetflixDesignSystem.ShimmerBase,
            NetflixDesignSystem.ShimmerHighlight,
            NetflixDesignSystem.ShimmerBase
        ),
        start = Offset(xShift, 0f),
        end = Offset(xShift + 280f, 180f)
    )
}

@Composable
fun NetflixHomeSkeleton(modifier: Modifier = Modifier) {
    val brush = rememberNetflixShimmerBrush()
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(NetflixDesignSystem.CanvasBlack)
            .padding(top = 96.dp)
    ) {
        // Featured Billboard Card Skeleton
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .aspectRatio(3f / 4f)
                .background(brush, NetflixDesignSystem.BillboardShape)
        )
        Spacer(Modifier.height(24.dp))
        repeat(2) {
            Box(
                modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .width(164.dp)
                    .height(18.dp)
                    .background(brush, RoundedCornerShape(4.dp))
            )
            Spacer(Modifier.height(10.dp))
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                userScrollEnabled = false
            ) {
                items(4) {
                    Box(
                        modifier = Modifier
                            .width(114.dp)
                            .aspectRatio(2f / 3f)
                            .background(brush, NetflixDesignSystem.PosterShape)
                    )
                }
            }
            Spacer(Modifier.height(22.dp))
        }
    }
}
