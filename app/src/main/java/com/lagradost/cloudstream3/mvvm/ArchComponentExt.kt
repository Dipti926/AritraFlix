@file:JvmName("ArchComponentExtKt")
package com.lagradost.cloudstream3.mvvm

import com.lagradost.api.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext

sealed class Resource<out T> {
    data class Success<out T>(val value: T) : Resource<T>()
    data class Failure(val isNetworkError: Boolean, val errorCode: Int?, val errorResponse: Any?, val errorString: String) : Resource<Nothing>()
    data class Loading(val url: String? = null) : Resource<Nothing>()
}

fun logError(throwable: Throwable) {
    Log.e("CS3Plugin", throwable.message ?: throwable.javaClass.simpleName)
}

fun <T> safe(apiCall: () -> T): T? = try {
    apiCall()
} catch (t: Throwable) {
    logError(t)
    null
}

suspend fun <T> safeAsync(apiCall: suspend () -> T): T? = try {
    apiCall()
} catch (t: Throwable) {
    logError(t)
    null
}

fun CoroutineScope.launchSafe(
    context: CoroutineContext = EmptyCoroutineContext,
    block: suspend CoroutineScope.() -> Unit
): Job = launch(context) {
    try {
        block()
    } catch (t: Throwable) {
        logError(t)
    }
}

suspend fun <T> safeApiCall(apiCall: suspend () -> T): Resource<T> = try {
    Resource.Success(apiCall())
} catch (t: Throwable) {
    logError(t)
    Resource.Failure(
        isNetworkError = false,
        errorCode = null,
        errorResponse = null,
        errorString = t.message ?: t.javaClass.simpleName
    )
}
