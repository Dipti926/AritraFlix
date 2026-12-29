@file:JvmName("ExtractorApiKt")
package com.lagradost.cloudstream3.utils

import com.lagradost.nicehttp.JacksonDefaultParser

enum class ExtractorLinkType {
    VIDEO,
    M3U8,
    DASH,
    TORRENT,
    MAGNET
}

enum class Qualities(val value: Int) {
    Unknown(400),
    P144(144),
    P240(240),
    P360(360),
    P480(480),
    P720(720),
    P1080(1080),
    P1440(1440),
    P2160(2160)
}

open class ExtractorLink @JvmOverloads constructor(
    open val source: String,
    open val name: String,
    open val url: String,
    open var referer: String = "",
    open var quality: Int = Qualities.Unknown.value,
    open var type: ExtractorLinkType = ExtractorLinkType.VIDEO,
    open var headers: Map<String, String> = emptyMap(),
    open var extractorData: String? = null
) {
    val isM3u8: Boolean get() = type == ExtractorLinkType.M3U8
    val isDash: Boolean get() = type == ExtractorLinkType.DASH
}

suspend fun newExtractorLink(
    source: String,
    name: String,
    url: String,
    type: ExtractorLinkType = ExtractorLinkType.VIDEO,
    initializer: suspend ExtractorLink.() -> Unit = {}
): ExtractorLink = ExtractorLink(
    source = source,
    name = name,
    url = url,
    type = type
).apply { initializer() }

object AppUtils {
    @JvmStatic
    fun toJson(obj: Any): String = JacksonDefaultParser.writeValueAsString(obj)

    inline fun <reified T : Any> parseJson(text: String): T =
        JacksonDefaultParser.parse(text, T::class)

    inline fun <reified T : Any> tryParseJson(text: String?): T? =
        if (text.isNullOrBlank()) null else JacksonDefaultParser.parseSafe(text, T::class)
}
