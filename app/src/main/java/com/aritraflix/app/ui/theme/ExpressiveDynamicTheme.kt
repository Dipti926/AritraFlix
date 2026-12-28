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
import coil.ImageLoader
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
    val surfaceContainer: Color = Color(0xFF141418),
    val surfaceContainerHigh: Color = Color(0xFF1E1E24),
    val glassTint: Color = Color(0xFF141418).copy(alpha = 0.72f),
    val background: Color = Color(0xFF08080A)
)

val LocalExpressiveColors = staticCompositionLocalOf { ExpressiveColorPalette() }

private val paletteCache = LruCache<String, ExpressiveColorPalette>(32)

/**
 * Pure helper computing an OLED-safe, high-contrast [ExpressiveColorPalette] from a raw
 * seed ARGB color extracted from artwork (or falling back cleanly to AritraFlix crimson).
 */
internal fun expressivePaletteFromSeed(seedArgb: Int?): ExpressiveColorPalette {
    if (seedArgb == null) return ExpressiveColorPalette()
    val hsv = FloatArray(3)
    AndroidColor.colorToHSV(seedArgb, hsv)
    // Lift dark or muddy colors so accents stay crisp against OLED black
    hsv[1] = hsv[1].coerceIn(0.38f, 0.88f)
    hsv[2] = hsv[2].coerceIn(0.68f, 0.96f)
    val accent = Color(AndroidColor.HSVToColor(hsv))

    val onPrimary = if (accent.luminance() > 0.45f) Color(0xFF0A0A0D) else Color.White

    // Deep subtle ambient surface tinted with the artwork hue (OLED-friendly!)
    val containerHsv = floatArrayOf(hsv[0], (hsv[1] * 0.45f).coerceAtMost(0.38f), 0.20f)
    val primaryContainer = Color(AndroidColor.HSVToColor(containerHsv))

    val surfHsv = floatArrayOf(hsv[0], (hsv[1] * 0.28f).coerceAtMost(0.18f), 0.085f)
    val surfaceContainer = Color(AndroidColor.HSVToColor(surfHsv))

    val surfHighHsv = floatArrayOf(hsv[0], (hsv[1] * 0.26f).coerceAtMost(0.18f), 0.135f)
    val surfaceContainerHigh = Color(AndroidColor.HSVToColor(surfHighHsv))

    val bgHsv = floatArrayOf(hsv[0], (hsv[1] * 0.22f).coerceAtMost(0.14f), 0.04f)
    val background = Color(AndroidColor.HSVToColor(bgHsv))

    return ExpressiveColorPalette(
        primary = accent,
        onPrimary = onPrimary,
        primaryContainer = primaryContainer,
        surfaceContainer = surfaceContainer,
        surfaceContainerHigh = surfaceContainerHigh,
        glassTint = surfaceContainer.copy(alpha = 0.72f),
        background = background
    )
}

@Composable
fun ExpressiveDynamicTheme(
    artworkUrl: String?,
    fallback: ExpressiveColorPalette = ExpressiveColorPalette(),
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    var targetPalette by remember(artworkUrl) {
        mutableStateOf(artworkUrl?.let { paletteCache.get(it) } ?: fallback)
    }

    LaunchedEffect(artworkUrl) {
        val url = artworkUrl?.takeIf { it.isNotBlank() } ?: run {
            targetPalette = fallback
            return@LaunchedEffect
        }
        paletteCache.get(url)?.let { cached ->
            targetPalette = cached
            return@LaunchedEffect
        }
        val extracted = withContext(Dispatchers.IO) {
            runCatching {
                val loader = ImageLoader(context)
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
            paletteCache.put(url, extracted)
            targetPalette = extracted
        } else {
            targetPalette = fallback
        }
    }

    val spec = tween<Color>(durationMillis = 480)
    val primary by animateColorAsState(targetPalette.primary, spec, label = "dynPrimary")
    val onPrimary by animateColorAsState(targetPalette.onPrimary, spec, label = "dynOnPrimary")
    val primaryContainer by animateColorAsState(targetPalette.primaryContainer, spec, label = "dynPrimaryContainer")
    val surfaceContainer by animateColorAsState(targetPalette.surfaceContainer, spec, label = "dynSurface")
    val surfaceContainerHigh by animateColorAsState(targetPalette.surfaceContainerHigh, spec, label = "dynSurfaceHigh")
    val background by animateColorAsState(targetPalette.background, spec, label = "dynBg")

    val animatedPalette = ExpressiveColorPalette(
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = primaryContainer,
        surfaceContainer = surfaceContainer,
        surfaceContainerHigh = surfaceContainerHigh,
        glassTint = surfaceContainer.copy(alpha = 0.72f),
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
