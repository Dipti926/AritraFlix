package com.lagradost.cloudstream3.extractors

import com.lagradost.cloudstream3.utils.ExtractorApi

/**
 * Lightweight no-op base extractor shims so third-party `.cs3` plugins subclassing
 * common Cloudstream3 host extractors instantiate cleanly without `NoClassDefFoundError`.
 */
open class ByseSX : ExtractorApi() {
    override val name: String = "ByseSX"
    override val mainUrl: String = ""
}

open class Filesim : ExtractorApi() {
    override val name: String = "Filesim"
    override val mainUrl: String = ""
}

open class PixelDrain : ExtractorApi() {
    override val name: String = "PixelDrain"
    override val mainUrl: String = "https://pixeldrain.com"
}

open class StreamSB : ExtractorApi() {
    override val name: String = "StreamSB"
    override val mainUrl: String = ""
}

open class StreamWishExtractor : ExtractorApi() {
    override val name: String = "StreamWish"
    override val mainUrl: String = ""
}

open class VidHidePro : ExtractorApi() {
    override val name: String = "VidHidePro"
    override val mainUrl: String = ""
}

open class VidStack : ExtractorApi() {
    override val name: String = "VidStack"
    override val mainUrl: String = ""
}

open class Vidmoly : ExtractorApi() {
    override val name: String = "Vidmoly"
    override val mainUrl: String = "https://vidmoly.to"
}

open class VidhideExtractor : ExtractorApi() {
    override val name: String = "Vidhide"
    override val mainUrl: String = ""
}

open class StreamTape : ExtractorApi() {
    override val name: String = "StreamTape"
    override val mainUrl: String = "https://streamtape.com"
}

open class Vtbe : ExtractorApi() {
    override val name: String = "Vtbe"
    override val mainUrl: String = "https://vtbe.to"
}
