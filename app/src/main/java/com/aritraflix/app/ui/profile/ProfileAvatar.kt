package com.aritraflix.app.ui.profile

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.aritraflix.app.R
import com.aritraflix.app.data.profile.ProfileAvatarRepository
import com.aritraflix.app.ui.theme.NetflixRed
import com.aritraflix.app.ui.theme.NetflixSurfaceElevated
import java.io.File

/**
 * Reusable circular profile avatar supporting preinstalled cinema vectors,
 * gallery-uploaded custom JPEGs, and Google profile photos.
 */
@Composable
fun ProfileAvatar(
    avatarId: String,
    googlePhotoUrl: String? = null,
    size: Dp = 44.dp,
    selected: Boolean = false,
    borderColor: Color = if (selected) NetflixRed else Color.White.copy(alpha = 0.16f),
    borderWidth: Dp = if (selected) 2.5.dp else 1.dp,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val customFile = remember(avatarId) {
        if (avatarId.startsWith(ProfileAvatarRepository.CUSTOM_PREFIX)) {
            val fileName = avatarId.removePrefix(ProfileAvatarRepository.CUSTOM_PREFIX).trim()
            if (fileName.isNotBlank() && !fileName.contains('/') && !fileName.contains("..")) {
                File(File(context.filesDir, "custom_avatars"), fileName).takeIf { it.exists() }
            } else null
        } else null
    }
    val presetRes = remember(avatarId) {
        when (avatarId) {
            "preset:1" -> R.drawable.avatar_preset_1
            "preset:2" -> R.drawable.avatar_preset_2
            "preset:3" -> R.drawable.avatar_preset_3
            "preset:4" -> R.drawable.avatar_preset_4
            "preset:5" -> R.drawable.avatar_preset_5
            "preset:6" -> R.drawable.avatar_preset_6
            "preset:7" -> R.drawable.avatar_preset_7
            "preset:8" -> R.drawable.avatar_preset_8
            else -> R.drawable.avatar_preset_1
        }
    }

    Surface(
        shape = CircleShape,
        color = NetflixSurfaceElevated,
        border = BorderStroke(borderWidth, borderColor),
        modifier = modifier.size(size)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .padding(if (selected) 2.dp else 0.dp)
                .clip(CircleShape)
                .background(NetflixSurfaceElevated)
        ) {
            when {
                avatarId == ProfileAvatarRepository.GOOGLE_AVATAR_ID && !googlePhotoUrl.isNullOrBlank() -> {
                    AsyncImage(
                        model = googlePhotoUrl,
                        contentDescription = "Google Avatar",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                customFile != null -> {
                    AsyncImage(
                        model = customFile,
                        contentDescription = "Custom Avatar",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                else -> {
                    Image(
                        painter = painterResource(presetRes),
                        contentDescription = "Preset Avatar",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
    }
}
