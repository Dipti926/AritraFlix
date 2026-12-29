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

open class StreamSB8 : ExtractorApi() {
    override val name: String = "StreamSB8"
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

open class VidHidePro3 : ExtractorApi() {
    override val name: String = "VidHidePro3"
    override val mainUrl: String = ""
}

open class VidHidePro6 : ExtractorApi() {
    override val name: String = "VidHidePro6"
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

open class Vidmolyme : ExtractorApi() {
    override val name: String = "Vidmolyme"
    override val mainUrl: String = "https://vidmoly.me"
}

open class Vidmolyto : ExtractorApi() {
    override val name: String = "Vidmolyto"
    override val mainUrl: String = "https://vidmoly.to"
}

open class Vidmolybiz : ExtractorApi() {
    override val name: String = "Vidmolybiz"
    override val mainUrl: String = "https://vidmoly.biz"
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

open class Voe : ExtractorApi() {
    override val name: String = "Voe"
    override val mainUrl: String = "https://voe.sx"
}

open class FileMoon : ExtractorApi() {
    override val name: String = "FileMoon"
    override val mainUrl: String = "https://filemoon.sx"
}

open class FilemoonV2 : ExtractorApi() {
    override val name: String = "FilemoonV2"
    override val mainUrl: String = "https://filemoon.sx"
}

open class MixDrop : ExtractorApi() {
    override val name: String = "MixDrop"
    override val mainUrl: String = "https://mixdrop.co"
}

open class MixDropAg : ExtractorApi() {
    override val name: String = "MixDropAg"
    override val mainUrl: String = "https://mixdrop.ag"
}

open class Mp4Upload : ExtractorApi() {
    override val name: String = "Mp4Upload"
    override val mainUrl: String = "https://www.mp4upload.com"
}

open class DoodLaExtractor : ExtractorApi() {
    override val name: String = "DoodStream"
    override val mainUrl: String = "https://dood.la"
}

open class DoodLiExtractor : ExtractorApi() {
    override val name: String = "DoodStream"
    override val mainUrl: String = "https://dood.li"
}

open class DoodYtExtractor : ExtractorApi() {
    override val name: String = "DoodStream"
    override val mainUrl: String = "https://dood.yt"
}

open class LuluStream : ExtractorApi() {
    override val name: String = "LuluStream"
    override val mainUrl: String = "https://lulustream.com"
}

open class Krakenfiles : ExtractorApi() {
    override val name: String = "Krakenfiles"
    override val mainUrl: String = "https://krakenfiles.com"
}

open class EmturbovidExtractor : ExtractorApi() {
    override val name: String = "Emturbovid"
    override val mainUrl: String = "https://emturbovid.com"
}

open class OkRuHTTP : ExtractorApi() {
    override val name: String = "OkRu"
    override val mainUrl: String = "http://ok.ru"
}

open class OkRuSSL : ExtractorApi() {
    override val name: String = "OkRu"
    override val mainUrl: String = "https://ok.ru"
}

open class Upstream : ExtractorApi() {
    override val name: String = "Upstream"
    override val mainUrl: String = "https://upstream.to"
}

open class Jeniusplay : ExtractorApi() {
    override val name: String = "Jeniusplay"
    override val mainUrl: String = "https://jeniusplay.com"
}

open class Streamlare : ExtractorApi() {
    override val name: String = "Streamlare"
    override val mainUrl: String = "https://streamlare.com"
}
