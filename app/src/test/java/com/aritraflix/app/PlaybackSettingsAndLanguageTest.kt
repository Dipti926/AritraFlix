package com.aritraflix.app

import com.aritraflix.app.domain.model.AudioDecoderMode
import com.aritraflix.app.domain.model.CaptionBackgroundStyle
import com.aritraflix.app.domain.model.CaptionEdgeStyle
import com.aritraflix.app.domain.model.CaptionHorizontalAlign
import com.aritraflix.app.domain.model.CaptionVerticalPosition
import com.aritraflix.app.domain.model.PlaybackLanguageOptions
import com.aritraflix.app.domain.model.StreamKind
import com.aritraflix.app.domain.model.StreamSource
import com.aritraflix.app.domain.model.SubtitlePreset
import com.aritraflix.app.domain.model.SubtitleStyle
import com.aritraflix.app.domain.usecase.StreamRanker
import com.aritraflix.app.engine.player.MpvOptionsBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackSettingsAndLanguageTest {

    @Test
    fun matchesLanguageHandlesAliasesAndSpecialCodes() {
        assertTrue(PlaybackLanguageOptions.matchesLanguage("Hindi [AC3 5.1]", "hi"))
        assertTrue(PlaybackLanguageOptions.matchesLanguage("hin", "hi"))
        assertTrue(PlaybackLanguageOptions.matchesLanguage("English (SDH)", "en"))
        assertTrue(PlaybackLanguageOptions.matchesLanguage("jpn", "ja"))
        assertFalse(PlaybackLanguageOptions.matchesLanguage("Hindi", "auto"))
        assertFalse(PlaybackLanguageOptions.matchesLanguage("English", "off"))
        assertFalse(PlaybackLanguageOptions.matchesLanguage("French", "hi"))
    }

    @Test
    fun subtitlePresetMatchesAndPreservesPlacement() {
        val base = SubtitleStyle(
            verticalPosition = CaptionVerticalPosition.LOWER_THIRD,
            horizontalAlign = CaptionHorizontalAlign.START,
            delayMs = 500L
        )
        val applied = SubtitlePreset.APPLE_GLASS.applyPreservingPlacement(base)
        assertEquals(SubtitlePreset.APPLE_GLASS, SubtitlePreset.matching(applied))
        assertEquals(CaptionVerticalPosition.LOWER_THIRD, applied.verticalPosition)
        assertEquals(CaptionHorizontalAlign.START, applied.horizontalAlign)
        assertEquals(500L, applied.delayMs)

        val custom = applied.copy(fontSizeSp = 28)
        assertNull(SubtitlePreset.matching(custom))
    }

    @Test
    fun mpvOptionsHonorBufferPassthroughAudioDecoderAndCaptions() {
        assertEquals(32 to 16, MpvOptionsBuilder.resolveCacheSizeMb(25, isLoopbackStream = false))
        assertEquals(64 to 32, MpvOptionsBuilder.resolveCacheSizeMb(50, isLoopbackStream = false))
        assertEquals(96 to 48, MpvOptionsBuilder.resolveCacheSizeMb(75, isLoopbackStream = false))
        assertEquals(128 to 64, MpvOptionsBuilder.resolveCacheSizeMb(100, isLoopbackStream = false))

        assertTrue(MpvOptionsBuilder.resolveCacheSizeMb(50, isLoopbackStream = true).first <= 24)

        val style = SubtitleStyle(
            edgeStyle = CaptionEdgeStyle.DROP_SHADOW,
            backgroundStyle = CaptionBackgroundStyle.GLASS_PILL,
            backgroundOpacityPercent = 60
        )
        val opts = MpvOptionsBuilder.buildInitialOptions(
            subtitleStyle = style,
            audioPassthrough = true,
            audioDecoderMode = AudioDecoderMode.SYSTEM,
            bitPerfectMode = true
        )
        assertEquals("gpu-next", opts["vo"])
        assertEquals("audiotrack", opts["ao"])
        assertEquals("ac3,eac3,dts,dts-hd,truehd", opts["audio-spdif"])
        assertEquals("0", opts["ad-lavc-ac3drc"])
        assertEquals("no", opts["replaygain"])
        assertEquals("no", opts["audio-pitch-correction"])
        assertEquals(0, SubtitleStyle().horizontalOffsetDp)
    }

    @Test
    fun streamRankerPrefersRequestedQualityAndRespectsP2pToggle() {
        val http720 = StreamSource(
            id = "h720",
            kind = StreamKind.HTTP,
            sourceAddonName = "Direct",
            title = "Movie 720p",
            url = "https://example.com/720.mp4",
            resolution = "720p"
        )
        val p2p1080 = StreamSource(
            id = "p1080",
            kind = StreamKind.TORRENT_INFOHASH,
            sourceAddonName = "Torrent",
            title = "Movie 1080p",
            infoHash = "0123456789abcdef0123456789abcdef01234567",
            resolution = "1080p",
            seeders = 120
        )
        val p2p4k = StreamSource(
            id = "p4k",
            kind = StreamKind.TORRENT_INFOHASH,
            sourceAddonName = "Torrent",
            title = "Movie 4K",
            infoHash = "fedcba9876543210fedcba9876543210fedcba98",
            resolution = "4K",
            seeders = 300
        )

        val all = listOf(http720, p2p1080, p2p4k)
        assertEquals("p4k", StreamRanker.pickBest(all, preferredQuality = "Auto", allowP2p = true)?.id)
        assertEquals("p1080", StreamRanker.pickBest(all, preferredQuality = "1080p", allowP2p = true)?.id)
        assertEquals("h720", StreamRanker.pickBest(all, preferredQuality = "1080p", allowP2p = false)?.id)
        assertEquals(listOf("h720"), StreamRanker.sortForManualPicker(all, allowP2p = false).map { it.id })
    }
}
