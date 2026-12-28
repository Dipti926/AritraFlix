package com.aritraflix.app.ui.navigation

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.aritraflix.app.domain.model.MediaType
import com.aritraflix.app.domain.model.PlaybackRequest
import com.aritraflix.app.ui.addons.AddonsScreen
import com.aritraflix.app.ui.detail.DetailScreen
import com.aritraflix.app.ui.home.HomeScreen
import com.aritraflix.app.ui.library.LibraryScreen
import com.aritraflix.app.ui.player.PlaybackSessionHolder
import com.aritraflix.app.ui.player.PlayerScreen
import com.aritraflix.app.ui.search.SearchScreen
import com.aritraflix.app.ui.settings.SettingsScreen
import com.aritraflix.app.ui.theme.FloatingNavBg
import com.aritraflix.app.ui.theme.GlassBorder
import com.aritraflix.app.ui.theme.NetflixBg
import com.aritraflix.app.ui.theme.NetflixRed
import com.aritraflix.app.ui.theme.NetflixTextSecondary
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

private enum class BottomTab(val route: String, val label: String, val icon: ImageVector) {
    HOME("home", "Home", Icons.Rounded.Home),
    SEARCH("search", "Search", Icons.Rounded.Search),
    LIBRARY("library", "Library", Icons.Rounded.VideoLibrary),
    ADDONS("addons", "Add-ons", Icons.Rounded.Extension),
    SETTINGS("settings", "Settings", Icons.Rounded.Settings)
}

@Composable
fun AritraFlixNavHost(
    playbackSessionHolder: PlaybackSessionHolder,
    detailPreviewHolder: com.aritraflix.app.ui.detail.DetailPreviewHolder
) {
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route
    val showBottomBar = BottomTab.entries.any { it.route == currentRoute }

    val openDetail: (MediaType, String, String?) -> Unit = { type, id, addonUrl ->
        val encId = URLEncoder.encode(id, StandardCharsets.UTF_8.name())
        val encAddon = URLEncoder.encode(addonUrl.orEmpty(), StandardCharsets.UTF_8.name())
        navController.navigate("detail/${type.apiValue}/$encId?addon=$encAddon")
    }

    val openDetailItem: (com.aritraflix.app.domain.model.CatalogItem) -> Unit = { item ->
        detailPreviewHolder.set(item)
        openDetail(item.type, item.id, item.addonUrl.ifBlank { null })
    }

    val openPlayer: (PlaybackRequest) -> Unit = { req ->
        playbackSessionHolder.set(req)
        navController.navigate("player")
    }

    val openProfile: () -> Unit = {
        navController.navigate("profile")
    }

    val openPlayback: () -> Unit = {
        navController.navigate("playback_settings")
    }

    val tokens = com.aritraflix.app.ui.theme.LocalAritraTheme.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.background)
    ) {
        NavHost(
            navController = navController,
            startDestination = BottomTab.HOME.route,
            // Ultra-snappy Material 3 Expressive transitions
            enterTransition = {
                fadeIn(animationSpec = tween(120)) + scaleIn(
                    initialScale = 0.97f,
                    animationSpec = tween(140)
                )
            },
            exitTransition = { fadeOut(animationSpec = tween(90)) },
            popEnterTransition = { fadeIn(animationSpec = tween(100)) },
            popExitTransition = { fadeOut(animationSpec = tween(80)) },
            modifier = Modifier.fillMaxSize()
        ) {
            composable(BottomTab.HOME.route) {
                HomeScreen(
                    onOpenDetail = openDetail,
                    onQuickPlay = { type, id, addonUrl -> openDetail(type, id, addonUrl) },
                    onOpenItem = openDetailItem,
                    onOpenProfile = openProfile,
                    onDirectResume = openPlayer
                )
            }
            composable(BottomTab.SEARCH.route) {
                SearchScreen(
                    onOpenDetail = openDetail,
                    onOpenItem = openDetailItem
                )
            }
            composable(BottomTab.LIBRARY.route) {
                LibraryScreen(
                    onOpenDetail = openDetail,
                    onOpenItem = openDetailItem
                )
            }
            composable(BottomTab.ADDONS.route) {
                AddonsScreen()
            }
            composable(BottomTab.SETTINGS.route) {
                SettingsScreen(
                    onOpenProfile = openProfile,
                    onOpenPlayback = openPlayback
                )
            }
            composable("profile") {
                com.aritraflix.app.ui.profile.ProfileScreen(
                    onBack = { navController.popBackStack() }
                )
            }
            composable("playback_settings") {
                com.aritraflix.app.ui.settings.PlaybackSettingsScreen(
                    onBack = { navController.popBackStack() }
                )
            }
            composable(
                route = "detail/{type}/{id}?addon={addon}",
                arguments = listOf(
                    navArgument("type") { type = NavType.StringType },
                    navArgument("id") { type = NavType.StringType },
                    navArgument("addon") { type = NavType.StringType; defaultValue = "" }
                )
            ) { entry ->
                val type = MediaType.fromApi(entry.arguments?.getString("type").orEmpty())
                val id = URLDecoder.decode(entry.arguments?.getString("id").orEmpty(), StandardCharsets.UTF_8.name())
                val addon = URLDecoder.decode(entry.arguments?.getString("addon").orEmpty(), StandardCharsets.UTF_8.name()).ifBlank { null }
                DetailScreen(
                    mediaType = type,
                    mediaId = id,
                    preferredAddonUrl = addon,
                    onBack = { navController.popBackStack() },
                    onPlay = openPlayer,
                    onOpenItem = openDetailItem
                )
            }
            composable("player") {
                PlayerScreen(onExit = { navController.popBackStack() })
            }
        }

        // Soft blurred bottom scrim + floating translucent pill nav bar (strictly 4 tabs)
        if (showBottomBar) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
            ) {
                val tokens = com.aritraflix.app.ui.theme.LocalAritraTheme.current
                // Soft ambient gradient scrim for clean separation over scrolled content
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(110.dp)
                        .background(
                            Brush.verticalGradient(
                                0f to Color.Transparent,
                                0.55f to tokens.background.copy(alpha = 0.65f),
                                1f to tokens.background.copy(alpha = 0.94f)
                            )
                        )
                )
                FloatingPillBottomBar(
                    currentRoute = currentRoute,
                    onSelect = { tab ->
                        if (currentRoute != tab.route) {
                            navController.navigate(tab.route) {
                                popUpTo(BottomTab.HOME.route) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        }
                    },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(horizontal = 18.dp, vertical = 12.dp)
                )
            }
        }
    }
}

@Composable
private fun FloatingPillBottomBar(
    currentRoute: String?,
    onSelect: (BottomTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = com.aritraflix.app.ui.theme.rememberAritraHaptics()
    val tokens = com.aritraflix.app.ui.theme.LocalAritraTheme.current
    Box(modifier = modifier.fillMaxWidth()) {
        Surface(
            color = Color.Transparent,
            contentColor = tokens.onSurface,
            shape = RoundedCornerShape(32.dp),
            border = BorderStroke(tokens.cardBorderWidthDp.dp, tokens.navBarBorder),
            shadowElevation = if (tokens.isAmoled) 0.dp else 18.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Box {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(tokens.navBarBackground, RoundedCornerShape(32.dp))
                )
                if (tokens.topHighlightAlpha > 0f) {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(
                                Brush.verticalGradient(
                                    0f to Color.White.copy(alpha = tokens.topHighlightAlpha),
                                    0.45f to Color.Transparent
                                ),
                                RoundedCornerShape(32.dp)
                            )
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 6.dp)
                ) {
                    BottomTab.entries.forEach { tab ->
                        val selected = currentRoute == tab.route
                        val bg by animateColorAsState(
                            targetValue = if (selected) tokens.onSurface.copy(alpha = 0.14f) else Color.Transparent,
                            animationSpec = tween(180),
                            label = "tabBg"
                        )
                        val fg by animateColorAsState(
                            targetValue = if (selected) tokens.onSurface else tokens.onSurfaceVariant,
                            animationSpec = tween(180),
                            label = "tabFg"
                        )
                        val glowAlpha by animateFloatAsState(
                            targetValue = if (selected) tokens.ambientGlowAlpha.coerceAtLeast(0.08f) else 0f,
                            animationSpec = tween(220),
                            label = "tabGlow"
                        )
                        val scale by animateFloatAsState(
                            targetValue = if (selected) 1.05f else 1f,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessMedium
                            ),
                            label = "tabScale"
                        )

                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f)
                                .graphicsLayer {
                                    scaleX = scale
                                    scaleY = scale
                                }
                                .clip(RoundedCornerShape(26.dp))
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = {
                                        haptics.navSelect()
                                        onSelect(tab)
                                    }
                                )
                        ) {
                            // Subtle GPU-friendly soft radial glow underneath active tab indicator
                            if (glowAlpha > 0.01f) {
                                Box(
                                    modifier = Modifier
                                        .matchParentSize()
                                        .background(
                                            Brush.radialGradient(
                                                listOf(
                                                    tokens.primary.copy(alpha = glowAlpha),
                                                    Color.Transparent
                                                )
                                            ),
                                            shape = RoundedCornerShape(26.dp)
                                        )
                                )
                            }
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(bg, shape = RoundedCornerShape(26.dp))
                                    .padding(vertical = 9.dp)
                            ) {
                                Icon(
                                    imageVector = tab.icon,
                                    contentDescription = tab.label,
                                    tint = fg,
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = tab.label,
                                    fontSize = 11.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = fg,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
