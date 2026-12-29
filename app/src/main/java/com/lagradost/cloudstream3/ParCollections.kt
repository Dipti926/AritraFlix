@file:JvmName("ParCollectionsKt")
package com.lagradost.cloudstream3

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

/** Binary-compatible parallel map helpers used by Cloudstream3 `.cs3` plugins. */
suspend fun <A, B> List<A>.amap(f: suspend (A) -> B): List<B> = coroutineScope {
    map { async { f(it) } }.awaitAll()
}

suspend fun <A, B> List<A>.amapIndexed(f: suspend (index: Int, A) -> B): List<B> = coroutineScope {
    mapIndexed { index, item -> async { f(index, item) } }.awaitAll()
}

suspend fun runAllAsync(vararg work: suspend () -> Unit) = coroutineScope {
    work.map { async { runCatching { it() } } }.awaitAll()
}

suspend fun <A, B> List<A>.apmap(f: suspend (A) -> B): List<B> = amap(f)
