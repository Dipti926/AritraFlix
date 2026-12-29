package com.aritraflix.app

import com.aritraflix.app.domain.model.AudioOutputRoute
import com.aritraflix.app.domain.model.IemStereoMode
import com.aritraflix.app.engine.player.AudiophileAudioEngine
import com.aritraflix.app.engine.player.VlcOptionsBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AudiophileAudioEngineTest {

    @Test
    fun `usb dac bit-perfect route activates when allowed and overrides hdmi passthrough safely`() {
        val res = AudiophileAudioEngine.resolveOutputRoute(
            hasUsbDac = true,
            usbBitPerfectActive = true,
            hasWiredHeadset = false,
            hasBluetooth = false,
            hasHdmi = true,
            passthroughRequested = true
        )
        assertEquals(AudioOutputRoute.USB_DAC_BIT_PERFECT, res.route)
        assertFalse(res.passthroughEffective)
        assertTrue(res.passthroughSuppressedForSafety)
    }

    @Test
    fun `wired iem automatically suppresses hdmi passthrough to prevent static bursts`() {
        val res = AudiophileAudioEngine.resolveOutputRoute(
            hasUsbDac = false,
            usbBitPerfectActive = false,
            hasWiredHeadset = true,
            hasBluetooth = false,
            hasHdmi = true,
            passthroughRequested = true
        )
        assertEquals(AudioOutputRoute.WIRED_IEM_PCM, res.route)
        assertFalse(res.passthroughEffective)
        assertTrue(res.passthroughSuppressedForSafety)
    }

    @Test
    fun `hdmi passthrough engages cleanly only when no headphones or usb dac are connected`() {
        val res = AudiophileAudioEngine.resolveOutputRoute(
            hasUsbDac = false,
            usbBitPerfectActive = false,
            hasWiredHeadset = false,
            hasBluetooth = false,
            hasHdmi = true,
            passthroughRequested = true
        )
        assertEquals(AudioOutputRoute.HDMI_PASSTHROUGH, res.route)
        assertTrue(res.passthroughEffective)
        assertFalse(res.passthroughSuppressedForSafety)
    }

    @Test
    fun `bit-perfect mode caps volume boost at 0 dB and iem presets use negative preamp headroom`() {
        assertEquals(0, VlcOptionsBuilder.computeEffectiveAmplificationDb(8, bitPerfectMode = true, allowVolumeBoost = false))
        assertEquals(-3, VlcOptionsBuilder.computeEffectiveAmplificationDb(-3, bitPerfectMode = true, allowVolumeBoost = false))
        assertEquals(8, VlcOptionsBuilder.computeEffectiveAmplificationDb(8, bitPerfectMode = true, allowVolumeBoost = true))

        val cinema = VlcOptionsBuilder.iemStereoProfile(IemStereoMode.RICH_CINEMA_IEM)
        assertTrue(cinema.preAmpBoostDb < 0f)
        assertEquals(10, cinema.bandGainsDb.size)

        val spatial = VlcOptionsBuilder.iemStereoProfile(IemStereoMode.BINAURAL_SPATIAL)
        assertTrue(spatial.preAmpBoostDb < 0f)
        assertEquals(10, spatial.bandGainsDb.size)

        val pure = VlcOptionsBuilder.iemStereoProfile(IemStereoMode.PURE_STEREO)
        assertEquals(0f, pure.preAmpBoostDb, 0.001f)
        assertTrue(pure.bandGainsDb.all { it == 0f })
    }
}
