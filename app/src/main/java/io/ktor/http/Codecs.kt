@file:JvmName("CodecsKt")
package io.ktor.http

import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.Charset

fun String.encodeURLParameter(spaceToPlus: Boolean = false): String {
    val encoded = URLEncoder.encode(this, Charsets.UTF_8.name())
    return if (spaceToPlus) encoded else encoded.replace("+", "%20")
}

fun String.encodeURLQueryComponent(
    encodeFull: Boolean = false,
    spaceToPlus: Boolean = false,
    charset: Charset = Charsets.UTF_8
): String {
    val encoded = URLEncoder.encode(this, charset.name())
    return if (spaceToPlus) encoded else encoded.replace("+", "%20")
}

fun String.decodeURLQueryComponent(
    startIndex: Int = 0,
    endIndex: Int = length,
    plusIsSpace: Boolean = false,
    charset: Charset = Charsets.UTF_8
): String {
    val slice = substring(startIndex.coerceIn(0, length), endIndex.coerceIn(0, length))
    val prepared = if (plusIsSpace) slice else slice.replace("+", "%2B")
    return runCatching { URLDecoder.decode(prepared, charset.name()) }.getOrDefault(slice)
}

fun String.decodeURLPart(
    startIndex: Int = 0,
    endIndex: Int = length,
    charset: Charset = Charsets.UTF_8
): String = decodeURLQueryComponent(startIndex, endIndex, plusIsSpace = false, charset = charset)
