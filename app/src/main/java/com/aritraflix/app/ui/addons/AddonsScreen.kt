package com.aritraflix.app.ui.addons

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aritraflix.app.ui.theme.NetflixBg
import com.aritraflix.app.ui.theme.NetflixDivider
import com.aritraflix.app.ui.theme.NetflixGreen
import com.aritraflix.app.ui.theme.NetflixRed
import com.aritraflix.app.ui.theme.NetflixSurface
import com.aritraflix.app.ui.theme.NetflixSurfaceElevated
import com.aritraflix.app.ui.theme.NetflixTextSecondary

@Composable
fun AddonsScreen(viewModel: AddonsViewModel = hiltViewModel()) {
    val addons by viewModel.addons.collectAsStateWithLifecycle()
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NetflixBg)
            .statusBarsPadding()
    ) {
        Text(
            text = "Add-ons",
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
        )

        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = state.inputUrl,
                    onValueChange = viewModel::onInputChanged,
                    placeholder = { Text("https://.../manifest.json") },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = NetflixSurface,
                        unfocusedContainerColor = NetflixSurface,
                        focusedBorderColor = NetflixRed,
                        unfocusedBorderColor = NetflixDivider,
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White
                    ),
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = viewModel::addAddon,
                    enabled = !state.isInstalling && state.inputUrl.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = NetflixRed),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.height(54.dp)
                ) {
                    if (state.isInstalling) {
                        CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                    } else {
                        Icon(Icons.Rounded.Add, "Add")
                    }
                }
            }
            state.statusMessage?.let { msg ->
                Spacer(Modifier.height(6.dp))
                Text(
                    text = msg,
                    fontSize = 12.sp,
                    color = if (state.isError) Color(0xFFCF6679) else NetflixGreen
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Supports any Stremio or Nuvio HTTP add-on providing catalogs, metadata, HTTP/P2P streams, or subtitles.",
                style = MaterialTheme.typography.bodyMedium
            )
        }

        Spacer(Modifier.height(12.dp))

        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 100.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            itemsIndexed(addons, key = { _, a -> a.manifestUrl }) { idx, addon ->
                Surface(
                    color = NetflixSurface,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, NetflixDivider),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = addon.manifest.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (addon.isDefault) {
                                        Surface(color = NetflixRed.copy(alpha = 0.22f), shape = RoundedCornerShape(4.dp)) {
                                            Text(
                                                "DEFAULT",
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = NetflixRed,
                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = addon.manifestUrl,
                                    fontSize = 11.sp,
                                    color = NetflixTextSecondary,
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
                                color = NetflixTextSecondary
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
                                Icon(Icons.Rounded.ArrowUpward, "Move up", tint = if (idx > 0) Color.White else NetflixDivider)
                            }
                            IconButton(
                                onClick = { viewModel.moveDown(addon.manifestUrl) },
                                enabled = idx < addons.lastIndex
                            ) {
                                Icon(Icons.Rounded.ArrowDownward, "Move down", tint = if (idx < addons.lastIndex) Color.White else NetflixDivider)
                            }
                            if (!addon.isDefault) {
                                IconButton(onClick = { viewModel.remove(addon.manifestUrl) }) {
                                    Icon(Icons.Rounded.Delete, "Remove", tint = Color(0xFFCF6679))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
