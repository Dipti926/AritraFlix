package com.aritraflix.app.ui.theme

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.util.LruCache
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.palette.graphics.Palette
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import coil.size.Scale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Artwork-driven Material 3 Expressive dynamic colors for the currently displayed screen.
 * Keeps deep OLED-friendly dark surfaces while adapting accents, pills, progress bars,
 * and glass tints cleanly to the visible poster/backdrop artwork.
 */
@Immutable
data class ExpressiveColorPalette(
    val primary: Color = NetflixRed,
    val onPrimary: Color = Color.White,
    val primaryContainer: Color = Color(0xFF3A1014),
    val surfaceContainerLow: Color = Color(0xFF101015),
    val surfaceContainer: Color = Color(0xFF15151B),
    val surfaceContainerHigh: Color = Color(0xFF1F1F27),
    val glassTint: Color = Color(0xFF15151B).copy(alpha = 0.74f),
    val ratingGold: Color = WarmGold,
    val background: Color = Color(0xFF0C0C0F)
)

val LocalExpressiveColors = staticCompositionLocalOf { ExpressiveColorPalette() }

private val paletteCache = LruCache<String, ExpressiveColorPalette>(64)

/**
 * Pure helper computing an OLED-safe, high-contrast [ExpressiveColorPalette] from a raw
 * seed ARGB color extracted from artwork (or falling back cleanly to AritraFlix crimson).
 */
internal fun expressivePaletteFromSeed(seedArgb: Int?): ExpressiveColorPalette {
    if (seedArgb == null) return ExpressiveColorPalette()
    val hsv = rgbToHsv(seedArgb)
    // Lift dark or muddy colors so accents stay crisp against deep cinematic dark
    hsv[1] = hsv[1].coerceIn(0.38f, 0.88f)
    hsv[2] = hsv[2].coerceIn(0.68f, 0.96f)
    val accent = hsvToComposeColor(hsv[0], hsv[1], hsv[2])

    val onPrimary = if (accent.luminance() > 0.45f) Color(0xFF0A0A0D) else Color.White

    // Deep subtle ambient surfaces tinted with the artwork hue (OLED-friendly)
    val primaryContainer = hsvToComposeColor(hsv[0], (hsv[1] * 0.45f).coerceAtMost(0.38f), 0.20f)
    val surfaceContainerLow = hsvToComposeColor(hsv[0], (hsv[1] * 0.24f).coerceAtMost(0.16f), 0.068f)
    val surfaceContainer = hsvToComposeColor(hsv[0], (hsv[1] * 0.28f).coerceAtMost(0.18f), 0.095f)
    val surfaceContainerHigh = hsvToComposeColor(hsv[0], (hsv[1] * 0.26f).coerceAtMost(0.18f), 0.145f)
    val background = hsvToComposeColor(hsv[0], (hsv[1] * 0.20f).coerceAtMost(0.13f), 0.055f)

    return ExpressiveColorPalette(
        primary = accent,
        onPrimary = onPrimary,
        primaryContainer = primaryContainer,
        surfaceContainerLow = surfaceContainerLow,
        surfaceContainer = surfaceContainer,
        surfaceContainerHigh = surfaceContainerHigh,
        glassTint = surfaceContainer.copy(alpha = 0.74f),
        ratingGold = WarmGold,
        background = background
    )
}

private fun rgbToHsv(argb: Int): FloatArray {
    val r = ((argb shr 16) and 0xFF) / 255f
    val g = ((argb shr 8) and 0xFF) / 255f
    val b = (argb and 0xFF) / 255f
    val max = maxOf(r, g, b)
    val min = minOf(r, g, b)
    val delta = max - min
    val h = when {
        delta == 0f -> 0f
        max == r -> 60f * (((g - b) / delta) % 6f)
        max == g -> 60f * (((b - r) / delta) + 2f)
        else -> 60f * (((r - g) / delta) + 4f)
    }.let { if (it < 0f) it + 360f else it }
    val s = if (max == 0f) 0f else delta / max
    return floatArrayOf(h, s, max)
}

private fun hsvToComposeColor(h: Float, s: Float, v: Float): Color {
    val c = v * s
    val x = c * (1f - kotlin.math.abs((h / 60f) % 2f - 1f))
    val m = v - c
    val (r1, g1, b1) = when {
        h < 60f -> Triple(c, x, 0f)
        h < 120f -> Triple(x, c, 0f)
        h < 180f -> Triple(0f, c, x)
        h < 240f -> Triple(0f, x, c)
        h < 300f -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
    }
    return Color(red = (r1 + m).coerceIn(0f, 1f), green = (g1 + m).coerceIn(0f, 1f), blue = (b1 + m).coerceIn(0f, 1f))
}

@Composable
fun ExpressiveDynamicTheme(
    artworkUrl: String?,
    cacheKey: String? = null,
    fallback: ExpressiveColorPalette = ExpressiveColorPalette(),
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val resolvedKey = cacheKey?.takeIf { it.isNotBlank() } ?: artworkUrl?.takeIf { it.isNotBlank() }
    var targetPalette by remember(resolvedKey) {
        mutableStateOf(resolvedKey?.let { paletteCache.get(it) } ?: fallback)
    }

    LaunchedEffect(resolvedKey, artworkUrl) {
        val key = resolvedKey ?: run {
            targetPalette = fallback
            return@LaunchedEffect
        }
        paletteCache.get(key)?.let { cached ->
            targetPalette = cached
            return@LaunchedEffect
        }
        val url = artworkUrl?.takeIf { it.isNotBlank() } ?: run {
            targetPalette = fallback
            return@LaunchedEffect
        }
        val extracted = withContext(Dispatchers.IO) {
            runCatching {
                val loader = context.imageLoader
                val req = ImageRequest.Builder(context)
                    .data(url)
                    .allowHardware(false) // Required for Palette pixel sampling
                    .size(160, 160)
                    .scale(Scale.FIT)
                    .build()
                val res = loader.execute(req) as? SuccessResult ?: return@runCatching null
                val bitmap = (res.drawable as? android.graphics.drawable.BitmapDrawable)?.bitmap
                    ?.takeIf { it.config != Bitmap.Config.HARDWARE }
                    ?: return@runCatching null
                val pal = Palette.from(bitmap).maximumColorCount(16).generate()
                val seed = pal.vibrantSwatch?.rgb
                    ?: pal.lightVibrantSwatch?.rgb
                    ?: pal.mutedSwatch?.rgb
                    ?: pal.dominantSwatch?.rgb
                expressivePaletteFromSeed(seed)
            }.getOrNull()
        }
        if (extracted != null) {
            paletteCache.put(key, extracted)
            targetPalette = extracted
        } else {
            targetPalette = fallback
        }
    }

    val spec = tween<Color>(durationMillis = 480)
    val primary by animateColorAsState(targetPalette.primary, spec, label = "dynPrimary")
    val onPrimary by animateColorAsState(targetPalette.onPrimary, spec, label = "dynOnPrimary")
    val primaryContainer by animateColorAsState(targetPalette.primaryContainer, spec, label = "dynPrimaryContainer")
    val surfaceContainerLow by animateColorAsState(targetPalette.surfaceContainerLow, spec, label = "dynSurfaceLow")
    val surfaceContainer by animateColorAsState(targetPalette.surfaceContainer, spec, label = "dynSurface")
    val surfaceContainerHigh by animateColorAsState(targetPalette.surfaceContainerHigh, spec, label = "dynSurfaceHigh")
    val background by animateColorAsState(targetPalette.background, spec, label = "dynBg")

    val animatedPalette = ExpressiveColorPalette(
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = primaryContainer,
        surfaceContainerLow = surfaceContainerLow,
        surfaceContainer = surfaceContainer,
        surfaceContainerHigh = surfaceContainerHigh,
        glassTint = surfaceContainer.copy(alpha = 0.74f),
        ratingGold = WarmGold,
        background = background
    )

    val dynamicScheme = darkColorScheme(
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = primaryContainer,
        onPrimaryContainer = Color.White,
        secondary = surfaceContainerHigh,
        onSecondary = Color.White,
        background = background,
        onBackground = NetflixTextPrimary,
        surface = surfaceContainer,
        onSurface = NetflixTextPrimary,
        surfaceVariant = surfaceContainerHigh,
        onSurfaceVariant = NetflixTextSecondary,
        outline = Color.White.copy(alpha = 0.14f),
        error = Color(0xFFFF6B7A)
    )

    CompositionLocalProvider(LocalExpressiveColors provides animatedPalette) {
        MaterialTheme(
            colorScheme = dynamicScheme,
            typography = MaterialTheme.typography,
            shapes = MaterialTheme.shapes,
            content = content
        )
    }
}
