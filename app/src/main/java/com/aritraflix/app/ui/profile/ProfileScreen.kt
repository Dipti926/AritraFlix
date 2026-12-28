package com.aritraflix.app.ui.profile

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aritraflix.app.R
import com.aritraflix.app.core.Constants
import com.aritraflix.app.data.profile.ProfileAvatarRepository
import com.aritraflix.app.ui.theme.NetflixBg
import com.aritraflix.app.ui.theme.NetflixDivider
import com.aritraflix.app.ui.theme.NetflixGreen
import com.aritraflix.app.ui.theme.NetflixRed
import com.aritraflix.app.ui.theme.NetflixSurface
import com.aritraflix.app.ui.theme.NetflixSurfaceElevated
import com.aritraflix.app.ui.theme.NetflixTextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun maskEmail(email: String): String {
    val parts = email.split('@')
    if (parts.size != 2) return email
    val user = parts[0]
    val masked = if (user.length <= 2) "***" else user.take(2) + "•".repeat((user.length - 2).coerceAtMost(6))
    return "$masked@${parts[1]}"
}

@Composable
fun ProfileScreen(
    onBack: () -> Unit,
    viewModel: ProfileViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val pendingLegacyIntent by viewModel.launchLegacySignInIntent.collectAsStateWithLifecycle()
    val pendingDriveConsentIntent by viewModel.launchDriveConsentIntent.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val haptic = LocalHapticFeedback.current

    var nameInput by remember(state.displayName) { mutableStateOf(state.displayName) }
    var webClientIdInput by remember(state.googleWebClientId) { mutableStateOf(state.googleWebClientId) }
    var emailMasked by remember { mutableStateOf(false) }
    var showSetupGuide by remember { mutableStateOf(false) }

    val galleryPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            viewModel.importGalleryAvatar(uri)
        }
    }

    val legacyGoogleSignInLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { res ->
        viewModel.onLegacySignInResult(res.data)
    }

    val driveConsentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { res ->
        viewModel.onDriveConsentResult(res.resultCode)
    }

    LaunchedEffect(pendingLegacyIntent) {
        val intent = pendingLegacyIntent ?: return@LaunchedEffect
        viewModel.consumeLegacySignInIntent()
        legacyGoogleSignInLauncher.launch(intent)
    }

    LaunchedEffect(pendingDriveConsentIntent) {
        val intent = pendingDriveConsentIntent ?: return@LaunchedEffect
        viewModel.consumeDriveConsentIntent()
        runCatching {
            driveConsentLauncher.launch(intent)
        }.onFailure { err ->
            viewModel.onDriveConsentLaunchFailed(err.message)
        }
    }

    val copyText: (String) -> Unit = { value ->
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        runCatching {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("AritraFlix", value))
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NetflixBg)
            .statusBarsPadding()
    ) {
        // Top Bar
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp)
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = Color.White)
            }
            Text(
                text = "Profile & Cloud Sync",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White
            )
        }

        // Status Feedback Banner
        state.statusMessage?.let { msg ->
            Surface(
                color = if (state.isErrorStatus) Color(0xFF3A1219) else Color(0xFF122B1B),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(
                    1.dp,
                    if (state.isErrorStatus) Color(0xFFFF6B7A).copy(alpha = 0.45f) else NetflixGreen.copy(alpha = 0.45f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = msg,
                        fontSize = 12.5.sp,
                        color = if (state.isErrorStatus) Color(0xFFFF9AA6) else NetflixGreen,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = viewModel::clearStatus, modifier = Modifier.size(22.dp)) {
                        Icon(Icons.Rounded.Close, "Dismiss", tint = NetflixTextSecondary, modifier = Modifier.size(14.dp))
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
        }

        LazyColumn(
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 48.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            // 1. Hero Profile Card
            item(key = "hero_profile") {
                Surface(
                    shape = RoundedCornerShape(26.dp),
                    color = NetflixSurface,
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.verticalGradient(
                                    listOf(NetflixRed.copy(alpha = 0.16f), Color.Transparent)
                                )
                            )
                            .padding(20.dp)
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            ProfileAvatar(
                                avatarId = state.avatarId,
                                googlePhotoUrl = state.googlePhotoUrl,
                                size = 96.dp,
                                selected = true,
                                borderColor = NetflixRed,
                                borderWidth = 3.dp
                            )
                            Spacer(Modifier.height(12.dp))
                            Text(
                                text = state.displayName,
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = if (state.isGoogleSignedIn) {
                                    val shownEmail = if (emailMasked) maskEmail(state.googleEmail.orEmpty()) else state.googleEmail.orEmpty()
                                    "Google Cloud Sync · $shownEmail"
                                } else {
                                    "Local Profile · Sign in with Google to sync"
                                },
                                fontSize = 12.5.sp,
                                color = if (state.isGoogleSignedIn) NetflixGreen else NetflixTextSecondary
                            )

                            Spacer(Modifier.height(16.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                OutlinedTextField(
                                    value = nameInput,
                                    onValueChange = { nameInput = it },
                                    label = { Text("Display name") },
                                    singleLine = true,
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = NetflixRed,
                                        unfocusedBorderColor = NetflixDivider,
                                        focusedTextColor = Color.White,
                                        unfocusedTextColor = Color.White,
                                        focusedLabelColor = NetflixRed
                                    ),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.weight(1f)
                                )
                                Button(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        viewModel.saveDisplayName(nameInput)
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = NetflixRed, contentColor = Color.White),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.height(54.dp)
                                ) {
                                    Text("Save", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }

            // 2. Avatar Picker (Preinstalled + Google Photo + Gallery Photo Picker)
            item(key = "avatars") {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = NetflixSurface,
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(18.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Choose Avatar", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                            OutlinedButton(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    galleryPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                },
                                border = BorderStroke(1.dp, NetflixRed.copy(alpha = 0.65f)),
                                shape = RoundedCornerShape(50),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Rounded.PhotoLibrary, null, tint = NetflixRed, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Gallery", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }

                        // Preinstalled 8 cinema avatars (2 rows of 4)
                        val rows = viewModel.presetAvatars.chunked(4)
                        rows.forEach { rowPresets ->
                            Row(
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                rowPresets.forEach { preset ->
                                    val isSelected = state.avatarId == preset.id
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(14.dp))
                                            .clickable {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                viewModel.selectAvatar(preset.id)
                                            }
                                            .padding(6.dp)
                                    ) {
                                        Box {
                                            ProfileAvatar(
                                                avatarId = preset.id,
                                                size = 60.dp,
                                                selected = isSelected
                                            )
                                            if (isSelected) {
                                                Surface(
                                                    color = NetflixRed,
                                                    shape = CircleShape,
                                                    modifier = Modifier
                                                        .size(20.dp)
                                                        .align(Alignment.BottomEnd)
                                                ) {
                                                    Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.padding(3.dp))
                                                }
                                            }
                                        }
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            text = preset.label,
                                            fontSize = 11.sp,
                                            color = if (isSelected) Color.White else NetflixTextSecondary,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                        )
                                    }
                                }
                            }
                        }

                        // Optional Google Photo + Recent Custom Gallery Uploads
                        if (!state.googlePhotoUrl.isNullOrBlank() || state.recentCustomAvatars.isNotEmpty()) {
                            Text("Your Photos", color = NetflixTextSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                if (!state.googlePhotoUrl.isNullOrBlank()) {
                                    item(key = "google_photo") {
                                        val isSelected = state.avatarId == ProfileAvatarRepository.GOOGLE_AVATAR_ID
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            modifier = Modifier.clickable {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                viewModel.selectAvatar(ProfileAvatarRepository.GOOGLE_AVATAR_ID)
                                            }
                                        ) {
                                            ProfileAvatar(
                                                avatarId = ProfileAvatarRepository.GOOGLE_AVATAR_ID,
                                                googlePhotoUrl = state.googlePhotoUrl,
                                                size = 56.dp,
                                                selected = isSelected
                                            )
                                            Spacer(Modifier.height(3.dp))
                                            Text("Google", fontSize = 10.sp, color = NetflixTextSecondary)
                                        }
                                    }
                                }
                                items(state.recentCustomAvatars, key = { it }) { fileName ->
                                    val id = "${ProfileAvatarRepository.CUSTOM_PREFIX}$fileName"
                                    val isSelected = state.avatarId == id
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier.clickable {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            viewModel.selectAvatar(id)
                                        }
                                    ) {
                                        ProfileAvatar(
                                            avatarId = id,
                                            size = 56.dp,
                                            selected = isSelected
                                        )
                                        Spacer(Modifier.height(3.dp))
                                        Text("Custom", fontSize = 10.sp, color = NetflixTextSecondary)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 3. Google Sign-In & Cloud Sync Card (Euthopiar multi-tier sign-in + Drive AppData sync)
            item(key = "google_cloud") {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = NetflixSurface,
                    border = BorderStroke(
                        1.dp,
                        if (state.isGoogleSignedIn) NetflixGreen.copy(alpha = 0.35f) else Color.White.copy(alpha = 0.08f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(18.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Image(
                                painter = painterResource(R.drawable.ic_google_logo),
                                contentDescription = "Google",
                                modifier = Modifier.size(26.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Google Cloud Sync", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                Text(
                                    text = if (state.isGoogleSignedIn) {
                                        "Synced privately to Google Drive AppData"
                                    } else {
                                        "Sync add-ons, watchlists & history across phones"
                                    },
                                    color = NetflixTextSecondary,
                                    fontSize = 12.sp
                                )
                            }
                            if (state.isGoogleSignedIn) {
                                Icon(Icons.Rounded.CloudDone, "Connected", tint = NetflixGreen, modifier = Modifier.size(22.dp))
                            }
                        }

                        if (!state.isGoogleSignedIn) {
                            // High-contrast official Google Sign-In pill button
                            Button(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    viewModel.startGoogleSignIn(activity)
                                },
                                enabled = !state.isSigningIn,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color.White,
                                    contentColor = Color.Black
                                ),
                                shape = RoundedCornerShape(50),
                                contentPadding = PaddingValues(vertical = 13.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                if (state.isSigningIn) {
                                    CircularProgressIndicator(
                                        color = Color.Black,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(18.dp)
                                    )
                                } else {
                                    Image(
                                        painter = painterResource(R.drawable.ic_google_logo),
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = if (state.isSigningIn) "Connecting…" else "Continue with Google",
                                    color = Color.Black,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                            }
                        } else {
                            // Signed-in account pill
                            Surface(
                                color = NetflixSurfaceElevated,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(12.dp)
                                ) {
                                    ProfileAvatar(
                                        avatarId = if (!state.googlePhotoUrl.isNullOrBlank()) ProfileAvatarRepository.GOOGLE_AVATAR_ID else state.avatarId,
                                        googlePhotoUrl = state.googlePhotoUrl,
                                        size = 42.dp
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(state.googleDisplayName ?: state.displayName, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                        Text(
                                            text = if (emailMasked) maskEmail(state.googleEmail.orEmpty()) else state.googleEmail.orEmpty(),
                                            color = NetflixTextSecondary,
                                            fontSize = 12.sp
                                        )
                                    }
                                    IconButton(onClick = { emailMasked = !emailMasked }) {
                                        Icon(
                                            imageVector = if (emailMasked) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                                            contentDescription = "Toggle email visibility",
                                            tint = NetflixTextSecondary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }

                            state.lastCloudSyncMs?.let { ts ->
                                val fmt = remember(ts) {
                                    SimpleDateFormat("MMM d, yyyy · h:mm a", Locale.getDefault()).format(Date(ts))
                                }
                                Text("Last synced: $fmt", fontSize = 11.5.sp, color = NetflixTextSecondary)
                            }

                            // Sync Category Toggles
                            SyncToggleRow("Add-ons & Plugins", "Sync installed URLs, switches & order", state.syncAddons, viewModel::setSyncAddons)
                            SyncToggleRow("Watchlists & Playlists", "Merge custom playlists & Watchlist", state.syncPlaylists, viewModel::setSyncPlaylists)
                            SyncToggleRow("Watch History & Stats", "Resume positions, watched & quality stats", state.syncHistory, viewModel::setSyncHistory)

                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                Button(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        viewModel.syncCloudNow()
                                    },
                                    enabled = !state.isSyncing,
                                    colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                                    shape = RoundedCornerShape(50),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    if (state.isSyncing) {
                                        CircularProgressIndicator(color = Color.Black, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                                    } else {
                                        Icon(Icons.Rounded.Sync, null, tint = Color.Black, modifier = Modifier.size(16.dp))
                                    }
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (state.isSyncing) "Syncing…" else "Sync Now", color = Color.Black, fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        viewModel.signOutGoogle()
                                    },
                                    border = BorderStroke(1.dp, NetflixDivider),
                                    shape = RoundedCornerShape(50)
                                ) {
                                    Icon(Icons.Rounded.Logout, null, tint = Color.White, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Sign out", color = Color.White)
                                }
                            }
                        }

                        // Collapsible Cloud Setup Guide (for self-hosters / OAuth SHA-1 registration)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { showSetupGuide = !showSetupGuide }
                                .padding(vertical = 4.dp)
                        ) {
                            Text(
                                "Cloud Setup Guide (Optional)",
                                color = NetflixTextSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(
                                if (showSetupGuide) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                null,
                                tint = NetflixTextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        AnimatedVisibility(visible = showSetupGuide) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    "To enable Google Sign-In & Drive AppData sync on your own Google Cloud project, create an Android OAuth Client (with Drive API enabled) using:",
                                    fontSize = 11.5.sp,
                                    color = NetflixTextSecondary
                                )
                                CopyInfoRow("Package", "com.aritraflix.app", copyText)
                                CopyInfoRow("SHA-1", Constants.APP_CERT_SHA1, copyText)
                                OutlinedTextField(
                                    value = webClientIdInput,
                                    onValueChange = { webClientIdInput = it },
                                    label = { Text("Web Client ID (optional, for Credential Manager)") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = com.aritraflix.app.ui.components.aritraOutlinedTextFieldColors(),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                                    TextButton(onClick = { viewModel.saveGoogleWebClientId(webClientIdInput) }) {
                                        Text("Save Web Client ID", color = com.aritraflix.app.ui.theme.LocalAritraTheme.current.primary, fontWeight = FontWeight.Bold)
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
private fun SyncToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp)
            Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun CopyInfoRow(label: String, value: String, onCopy: (String) -> Unit) {
    val tokens = com.aritraflix.app.ui.theme.LocalAritraTheme.current
    Surface(
        color = tokens.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(label, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(value, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconButton(onClick = { onCopy(value) }, modifier = Modifier.size(28.dp)) {
                Icon(Icons.Rounded.ContentCopy, "Copy $label", tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(15.dp))
            }
        }
    }
}
