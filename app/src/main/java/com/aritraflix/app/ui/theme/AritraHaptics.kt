package com.aritraflix.app.ui.theme

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView

/**
 * Lightweight, system-settings-respecting haptic feedback helper for AritraFlix.
 * Uses Android [View.performHapticFeedback] constants so tactile strength matches
 * the user's device preferences without ever forcing vibrations.
 */
@Immutable
class AritraHaptics(private val view: View) {

    /** Crisp confirmation tick for primary CTAs (`Play`, `Resume`). */
    fun confirm() {
        val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.CONFIRM
        } else {
            HapticFeedbackConstants.VIRTUAL_KEY
        }
        view.performHapticFeedback(constant)
    }

    /** Subtle light tick for secondary buttons, metadata chips, avatar, and card taps. */
    fun lightTick() {
        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }

    /** Gentle selection tick when switching bottom navigation tabs. */
    fun navSelect() {
        val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            HapticFeedbackConstants.SEGMENT_TICK
        } else {
            HapticFeedbackConstants.CLOCK_TICK
        }
        view.performHapticFeedback(constant)
    }

    /** Soft micro-tick for scroll/snap edge interactions without over-vibrating. */
    fun microTick() {
        val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            HapticFeedbackConstants.SEGMENT_FREQUENT_TICK
        } else {
            HapticFeedbackConstants.CLOCK_TICK
        }
        view.performHapticFeedback(constant)
    }
}

@Composable
fun rememberAritraHaptics(): AritraHaptics {
    val view = LocalView.current
    return remember(view) { AritraHaptics(view) }
}
