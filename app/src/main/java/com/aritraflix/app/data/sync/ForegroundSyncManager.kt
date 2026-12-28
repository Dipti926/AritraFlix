package com.aritraflix.app.data.sync

import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import com.aritraflix.app.data.local.SecureCredentialStore
import com.aritraflix.app.data.repository.CloudSyncRepository
import com.aritraflix.app.domain.model.TrackingProvider
import com.aritraflix.app.domain.model.WatchProgressSource
import com.aritraflix.app.domain.repository.LibraryRepository
import com.aritraflix.app.domain.repository.TrackingRepository
import com.aritraflix.app.domain.repository.WatchHistoryRepository
import com.aritraflix.app.engine.torrent.TorrentEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.sync.Mutex
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.minutes

/**
 * Pure Kotlin, unit-testable foreground-only periodic sync scheduler.
 *
 * - On [onForeground]: runs immediately if >= [syncIntervalMs] has elapsed since the last sync,
 *   otherwise waits the remaining time, then repeats every [syncIntervalMs] strictly while active.
 * - On [onBackground]: immediately cancels the coroutine loop so zero network calls, timers, or
 *   wakeups occur when the app is not open in the foreground.
 * - Uses a [Mutex] to deduplicate overlapping sync requests and isolates each provider with
 *   independent `try/catch` blocks inside [supervisorScope] (always rethrowing [CancellationException]).
 */
class ForegroundSyncScheduler(
    private val scope: CoroutineScope,
    private val syncIntervalMs: Long = DEFAULT_SYNC_INTERVAL_MS,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val readLastSyncMs: () -> Long,
    private val writeLastSyncMs: (Long) -> Unit,
    private val cloudSync: suspend () -> Unit,
    private val traktSync: suspend () -> Unit,
    private val simklSync: suspend () -> Unit
) {
    private val syncMutex = Mutex()
    private var syncLoopJob: Job? = null

    fun onForeground() {
        syncLoopJob?.cancel()
        syncLoopJob = scope.launch {
            val lastSync = readLastSyncMs()
            val elapsed = (clockMs() - lastSync).coerceAtLeast(0L)
            if (lastSync <= 0L || elapsed >= syncIntervalMs) {
                syncCycleNow()
            } else {
                delay(syncIntervalMs - elapsed)
                syncCycleNow()
            }
            while (isActive) {
                delay(syncIntervalMs)
                syncCycleNow()
            }
        }
    }

    fun onBackground() {
        syncLoopJob?.cancel()
        syncLoopJob = null
    }

    suspend fun syncCycleNow(): Boolean {
        if (!syncMutex.tryLock()) return false
        var completed = false
        try {
            supervisorScope {
                runIsolated(cloudSync)
                runIsolated(traktSync)
                runIsolated(simklSync)
            }
            completed = true
        } finally {
            if (completed) {
                writeLastSyncMs(clockMs())
            }
            syncMutex.unlock()
        }
        return true
    }

    private suspend fun runIsolated(block: suspend () -> Unit) {
        try {
            block()
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            // Isolate failures so one missing token or network error never blocks other services.
        }
    }

    companion object {
        val DEFAULT_SYNC_INTERVAL_MS: Long = 15.minutes.inWholeMilliseconds
    }
}

/**
 * Lifecycle-aware foreground-only sync coordinator attached to `ProcessLifecycleOwner`.
 * Zero WorkManager periodic jobs or background wakeups.
 */
@Singleton
class ForegroundSyncManager @Inject constructor(
    private val cloudSyncRepository: CloudSyncRepository,
    private val trackingRepository: TrackingRepository,
    private val libraryRepository: LibraryRepository,
    private val watchHistoryRepository: WatchHistoryRepository,
    private val credentials: SecureCredentialStore,
    private val torrentEngine: TorrentEngine
) : DefaultLifecycleObserver {

    private val syncScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val scheduler = ForegroundSyncScheduler(
        scope = syncScope,
        clockMs = { System.currentTimeMillis() },
        readLastSyncMs = { credentials.lastForegroundSyncAtMs },
        writeLastSyncMs = { credentials.lastForegroundSyncAtMs = it },
        cloudSync = {
            if (!credentials.googleEmail.isNullOrBlank()) {
                cloudSyncRepository.syncNow()
            }
        },
        traktSync = {
            if (!credentials.traktAccessToken.isNullOrBlank()) {
                trackingRepository.syncAccount(TrackingProvider.TRAKT)
                mergeRemotePlaybackProgress(WatchProgressSource.TRAKT)
                libraryRepository.syncWithConnectedProfiles()
            }
        },
        simklSync = {
            if (!credentials.simklAccessToken.isNullOrBlank()) {
                trackingRepository.syncAccount(TrackingProvider.SIMKL)
                mergeRemotePlaybackProgress(WatchProgressSource.SIMKL)
                if (credentials.traktAccessToken.isNullOrBlank()) {
                    libraryRepository.syncWithConnectedProfiles()
                }
            }
        }
    )

    private suspend fun mergeRemotePlaybackProgress(source: WatchProgressSource) {
        val remoteItems = trackingRepository.fetchPlaybackProgress(source)
        for (remote in remoteItems) {
            val local = watchHistoryRepository.getProgress(remote.mediaId, remote.episodeId)
            if (local == null || remote.updatedAtMs > local.updatedAtMs) {
                val mergedPoster = remote.posterUrl?.takeIf { it.isNotBlank() } ?: local?.posterUrl
                val merged = if (local != null && local.durationMs > 100_000L && remote.durationMs in 1L..100_000L) {
                    val pos = (remote.progressFraction * local.durationMs).toLong()
                    remote.copy(posterUrl = mergedPoster, positionMs = pos, durationMs = local.durationMs)
                } else {
                    remote.copy(posterUrl = mergedPoster)
                }
                watchHistoryRepository.saveProgress(merged)
            }
        }
    }

    override fun onStart(owner: LifecycleOwner) {
        torrentEngine.onAppForegrounded()
        scheduler.onForeground()
    }

    override fun onStop(owner: LifecycleOwner) {
        scheduler.onBackground()
        torrentEngine.onAppBackgrounded()
    }
}
