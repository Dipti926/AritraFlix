package com.aritraflix.app.ui.addons

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aritraflix.app.domain.model.CloudstreamPluginConfig
import com.aritraflix.app.domain.model.CloudstreamRepoConfig
import com.aritraflix.app.ui.components.AritraScreenContainer
import com.aritraflix.app.ui.components.AritraSurfaceCard
import com.aritraflix.app.ui.components.aritraOutlinedTextFieldColors
import com.aritraflix.app.ui.theme.LocalAritraTheme
import com.aritraflix.app.ui.theme.NetflixGreen
import com.aritraflix.app.ui.theme.ensureReadableTextColor

@Composable
fun AddonsScreen(viewModel: AddonsViewModel = hiltViewModel()) {
    val addons by viewModel.addons.collectAsStateWithLifecycle()
    val repos by viewModel.cloudstreamRepos.collectAsStateWithLifecycle()
    val netMirrorSettings by viewModel.netMirrorSettings.collectAsStateWithLifecycle()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val tokens = LocalAritraTheme.current
    val onPrimary = ensureReadableTextColor(tokens.primary)
    val haptic = LocalHapticFeedback.current

    AritraScreenContainer(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            Text(
                text = "Add-ons",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
            )

            Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = state.inputUrl,
                        onValueChange = viewModel::onInputChanged,
                        placeholder = {
                            Text(
                                "manifest.json or Cloudstream repo URL",
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
                            )
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(50),
                        colors = aritraOutlinedTextFieldColors(),
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.addSource()
                        },
                        enabled = !state.isInstalling && state.inputUrl.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = tokens.primary,
                            contentColor = onPrimary
                        ),
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.height(54.dp)
                    ) {
                        if (state.isInstalling) {
                            CircularProgressIndicator(color = onPrimary, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                        } else {
                            Icon(Icons.Rounded.Add, "Add")
                        }
                    }
                }
                AnimatedVisibility(visible = state.statusMessage != null) {
                    state.statusMessage?.let { msg ->
                        Text(
                            text = msg,
                            fontSize = 12.sp,
                            color = if (state.isError) MaterialTheme.colorScheme.error else NetflixGreen,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Supports Stremio/Nuvio manifests, built-in NetMirror, and Cloudstream repositories (.json / plugins.json / .cs3) with individual provider toggles.",
                    style = MaterialTheme.typography.bodyMedium,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(12.dp))

            LazyColumn(
                contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 124.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                item(key = "builtin_netmirror", contentType = "netmirror_card") {
                    BuiltInNetMirrorCard(
                        settings = netMirrorSettings,
                        onToggleMaster = viewModel::toggleNetMirrorMaster,
                        onToggleProvider = viewModel::toggleNetMirrorProvider,
                        onSetAll = viewModel::setAllNetMirrorProviders
                    )
                }

                if (repos.isNotEmpty()) {
                    item(key = "cs3_header", contentType = "section_header") {
                        Text(
                            text = "Cloudstream Repositories (${repos.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.padding(top = 4.dp, bottom = 2.dp)
                        )
                    }
                    items(
                        items = repos,
                        key = { "cs3:${it.repoUrl}" },
                        contentType = { "cs3_repo" }
                    ) { repo ->
                        CloudstreamRepoCard(
                            repo = repo,
                            isExpanded = repo.repoUrl in state.expandedRepoUrls,
                            isRefreshing = repo.repoUrl in state.refreshingRepoUrls,
                            expandedPluginIds = state.expandedPluginIds,
                            busyPluginIds = state.busyPluginIds,
                            searchQuery = state.repoSearchQueries[repo.repoUrl].orEmpty(),
                            onToggleExpand = { viewModel.toggleRepoExpanded(repo.repoUrl) },
                            onToggleRepoEnabled = { viewModel.toggleRepoEnabled(repo.repoUrl, it) },
                            onRefresh = { viewModel.refreshRepo(repo.repoUrl) },
                            onRemove = { viewModel.removeRepo(repo.repoUrl) },
                            onSearchChanged = { viewModel.onRepoSearchChanged(repo.repoUrl, it) },
                            onSetAllPlugins = { viewModel.setAllPluginsInRepo(repo.repoUrl, it) },
                            onTogglePluginExpanded = viewModel::togglePluginExpanded,
                            onTogglePluginEnabled = viewModel::togglePluginEnabled,
                            onToggleProviderEnabled = viewModel::toggleProviderEnabled,
                            onSetAllProvidersInPlugin = viewModel::setAllProvidersInPlugin
                        )
                    }
                }

                if (addons.isNotEmpty()) {
                    item(key = "addons_header", contentType = "section_header") {
                        Text(
                            text = "Stremio & Nuvio Add-ons (${addons.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.padding(top = if (repos.isNotEmpty()) 10.dp else 4.dp, bottom = 2.dp)
                        )
                    }
                }

                itemsIndexed(
                    items = addons,
                    key = { _, a -> a.manifestUrl },
                    contentType = { _, _ -> "addon" }
                ) { idx, addon ->
                    AritraSurfaceCard(
                        shape = RoundedCornerShape(22.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            text = addon.manifest.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (addon.isDefault) {
                                            AddonBadgePill(
                                                text = "DEFAULT",
                                                bg = tokens.primary.copy(alpha = 0.22f),
                                                fg = tokens.primary
                                            )
                                        }
                                    }
                                    Text(
                                        text = addon.manifestUrl,
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Switch(
                                    checked = addon.isEnabled,
                                    onCheckedChange = { viewModel.toggleEnabled(addon.manifestUrl, it) }
                                )
                            }

                            if (addon.manifest.resources.isNotEmpty()) {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = "Resources: ${addon.manifest.resources.joinToString(" · ")}",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            Spacer(Modifier.height(6.dp))
                            Row(
                                horizontalArrangement = Arrangement.End,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                IconButton(
                                    onClick = { viewModel.moveUp(addon.manifestUrl) },
                                    enabled = idx > 0
                                ) {
                                    Icon(
                                        Icons.Rounded.ArrowUpward,
                                        "Move up",
                                        tint = if (idx > 0) MaterialTheme.colorScheme.onSurface else tokens.outlineVariant
                                    )
                                }
                                IconButton(
                                    onClick = { viewModel.moveDown(addon.manifestUrl) },
                                    enabled = idx < addons.lastIndex
                                ) {
                                    Icon(
                                        Icons.Rounded.ArrowDownward,
                                        "Move down",
                                        tint = if (idx < addons.lastIndex) MaterialTheme.colorScheme.onSurface else tokens.outlineVariant
                                    )
                                }
                                if (!addon.isDefault) {
                                    IconButton(onClick = { viewModel.remove(addon.manifestUrl) }) {
                                        Icon(Icons.Rounded.Delete, "Remove", tint = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CloudstreamRepoCard(
    repo: CloudstreamRepoConfig,
    isExpanded: Boolean,
    isRefreshing: Boolean,
    expandedPluginIds: Set<String>,
    busyPluginIds: Set<String>,
    searchQuery: String,
    onToggleExpand: () -> Unit,
    onToggleRepoEnabled: (Boolean) -> Unit,
    onRefresh: () -> Unit,
    onRemove: () -> Unit,
    onSearchChanged: (String) -> Unit,
    onSetAllPlugins: (Boolean) -> Unit,
    onTogglePluginExpanded: (String) -> Unit,
    onTogglePluginEnabled: (String, Boolean) -> Unit,
    onToggleProviderEnabled: (String, String, Boolean) -> Unit,
    onSetAllProvidersInPlugin: (String, Boolean) -> Unit
) {
    val tokens = LocalAritraTheme.current
    val filteredPlugins = remember(repo.plugins, searchQuery) {
        val q = searchQuery.trim()
        if (q.isBlank()) repo.plugins
        else repo.plugins.filter { p ->
            p.name.contains(q, true) ||
                p.internalName.contains(q, true) ||
                p.language.contains(q, true) ||
                p.providers.any { it.name.contains(q, true) }
        }
    }

    AritraSurfaceCard(
        shape = RoundedCornerShape(22.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onToggleExpand)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = repo.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        AddonBadgePill(
                            text = "CS3 REPO",
                            bg = tokens.primary.copy(alpha = 0.2f),
                            fg = tokens.primary
                        )
                    }
                    if (repo.description.isNotBlank()) {
                        Text(
                            text = repo.description,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = "${repo.enabledPluginsCount}/${repo.plugins.size} plugins · ${repo.enabledProvidersCount} active providers",
                        fontSize = 11.sp,
                        color = if (repo.enabledProvidersCount > 0 && repo.isEnabled) NetflixGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Medium
                    )
                }
                Switch(
                    checked = repo.isEnabled,
                    onCheckedChange = onToggleRepoEnabled
                )
            }

            Spacer(Modifier.height(6.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                TextButton(onClick = onToggleExpand, contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)) {
                    Icon(
                        imageVector = if (isExpanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = if (isExpanded) "Hide Plugins" else "Choose Providers (${repo.plugins.size})",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isRefreshing) {
                        CircularProgressIndicator(color = tokens.primary, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                    } else {
                        IconButton(onClick = onRefresh) {
                            Icon(Icons.Rounded.Refresh, "Refresh repo", tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(20.dp))
                        }
                    }
                    IconButton(onClick = onRemove) {
                        Icon(Icons.Rounded.Delete, "Remove repo", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(20.dp))
                    }
                }
            }

            AnimatedVisibility(
                visible = isExpanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(modifier = Modifier.padding(top = 8.dp)) {
                    HorizontalDivider(color = tokens.outlineVariant, thickness = 1.dp)
                    Spacer(Modifier.height(10.dp))

                    if (repo.plugins.size >= 4) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = onSearchChanged,
                            placeholder = { Text("Filter plugins or providers…", fontSize = 12.sp) },
                            leadingIcon = { Icon(Icons.Rounded.Search, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp)) },
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { onSearchChanged("") }) {
                                        Icon(Icons.Rounded.Close, "Clear", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            colors = aritraOutlinedTextFieldColors(),
                            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                        )
                    }

                    if (repo.plugins.size > 1) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                        ) {
                            TextButton(onClick = { onSetAllPlugins(true) }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)) {
                                Text("Enable All", fontSize = 12.sp, color = NetflixGreen, fontWeight = FontWeight.SemiBold)
                            }
                            TextButton(onClick = { onSetAllPlugins(false) }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)) {
                                Text("Disable All", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        filteredPlugins.forEach { plugin ->
                            CloudstreamPluginRow(
                                plugin = plugin,
                                isBusy = plugin.pluginId in busyPluginIds,
                                isExpanded = plugin.pluginId in expandedPluginIds,
                                onToggleExpand = { onTogglePluginExpanded(plugin.pluginId) },
                                onToggleEnabled = { onTogglePluginEnabled(plugin.pluginId, it) },
                                onToggleProvider = { cls, en -> onToggleProviderEnabled(plugin.pluginId, cls, en) },
                                onSetAllProviders = { en -> onSetAllProvidersInPlugin(plugin.pluginId, en) }
                            )
                        }
                        if (filteredPlugins.isEmpty()) {
                            Text(
                                text = "No plugins match \"$searchQuery\".",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 8.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CloudstreamPluginRow(
    plugin: CloudstreamPluginConfig,
    isBusy: Boolean,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onToggleProvider: (String, Boolean) -> Unit,
    onSetAllProviders: (Boolean) -> Unit
) {
    val tokens = LocalAritraTheme.current
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            0.8.dp,
            if (plugin.isEnabled) NetflixGreen.copy(alpha = 0.42f) else tokens.outlineVariant
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = plugin.name,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        AddonBadgePill(
                            text = "v${plugin.version}",
                            bg = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f),
                            fg = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (plugin.language.isNotBlank()) {
                            AddonBadgePill(
                                text = plugin.language.uppercase(),
                                bg = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f),
                                fg = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                    if (plugin.description.isNotBlank()) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = plugin.description,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (plugin.tvTypes.isNotEmpty() || plugin.isInstalled) {
                        Spacer(Modifier.height(4.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            plugin.tvTypes.take(3).forEach { tv ->
                                AddonBadgePill(
                                    text = tv,
                                    bg = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f),
                                    fg = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (plugin.providers.isNotEmpty()) {
                                AddonBadgePill(
                                    text = "${plugin.enabledProviderCount}/${plugin.providers.size} providers",
                                    bg = NetflixGreen.copy(alpha = 0.18f),
                                    fg = NetflixGreen
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.width(8.dp))
                if (isBusy) {
                    CircularProgressIndicator(color = tokens.primary, strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
                } else {
                    Switch(
                        checked = plugin.isEnabled,
                        onCheckedChange = onToggleEnabled
                    )
                }
            }

            // Individual provider switches when a plugin exposes multiple providers (e.g. NetMirror: 4 providers)
            if (plugin.providers.size > 1) {
                Spacer(Modifier.height(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onToggleExpand)
                        .padding(vertical = 4.dp)
                ) {
                    Text(
                        text = if (isExpanded) "Hide individual providers" else "Choose individual providers (${plugin.enabledProviderCount}/${plugin.providers.size})",
                        fontSize = 11.sp,
                        color = tokens.primary,
                        fontWeight = FontWeight.Medium
                    )
                    Icon(
                        imageVector = if (isExpanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                        contentDescription = null,
                        tint = tokens.primary,
                        modifier = Modifier.size(16.dp)
                    )
                }

                AnimatedVisibility(
                    visible = isExpanded,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    Column(modifier = Modifier.padding(top = 6.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = "Enable all",
                                fontSize = 11.sp,
                                color = NetflixGreen,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { onSetAllProviders(true) }
                                    .padding(horizontal = 4.dp, vertical = 2.dp)
                            )
                            Text(
                                text = "Disable all",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { onSetAllProviders(false) }
                                    .padding(horizontal = 4.dp, vertical = 2.dp)
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            plugin.providers.forEach { provider ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(
                                            MaterialTheme.colorScheme.background.copy(alpha = 0.45f),
                                            RoundedCornerShape(10.dp)
                                        )
                                        .padding(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = provider.name,
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = listOfNotNull(
                                                provider.lang.uppercase().takeIf { it.isNotBlank() },
                                                provider.supportedTypes.take(2).joinToString(" · ").takeIf { it.isNotBlank() }
                                            ).joinToString(" · "),
                                            fontSize = 10.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Switch(
                                        checked = provider.isEnabled,
                                        onCheckedChange = { onToggleProvider(provider.className, it) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BuiltInNetMirrorCard(
    settings: com.aritraflix.app.data.repository.NetMirrorSettings,
    onToggleMaster: (Boolean) -> Unit,
    onToggleProvider: (com.aritraflix.app.engine.netmirror.NetMirrorProviderType, Boolean) -> Unit,
    onSetAll: (Boolean) -> Unit
) {
    val tokens = LocalAritraTheme.current
    val activeCount = settings.activeProviders().size
    val totalCount = com.aritraflix.app.engine.netmirror.NetMirrorProviderType.entries.size

    AritraSurfaceCard(
        shape = RoundedCornerShape(22.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "NetMirror",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        AddonBadgePill(
                            text = "BUILT-IN",
                            bg = tokens.primary.copy(alpha = 0.2f),
                            fg = tokens.primary
                        )
                        AddonBadgePill(
                            text = "1080p HLS",
                            bg = NetflixGreen.copy(alpha = 0.16f),
                            fg = NetflixGreen
                        )
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "$activeCount/$totalCount providers enabled · Multi-audio & subs via NewTV API",
                        fontSize = 11.sp,
                        color = if (activeCount > 0) NetflixGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Medium
                    )
                }
                Switch(
                    checked = settings.masterEnabled,
                    onCheckedChange = onToggleMaster
                )
            }

            AnimatedVisibility(
                visible = settings.masterEnabled,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(modifier = Modifier.padding(top = 10.dp)) {
                    HorizontalDivider(color = tokens.outlineVariant, thickness = 1.dp)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "Enable all",
                            fontSize = 11.sp,
                            color = NetflixGreen,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { onSetAll(true) }
                                .padding(horizontal = 4.dp, vertical = 2.dp)
                        )
                        Text(
                            text = "Disable all",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { onSetAll(false) }
                                .padding(horizontal = 4.dp, vertical = 2.dp)
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        com.aritraflix.app.engine.netmirror.NetMirrorProviderType.entries.forEach { provider ->
                            val isOn = provider in settings.enabledProviders
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
                                        RoundedCornerShape(12.dp)
                                    )
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = provider.displayName,
                                        fontSize = 13.sp,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = provider.description,
                                        fontSize = 10.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Switch(
                                    checked = isOn,
                                    onCheckedChange = { onToggleProvider(provider, it) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AddonBadgePill(text: String, bg: Color, fg: Color) {
    Surface(color = bg, shape = RoundedCornerShape(4.dp)) {
        Text(
            text = text,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            color = fg,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
        )
    }
}
