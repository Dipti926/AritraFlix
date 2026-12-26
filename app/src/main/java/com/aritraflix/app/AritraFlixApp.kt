package com.aritraflix.app

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import com.aritraflix.app.core.Constants
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class AritraFlixApp : Application() {
    override fun onCreate() {
        super.onCreate()
        createNotificationChannels()
    }

    private fun createNotificationChannels() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            Constants.TORRENT_NOTIFICATION_CHANNEL_ID,
            getString(R.string.torrent_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.torrent_channel_desc)
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }
}
