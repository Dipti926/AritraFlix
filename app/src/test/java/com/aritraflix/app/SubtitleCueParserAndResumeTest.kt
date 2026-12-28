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
import com.aritraflix.app.domain.model.SubtitleTrack
import com.aritraflix.app.engine.player.SubtitleCueParser
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream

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
    fun parsesShortFractionalTimestampsAndWhitespaceSeparators() {
        val srt = "1\n00:00:01.5 --> 00:00:03.25\nFirst line\n   \n2\n0:00:04,2 --> 0:00:06,75\nSecond line"
        val cues = SubtitleCueParser.parse(srt)
        assertEquals(2, cues.size)
        assertEquals(1_500L, cues[0].startMs)
        assertEquals(3_250L, cues[0].endMs)
        assertEquals("First line", cues[0].text)
        assertEquals(4_200L, cues[1].startMs)
        assertEquals(6_750L, cues[1].endMs)
        assertEquals("Second line", cues[1].text)
    }

    @Test
    fun parsesAssEventsDialogueFallback() {
        val ass = """
            [Script Info]
            Title: Test

            [Events]
            Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text
            Dialogue: 0,0:00:02.10,0:00:05.50,Default,,0,0,0,,{\an8}Line one\NLine two, friend
        """.trimIndent()

        val cues = SubtitleCueParser.parse(ass)
        assertEquals(1, cues.size)
        assertEquals(2_100L, cues[0].startMs)
        assertEquals(5_500L, cues[0].endMs)
        assertEquals("Line one\nLine two, friend", cues[0].text)
    }

    @Test
    fun decodesGzippedAndUtf8BomSubtitleBytes() {
        val text = "1\n00:00:01,000 --> 00:00:02,000\nGzip cue"
        val baos = ByteArrayOutputStream()
        GZIPOutputStream(baos).use { it.write(text.toByteArray(Charsets.UTF_8)) }
        assertEquals(text, SubtitleCueParser.decodeSubtitleBytes(baos.toByteArray()))

        val bomBytes = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + text.toByteArray(Charsets.UTF_8)
        assertEquals(text, SubtitleCueParser.decodeSubtitleBytes(bomBytes))
    }

    @Test
    fun picksBestExternalSubtitleByLanguageAndFormat() {
        val tracks = listOf(
            SubtitleTrack(id = "1", url = "https://example.com/en.ass", language = "eng", label = "English ASS"),
            SubtitleTrack(id = "2", url = "https://example.com/en.srt", language = "eng", label = "English SRT"),
            SubtitleTrack(id = "3", url = "https://example.com/hi.srt", language = "hin", label = "Hindi")
        )
        assertEquals("2", SubtitleCueParser.pickBestExternalSubtitle(tracks, "en")?.id)
        assertEquals("3", SubtitleCueParser.pickBestExternalSubtitle(tracks, "hi")?.id)
        assertEquals("2", SubtitleCueParser.pickBestExternalSubtitle(tracks, "auto")?.id)
        assertNull(SubtitleCueParser.pickBestExternalSubtitle(tracks, "off"))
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
