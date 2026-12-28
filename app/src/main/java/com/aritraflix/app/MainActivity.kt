package com.aritraflix.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.lifecycleScope
import com.aritraflix.app.data.local.HomeCatalogCache
import com.aritraflix.app.ui.detail.DetailPreviewHolder
import com.aritraflix.app.ui.navigation.AritraFlixNavHost
import com.aritraflix.app.ui.player.PlaybackSessionHolder
import com.aritraflix.app.ui.splash.SplashIntroOverlay
import com.aritraflix.app.ui.theme.AritraFlixTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var playbackSessionHolder: PlaybackSessionHolder

    @Inject
    lateinit var detailPreviewHolder: DetailPreviewHolder

    @Inject
    lateinit var homeCatalogCache: HomeCatalogCache

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // Pre-warm cached Nuvio catalog on IO thread in parallel with the 2.6s intro animation
        lifecycleScope.launch(Dispatchers.IO) {
            runCatching { homeCatalogCache.load() }
        }

        setContent {
            AritraFlixTheme {
                var showSplash by rememberSaveable { mutableStateOf(true) }

                Box(modifier = Modifier.fillMaxSize()) {
                    AritraFlixNavHost(
                        playbackSessionHolder = playbackSessionHolder,
                        detailPreviewHolder = detailPreviewHolder
                    )
                    AnimatedVisibility(
                        visible = showSplash,
                        exit = fadeOut(animationSpec = tween(durationMillis = 360))
                    ) {
                        SplashIntroOverlay(
                            onFinished = { showSplash = false }
                        )
                    }
                }
            }
        }
    }
}
