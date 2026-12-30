package com.aritraflix.app.engine.torrent

import android.app.Notification
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.aritraflix.app.AritraFlixApp
import com.aritraflix.app.core.Constants
import com.aritraflix.app.core.FormatUtils
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Crash-safe foreground service keeping `libtorrent4j` and the local `127.0.0.1` HTTP Range proxy
 * alive smoothly while streaming P2P content on Android 14/15.
 */
@AndroidEntryPoint
class TorrentEngineService : Service() {

    @Inject
    lateinit var torrentEngine: TorrentEngine

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var statsJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        AritraFlixApp.createNotificationChannels(this)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            val clearCache = intent.getBooleanExtra(EXTRA_CLEAR_CACHE, false)
            serviceScope.launch {
                runCatching { torrentEngine.stop(clearCache) }
            }
            runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
            stopSelf()
            return START_NOT_STICKY
        }

        val initial = buildNotification("AritraFlix P2P Engine", "Preparing sequential stream…")
        val startedForeground = runCatching {
            startForeground(
                Constants.TORRENT_NOTIFICATION_ID,
                initial,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
            true
        }.getOrDefault(false)

        if (!startedForeground) {
            // Avoid ForegroundServiceDidNotStartInTimeException crash if OS blocked foreground start
            stopSelf()
            return START_NOT_STICKY
        }

        statsJob?.cancel()
        statsJob = serviceScope.launch {
            var lastNotifyElapsedMs = 0L
            var lastTitle = ""
            var lastText = ""
            torrentEngine.stats.collectLatest { st ->
                val title = st.fileName.ifBlank { "AritraFlix P2P Stream" }
                val text = if (st.isActive) {
                    "${FormatUtils.formatSpeed(st.downloadSpeedBps)} · ${st.seeds} seeds · ${st.progressPercent.toInt()}%"
                } else {
                    st.errorMessage ?: "Idle"
                }
                val nowElapsed = android.os.SystemClock.elapsedRealtime()
                if (title == lastTitle && text == lastText) return@collectLatest
                if (st.isActive && lastNotifyElapsedMs > 0L && nowElapsed - lastNotifyElapsedMs < 5_000L) {
                    return@collectLatest
                }
                lastNotifyElapsedMs = nowElapsed
                lastTitle = title
                lastText = text
                runCatching {
                    val mgr = getSystemService(NotificationManager::class.java)
                    mgr?.notify(Constants.TORRENT_NOTIFICATION_ID, buildNotification(title, text))
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun buildNotification(title: String, content: String): Notification =
        NotificationCompat.Builder(this, Constants.TORRENT_NOTIFICATION_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title)
            .setContentText(content)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

    override fun onDestroy() {
        statsJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val ACTION_STOP = "com.aritraflix.app.ACTION_STOP_TORRENT_SERVICE"
        private const val EXTRA_CLEAR_CACHE = "extra_clear_cache"

        fun start(context: Context): Boolean {
            return runCatching {
                AritraFlixApp.createNotificationChannels(context)
                val intent = Intent(context, TorrentEngineService::class.java)
                ContextCompat.startForegroundService(context, intent)
                true
            }.getOrDefault(false)
        }

        fun stop(context: Context, clearCache: Boolean = false) {
            runCatching {
                val intent = Intent(context, TorrentEngineService::class.java).apply {
                    action = ACTION_STOP
                    putExtra(EXTRA_CLEAR_CACHE, clearCache)
                }
                context.startService(intent)
            }
        }
    }
}
