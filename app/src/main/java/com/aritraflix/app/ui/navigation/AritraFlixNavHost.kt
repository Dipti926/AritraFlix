package com.aritraflix.app.ui.navigation

import dev.chrisbanes.haze.haze
import dev.chrisbanes.haze.HazeState
import com.aritraflix.app.ui.theme.liquidGlass
import com.aritraflix.app.ui.theme.glassEdge
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.aritraflix.app.domain.model.AppThemeMode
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
import com.aritraflix.app.ui.splash.IntroSplash
import com.aritraflix.app.ui.theme.LocalAritraTheme
import com.aritraflix.app.ui.theme.NetflixDesignSystem
import com.aritraflix.app.ui.theme.rememberAritraHaptics
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

private const val DEPTH_MS = 380

/** Material's emphasized curve: leaves fast, settles slowly. */
private val EmphasizedEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)

private enum class BottomTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    HOME("home", "Home", Icons.Rounded.Home, Icons.Outlined.Home),
    SEARCH("search", "Search", Icons.Rounded.Search, Icons.Outlined.Search),
    LIBRARY("library", "My Hub", Icons.Rounded.Person, Icons.Outlined.Person),
    ADDONS("addons", "Add-ons", Icons.Rounded.Extension, Icons.Outlined.Extension),
    SETTINGS("settings", "Settings", Icons.Rounded.Settings, Icons.Outlined.Settings)
}

@Composable
fun AritraFlixNavHost(
    playbackSessionHolder: PlaybackSessionHolder,
    detailPreviewHolder: com.aritraflix.app.ui.detail.DetailPreviewHolder,
    introSoundEnabled: Boolean = true
) {
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route
    val showBottomBar = BottomTab.entries.any { it.route == currentRoute }
    val tokens = LocalAritraTheme.current
    val isNetflix = tokens.mode == AppThemeMode.NETFLIX_CLASSIC

    // Keeps its tab highlighted while the bar slides away.
    var lastTabRoute by remember { mutableStateOf(BottomTab.HOME.route) }
    if (showBottomBar && currentRoute != null) lastTabRoute = currentRoute

    // Cold-start intro; Home composes and loads underneath it.
    var showSplash by rememberSaveable { mutableStateOf(true) }

    val navigateToTab: (BottomTab) -> Unit = { tab ->
        if (currentRoute != tab.route) {
            navController.navigate(tab.route) {
                popUpTo(BottomTab.HOME.route) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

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

    val openProfile: () -> Unit = { navController.navigate("profile") }
    val openPlayback: () -> Unit = { navController.navigate("playback_settings") }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.background)
    ) {
        val glass = remember { HazeState() }
        NavHost(
            navController = navController,
            startDestination = BottomTab.HOME.route,
            enterTransition = {
                fadeIn(tween(260, easing = LinearOutSlowInEasing)) +
                    scaleIn(spring(dampingRatio = 0.86f, stiffness = 320f), initialScale = 0.96f)
            },
            exitTransition = {
                if (targetState.destination.route?.startsWith("detail/") == true) {
                    // The list sinks back while the title rises over it.
                    scaleOut(tween(DEPTH_MS, easing = EmphasizedEasing), targetScale = 0.94f) +
                        fadeOut(tween(DEPTH_MS, easing = EmphasizedEasing), targetAlpha = 0.25f)
                } else {
                    fadeOut(tween(120, easing = FastOutLinearInEasing))
                }
            },
            popEnterTransition = {
                if (initialState.destination.route?.startsWith("detail/") == true) {
                    scaleIn(tween(DEPTH_MS, easing = EmphasizedEasing), initialScale = 0.94f) +
                        fadeIn(tween(DEPTH_MS, easing = EmphasizedEasing), initialAlpha = 0.25f)
                } else {
                    fadeIn(tween(260, easing = LinearOutSlowInEasing)) +
                        scaleIn(spring(dampingRatio = 0.86f, stiffness = 320f), initialScale = 1.03f)
                }
            },
            popExitTransition = { fadeOut(tween(120, easing = FastOutLinearInEasing)) },
            // Only the Netflix bar blurs what is behind it.
            modifier = Modifier.fillMaxSize().then(if (isNetflix) Modifier.haze(glass) else Modifier)
        ) {
            composable(BottomTab.HOME.route) {
                HomeScreen(
                    onOpenDetail = openDetail,
                    onQuickPlay = { type, id, addonUrl -> openDetail(type, id, addonUrl) },
                    onOpenItem = openDetailItem,
                    onOpenProfile = openProfile,
                    onDirectResume = openPlayer,
                    onOpenSearch = { navigateToTab(BottomTab.SEARCH) }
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
            composable(
                route = "profile",
                enterTransition = {
                    slideInVertically(tween(260, easing = FastOutSlowInEasing)) { it / 12 } +
                        fadeIn(tween(240, easing = FastOutSlowInEasing))
                },
                popExitTransition = {
                    slideOutVertically(tween(220, easing = FastOutSlowInEasing)) { it / 12 } +
                        fadeOut(tween(180))
                }
            ) {
                com.aritraflix.app.ui.profile.ProfileScreen(
                    onBack = { navController.popBackStack() }
                )
            }
            composable(
                route = "playback_settings",
                enterTransition = {
                    slideInVertically(tween(260, easing = FastOutSlowInEasing)) { it / 12 } +
                        fadeIn(tween(240, easing = FastOutSlowInEasing))
                },
                popExitTransition = {
                    slideOutVertically(tween(220, easing = FastOutSlowInEasing)) { it / 12 } +
                        fadeOut(tween(180))
                }
            ) {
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
                ),
                enterTransition = {
                    // Opaque all the way, so the two screens' text never mixes.
                    slideInVertically(tween(DEPTH_MS, easing = EmphasizedEasing)) { it }
                },
                exitTransition = { fadeOut(tween(140)) },
                popEnterTransition = { fadeIn(tween(180)) },
                popExitTransition = {
                    slideOutVertically(tween(DEPTH_MS, easing = EmphasizedEasing)) { it }
                }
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
            composable(
                route = "player",
                enterTransition = { fadeIn(tween(180)) },
                exitTransition = { fadeOut(tween(150)) }
            ) {
                PlayerScreen(onExit = { navController.popBackStack() })
            }
        }

        if (isNetflix) {
            AnimatedVisibility(
                visible = showBottomBar,
                enter = slideInVertically(tween(DEPTH_MS, easing = EmphasizedEasing)) { it },
                exit = slideOutVertically(tween(220, easing = FastOutLinearInEasing)) { it },
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                NetflixBottomNavBar(
                    currentRoute = lastTabRoute,
                    onSelect = navigateToTab,
                    modifier = Modifier
                        .liquidGlass(glass)
                        .glassEdge(atTop = true)
                )
            }
        } else if (showBottomBar) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
            ) {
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
                    onSelect = navigateToTab,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(horizontal = 18.dp, vertical = 12.dp)
                )
            }
        }

        if (showSplash) {
            IntroSplash(
                soundEnabled = introSoundEnabled,
                onFinished = { showSplash = false },
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
private fun NetflixBottomNavBar(
    currentRoute: String?,
    onSelect: (BottomTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = rememberAritraHaptics()
    Column(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly,
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .padding(horizontal = 4.dp)
        ) {
            BottomTab.entries.forEach { tab ->
                val selected = currentRoute == tab.route
                val tint by animateColorAsState(
                    targetValue = if (selected) NetflixDesignSystem.TextPrimary else NetflixDesignSystem.NavInactive,
                    animationSpec = tween(150),
                    label = "nfTabTint"
                )
                val interaction = remember { MutableInteractionSource() }
                val pressed by interaction.collectIsPressedAsState()
                val scale by animateFloatAsState(
                    targetValue = if (pressed) 0.86f else if (selected) 1.08f else 1f,
                    animationSpec = spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMediumLow),
                    label = "nfTabScale"
                )
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .weight(1f)
                        .height(56.dp)
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                        }
                        .clickable(
                            interactionSource = interaction,
                            indication = null,
                            onClick = {
                                haptics.navSelect()
                                onSelect(tab)
                            }
                        )
                ) {
                    Icon(
                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                        contentDescription = tab.label,
                        tint = tint,
                        modifier = Modifier.size(23.dp)
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = tab.label,
                        fontSize = 10.sp,
                        lineHeight = 12.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        color = tint,
                        maxLines = 1
                    )
                }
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
    val haptics = rememberAritraHaptics()
    val tokens = LocalAritraTheme.current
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
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(bg, shape = RoundedCornerShape(26.dp))
                                    .padding(vertical = 9.dp)
                            ) {
                                Icon(
                                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                    contentDescription = tab.label,
                                    tint = fg,
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = tab.label,
                                    fontSize = 10.sp,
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
