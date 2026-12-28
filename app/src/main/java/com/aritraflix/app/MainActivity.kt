package com.aritraflix.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.aritraflix.app.ui.detail.DetailPreviewHolder
import com.aritraflix.app.ui.navigation.AritraFlixNavHost
import com.aritraflix.app.ui.player.PlaybackSessionHolder
import com.aritraflix.app.ui.theme.AritraFlixTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var playbackSessionHolder: PlaybackSessionHolder

    @Inject
    lateinit var detailPreviewHolder: DetailPreviewHolder

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AritraFlixTheme {
                AritraFlixNavHost(
                    playbackSessionHolder = playbackSessionHolder,
                    detailPreviewHolder = detailPreviewHolder
                )
            }
        }
    }
}
