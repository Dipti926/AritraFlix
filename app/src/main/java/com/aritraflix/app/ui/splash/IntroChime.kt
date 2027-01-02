package com.aritraflix.app.ui.splash

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import com.aritraflix.app.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

/**
 * AritraFlix's own two-second sonic logo (`res/raw/intro_chime.ogg`, synthesised for this app).
 * It never takes audio focus, and stays quiet in silent/vibrate mode or while other audio plays.
 */
class IntroChime private constructor(private val player: MediaPlayer) {

    /** Plays once and frees itself, so it can ring out after the intro has left the screen. */
    fun start() {
        player.setOnCompletionListener { it.release() }
        runCatching { player.start() }.onFailure { player.release() }
    }

    fun release() {
        runCatching { player.release() }
    }

    companion object {
        private const val VOLUME = 0.7f

        suspend fun prepare(context: Context): IntroChime? = withContext(Dispatchers.IO) {
            val audio = context.getSystemService(AudioManager::class.java) ?: return@withContext null
            if (audio.ringerMode != AudioManager.RINGER_MODE_NORMAL || audio.isMusicActive) {
                return@withContext null
            }
            runCatching {
                val attributes = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                MediaPlayer.create(context, R.raw.intro_chime, attributes, audio.generateAudioSessionId())
                    ?.apply { setVolume(VOLUME, VOLUME) }
                    ?.let(::IntroChime)
            }.getOrNull()?.let { chime ->
                // Prepared too late: the caller has given up, and would never release it.
                if (isActive) chime else null.also { chime.release() }
            }
        }
    }
}
