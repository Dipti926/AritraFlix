package com.aritraflix.app

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Guards R8 keep rules required by dynamically loaded Cloudstream3 `.cs3` plugins
 * (e.g. `phisher98` repository) so R8 optimization never strips stdlib, Coroutines,
 * OkHttp/Okio, Ktor, Ksoup, Gson, or Cloudstream3 runtime symbols.
 */
class CloudstreamProguardRulesTest {

    private fun readProguardRules(): String {
        val candidates = listOf(
            File("proguard-rules.pro"),
            File("app/proguard-rules.pro")
        )
        val file = candidates.firstOrNull { it.exists() }
            ?: error("Could not locate app/proguard-rules.pro from ${File(".").absolutePath}")
        return file.readText()
    }

    @Test
    fun proguardRulesKeepCriticalDynamicCs3PluginDependencies() {
        val rules = readProguardRules()
        val requiredRules = listOf(
            "-keep class kotlin.Result { *; }",
            "-keep class kotlin.Result\$Companion { *; }",
            "-keep class kotlin.Result\$Failure { *; }",
            "-keep class kotlin.ResultKt { *; }",
            "-keep class kotlin.LazyKt { *; }",
            "-keep class kotlin.random.** { *; }",
            "-keep class kotlin.enums.** { *; }",
            "-keep class kotlin.time.** { *; }",
            "-keep class kotlin.coroutines.** { *; }",
            "-keep class kotlinx.coroutines.BuildersKt { *; }",
            "-keep class kotlinx.coroutines.BuildersKt__BuildersKt { *; }",
            "-keep class kotlinx.coroutines.BuildersKt__Builders_commonKt { *; }",
            "-keep class kotlinx.coroutines.CompletableJob { *; }",
            "-keep class kotlinx.coroutines.Job\$** { *; }",
            "-keep class kotlinx.coroutines.TimeoutKt { *; }",
            "-keep class kotlinx.coroutines.CoroutineScopeKt { *; }",
            "-keep class okhttp3.** { *; }",
            "-keep interface okhttp3.** { *; }",
            "-keep class okio.** { *; }",
            "-keep class org.jsoup.** { *; }",
            "-keep class com.google.gson.** { *; }",
            "-keep class io.ktor.http.** { *; }",
            "-keep class com.fleeksoft.ksoup.** { *; }",
            "-keep class com.lagradost.cloudstream3.** { *; }",
            "-keep interface com.lagradost.cloudstream3.** { *; }",
            "-keep class com.lagradost.nicehttp.** { *; }",
            "-keep class kotlinx.serialization.** { *; }"
        )
        requiredRules.forEach { expected ->
            assertTrue("Missing required R8 keep rule: $expected", rules.contains(expected))
        }
    }
}
