package com.aritraflix.app

import android.media.AudioManager
import com.aritraflix.app.ui.splash.shouldPlayIntroChime
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SplashIntroAudioPolicyTest {

    @Test
    fun playsOnlyWhenRingerIsNormalAndMediaVolumeIsPositive() {
        assertTrue(shouldPlayIntroChime(AudioManager.RINGER_MODE_NORMAL, mediaVolume = 5))
        assertFalse(shouldPlayIntroChime(AudioManager.RINGER_MODE_NORMAL, mediaVolume = 0))
        assertFalse(shouldPlayIntroChime(AudioManager.RINGER_MODE_VIBRATE, mediaVolume = 5))
        assertFalse(shouldPlayIntroChime(AudioManager.RINGER_MODE_SILENT, mediaVolume = 5))
    }
}
