package com.aritraflix.app.data.profile

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.aritraflix.app.R
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import javax.inject.Inject
import javax.inject.Singleton

data class PresetAvatar(
    val id: String,
    val label: String,
    val drawableRes: Int
)

/**
 * Manages preinstalled cinema avatars and up to 3 recent custom gallery avatars stored privately
 * in app files storage (inspired by Euthopiar's CustomAvatarRepository).
 */
@Singleton
class ProfileAvatarRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val json: Json
) {
    private val prefs by lazy {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    private val _recentCustomAvatars = MutableStateFlow<List<String>>(emptyList())
    val recentCustomAvatars: StateFlow<List<String>> = _recentCustomAvatars.asStateFlow()

    init {
        refreshRecent()
    }

    val presets: List<PresetAvatar> = listOf(
        PresetAvatar("preset:1", "Crimson", R.drawable.avatar_preset_1),
        PresetAvatar("preset:2", "Cyber", R.drawable.avatar_preset_2),
        PresetAvatar("preset:3", "Violet", R.drawable.avatar_preset_3),
        PresetAvatar("preset:4", "Indie", R.drawable.avatar_preset_4),
        PresetAvatar("preset:5", "Classic", R.drawable.avatar_preset_5),
        PresetAvatar("preset:6", "Noir", R.drawable.avatar_preset_6),
        PresetAvatar("preset:7", "Retro", R.drawable.avatar_preset_7),
        PresetAvatar("preset:8", "Sci-Fi", R.drawable.avatar_preset_8)
    )

    fun resolvePresetDrawable(avatarId: String): Int =
        presets.firstOrNull { it.id == avatarId }?.drawableRes ?: R.drawable.avatar_preset_1

    fun getCustomAvatarFile(avatarId: String): File? {
        if (!avatarId.startsWith(CUSTOM_PREFIX)) return null
        val name = avatarId.removePrefix(CUSTOM_PREFIX).trim()
        if (name.isBlank() || name.contains('/') || name.contains('\\') || name.contains("..")) return null
        return File(getAvatarsDir(), name).takeIf { it.exists() }
    }

    fun getCustomAvatarFileByName(fileName: String): File =
        File(getAvatarsDir(), fileName)

    private fun getAvatarsDir(): File = File(context.filesDir, AVATARS_DIR).apply {
        if (!exists()) mkdirs()
    }

    private fun refreshRecent() {
        val raw = prefs.getString(KEY_RECENT, null)
        val parsed = raw?.let {
            runCatching { json.decodeFromString<List<String>>(it) }.getOrNull()
        }.orEmpty()
        val dir = getAvatarsDir()
        _recentCustomAvatars.value = parsed.filter { File(dir, it).exists() }
    }

    /**
     * Reads an image selected from the system Photo Picker, center-crops it to a crisp 512x512 JPEG,
     * saves it privately, and returns `"custom:<fileName>"`.
     */
    suspend fun saveCustomAvatarFromUri(uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream)
            } ?: error("Could not read selected image.")

            val side = minOf(decoded.width, decoded.height)
            val cropX = (decoded.width - side) / 2
            val cropY = (decoded.height - side) / 2
            val square = Bitmap.createBitmap(decoded, cropX, cropY, side, side)
            val scaled = Bitmap.createScaledBitmap(square, TARGET_SIZE_PX, TARGET_SIZE_PX, true)
            if (square !== decoded && square !== scaled) square.recycle()
            if (decoded !== scaled) decoded.recycle()

            val fileName = "avatar_${System.currentTimeMillis()}.jpg"
            val target = File(getAvatarsDir(), fileName)
            FileOutputStream(target).use { out ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 90, out)
                out.flush()
            }
            scaled.recycle()

            val updated = (_recentCustomAvatars.value.filterNot { it == fileName }).toMutableList().apply {
                add(0, fileName)
            }
            val kept = updated.take(MAX_RECENT)
            val excess = updated.drop(MAX_RECENT)
            excess.forEach { oldName ->
                runCatching { File(getAvatarsDir(), oldName).delete() }
            }
            _recentCustomAvatars.value = kept
            prefs.edit().putString(KEY_RECENT, json.encodeToString(kept)).apply()

            "$CUSTOM_PREFIX$fileName"
        }
    }

    companion object {
        const val DEFAULT_AVATAR_ID = "preset:1"
        const val CUSTOM_PREFIX = "custom:"
        const val GOOGLE_AVATAR_ID = "google"
        private const val PREFS_NAME = "aritraflix_custom_avatars"
        private const val KEY_RECENT = "recent_custom_avatars"
        private const val AVATARS_DIR = "custom_avatars"
        private const val MAX_RECENT = 3
        private const val TARGET_SIZE_PX = 512
    }
}
