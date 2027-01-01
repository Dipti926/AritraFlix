# libmpv native callbacks & JNI bindings
-keep class dev.jdtech.mpv.** { *; }
-keep class is.xyz.mpv.** { *; }
-dontwarn dev.jdtech.mpv.**
-dontwarn is.xyz.mpv.**

# Nuvio Engine JNI & JSON payload models
-keepclasseswithmembernames,includedescriptorclasses class com.nuvio.engine.** {
    native <methods>;
}
-keep class com.nuvio.engine.internal.NativeEventPayload { *; }
-keep class com.nuvio.engine.internal.NativeFilePayload { *; }
-keep class com.nuvio.engine.internal.NativeFilesPayload { *; }

# Cloudstream3 dynamically loaded .cs3 plugin host runtime
-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod, RuntimeVisibleAnnotations
-keep class com.lagradost.cloudstream3.** { *; }
-keep interface com.lagradost.cloudstream3.** { *; }
-keep class com.lagradost.nicehttp.** { *; }
-keep interface com.lagradost.nicehttp.** { *; }
-keep class com.lagradost.** { *; }
-keep interface com.lagradost.** { *; }
-keep class com.fasterxml.jackson.** { *; }
-keep interface com.fasterxml.jackson.** { *; }
-dontwarn com.fasterxml.jackson.**
-keep class org.jsoup.** { *; }
-keep interface org.jsoup.** { *; }
-dontwarn org.jsoup.**
-keep class com.google.gson.** { *; }
-keep interface com.google.gson.** { *; }
-dontwarn com.google.gson.**
-keep class io.ktor.http.** { *; }
-keep interface io.ktor.http.** { *; }
-keep class com.fleeksoft.ksoup.** { *; }
-keep interface com.fleeksoft.ksoup.** { *; }

# OkHttp & Okio classes referenced directly by Cloudstream3 .cs3 plugins
-keep class okhttp3.** { *; }
-keep interface okhttp3.** { *; }
-dontwarn okhttp3.**
-keep class okio.** { *; }
-keep interface okio.** { *; }
-dontwarn okio.**

# Kotlin stdlib runtime classes invoked dynamically by Cloudstream3 .cs3 plugins
-keep class kotlin.collections.** { *; }
-keep interface kotlin.collections.** { *; }
-keep class kotlin.comparisons.** { *; }
-keep class kotlin.text.** { *; }
-keep interface kotlin.text.** { *; }
-keep class kotlin.ranges.** { *; }
-keep interface kotlin.ranges.** { *; }
-keep class kotlin.sequences.** { *; }
-keep interface kotlin.sequences.** { *; }
-keep class kotlin.enums.** { *; }
-keep interface kotlin.enums.** { *; }
-keep class kotlin.time.** { *; }
-keep class kotlin.math.** { *; }
-keep class kotlin.io.** { *; }
-keep class kotlin.random.** { *; }
-keep class kotlin.coroutines.** { *; }
-keep interface kotlin.coroutines.** { *; }
-keep class kotlin.reflect.** { *; }
-keep interface kotlin.reflect.** { *; }
-keep class kotlin.jvm.** { *; }
-keep interface kotlin.jvm.** { *; }
-keep class kotlin.internal.** { *; }
-keep class kotlin.Lazy { *; }
-keep interface kotlin.Lazy { *; }
-keep class kotlin.LazyKt { *; }
-keep class kotlin.ExceptionsKt { *; }
-keep class kotlin.NoWhenBranchMatchedException { *; }
-keep class kotlin.NotImplementedError { *; }
-keep class kotlin.Pair { *; }
-keep class kotlin.Triple { *; }
-keep class kotlin.TuplesKt { *; }
-keep class kotlin.Result { *; }
-keep class kotlin.Result$Companion { *; }
-keep class kotlin.Result$Failure { *; }
-keep class kotlin.ResultKt { *; }
-keep class kotlin.Unit { *; }
-keep class kotlin.UInt { *; }
-keep class kotlin.UIntArray { *; }
-keep class kotlin.ULong { *; }
-keep class kotlin.ULongArray { *; }
-keep class kotlin.Metadata { *; }
-keep class kotlin.Deprecated { *; }

# kotlinx.coroutines (including BuildersKt.runBlockingK / Job.cancel$default / SendChannel.close$default)
-keep class kotlinx.coroutines.AwaitKt { *; }
-keep class kotlinx.coroutines.BuildersKt { *; }
-keep class kotlinx.coroutines.BuildersKt__BuildersKt { *; }
-keep class kotlinx.coroutines.BuildersKt__Builders_commonKt { *; }
-keep class kotlinx.coroutines.CancellableContinuation { *; }
-keep interface kotlinx.coroutines.CancellableContinuation { *; }
-keep class kotlinx.coroutines.CancellableContinuationImpl { *; }
-keep class kotlinx.coroutines.CompletableDeferred { *; }
-keep interface kotlinx.coroutines.CompletableDeferred { *; }
-keep class kotlinx.coroutines.CompletableDeferredKt { *; }
-keep class kotlinx.coroutines.CompletableJob { *; }
-keep interface kotlinx.coroutines.CompletableJob { *; }
-keep class kotlinx.coroutines.CoroutineDispatcher { *; }
-keep class kotlinx.coroutines.CoroutineScope { *; }
-keep interface kotlinx.coroutines.CoroutineScope { *; }
-keep class kotlinx.coroutines.CoroutineScopeKt { *; }
-keep class kotlinx.coroutines.CoroutineStart { *; }
-keep class kotlinx.coroutines.Deferred { *; }
-keep interface kotlinx.coroutines.Deferred { *; }
-keep class kotlinx.coroutines.DelayKt { *; }
-keep class kotlinx.coroutines.Dispatchers { *; }
-keep class kotlinx.coroutines.GlobalScope { *; }
-keep class kotlinx.coroutines.Job { *; }
-keep interface kotlinx.coroutines.Job { *; }
-keep class kotlinx.coroutines.Job$** { *; }
-keep class kotlinx.coroutines.JobKt { *; }
-keep class kotlinx.coroutines.JobKt__** { *; }
-keep class kotlinx.coroutines.MainCoroutineDispatcher { *; }
-keep class kotlinx.coroutines.NonCancellable { *; }
-keep class kotlinx.coroutines.SupervisorKt { *; }
-keep class kotlinx.coroutines.TimeoutKt { *; }
-keep class kotlinx.coroutines.channels.** { *; }
-keep interface kotlinx.coroutines.channels.** { *; }
-keep class kotlinx.coroutines.flow.Flow { *; }
-keep interface kotlinx.coroutines.flow.Flow { *; }
-keep class kotlinx.coroutines.flow.FlowCollector { *; }
-keep interface kotlinx.coroutines.flow.FlowCollector { *; }
-keep class kotlinx.coroutines.sync.** { *; }
-keep interface kotlinx.coroutines.sync.** { *; }
-dontwarn kotlinx.coroutines.**

# kotlinx.serialization
-keep class kotlinx.serialization.** { *; }
-keep interface kotlinx.serialization.** { *; }
-keepclassmembers class * {
    @kotlinx.serialization.SerialName <fields>;
}
-keepclassmembers class **$$serializer { *; }

# Google Credential Manager & Sign-In
-keep class com.google.android.libraries.identity.googleid.** { *; }
-keep class com.google.android.gms.auth.** { *; }
-dontwarn com.google.android.gms.**

# App domain models serialized to Room/Drive JSON
-keep class com.aritraflix.app.domain.model.** { *; }
-keep class com.aritraflix.app.domain.usecase.CloudSyncBundle { *; }
-keep class com.aritraflix.app.domain.usecase.Cloud*Payload { *; }

# QuickJS (Nuvio plugins): classes and methods are looked up from JNI
-keep class com.whl.quickjs.** { *; }
