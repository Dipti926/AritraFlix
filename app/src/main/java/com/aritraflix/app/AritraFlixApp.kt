package com.aritraflix.app

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import com.aritraflix.app.core.Constants
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

@HiltAndroidApp
class AritraFlixApp : Application() {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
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
