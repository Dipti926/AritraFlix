@file:JvmName("URLUtilsKt")
package io.ktor.http

fun Url(urlString: String): Url = Url.parse(urlString)
