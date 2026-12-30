package com.aritraflix.app

import com.aritraflix.app.data.sync.ForegroundSyncScheduler
import com.aritraflix.app.domain.model.SubtitleStyle
import com.aritraflix.app.engine.player.MpvOptionsBuilder
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

@OptIn(ExperimentalCoroutinesApi::class)
class ForegroundSyncAndBrightnessTest {

    @Test
    fun schedulerRunsImmediatelyWhenStaleAndRepeatsEvery15MinOnlyInForeground() = runTest {
        val intervalMs = 15.minutes.inWholeMilliseconds
        var clock = 100.minutes.inWholeMilliseconds
        var lastSync = 0L
        var cloudCalls = 0
        var traktCalls = 0
        var simklCalls = 0

        val scheduler = ForegroundSyncScheduler(
            scope = this,
            syncIntervalMs = intervalMs,
            clockMs = { clock },
            readLastSyncMs = { lastSync },
            writeLastSyncMs = { lastSync = it },
            cloudSync = { cloudCalls += 1 },
            traktSync = { traktCalls += 1 },
            simklSync = { simklCalls += 1 }
        )

        scheduler.onForeground()
        runCurrent()
        assertEquals(1, cloudCalls)
        assertEquals(1, traktCalls)
        assertEquals(1, simklCalls)

        // Advance 15 minutes in foreground -> triggers second sync
        clock += intervalMs
        advanceTimeBy(intervalMs)
        runCurrent()
        assertEquals(2, cloudCalls)

        // Background stops all periodic syncs immediately
        scheduler.onBackground()
        clock += 2.hours.inWholeMilliseconds
        advanceTimeBy(2.hours.inWholeMilliseconds)
        runCurrent()
        assertEquals(2, cloudCalls)
        assertEquals(2, traktCalls)
        assertEquals(2, simklCalls)
    }

    @Test
    fun schedulerWaitsRemainingIntervalWhenRecentlySynced() = runTest {
        val intervalMs = 15.minutes.inWholeMilliseconds
        var clock = 20.minutes.inWholeMilliseconds
        var lastSync = 10.minutes.inWholeMilliseconds // 10 min ago -> wait 5 min
        var syncCount = 0

        val scheduler = ForegroundSyncScheduler(
            scope = this,
            syncIntervalMs = intervalMs,
            clockMs = { clock },
            readLastSyncMs = { lastSync },
            writeLastSyncMs = { lastSync = it },
            cloudSync = { syncCount += 1 },
            traktSync = {},
            simklSync = {}
        )

        scheduler.onForeground()
        runCurrent()
        assertEquals(0, syncCount)

        clock += 5.minutes.inWholeMilliseconds
        advanceTimeBy(5.minutes.inWholeMilliseconds)
        runCurrent()
        assertEquals(1, syncCount)

        scheduler.onBackground()
    }

    @Test
    fun schedulerIsolatesFailuresAndDeduplicatesConcurrentSyncs() = runTest {
        val gate = CompletableDeferred<Unit>()
        var traktCalls = 0
        var simklCalls = 0
        var cloudCalls = 0

        val scheduler = ForegroundSyncScheduler(
            scope = this,
            clockMs = { 1000L },
            readLastSyncMs = { 0L },
            writeLastSyncMs = {},
            cloudSync = {
                cloudCalls += 1
                gate.await()
                throw RuntimeException("cloud offline")
            },
            traktSync = { traktCalls += 1 },
            simklSync = { simklCalls += 1 }
        )

        val first = launch { assertTrue(scheduler.syncCycleNow()) }
        runCurrent()
        // Concurrent invocation while first holds mutex must return false without overlapping
        assertFalse(scheduler.syncCycleNow())
        gate.complete(Unit)
        first.join()

        assertEquals(1, cloudCalls)
        assertEquals(1, traktCalls)
        assertEquals(1, simklCalls)
    }

    @Test
    fun brightnessHelpersNormalizeSystemRangeAndApplyGentleDelta() {
        assertEquals(0.05f, MpvOptionsBuilder.normalizeSystemBrightness(0), 0.001f)
        assertEquals(128f / 255f, MpvOptionsBuilder.normalizeSystemBrightness(128), 0.001f)
        assertEquals(512f / 1023f, MpvOptionsBuilder.normalizeSystemBrightness(512), 0.001f)
        assertEquals(2048f / 4095f, MpvOptionsBuilder.normalizeSystemBrightness(2048), 0.001f)

        // Never adds drag delta to -1f (BRIGHTNESS_OVERRIDE_NONE); starts from safe 0.5f fallback
        val fromNone = MpvOptionsBuilder.computeNextBrightness(-1f, dragDeltaY = -10f, screenHeightPx = 1000)
        assertTrue(fromNone in 0.50f..0.53f)

        // Small upward drag gently increases brightness (~2-3%) instead of spiking to 100%
        val gentleUp = MpvOptionsBuilder.computeNextBrightness(0.40f, dragDeltaY = -20f, screenHeightPx = 1080)
        assertTrue(gentleUp > 0.41f && gentleUp < 0.44f)

        // Clamped strictly to [0.01f, 1.0f]
        assertEquals(0.01f, MpvOptionsBuilder.computeNextBrightness(0.02f, dragDeltaY = 5000f, screenHeightPx = 1080), 0.0001f)
        assertEquals(1.0f, MpvOptionsBuilder.computeNextBrightness(0.95f, dragDeltaY = -5000f, screenHeightPx = 1080), 0.0001f)
    }

    @Test
    fun subtitleStyleBackwardCompatAndNewBlurFieldsRoundTrip() {
        val json = Json { ignoreUnknownKeys = true }
        val legacyJson = """{"fontSizeSp":18,"fontColorHex":"#FFD54F","verticalOffsetPx":40}"""
        val legacyDecoded = json.decodeFromString<SubtitleStyle>(legacyJson)
        assertEquals(18, legacyDecoded.fontSizeSp)
        assertEquals(false, legacyDecoded.showBackground)
        assertEquals(0f, legacyDecoded.backgroundBlurDp, 0.001f)
        assertEquals(0.45f, legacyDecoded.backgroundAlpha, 0.001f)

        val updated = legacyDecoded.copy(
            showBackground = true,
            backgroundBlurDp = 16.5f,
            backgroundAlpha = 0.62f
        )
        val roundTripped = json.decodeFromString<SubtitleStyle>(json.encodeToString(updated))
        assertTrue(roundTripped.showBackground)
        assertEquals(16.5f, roundTripped.backgroundBlurDp, 0.001f)
        assertEquals(0.62f, roundTripped.backgroundAlpha, 0.001f)
    }
}
