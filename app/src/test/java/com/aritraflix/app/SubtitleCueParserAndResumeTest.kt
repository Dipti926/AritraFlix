package com.aritraflix.app

import com.aritraflix.app.domain.model.CaptionAnimationStyle
import com.aritraflix.app.domain.model.CaptionBackgroundStyle
import com.aritraflix.app.domain.model.CaptionEdgeStyle
import com.aritraflix.app.domain.model.MediaType
import com.aritraflix.app.domain.model.NightMode
import com.aritraflix.app.domain.model.PlaybackResumeState
import com.aritraflix.app.domain.model.StreamKind
import com.aritraflix.app.domain.model.StreamSource
import com.aritraflix.app.domain.model.SubtitleStyle
import com.aritraflix.app.engine.player.SubtitleCueParser
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SubtitleCueParserAndResumeTest {

    @Test
    fun parsesSrtAndStripsTags() {
        val srt = """
            1
            00:00:01,500 --> 00:00:04,000
            <i>"We'll always have Paris."</i>

            2
            00:00:05,250 --> 00:00:08,750
            {\an8}Second line here
            with two lines
        """.trimIndent()

        val cues = SubtitleCueParser.parse(srt)
        assertEquals(2, cues.size)
        assertEquals("\"We'll always have Paris.\"", cues[0].text)
        assertEquals("Second line here\nwith two lines", cues[1].text)

        assertEquals(cues[0], SubtitleCueParser.findActiveCue(cues, positionMs = 2_000L))
        assertNull(SubtitleCueParser.findActiveCue(cues, positionMs = 4_500L))
        assertEquals(cues[1], SubtitleCueParser.findActiveCue(cues, positionMs = 6_000L))
        // Respects subtitle delayMs (+1000ms delays appearance by 1s)
        assertNull(SubtitleCueParser.findActiveCue(cues, positionMs = 5_500L, delayMs = 1_000L))
        assertEquals(cues[1], SubtitleCueParser.findActiveCue(cues, positionMs = 6_500L, delayMs = 1_000L))
    }

    @Test
    fun parsesWebVttCues() {
        val vtt = """
            WEBVTT

            00:01.000 --> 00:03.500
            Hello &amp; welcome
        """.trimIndent()

        val cues = SubtitleCueParser.parse(vtt)
        assertEquals(1, cues.size)
        assertEquals("Hello & welcome", cues[0].text)
        assertEquals(1_000L, cues[0].startMs)
        assertEquals(3_500L, cues[0].endMs)
    }

    @Test
    fun playbackResumeStateRoundTripsFullSelections() {
        val json = Json { ignoreUnknownKeys = true }
        val state = PlaybackResumeState(
            mediaId = "tt1234567",
            mediaType = MediaType.MOVIE,
            title = "Harry Potter",
            stream = StreamSource(
                id = "s1",
                kind = StreamKind.HTTP,
                sourceAddonName = "Direct",
                title = "1080p",
                url = "https://example.com/movie.mp4",
                resolution = "1080p"
            ),
            selectedAudioTrackId = 2,
            selectedAudioTrackName = "Track 2 - [English]",
            selectedSubtitleTrackId = null,
            selectedExternalSubtitleUrl = "https://example.com/sub.srt",
            subtitleStyle = SubtitleStyle(
                fontSizeSp = 18,
                edgeStyle = CaptionEdgeStyle.DROP_SHADOW,
                backgroundStyle = CaptionBackgroundStyle.GLASS_PILL,
                backgroundOpacityPercent = 60,
                animationStyle = CaptionAnimationStyle.SLIDE_UP
            ),
            nightMode = NightMode.MEDIUM,
            audioAmplificationDb = 6,
            audioDelayMs = 200L
        )
        val decoded = json.decodeFromString<PlaybackResumeState>(json.encodeToString(state))
        assertEquals(state.stream?.url, decoded.stream?.url)
        assertEquals("Track 2 - [English]", decoded.selectedAudioTrackName)
        assertEquals("https://example.com/sub.srt", decoded.selectedExternalSubtitleUrl)
        assertEquals(CaptionBackgroundStyle.GLASS_PILL, decoded.subtitleStyle?.backgroundStyle)
        assertEquals(NightMode.MEDIUM, decoded.nightMode)
        assertEquals(6, decoded.audioAmplificationDb)
        assertEquals(200L, decoded.audioDelayMs)
    }
}
