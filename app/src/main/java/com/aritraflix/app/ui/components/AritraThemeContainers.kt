package com.aritraflix.app.ui.components

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SheetState
import androidx.compose.material3.Surface
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aritraflix.app.domain.model.AppThemeMode
import com.aritraflix.app.ui.theme.FrostBehindWindow
import com.aritraflix.app.ui.theme.LocalAritraTheme
import com.aritraflix.app.ui.theme.rememberCanFrostWindows
import com.aritraflix.app.ui.theme.ensureReadableTextColor

/**
 * Full-screen themed backdrop container supporting Soft Blur ambient glows,
 * subtle atmospheric lighting behind iOS/Frosted glass panels, and flat #000000 AMOLED.
 * Always provides an explicit high-contrast [LocalContentColor].
 */
@Composable
fun AritraScreenContainer(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val tokens = LocalAritraTheme.current
    Box(
        modifier = modifier.background(tokens.background)
    ) {
        when {
            tokens.isSoftBlur -> {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    tokens.primary.copy(alpha = tokens.ambientGlowAlpha),
                                    Color.Transparent
                                ),
                                center = Offset(220f, 180f),
                                radius = 920f
                            )
                        )
                )
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    tokens.primary.copy(alpha = tokens.ambientGlowAlpha * 0.65f),
                                    Color.Transparent
                                ),
                                center = Offset(900f, 1850f),
                                radius = 980f
                            )
                        )
                )
            }
            tokens.isGlass -> {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            Brush.verticalGradient(
                                0f to tokens.primary.copy(alpha = 0.09f),
                                0.42f to Color(0xFF0A1120),
                                1f to tokens.background
                            )
                        )
                )
            }
            tokens.isAmoled -> Unit // Pure #000000, zero extra overdraw
            else -> {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    tokens.primary.copy(alpha = tokens.ambientGlowAlpha * 0.45f),
                                    Color.Transparent
                                ),
                                center = Offset(260f, 120f),
                                radius = 820f
                            )
                        )
                )
            }
        }
        CompositionLocalProvider(LocalContentColor provides tokens.onBackground) {
            content()
        }
    }
}

/**
 * Shared theme-aware card wrapper.
 * For [FROSTED_GLASS], applies blur strictly on a dedicated sibling under-layer
 * so foreground text/icons are never blurred.
 */
@Composable
fun AritraSurfaceCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(LocalAritraTheme.current.cardCornerRadiusDp.dp),
    containerColor: Color = LocalAritraTheme.current.cardBackground,
    borderColor: Color = LocalAritraTheme.current.cardBorder,
    borderWidth: Dp = LocalAritraTheme.current.cardBorderWidthDp.dp,
    shadowElevation: Dp = 0.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val tokens = LocalAritraTheme.current
    val resolvedContentColor = ensureReadableTextColor(
        background = containerColor,
        preferredLight = tokens.onSurface,
        backdropForTranslucent = tokens.background
    )
    val clickMod = if (onClick != null) {
        Modifier
            .clip(shape)
            .clickable(onClick = onClick)
    } else {
        Modifier
    }

    Surface(
        color = Color.Transparent,
        contentColor = resolvedContentColor,
        shape = shape,
        border = BorderStroke(borderWidth, borderColor),
        shadowElevation = shadowElevation,
        modifier = modifier.then(clickMod)
    ) {
        Box {
            // Dedicated clipped background layer so blur/sheen NEVER blurs foreground text or wastes fill-rate
            val blurModifier = if (tokens.isFrosted && tokens.blurRadiusDp > 0f && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                Modifier
                    .clip(shape)
                    .blur(tokens.blurRadiusDp.dp)
            } else {
                Modifier
            }
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .then(blurModifier)
                    .background(containerColor, shape)
            )
            if (tokens.topHighlightAlpha > 0f) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            Brush.verticalGradient(
                                0f to Color.White.copy(alpha = tokens.topHighlightAlpha),
                                0.30f to Color.Transparent
                            ),
                            shape
                        )
                )
            }
            CompositionLocalProvider(LocalContentColor provides resolvedContentColor) {
                content()
            }
        }
    }
}

/**
 * Shared theme-aware modal bottom sheet.
 * Always passes explicit [containerColor] AND WCAG-verified [contentColor] so child
 * text inside the separate Android sheet window can NEVER fall back to black-on-dark.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AritraModalSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    sheetState: SheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    content: @Composable ColumnScope.() -> Unit
) {
    val tokens = LocalAritraTheme.current
    val isNetflix = tokens.mode == AppThemeMode.NETFLIX_CLASSIC
    val resolvedContainer = tokens.modalBackground
    val resolvedContent = ensureReadableTextColor(
        background = resolvedContainer,
        preferredLight = tokens.onSurface,
        backdropForTranslucent = Color.Black
    )
    // With the app behind it blurred, the sheet itself can be a sheet of frosted glass.
    val frosted = (isNetflix || tokens.isGlass) && rememberCanFrostWindows()
    val sheetColor = if (frosted) {
        resolvedContainer.copy(alpha = resolvedContainer.alpha.coerceAtMost(0.80f))
    } else {
        resolvedContainer
    }

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        containerColor = sheetColor,
        contentColor = resolvedContent,
        scrimColor = Color.Black.copy(alpha = if (tokens.isAmoled) 0.78f else 0.62f),
        shape = if (isNetflix) RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp) else RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        modifier = modifier,
        dragHandle = {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (tokens.isGlass || tokens.isAmoled || frosted) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(
                                Brush.horizontalGradient(
                                    listOf(
                                        Color.Transparent,
                                        Color.White.copy(alpha = if (tokens.isGlass) 0.28f else 0.16f),
                                        Color.Transparent
                                    )
                                )
                            )
                    )
                }
                Box(
                    modifier = Modifier
                        .padding(vertical = 12.dp)
                        .width(42.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(50))
                        .background(resolvedContent.copy(alpha = 0.36f))
                )
            }
        }
    ) {
        if (frosted) FrostBehindWindow()
        CompositionLocalProvider(LocalContentColor provides resolvedContent) {
            content()
        }
    }
}

/**
 * Shared theme-aware AlertDialog guaranteeing crisp semantic colors on all 7 themes.
 */
@Composable
fun AritraAlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null
) {
    val tokens = LocalAritraTheme.current
    val resolvedContainer = tokens.modalBackground
    val titleColor = ensureReadableTextColor(
        background = resolvedContainer,
        preferredLight = tokens.onSurface,
        backdropForTranslucent = Color.Black
    )

    AlertDialog(
        onDismissRequest = onDismissRequest,
        confirmButton = confirmButton,
        dismissButton = dismissButton,
        title = title,
        text = text,
        containerColor = resolvedContainer,
        titleContentColor = titleColor,
        textContentColor = tokens.onSurfaceVariant,
        iconContentColor = tokens.primary,
        shape = RoundedCornerShape(28.dp),
        modifier = modifier
    )
}

/**
 * Theme-aware OutlinedTextField colors with guaranteed legibility across all 7 themes.
 */
@Composable
fun aritraOutlinedTextFieldColors(): TextFieldColors {
    val tokens = LocalAritraTheme.current
    val fieldBg = if (tokens.isAmoled) {
        tokens.surfaceContainer
    } else if (tokens.isGlass) {
        tokens.cardBackground
    } else {
        tokens.surfaceContainerLow
    }
    return OutlinedTextFieldDefaults.colors(
        focusedContainerColor = fieldBg,
        unfocusedContainerColor = fieldBg,
        focusedBorderColor = tokens.primary,
        unfocusedBorderColor = tokens.outlineVariant,
        focusedTextColor = tokens.onSurface,
        unfocusedTextColor = tokens.onSurface,
        focusedLabelColor = tokens.primary,
        unfocusedLabelColor = tokens.onSurfaceVariant,
        focusedPlaceholderColor = tokens.onSurfaceVariant.copy(alpha = 0.72f),
        unfocusedPlaceholderColor = tokens.onSurfaceVariant.copy(alpha = 0.72f),
        cursorColor = tokens.primary
    )
}
