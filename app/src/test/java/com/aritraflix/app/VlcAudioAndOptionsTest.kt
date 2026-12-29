package com.aritraflix.app

import com.aritraflix.app.core.Constants
import com.aritraflix.app.domain.model.NightMode
import com.aritraflix.app.domain.model.SubtitleStyle
import com.aritraflix.app.engine.player.VlcOptionsBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VlcAudioAndOptionsTest {

    @Test
    fun `detects loopback proxy URLs accurately`() {
        assertTrue(VlcOptionsBuilder.isLoopbackUrl("http://127.0.0.1:41234/stream/abc"))
        assertTrue(VlcOptionsBuilder.isLoopbackUrl("http://localhost:8080/video"))
        assertTrue(VlcOptionsBuilder.isLoopbackUrl("http://[::1]:9000/stream"))
        assertFalse(VlcOptionsBuilder.isLoopbackUrl("https://cdn.example.com/movie.mp4"))
        assertFalse(VlcOptionsBuilder.isLoopbackUrl(null))
    }

    @Test
    fun `uses tighter caching options for loopback P2P streams`() {
        val loopbackOpts = VlcOptionsBuilder.buildLibVlcOptions(SubtitleStyle(), isLoopbackStream = true)
        val remoteOpts = VlcOptionsBuilder.buildLibVlcOptions(SubtitleStyle(), isLoopbackStream = false)

        assertTrue(loopbackOpts.contains("--network-caching=${Constants.LOOPBACK_NETWORK_CACHING_MS}"))
        assertTrue(loopbackOpts.contains("--file-caching=${Constants.LOOPBACK_FILE_CACHING_MS}"))
        assertTrue(remoteOpts.contains("--network-caching=1500"))
        assertTrue(remoteOpts.contains("--file-caching=1000"))
        assertTrue(remoteOpts.contains("--live-caching=1000"))
        assertTrue(Constants.LOOPBACK_NETWORK_CACHING_MS < 1500)
    }

    @Test
    fun `night mode profiles lift dialogue bands and tame bass rumble progressively`() {
        val off = VlcOptionsBuilder.nightModeProfile(NightMode.OFF)
        val light = VlcOptionsBuilder.nightModeProfile(NightMode.LIGHT)
        val medium = VlcOptionsBuilder.nightModeProfile(NightMode.MEDIUM)
        val strong = VlcOptionsBuilder.nightModeProfile(NightMode.STRONG)

        assertEquals(10, off.bandGainsDb.size)
        assertEquals(10, strong.bandGainsDb.size)

        // Dialogue band (1 kHz = index 4, 3 kHz = index 5) rises monotonically
        assertTrue(off.bandGainsDb[4] < light.bandGainsDb[4])
        assertTrue(light.bandGainsDb[4] < medium.bandGainsDb[4])
        assertTrue(medium.bandGainsDb[4] < strong.bandGainsDb[4])

        // Sub-bass rumble (60 Hz = index 0) drops monotonically
        assertTrue(off.bandGainsDb[0] > light.bandGainsDb[0])
        assertTrue(light.bandGainsDb[0] > medium.bandGainsDb[0])
        assertTrue(medium.bandGainsDb[0] > strong.bandGainsDb[0])
    }

    @Test
    fun `combines night mode preamp with amplification dB safely`() {
        assertEquals(0f, VlcOptionsBuilder.computeCombinedPreAmpDb(NightMode.OFF, 0), 0.01f)
        assertEquals(4f, VlcOptionsBuilder.computeCombinedPreAmpDb(NightMode.LIGHT, 2), 0.01f)
        assertEquals(17f, VlcOptionsBuilder.computeCombinedPreAmpDb(NightMode.STRONG, 99), 0.01f)
        assertEquals(100, VlcOptionsBuilder.computeVolumePercentForDb(6))
        assertTrue(VlcOptionsBuilder.computeVolumePercentForDb(-6) in 45..55)
    }

    @Test
    fun `formats audio delay and amplification labels`() {
        assertEquals("0.000s", VlcOptionsBuilder.formatAudioDelaySeconds(0L))
        assertEquals("+0.200s", VlcOptionsBuilder.formatAudioDelaySeconds(200L))
        assertEquals("-0.150s", VlcOptionsBuilder.formatAudioDelaySeconds(-150L))
        assertEquals("0 dB", VlcOptionsBuilder.formatAmplificationDb(0))
        assertEquals("+2 dB", VlcOptionsBuilder.formatAmplificationDb(2))
        assertEquals("-3 dB", VlcOptionsBuilder.formatAmplificationDb(-3))
    }

    @Test
    fun `auto scale mode chooses fill for near-matching ratios and fit for ultrawide or 4by3`() {
        // 16:9 on 16:9 -> FILL (zero distortion, clean full screen)
        assertEquals(
            com.aritraflix.app.domain.model.VideoScaleMode.FILL,
            VlcOptionsBuilder.resolveEffectiveScaleMode(
                com.aritraflix.app.domain.model.VideoScaleMode.AUTO, 1920, 1080, 2400, 1350
            )
        )
        // 2.39:1 ultrawide on 16:9 -> FIT (preserves cinema framing)
        assertEquals(
            com.aritraflix.app.domain.model.VideoScaleMode.FIT,
            VlcOptionsBuilder.resolveEffectiveScaleMode(
                com.aritraflix.app.domain.model.VideoScaleMode.AUTO, 1920, 804, 1920, 1080
            )
        )
        // 4:3 classic on 20:9 phone -> FIT
        assertEquals(
            com.aritraflix.app.domain.model.VideoScaleMode.FIT,
            VlcOptionsBuilder.resolveEffectiveScaleMode(
                com.aritraflix.app.domain.model.VideoScaleMode.AUTO, 1440, 1080, 2400, 1080
            )
        )
        // Explicit user selection always wins
        assertEquals(
            com.aritraflix.app.domain.model.VideoScaleMode.ZOOM,
            VlcOptionsBuilder.resolveEffectiveScaleMode(
                com.aritraflix.app.domain.model.VideoScaleMode.ZOOM, 1920, 804, 1920, 1080
            )
        )
    }

    @Test
    fun `zoom scale factor scales proportionally above viewport fill`() {
        val factor = VlcOptionsBuilder.computeZoomScaleFactor(1920, 804, 1920, 1080, extraZoom = 1.18f)
        // Needs 1080 / 804 ~= 1.343 to fill vertically, times 1.18 ~= 1.585
        assertTrue(factor > 1.5f && factor < 1.7f)
        assertEquals(0f, VlcOptionsBuilder.computeZoomScaleFactor(0, 0, 1920, 1080), 0.001f)
    }

    @Test
    fun `viewport scale multiplier guarantees proportional fit fill and zoom`() {
        val fit = VlcOptionsBuilder.computeViewportScaleMultiplier(
            com.aritraflix.app.domain.model.VideoScaleMode.FIT, 1920, 804, 2400, 1080
        )
        val fill = VlcOptionsBuilder.computeViewportScaleMultiplier(
            com.aritraflix.app.domain.model.VideoScaleMode.FILL, 1920, 804, 1920, 1080
        )
        val zoom = VlcOptionsBuilder.computeViewportScaleMultiplier(
            com.aritraflix.app.domain.model.VideoScaleMode.ZOOM, 1920, 804, 1920, 1080
        )
        val fillUnknown = VlcOptionsBuilder.computeViewportScaleMultiplier(
            com.aritraflix.app.domain.model.VideoScaleMode.FILL, 0, 0, 1920, 1080
        )
        assertEquals(1.0f, fit, 0.001f)
        assertTrue(fill > 1.3f)
        assertTrue(zoom > fill)
        assertTrue(fillUnknown > 1.15f)
    }

    @Test
    fun `color matrix is identity at neutral settings and scales with brightness`() {
        val neutral = VlcOptionsBuilder.buildVideoColorMatrix(1f, 1f, 1f)
        assertEquals(20, neutral.size)
        assertEquals(1f, neutral[0], 0.001f)
        assertEquals(1f, neutral[6], 0.001f)
        assertEquals(1f, neutral[12], 0.001f)
        assertEquals(0f, neutral[4], 0.001f)

        val bright = VlcOptionsBuilder.buildVideoColorMatrix(1.25f, 1f, 1f)
        assertEquals(1.25f, bright[0], 0.001f)
    }

    @Test
    fun `libvlc options contain only verified 3x flags and omit invalid desktop or freetype args`() {
        val pureOpts = VlcOptionsBuilder.buildLibVlcOptions(SubtitleStyle(), bitPerfectMode = true, playbackSpeed = 1.0f)
        assertTrue(pureOpts.contains("--network-caching=1500"))
        assertTrue(pureOpts.contains("--file-caching=1000"))
        assertTrue(pureOpts.contains("--live-caching=1000"))
        assertTrue(pureOpts.contains("--drop-late-frames"))
        assertTrue(pureOpts.contains("--skip-frames"))
        assertTrue(pureOpts.contains("--no-stats"))
        assertTrue(pureOpts.contains("--aout=android_audiotrack"))
        assertTrue(pureOpts.contains("--no-a52-dynrng"))
        assertTrue(pureOpts.contains("--audio-replay-gain-mode=none"))

        // Pure 1.0x Bit-Perfect path disables --audio-time-stretch
        assertFalse(pureOpts.contains("--audio-time-stretch"))
        // Unsupported/invalid flags must NEVER appear
        assertFalse(pureOpts.any { it.startsWith("--freetype") })
        assertFalse(pureOpts.any { it.startsWith("--gl-tone-mapping") })
        assertFalse(pureOpts.any { it.startsWith("--vout=") })
        assertFalse(pureOpts.any { it == "--aout=audiotrack" || it == "--aout=audiotrack,opensles" })
        assertFalse(pureOpts.contains("--clock-jitter=0"))
        assertFalse(pureOpts.contains("--avcodec-fast"))
        assertFalse(pureOpts.contains("--avcodec-hw=any"))
        assertFalse(pureOpts.contains("--spdif"))

        // Speed != 1.0x re-enables time-stretch
        val speedOpts = VlcOptionsBuilder.buildLibVlcOptions(SubtitleStyle(), bitPerfectMode = true, playbackSpeed = 1.5f)
        assertTrue(speedOpts.contains("--audio-time-stretch"))

        // Per-media HW/SW decoder uses media.setHWDecoderEnabled exclusively (no CLI :codec= strings)
        assertTrue(VlcOptionsBuilder.buildMediaDecoderOptions(com.aritraflix.app.domain.model.DecoderMode.HARDWARE, true).isEmpty())
    }

    @Test
    fun `formats bitrates and horizontal drag seek deltas`() {
        assertEquals("—", VlcOptionsBuilder.formatBitrateMbps(0f))
        assertEquals("500 kbps", VlcOptionsBuilder.formatBitrateMbps(0.5f))
        assertEquals("12.50 Mbps", VlcOptionsBuilder.formatBitrateMbps(12.5f))
        assertEquals("320 kbps", VlcOptionsBuilder.formatBitrateBps(320_000))
        assertEquals("+45s", VlcOptionsBuilder.formatSeekDeltaMs(45_000L))
        assertEquals("-1m 20s", VlcOptionsBuilder.formatSeekDeltaMs(-80_000L))
    }
}
