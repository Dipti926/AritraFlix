# LibVLC native callbacks
-keep class org.videolan.libvlc.** { *; }
-dontwarn org.videolan.libvlc.**

# Nuvio Engine JNI & JSON payload models
-keepclasseswithmembernames,includedescriptorclasses class com.nuvio.engine.** {
    native <methods>;
}
-keep class com.nuvio.engine.internal.NativeEventPayload { *; }
-keep class com.nuvio.engine.internal.NativeFilePayload { *; }
-keep class com.nuvio.engine.internal.NativeFilesPayload { *; }

# Cloudstream3 dynamically loaded .cs3 plugin host runtime
-keep class com.lagradost.** { *; }
-keep interface com.lagradost.** { *; }
-keep class com.fasterxml.jackson.** { *; }
-keep interface com.fasterxml.jackson.** { *; }
-dontwarn com.fasterxml.jackson.**
-keep class org.jsoup.** { *; }
-dontwarn org.jsoup.**

# OkHttp classes referenced directly by Cloudstream3 .cs3 plugins
-keep class okhttp3.CookieJar { *; }
-keep interface okhttp3.CookieJar { *; }
-keep class okhttp3.OkHttpClient { *; }
-keep class okhttp3.OkHttpClient$Builder { *; }
-keep class okhttp3.Request { *; }
-keep class okhttp3.Request$Builder { *; }
-keep class okhttp3.RequestBody { *; }
-keep class okhttp3.RequestBody$Companion { *; }
-keep class okhttp3.FormBody { *; }
-keep class okhttp3.FormBody$Builder { *; }
-keep class okhttp3.MultipartBody { *; }
-keep class okhttp3.MultipartBody$Builder { *; }
-keep class okhttp3.Response { *; }
-keep class okhttp3.Response$Builder { *; }
-keep class okhttp3.ResponseBody { *; }
-keep class okhttp3.ResponseBody$Companion { *; }
-keep class okhttp3.Headers { *; }
-keep class okhttp3.Headers$Builder { *; }
-keep class okhttp3.Interceptor { *; }
-keep interface okhttp3.Interceptor { *; }
-keep class okhttp3.Interceptor$Chain { *; }
-keep interface okhttp3.Interceptor$Chain { *; }
-keep class okhttp3.Call { *; }
-keep interface okhttp3.Call { *; }
-keep class okhttp3.MediaType { *; }
-keep class okhttp3.MediaType$Companion { *; }
-keep class okhttp3.HttpUrl { *; }
-keep class okhttp3.HttpUrl$Builder { *; }

# Kotlin stdlib runtime classes invoked dynamically by Cloudstream3 .cs3 plugins (prevents Result$Companion / SetsKt / CollectionsKt / MapsKt / StringsKt R8 stripping)
-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod, RuntimeVisibleAnnotations
-keep class kotlin.collections.CollectionsKt { *; }
-keep class kotlin.collections.MapsKt { *; }
-keep class kotlin.collections.SetsKt { *; }
-keep class kotlin.collections.ArraysKt { *; }
-keep class kotlin.collections.HashMap { *; }
-keep class kotlin.collections.IntIterator { *; }
-keep class kotlin.comparisons.ComparisonsKt { *; }
-keep class kotlin.text.StringsKt { *; }
-keep class kotlin.text.CharsKt { *; }
-keep class kotlin.text.Regex { *; }
-keep class kotlin.text.Regex$Companion { *; }
-keep class kotlin.text.RegexOption { *; }
-keep class kotlin.text.MatchResult { *; }
-keep interface kotlin.text.MatchResult { *; }
-keep class kotlin.text.Charsets { *; }
-keep class kotlin.ranges.** { *; }
-keep interface kotlin.ranges.** { *; }
-keep class kotlin.sequences.Sequence { *; }
-keep interface kotlin.sequences.Sequence { *; }
-keep class kotlin.sequences.SequencesKt { *; }
-keep class kotlin.enums.** { *; }
-keep interface kotlin.enums.** { *; }
-keep class kotlin.time.** { *; }
-keep class kotlin.math.MathKt { *; }
-keep class kotlin.io.CloseableKt { *; }
-keep class kotlin.io.TextStreamsKt { *; }
-keep class kotlin.Lazy { *; }
-keep interface kotlin.Lazy { *; }
-keep class kotlin.LazyKt { *; }
-keep class kotlin.NoWhenBranchMatchedException { *; }
-keep class kotlin.Pair { *; }
-keep class kotlin.Triple { *; }
-keep class kotlin.TuplesKt { *; }
-keep class kotlin.Result { *; }
-keep class kotlin.Result$Companion { *; }
-keep class kotlin.Result$Failure { *; }
-keep class kotlin.ResultKt { *; }
-keep class kotlin.Unit { *; }
-keep class kotlin.Metadata { *; }
-keep class kotlin.jvm.JvmClassMappingKt { *; }
-keep class kotlin.jvm.functions.** { *; }
-keep interface kotlin.jvm.functions.** { *; }
-keep class kotlin.jvm.internal.DefaultConstructorMarker { *; }
-keep class kotlin.jvm.internal.Intrinsics { *; }
-keep class kotlin.jvm.internal.MagicApiIntrinsics { *; }
-keep class kotlin.jvm.internal.Reflection { *; }
-keep class kotlin.jvm.internal.Ref$** { *; }
-keep class kotlin.jvm.internal.Lambda { *; }
-keep class kotlin.jvm.internal.StringCompanionObject { *; }
-keep class kotlin.reflect.** { *; }
-keep interface kotlin.reflect.** { *; }
-keep class kotlin.coroutines.** { *; }
-keep interface kotlin.coroutines.** { *; }
-keep class kotlinx.coroutines.AwaitKt { *; }
-keep class kotlinx.coroutines.BuildersKt { *; }
-keep class kotlinx.coroutines.CancellableContinuation { *; }
-keep interface kotlinx.coroutines.CancellableContinuation { *; }
-keep class kotlinx.coroutines.CancellableContinuationImpl { *; }
-keep class kotlinx.coroutines.CompletableDeferred { *; }
-keep interface kotlinx.coroutines.CompletableDeferred { *; }
-keep class kotlinx.coroutines.CompletableDeferredKt { *; }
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

# kotlinx.serialization
-keep class kotlinx.serialization.DeserializationStrategy { *; }
-keep interface kotlinx.serialization.DeserializationStrategy { *; }
-keep class kotlinx.serialization.KSerializer { *; }
-keep interface kotlinx.serialization.KSerializer { *; }
-keep class kotlinx.serialization.SerializationException { *; }
-keep class kotlinx.serialization.SerializersKt { *; }
-keep class kotlinx.serialization.modules.SerializersModule { *; }
-keep class kotlinx.serialization.json.Json { *; }
-keep class kotlinx.serialization.json.Json$Default { *; }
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
