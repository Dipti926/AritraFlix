@file:JvmName("HttpUrlEncodedKt")
package io.ktor.http

fun Parameters.formUrlEncode(): String = buildString {
    var first = true
    names().forEach { name ->
        val encName = name.encodeURLParameter(spaceToPlus = true)
        getAll(name).orEmpty().forEach { value ->
            if (!first) append('&')
            first = false
            append(encName)
            append('=')
            append(value.encodeURLParameter(spaceToPlus = true))
        }
    }
}
