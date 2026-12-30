package com.aritraflix.app.engine.player

import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/**
 * Serializes all post-init `libmpv` calls onto a dedicated daemon thread so stalled decoders or
 * dropped network streams never block the Android main thread into an ANR.
 */
internal class MpvCallQueue(name: String = "aritraflix-mpv") {

    private val executor: ExecutorService = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, name).apply { isDaemon = true }
    }

    @Volatile
    private var closed: Boolean = false

    @Volatile
    private var stuck: Boolean = false

    fun post(label: String, block: () -> Unit) {
        if (closed) return
        try {
            executor.execute { runLogged(label, block) }
        } catch (_: RejectedExecutionException) {
            // close() raced with this call.
        }
    }

    fun <T> read(label: String, timeoutMs: Long = READ_TIMEOUT_MS, block: () -> T?): T? {
        if (closed) return null
        val wasStuck = stuck
        val future = try {
            executor.submit<T?> { runLogged(label, block) }
        } catch (_: RejectedExecutionException) {
            return null
        }
        return try {
            future.get(if (wasStuck) 0L else timeoutMs, TimeUnit.MILLISECONDS)
        } catch (_: TimeoutException) {
            stuck = true
            null
        } catch (_: Throwable) {
            null
        }
    }

    fun runBounded(timeoutMs: Long = SURFACE_DETACH_TIMEOUT_MS, block: () -> Unit): Boolean =
        read("drain", timeoutMs) {
            block()
            true
        } == true

    fun close(last: () -> Unit) {
        if (closed) return
        closed = true
        try {
            executor.execute { runLogged("destroy", last) }
        } catch (_: RejectedExecutionException) {
            // Already shut down.
        }
        executor.shutdown()
    }

    private fun <T> runLogged(@Suppress("UNUSED_PARAMETER") label: String, block: () -> T?): T? {
        return try {
            block()
        } catch (_: Throwable) {
            null
        } finally {
            stuck = false
        }
    }

    companion object {
        const val READ_TIMEOUT_MS = 800L
        const val SURFACE_DETACH_TIMEOUT_MS = 1_500L
    }
}
