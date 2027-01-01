package com.aritraflix.app

import com.aritraflix.app.domain.model.AudioDecoderMode
import com.aritraflix.app.domain.model.DecoderMode
import com.aritraflix.app.domain.model.HdrHandlingMode
import com.aritraflix.app.domain.model.NightMode
import com.aritraflix.app.domain.model.SubtitleFont
import com.aritraflix.app.domain.model.SubtitleStyle
import com.aritraflix.app.domain.model.VideoScaleMode
import com.aritraflix.app.engine.player.MpvOptionsBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class MpvAudioAndOptionsTest {

    @Test
    fun loopbackDetectionHandlesLocalhostAndIpv6() {
        assertTrue(MpvOptionsBuilder.isLoopbackUrl("http://127.0.0.1:8080/stream.mkv"))
        assertTrue(MpvOptionsBuilder.isLoopbackUrl("HTTP://LOCALHOST:9000/video"))
        assertTrue(MpvOptionsBuilder.isLoopbackUrl("http://[::1]:1234/file"))
        assertFalse(MpvOptionsBuilder.isLoopbackUrl("https://cdn.example.com/movie.mp4"))
        assertFalse(MpvOptionsBuilder.isLoopbackUrl(null))
    }

    @Test
    fun cacheSizesScaleForLoopbackVsRemote() {
        assertEquals(12 to 6, MpvOptionsBuilder.resolveCacheSizeMb(25, isLoopbackStream = true))
        assertEquals(16 to 8, MpvOptionsBuilder.resolveCacheSizeMb(50, isLoopbackStream = true))
        assertEquals(32 to 16, MpvOptionsBuilder.resolveCacheSizeMb(100, isLoopbackStream = true))

        assertEquals(64 to 16, MpvOptionsBuilder.resolveCacheSizeMb(25, isLoopbackStream = false))
        assertEquals(128 to 32, MpvOptionsBuilder.resolveCacheSizeMb(50, isLoopbackStream = false))
        assertEquals(160 to 32, MpvOptionsBuilder.resolveCacheSizeMb(100, isLoopbackStream = false))
    }

    @Test
    fun initialOptionsIncludeExpectedMpvDefaultsAndLanguages() {
        val style = SubtitleStyle(
            fontFamily = SubtitleFont.SERIF,
            fontSizeSp = 20,
            fontColorHex = "#FFD54F",
            isBold = true,
            outlineThickness = 3,
            verticalOffsetPx = 64,
            showBackground = true,
            backgroundAlpha = 0.5f
        )
        val opts = MpvOptionsBuilder.buildInitialOptions(
            subtitleStyle = style,
            isLoopbackStream = false,
            bufferSizeMb = 50,
            decoderMode = DecoderMode.AUTO,
            audioPassthrough = true,
            audioDecoderMode = AudioDecoderMode.AUTO,
            preferredAudioLanguage = "hi",
            preferredSubtitleLanguage = "en",
            hdrMode = HdrHandlingMode.AUTO,
            displaySupportsHdr = true,
            manufacturer = "OnePlus",
            model = "CPH2581",
            displayRefreshRate = 120f
        )

        assertEquals("gpu", opts["vo"])
        assertEquals("yes", opts["gpu-dumb-mode"])
        assertEquals("bilinear", opts["scale"])
        assertEquals("no", opts["deband"])
        assertEquals("no", opts["interpolation"])
        assertEquals("no", opts["opengl-pbo"])
        assertEquals("yes", opts["gpu-shader-cache"])
        assertEquals("0.05", opts["video-timing-offset"])
        assertEquals("0.5", opts["audio-buffer"])
        assertEquals("6", opts["hwdec-extra-frames"])
        assertEquals("yes", opts["vd-lavc-dr"])
        assertEquals("yes", opts["vd-lavc-fast"])
        assertEquals("4", opts["vd-lavc-threads"])
        assertEquals("2", opts["ad-lavc-threads"])
        assertEquals("yes", opts["ad-lavc-downmix"])
        assertEquals("no", opts["sub-ass-force-margins"])
        assertEquals("no", opts["sub-ass-vsfilter-aspect-compat"])
        assertEquals("60", opts["cache-secs"])
        assertEquals("no", opts["cache-on-disk"])
        assertEquals("yes", opts["cache-pause"])
        assertEquals("15", opts["network-timeout"])
        assertTrue(opts["stream-lavf-o"]?.contains("reconnect=1") == true)
        // Unquoted, the comma makes mpv reject the whole option.
        assertTrue(opts["stream-lavf-o"]?.contains("reconnect_on_http_error=[429,5xx],") == true)
        assertEquals("yes", opts["demuxer-thread"])
        assertNull(opts["profile"])
        assertEquals("no", opts["tls-verify"])
        assertEquals("audiotrack,opensles", opts["ao"])
        assertEquals("mediacodec,mediacodec-copy", opts["hwdec"])
        assertEquals("yes", opts["idle"])
        assertEquals("yes", opts["force-window"])
        assertEquals("no", opts["keep-open"])
        assertEquals("audio", opts["video-sync"])
        assertNull(opts["display-fps-override"])
        assertEquals("default", opts["hr-seek"])
        assertEquals("yes", opts["hr-seek-framedrop"])
        assertNull(opts["demuxer-lavf-o"])
        assertEquals("yes", opts["initial-audio-sync"])
        assertEquals("2", opts["cache-pause-wait"])
        assertEquals("inf", opts["target-contrast"])
        assertEquals("ac3,eac3,dts,dts-hd,truehd", opts["audio-spdif"])
        assertEquals("0", opts["ad-lavc-ac3drc"])
        assertEquals("no", opts["replaygain"])
        assertEquals("no", opts["audio-pitch-correction"])
        assertEquals("warn", opts["msg-level"]?.substringAfter("all="))
        assertEquals("0", opts["osd-level"])
        assertEquals("no", opts["osc"])
        assertEquals("no", opts["load-scripts"])
        assertEquals("no", opts["sub-auto"])
        assertEquals("no", opts["audio-file-auto"])
        assertEquals("60", opts["demuxer-readahead-secs"])
        assertEquals("no", opts["audio-normalize-downmix"])
        assertEquals("8", opts["audio-resample-filter-size"])
        assertEquals("hi", opts["alang"])
        assertEquals("en", opts["slang"])
        assertNull(opts["target-colorspace-hint"])
        assertEquals("bt.2446a", opts["tone-mapping"])
        assertEquals("no", opts["hdr-compute-peak"])
        assertEquals("serif", opts["sub-font"])
        assertEquals("#FFFFD54F", opts["sub-color"])
        assertEquals("yes", opts["sub-bold"])
        assertEquals("3", opts["sub-border-size"])
        assertEquals("64", opts["sub-margin-y"])
        assertEquals("#80000000", opts["sub-back-color"])

        val safeOpts = MpvOptionsBuilder.buildInitialOptions(
            subtitleStyle = style,
            isLoopbackStream = false,
            bufferSizeMb = 50,
            decoderMode = DecoderMode.HARDWARE,
            audioPassthrough = false,
            audioDecoderMode = AudioDecoderMode.AUTO,
            preferredAudioLanguage = "auto",
            preferredSubtitleLanguage = "en",
            hdrMode = HdrHandlingMode.AUTO,
            displaySupportsHdr = true,
            manufacturer = "OnePlus",
            model = "CPH2581",
            displayRefreshRate = 120f,
            experimentalGpuNext = true
        )
        assertEquals("gpu-next", safeOpts["vo"])
        assertEquals("no", safeOpts["gpu-dumb-mode"])
        assertEquals("mediacodec-copy", safeOpts["hwdec"])
        assertEquals("", safeOpts["audio-spdif"])

        val directOpts = MpvOptionsBuilder.buildInitialOptions(
            subtitleStyle = style,
            videoOutputOverride = "mediacodec_embed",
            gpuDumbMode = true
        )
        assertEquals("mediacodec_embed", directOpts["vo"])
        assertEquals("mediacodec", directOpts["hwdec"])
        assertEquals("no", directOpts["gpu-dumb-mode"])
    }

    @Test
    fun smartVideoOutputPicksDirectHwOnlyWhenClean() {
        assertEquals(
            "mediacodec_embed",
            MpvOptionsBuilder.resolveSmartVideoOutput(
                decoderMode = DecoderMode.AUTO,
                experimentalGpuNext = false,
                effectActive = false,
                pictureIsNeutralSliders = true,
                needsEmbeddedSubtitles = false,
                videoScaleMode = VideoScaleMode.AUTO,
                embedFailed = false,
                fellBackToSoftware = false,
                manufacturer = "OnePlus",
                model = "CPH2581"
            )
        )
        assertEquals(
            "gpu-next",
            MpvOptionsBuilder.resolveSmartVideoOutput(
                decoderMode = DecoderMode.AUTO,
                experimentalGpuNext = true,
                effectActive = false,
                pictureIsNeutralSliders = true,
                needsEmbeddedSubtitles = false,
                videoScaleMode = VideoScaleMode.AUTO,
                embedFailed = false,
                fellBackToSoftware = false
            )
        )
        // Must drop to vo=gpu when any feature requires OpenGL ES or embed is unsupported/failed.
        val casesRequiringGpu = listOf(
            MpvOptionsBuilder.resolveSmartVideoOutput(DecoderMode.HARDWARE, false, false, true, false, VideoScaleMode.AUTO, false, false),
            MpvOptionsBuilder.resolveSmartVideoOutput(DecoderMode.SOFTWARE, false, false, true, false, VideoScaleMode.AUTO, false, false),
            MpvOptionsBuilder.resolveSmartVideoOutput(DecoderMode.AUTO, false, true, true, false, VideoScaleMode.AUTO, false, false),
            MpvOptionsBuilder.resolveSmartVideoOutput(DecoderMode.AUTO, false, false, false, false, VideoScaleMode.AUTO, false, false),
            MpvOptionsBuilder.resolveSmartVideoOutput(DecoderMode.AUTO, false, false, true, true, VideoScaleMode.AUTO, false, false),
            MpvOptionsBuilder.resolveSmartVideoOutput(DecoderMode.AUTO, false, false, true, false, VideoScaleMode.ZOOM, false, false),
            MpvOptionsBuilder.resolveSmartVideoOutput(DecoderMode.AUTO, false, false, true, false, VideoScaleMode.RATIO_16_9, false, false),
            MpvOptionsBuilder.resolveSmartVideoOutput(DecoderMode.AUTO, false, false, true, false, VideoScaleMode.AUTO, true, false),
            MpvOptionsBuilder.resolveSmartVideoOutput(DecoderMode.AUTO, false, false, true, false, VideoScaleMode.AUTO, false, true),
            MpvOptionsBuilder.resolveSmartVideoOutput(DecoderMode.AUTO, false, false, true, false, VideoScaleMode.AUTO, false, false, "Google", "Pixel 11 Pro")
        )
        assertTrue(casesRequiringGpu.all { it == "gpu" })
    }

    @Test
    fun deviceWorkaroundsForceAudiotrackOnSamsungAndCopyOnPixel11() {
        assertEquals("audiotrack", MpvOptionsBuilder.resolveAudioOutput(AudioDecoderMode.AUTO, manufacturer = "samsung"))
        assertEquals("audiotrack", MpvOptionsBuilder.resolveAudioOutput(AudioDecoderMode.FFMPEG, manufacturer = "Samsung"))
        assertEquals("audiotrack", MpvOptionsBuilder.resolveAudioOutput(AudioDecoderMode.SYSTEM, manufacturer = "Google"))
        assertEquals("audiotrack,opensles", MpvOptionsBuilder.resolveAudioOutput(AudioDecoderMode.AUTO, manufacturer = "Google"))
        assertEquals("audiotrack,opensles", MpvOptionsBuilder.resolveAudioOutput(AudioDecoderMode.FFMPEG, manufacturer = "Google"))
        assertEquals("audiotrack,opensles", MpvOptionsBuilder.sanitizeAudioOutput("aaudio"))
        assertEquals("audiotrack,opensles", MpvOptionsBuilder.sanitizeAudioOutput("aaudio,audiotrack"))
        assertEquals("audiotrack", MpvOptionsBuilder.sanitizeAudioOutput("audiotrack"))

        assertEquals("mediacodec,mediacodec-copy", MpvOptionsBuilder.resolveHwdec(DecoderMode.AUTO, manufacturer = "OnePlus", model = "CPH2581"))
        assertEquals("mediacodec-copy", MpvOptionsBuilder.resolveHwdec(DecoderMode.AUTO, manufacturer = "Google", model = "Pixel 11 Pro"))
        assertEquals("mediacodec-copy", MpvOptionsBuilder.resolveHwdec(DecoderMode.HARDWARE, manufacturer = "Google", model = "Pixel 11 Pro"))
        assertEquals("no", MpvOptionsBuilder.resolveHwdec(DecoderMode.SOFTWARE, manufacturer = "Google", model = "Pixel 11 Pro"))
        assertEquals("mediacodec-copy", MpvOptionsBuilder.resolveHwdec(DecoderMode.HARDWARE, manufacturer = "Xiaomi", model = "15"))

        assertEquals("yes", MpvOptionsBuilder.resolveGpuDumbMode("gpu", effectActive = false, isHdrContent = false, pictureIsNeutral = true))
        assertEquals("no", MpvOptionsBuilder.resolveGpuDumbMode("gpu", effectActive = true, isHdrContent = false, pictureIsNeutral = true))
        assertEquals("no", MpvOptionsBuilder.resolveGpuDumbMode("gpu", effectActive = false, isHdrContent = true, pictureIsNeutral = true))
        assertEquals("no", MpvOptionsBuilder.resolveGpuDumbMode("gpu", effectActive = false, isHdrContent = false, pictureIsNeutral = false))
        assertEquals("no", MpvOptionsBuilder.resolveGpuDumbMode("mediacodec_embed", effectActive = false, isHdrContent = false, pictureIsNeutral = true))
    }

    @Test
    fun hdrOptionsAndDetectionWorkCorrectly() {
        val auto = MpvOptionsBuilder.resolveHdrOptions(HdrHandlingMode.AUTO, displaySupportsHdr = true)
        assertNull(auto["target-colorspace-hint"])
        assertEquals("bt.2446a", auto["tone-mapping"])
        assertEquals("no", auto["hdr-compute-peak"])
        assertEquals("perceptual", auto["gamut-mapping-mode"])

        val filmic = MpvOptionsBuilder.resolveHdrOptions(HdrHandlingMode.FILMIC_TONE_MAP, displaySupportsHdr = true)
        assertNull(filmic["target-colorspace-hint"])
        assertEquals("hable", filmic["tone-mapping"])
        assertEquals("no", filmic["hdr-compute-peak"])
        assertEquals("perceptual", filmic["gamut-mapping-mode"])

        val passthrough = MpvOptionsBuilder.resolveHdrOptions(HdrHandlingMode.NATIVE_HDR_PASSTHROUGH, displaySupportsHdr = false)
        assertNull(passthrough["target-colorspace-hint"])
        assertEquals("clip", passthrough["tone-mapping"])
        assertEquals("no", passthrough["hdr-compute-peak"])
        assertEquals("clip", passthrough["gamut-mapping-mode"])

        assertTrue(MpvOptionsBuilder.isHdrMpvTransfer(primaries = "bt.2020", gamma = "bt.1886", sigPeak = 1.0))
        assertTrue(MpvOptionsBuilder.isHdrMpvTransfer(primaries = "bt.709", gamma = "pq", sigPeak = 1.0))
        assertTrue(MpvOptionsBuilder.isHdrMpvTransfer(primaries = "bt.709", gamma = "hlg", sigPeak = 1.0))
        assertTrue(MpvOptionsBuilder.isHdrMpvTransfer(primaries = "bt.709", gamma = "bt.1886", sigPeak = 4.0))
        assertFalse(MpvOptionsBuilder.isHdrMpvTransfer(primaries = "bt.709", gamma = "bt.1886", sigPeak = 1.0))

        assertTrue(MpvOptionsBuilder.isHdrStreamMetadata("hevc", "Dune.2160p.HDR10.DV", null))
        assertFalse(MpvOptionsBuilder.isHdrStreamMetadata("hevc", "Anime.1080p.x265.10bit.Main 10", null))
        assertFalse(MpvOptionsBuilder.isHdrStreamMetadata("h264", "High@L4.1 1080p", null))
    }

    @Test
    fun subtitleColorNormalizationHandlesValidAndInvalidInputs() {
        assertEquals("#FFFFFFFF", MpvOptionsBuilder.normalizeMpvColorHex("#ffffff"))
        assertEquals("#80FFAA00", MpvOptionsBuilder.normalizeMpvColorHex("#80ffaa00"))
        assertEquals("#FFFFFFFF", MpvOptionsBuilder.normalizeMpvColorHex("invalid"))
        val hiddenBg = MpvOptionsBuilder.resolveSubtitleStyleProperties(SubtitleStyle(showBackground = false))
        assertEquals("#00000000", hiddenBg["sub-back-color"])
    }

    @Test
    fun scaleModesAndToastLabelsMatchExpectedBehavior() {
        val (autoFillMode, autoFillProps) = MpvOptionsBuilder.resolveScaleProperties(
            requested = VideoScaleMode.AUTO,
            videoWidth = 1920,
            videoHeight = 1080,
            surfaceWidth = 2400,
            surfaceHeight = 1080
        )
        assertEquals(VideoScaleMode.FIT, autoFillMode)
        assertEquals("0.0", autoFillProps["panscan"])
        assertEquals("Auto (Fit to Screen)", MpvOptionsBuilder.formatAspectToastLabel(VideoScaleMode.AUTO, autoFillMode))

        val (closeRatioMode, closeRatioProps) = MpvOptionsBuilder.resolveScaleProperties(
            requested = VideoScaleMode.AUTO,
            videoWidth = 2000,
            videoHeight = 1000,
            surfaceWidth = 2200,
            surfaceHeight = 1080
        )
        assertEquals(VideoScaleMode.FILL, closeRatioMode)
        assertEquals("1.0", closeRatioProps["panscan"])
        assertEquals("Auto (Fill Screen)", MpvOptionsBuilder.formatAspectToastLabel(VideoScaleMode.AUTO, closeRatioMode))

        val (_, zoomProps) = MpvOptionsBuilder.resolveScaleProperties(VideoScaleMode.ZOOM, 1920, 1080, 2400, 1080)
        assertEquals("0.26", zoomProps["video-zoom"])

        val (_, sixteenNineProps) = MpvOptionsBuilder.resolveScaleProperties(VideoScaleMode.RATIO_16_9, 1920, 800, 2400, 1080)
        assertEquals("16:9", sixteenNineProps["video-aspect-override"])

        assertEquals("Fit to Screen", MpvOptionsBuilder.formatAspectToastLabel(VideoScaleMode.FIT, VideoScaleMode.FIT))
        assertEquals("Fill Screen", MpvOptionsBuilder.formatAspectToastLabel(VideoScaleMode.FILL, VideoScaleMode.FILL))
        assertEquals("Original", MpvOptionsBuilder.formatAspectToastLabel(VideoScaleMode.ORIGINAL, VideoScaleMode.ORIGINAL))
    }

    @Test
    fun httpHeaderFormattingSplitsSpecialFieldsAndStripsCrlf() {
        val (ua, ref, fields) = MpvOptionsBuilder.formatHttpHeaderFields(
            mapOf(
                "User-Agent" to "AritraFlix/2.0\r\nInjected: bad",
                "Referer" to "https://example.com/\nwatch",
                "X-Token" to "abc\r\n123",
                "Origin" to "https://example.com",
                "Empty" to "   "
            )
        )
        assertEquals("AritraFlix/2.0Injected: bad", ua)
        assertEquals("https://example.com/watch", ref)
        assertEquals("X-Token: abc123,Origin: https://example.com", fields)

        val (ua2, ref2, fields2) = MpvOptionsBuilder.formatHttpHeaderFields(emptyMap())
        assertNull(ua2)
        assertNull(ref2)
        assertNull(fields2)

        // Commas inside one header value must not split it into two headers.
        val (_, _, fields3) = MpvOptionsBuilder.formatHttpHeaderFields(mapOf("Accept-Language" to "en-US,en;q=0.9"))
        assertEquals("Accept-Language: en-US\\,en;q=0.9", fields3)
    }

    @Test
    fun pictureSlidersMapToMpvBounds() {
        assertEquals(Triple(0, 0, 0), MpvOptionsBuilder.mapPictureSlidersToMpv(1.0f, 1.0f, 1.0f))
        assertEquals(Triple(-50, 80, -100), MpvOptionsBuilder.mapPictureSlidersToMpv(0.1f, 3.0f, -0.5f))
        assertEquals(Triple(50, -50, 100), MpvOptionsBuilder.mapPictureSlidersToMpv(2.0f, 0.2f, 2.5f))
    }

    @Test
    fun audioEqNightModeAndVolumeMath() {
        assertEquals(0f, MpvOptionsBuilder.nightModeProfile(NightMode.OFF).preAmpBoostDb, 0.001f)
        assertEquals(10, MpvOptionsBuilder.nightModeProfile(NightMode.STRONG).bandGainsDb.size)
        assertEquals(11f, MpvOptionsBuilder.computeCombinedPreAmpDb(NightMode.STRONG, 6), 0.001f)
        assertEquals(17f, MpvOptionsBuilder.computeCombinedPreAmpDb(NightMode.STRONG, 40), 0.001f)
        assertEquals(50, MpvOptionsBuilder.computeVolumePercentForDb(-6))
        assertEquals(100, MpvOptionsBuilder.computeVolumePercentForDb(6))
        assertEquals(200, MpvOptionsBuilder.computeMpvVolumeForAmpDb(6))
        assertEquals(100, MpvOptionsBuilder.computeMpvVolumeForAmpDb(0))
        assertEquals(50, MpvOptionsBuilder.computeMpvVolumeForAmpDb(-6))
        val combined = MpvOptionsBuilder.computeCombinedBandGainsDb(
            NightMode.LIGHT,
            com.aritraflix.app.domain.model.IemStereoMode.RICH_CINEMA_IEM
        )
        assertEquals(10, combined.size)
        assertEquals(0.0f, combined[0], 0.001f)
        assertEquals(5.0f, combined[5], 0.001f)
    }

    @Test
    fun trackListJsonParsesAudioSubVideoAndDisableOption() {
        val json = """
            [
              {"id":1,"type":"video","selected":true,"codec":"hevc","demux-w":3840,"demux-h":2160,"demux-fps":23.976},
              {"id":1,"type":"audio","selected":true,"title":"Hindi 5.1","lang":"hin","codec":"eac3","demux-channel-count":6,"demux-samplerate":48000},
              {"id":2,"type":"audio","selected":false,"lang":"eng","codec":"aac"},
              {"id":3,"type":"sub","selected":true,"title":"English","lang":"eng","external":true}
            ]
        """.trimIndent()
        val (audio, subs, snap) = MpvOptionsBuilder.parseTrackListJson(json)
        assertEquals(2, audio.size)
        assertEquals("Hindi 5.1 · EAC3", audio[0].name)
        assertTrue(audio[0].isSelected)
        assertEquals("ENG · AAC", audio[1].name)

        assertEquals(2, subs.size)
        assertEquals(-1, subs[0].id)
        assertEquals("Disable", subs[0].name)
        assertFalse(subs[0].isSelected)
        assertEquals("English (ext)", subs[1].name)
        assertTrue(subs[1].isSelected)

        assertEquals(3840, snap.width)
        assertEquals(2160, snap.height)
        assertEquals("HEVC", snap.codec)
        assertEquals("EAC3", snap.audioCodec)
        assertEquals(6, snap.audioChannels)
        assertEquals(48000, snap.audioSampleRate)

        val (_, emptySubs, _) = MpvOptionsBuilder.parseTrackListJson("")
        assertEquals(1, emptySubs.size)
        assertTrue(emptySubs[0].isSelected)
    }

    @Test
    fun formattersReturnReadableUnits() {
        assertEquals("—", MpvOptionsBuilder.formatBitrateMbps(0f))
        assertEquals("500 kbps", MpvOptionsBuilder.formatBitrateMbps(0.5f))
        assertEquals("12.34 Mbps", MpvOptionsBuilder.formatBitrateMbps(12.34f))
        assertEquals("—", MpvOptionsBuilder.formatBitrateBps(0))
        assertEquals("320 kbps", MpvOptionsBuilder.formatBitrateBps(320_000))
        assertEquals("4.50 Mbps", MpvOptionsBuilder.formatBitrateBps(4_500_000))
        assertEquals("+10s", MpvOptionsBuilder.formatSeekDeltaMs(10_000L))
        assertEquals("-1m 05s", MpvOptionsBuilder.formatSeekDeltaMs(-65_000L))
        assertEquals("+0.250s", MpvOptionsBuilder.formatAudioDelaySeconds(250L))
        assertEquals("-0.100s", MpvOptionsBuilder.formatAudioDelaySeconds(-100L))
        assertEquals("+6 dB", MpvOptionsBuilder.formatAmplificationDb(6))
        assertEquals("-3 dB", MpvOptionsBuilder.formatAmplificationDb(-3))
        assertEquals("+6 dB · 200%", MpvOptionsBuilder.formatAmplificationWithPercent(6, bitPerfectMode = true, allowVolumeBoost = true))
        assertEquals("0 dB · 100%", MpvOptionsBuilder.formatAmplificationWithPercent(6, bitPerfectMode = true, allowVolumeBoost = false))
    }

    @Test
    fun nativeAudioFilterChainAndGainPercentWorkCorrectly() {
        assertEquals(
            "",
            MpvOptionsBuilder.buildAudioFilterChain(
                NightMode.OFF,
                com.aritraflix.app.domain.model.IemStereoMode.PURE_STEREO,
                effectiveAmpDb = 0
            )
        )
        val iemChain = MpvOptionsBuilder.buildAudioFilterChain(
            NightMode.OFF,
            com.aritraflix.app.domain.model.IemStereoMode.RICH_CINEMA_IEM,
            effectiveAmpDb = 0
        )
        assertTrue(iemChain.startsWith("lavfi=["))
        assertTrue(iemChain.contains("equalizer=f=55"))
        assertTrue(iemChain.contains("equalizer=f=2800"))
        assertTrue(iemChain.contains("alimiter="))

        val spatialChain = MpvOptionsBuilder.buildAudioFilterChain(
            NightMode.OFF,
            com.aritraflix.app.domain.model.IemStereoMode.BINAURAL_SPATIAL,
            effectiveAmpDb = 0
        )
        assertTrue(spatialChain.contains("extrastereo="))

        val nightChain = MpvOptionsBuilder.buildAudioFilterChain(
            NightMode.STRONG,
            com.aritraflix.app.domain.model.IemStereoMode.PURE_STEREO,
            effectiveAmpDb = 0
        )
        assertTrue(nightChain.contains("highpass="))
        assertTrue(nightChain.contains("acompressor="))
        assertTrue(nightChain.contains("alimiter="))

        val boostOnly = MpvOptionsBuilder.buildAudioFilterChain(
            NightMode.OFF,
            com.aritraflix.app.domain.model.IemStereoMode.PURE_STEREO,
            effectiveAmpDb = 6
        )
        assertEquals("lavfi=[alimiter=limit=0.95:attack=5:release=50]", boostOnly)
    }

    @Test
    fun proguardKeepsLibmpvAndDropsLegacyEngine() {
        val candidates = listOf(
            File("proguard-rules.pro"),
            File("app/proguard-rules.pro")
        )
        val file = candidates.firstOrNull { it.exists() }
        assertTrue("proguard-rules.pro not found", file != null)
        val text = file!!.readText()
        assertTrue(text.contains("-keep class dev.jdtech.mpv.** { *; }"))
        assertTrue(text.contains("-keep class is.xyz.mpv.** { *; }"))
        assertFalse(text.contains("org." + "videolan." + "lib" + "vlc"))
    }
}
