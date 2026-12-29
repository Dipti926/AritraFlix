package com.aritraflix.app

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Guards R8 keep rules required by dynamically loaded Cloudstream3 `.cs3` plugins
 * (e.g. `phisher98` repository) so R8 optimization never strips stdlib Companion fields
 * like `kotlin.Result.Companion`.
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
            "-keep class kotlin.text.Regex\$Companion { *; }",
            "-keep class kotlin.enums.** { *; }",
            "-keep class kotlin.time.** { *; }",
            "-keep class kotlin.coroutines.** { *; }",
            "-keep class kotlinx.coroutines.TimeoutKt { *; }",
            "-keep class kotlinx.coroutines.CoroutineScopeKt { *; }",
            "-keep class okhttp3.ResponseBody\$Companion { *; }",
            "-keep class okhttp3.RequestBody\$Companion { *; }",
            "-keep class okhttp3.MultipartBody { *; }",
            "-keep class com.lagradost.** { *; }",
            "-keep class kotlinx.serialization.json.Json { *; }"
        )
        requiredRules.forEach { expected ->
            assertTrue("Missing required R8 keep rule: $expected", rules.contains(expected))
        }
    }
}
