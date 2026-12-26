package com.aritraflix.app.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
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
import com.aritraflix.app.ui.player.PlaybackSessionHolder
import com.aritraflix.app.ui.player.PlayerScreen
import com.aritraflix.app.ui.search.SearchScreen
import com.aritraflix.app.ui.settings.SettingsScreen
import com.aritraflix.app.ui.theme.NetflixBg
import com.aritraflix.app.ui.theme.NetflixRed
import com.aritraflix.app.ui.theme.NetflixSurface
import com.aritraflix.app.ui.theme.NetflixTextSecondary
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

private enum class BottomTab(val route: String, val label: String, val icon: ImageVector) {
    HOME("home", "Home", Icons.Rounded.Home),
    SEARCH("search", "Search", Icons.Rounded.Search),
    ADDONS("addons", "Add-ons", Icons.Rounded.Extension),
    SETTINGS("settings", "Settings", Icons.Rounded.Settings)
}

@Composable
fun AritraFlixNavHost(playbackSessionHolder: PlaybackSessionHolder) {
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route
    val showBottomBar = BottomTab.entries.any { it.route == currentRoute }

    val openDetail: (MediaType, String, String?) -> Unit = { type, id, addonUrl ->
        val encId = URLEncoder.encode(id, StandardCharsets.UTF_8.name())
        val encAddon = URLEncoder.encode(addonUrl.orEmpty(), StandardCharsets.UTF_8.name())
        navController.navigate("detail/${type.apiValue}/$encId?addon=$encAddon")
    }

    val openPlayer: (PlaybackRequest) -> Unit = { req ->
        playbackSessionHolder.set(req)
        navController.navigate("player")
    }

    Scaffold(
        containerColor = NetflixBg,
        bottomBar = {
            if (showBottomBar) {
                NavigationBar(containerColor = NetflixSurface) {
                    BottomTab.entries.forEach { tab ->
                        val selected = currentRoute == tab.route
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                if (!selected) {
                                    navController.navigate(tab.route) {
                                        popUpTo(BottomTab.HOME.route) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                }
                            },
                            icon = { Icon(tab.icon, contentDescription = tab.label) },
                            label = { Text(tab.label) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = NetflixRed,
                                selectedTextColor = Color.White,
                                indicatorColor = NetflixRed.copy(alpha = 0.16f),
                                unselectedIconColor = NetflixTextSecondary,
                                unselectedTextColor = NetflixTextSecondary
                            )
                        )
                    }
                }
            }
        }
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = if (showBottomBar) paddingValues.calculateBottomPadding() else androidx.compose.ui.unit.Dp(0f))
        ) {
            NavHost(
                navController = navController,
                startDestination = BottomTab.HOME.route
            ) {
                composable(BottomTab.HOME.route) {
                    HomeScreen(
                        onOpenDetail = openDetail,
                        onQuickPlay = { type, id, addonUrl -> openDetail(type, id, addonUrl) }
                    )
                }
                composable(BottomTab.SEARCH.route) {
                    SearchScreen(onOpenDetail = openDetail)
                }
                composable(BottomTab.ADDONS.route) {
                    AddonsScreen()
                }
                composable(BottomTab.SETTINGS.route) {
                    SettingsScreen()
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
                        onPlay = openPlayer
                    )
                }
                composable("player") {
                    PlayerScreen(onExit = { navController.popBackStack() })
                }
            }
        }
    }
}
