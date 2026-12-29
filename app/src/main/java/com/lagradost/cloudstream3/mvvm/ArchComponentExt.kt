@file:JvmName("ArchComponentExtKt")
package com.lagradost.cloudstream3.mvvm

import com.lagradost.api.Log

sealed class Resource<out T> {
    data class Success<out T>(val value: T) : Resource<T>()
    data class Failure(val isNetworkError: Boolean, val errorCode: Int?, val errorResponse: Any?, val errorString: String) : Resource<Nothing>()
    data class Loading(val url: String? = null) : Resource<Nothing>()
}

fun logError(throwable: Throwable) {
    Log.e("CS3Plugin", throwable.message ?: throwable.javaClass.simpleName)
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
