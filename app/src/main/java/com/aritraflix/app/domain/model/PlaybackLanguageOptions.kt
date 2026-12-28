package com.aritraflix.app.domain.model

/**
 * Shared language options and ISO-639 normalization helpers for default audio & subtitle tracks.
 * Adapted cleanly from Euthopiar.
 */
object PlaybackLanguageOptions {
    val audioLanguages: List<Pair<String, String>> = listOf(
        "auto" to "Stream default",
        "en" to "English",
        "hi" to "Hindi",
        "ta" to "Tamil",
        "te" to "Telugu",
        "ml" to "Malayalam",
        "kn" to "Kannada",
        "bn" to "Bengali",
        "mr" to "Marathi",
        "pa" to "Punjabi",
        "gu" to "Gujarati",
        "ur" to "Urdu",
        "es" to "Spanish",
        "fr" to "French",
        "de" to "German",
        "ja" to "Japanese",
        "ko" to "Korean",
        "zh" to "Chinese",
        "pt" to "Portuguese",
        "it" to "Italian",
        "ru" to "Russian",
        "ar" to "Arabic",
        "tr" to "Turkish",
        "id" to "Indonesian",
        "th" to "Thai",
        "vi" to "Vietnamese"
    )

    val subtitleLanguages: List<Pair<String, String>> = listOf(
        "en" to "English",
        "off" to "Off",
        "auto" to "Stream default",
        "hi" to "Hindi",
        "ta" to "Tamil",
        "te" to "Telugu",
        "ml" to "Malayalam",
        "kn" to "Kannada",
        "bn" to "Bengali",
        "mr" to "Marathi",
        "pa" to "Punjabi",
        "gu" to "Gujarati",
        "ur" to "Urdu",
        "es" to "Spanish",
        "fr" to "French",
        "de" to "German",
        "ja" to "Japanese",
        "ko" to "Korean",
        "zh" to "Chinese",
        "pt" to "Portuguese",
        "it" to "Italian",
        "ru" to "Russian",
        "ar" to "Arabic",
        "tr" to "Turkish",
        "id" to "Indonesian",
        "th" to "Thai",
        "vi" to "Vietnamese"
    )

    private val isoAliases: Map<String, Set<String>> = mapOf(
        "en" to setOf("en", "eng", "english"),
        "hi" to setOf("hi", "hin", "hindi"),
        "ta" to setOf("ta", "tam", "tamil"),
        "te" to setOf("te", "tel", "telugu"),
        "ml" to setOf("ml", "mal", "malayalam"),
        "kn" to setOf("kn", "kan", "kannada"),
        "bn" to setOf("bn", "ben", "bengali", "bangla"),
        "mr" to setOf("mr", "mar", "marathi"),
        "pa" to setOf("pa", "pan", "pun", "punjabi", "panjabi"),
        "gu" to setOf("gu", "guj", "gujarati"),
        "ur" to setOf("ur", "urd", "urdu"),
        "es" to setOf("es", "spa", "esp", "spanish", "espanol", "español", "castellano", "lat", "latino"),
        "fr" to setOf("fr", "fre", "fra", "french", "francais", "français"),
        "de" to setOf("de", "ger", "deu", "german", "deutsch"),
        "ja" to setOf("ja", "jp", "jpn", "japanese"),
        "ko" to setOf("ko", "kor", "korean"),
        "zh" to setOf("zh", "chi", "zho", "man", "cmn", "yue", "chinese", "mandarin", "cantonese", "chs", "cht"),
        "pt" to setOf("pt", "por", "portuguese", "portugues", "português", "pt-br", "pob"),
        "it" to setOf("it", "ita", "italian", "italiano"),
        "ru" to setOf("ru", "rus", "russian"),
        "ar" to setOf("ar", "ara", "arabic"),
        "tr" to setOf("tr", "tur", "turkish"),
        "id" to setOf("id", "ind", "indonesian", "bahasa"),
        "th" to setOf("th", "tha", "thai"),
        "vi" to setOf("vi", "vie", "vietnamese")
    )

    fun labelForAudio(code: String): String {
        val norm = code.trim().lowercase()
        return audioLanguages.firstOrNull { it.first == norm }?.second ?: norm.uppercase()
    }

    fun labelForSubtitle(code: String): String {
        val norm = code.trim().lowercase()
        return subtitleLanguages.firstOrNull { it.first == norm }?.second ?: norm.uppercase()
    }

    fun matchesLanguage(candidate: String?, preferredCode: String?): Boolean {
        val pref = preferredCode?.trim()?.lowercase().orEmpty()
        if (pref.isBlank() || pref == "auto" || pref == "off") return false
        val raw = candidate?.trim()?.lowercase().orEmpty()
        if (raw.isBlank()) return false
        val base = raw.substringBefore('-').substringBefore('_').substringBefore('(').trim()
        val aliases = isoAliases[pref] ?: setOf(pref)
        return raw == pref ||
            base in aliases ||
            aliases.any { alias -> alias.length >= 3 && raw.contains(alias) }
    }
}
