package com.aritraflix.app

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import androidx.lifecycle.ProcessLifecycleOwner
import com.aritraflix.app.core.Constants
import com.aritraflix.app.data.sync.ForegroundSyncManager
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class AritraFlixApp : Application() {
    @Inject
    lateinit var foregroundSyncManager: ForegroundSyncManager

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        ProcessLifecycleOwner.get().lifecycle.addObserver(foregroundSyncManager)
        // Never block main thread on cold launch; channel registration also runs idempotently inside TorrentEngineService.
        appScope.launch {
            createNotificationChannels(this@AritraFlixApp)
        }
    }

    companion object {
        fun createNotificationChannels(context: android.content.Context) {
            runCatching {
                val manager = context.getSystemService(NotificationManager::class.java) ?: return
                val channel = NotificationChannel(
                    Constants.TORRENT_NOTIFICATION_CHANNEL_ID,
                    context.getString(R.string.torrent_channel_name),
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = context.getString(R.string.torrent_channel_desc)
                    setShowBadge(false)
                }
                manager.createNotificationChannel(channel)
            }
        }
    }
}
