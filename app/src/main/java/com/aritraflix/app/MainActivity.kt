package com.aritraflix.app

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aritraflix.app.data.local.PreferencesStore
import com.aritraflix.app.domain.model.AppThemeMode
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

    @Inject
    lateinit var preferencesStore: PreferencesStore

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val themeMode by preferencesStore.appThemeModeFlow.collectAsStateWithLifecycle(
                initialValue = AppThemeMode.NETFLIX_CLASSIC
            )
            AritraFlixTheme(themeMode = themeMode) {
                AritraFlixNavHost(
                    playbackSessionHolder = playbackSessionHolder,
                    detailPreviewHolder = detailPreviewHolder,
                    introSoundEnabled = preferencesStore.introSoundEnabled.value
                )
            }
        }
    }

    override fun onStop() {
        val lp = window.attributes
        if (lp.screenBrightness >= 0f) {
            lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
            window.attributes = lp
        }
        super.onStop()
    }
}
