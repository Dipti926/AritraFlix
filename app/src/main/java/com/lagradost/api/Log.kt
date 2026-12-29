package com.lagradost.api

/**
 * Lightweight Cloudstream3 Log shim forwarding to Android's native Logcat.
 */
object Log {
    @JvmStatic
    fun d(tag: String, message: String) {
        android.util.Log.d(tag, message)
    }

    @JvmStatic
    fun i(tag: String, message: String) {
        android.util.Log.i(tag, message)
    }

    @JvmStatic
    fun w(tag: String, message: String) {
        android.util.Log.w(tag, message)
    }

    @JvmStatic
    fun w(tag: String, message: String, tr: Throwable?) {
        android.util.Log.w(tag, message, tr)
    }

    @JvmStatic
    fun e(tag: String, message: String) {
        android.util.Log.e(tag, message)
    }

    @JvmStatic
    fun e(tag: String, message: String, tr: Throwable?) {
        android.util.Log.e(tag, message, tr)
    }
}
