package com.aritraflix.app.engine.player

import android.content.Context
import android.util.Log
import org.videolan.libvlc.LibVLC

data class SafeLibVlcResult(
    val libVlc: LibVLC,
    val tierUsed: Int
)

/**
 * Multi-stage defensive factory for [LibVLC] 3.x on Android.
 *
 * LibVLC 3.7.x throws `IllegalStateException("Can't create LibVLC instance")` if any
 * unsupported or LibVLC-4.0-only CLI flag is present. This factory tries:
 * 1. Verified optimized options + safe Android AudioTrack/DRC flags.
 * 2. Core verified LibVLC 3.x options only.
 * 3. Bare empty `ArrayList<String>()` fallback so playback never dead-ends on an error screen.
 */
object SafeLibVlcFactory {
    private const val TAG = "SafeLibVlcFactory"

    fun create(
        context: Context,
        primaryOptions: ArrayList<String>,
        coreOptions: ArrayList<String>
    ): SafeLibVlcResult {
        val appContext = context.applicationContext

        val attempts = listOf(
            1 to primaryOptions,
            2 to coreOptions,
            3 to ArrayList()
        )

        var lastError: Throwable? = null
        for ((tier, opts) in attempts) {
            try {
                val instance = LibVLC(appContext, ArrayList(opts))
                if (tier > 1) {
                    Log.w(TAG, "LibVLC initialized using fallback tier $tier (${opts.size} options)")
                }
                return SafeLibVlcResult(instance, tierUsed = tier)
            } catch (e: IllegalStateException) {
                Log.w(TAG, "LibVLC tier $tier init failed (IllegalStateException): ${e.message}")
                lastError = e
            } catch (e: UnsatisfiedLinkError) {
                Log.e(TAG, "LibVLC tier $tier init failed (UnsatisfiedLinkError): ${e.message}")
                lastError = e
            } catch (t: Throwable) {
                Log.w(TAG, "LibVLC tier $tier init failed: ${t.message}")
                lastError = t
            }
        }

        throw lastError ?: IllegalStateException("Can't create LibVLC instance")
    }
}
