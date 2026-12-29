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
-keep class okhttp3.OkHttpClient { *; }
-keep class okhttp3.OkHttpClient$Builder { *; }
-keep class okhttp3.Request { *; }
-keep class okhttp3.Request$Builder { *; }
-keep class okhttp3.RequestBody { *; }
-keep class okhttp3.RequestBody$Companion { *; }
-keep class okhttp3.FormBody { *; }
-keep class okhttp3.FormBody$Builder { *; }
-keep class okhttp3.Response { *; }
-keep class okhttp3.ResponseBody { *; }
-keep class okhttp3.Headers { *; }
-keep class okhttp3.Headers$Builder { *; }
-keep class okhttp3.Interceptor { *; }
-keep class okhttp3.Interceptor$Chain { *; }
-keep class okhttp3.Call { *; }
-keep class okhttp3.MediaType { *; }
-keep class okhttp3.MediaType$Companion { *; }
-keep class okhttp3.HttpUrl { *; }
-keep class okhttp3.HttpUrl$Builder { *; }

# Kotlin stdlib runtime classes invoked dynamically by Cloudstream3 .cs3 plugins (prevents SetsKt / CollectionsKt / MapsKt / StringsKt R8 stripping)
-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod, RuntimeVisibleAnnotations
-keep class kotlin.collections.CollectionsKt { *; }
-keep class kotlin.collections.MapsKt { *; }
-keep class kotlin.collections.SetsKt { *; }
-keep class kotlin.collections.ArraysKt { *; }
-keep class kotlin.comparisons.ComparisonsKt { *; }
-keep class kotlin.text.StringsKt { *; }
-keep class kotlin.text.Regex { *; }
-keep class kotlin.text.MatchResult { *; }
-keep class kotlin.text.Charsets { *; }
-keep class kotlin.ranges.RangesKt { *; }
-keep class kotlin.sequences.SequencesKt { *; }
-keep class kotlin.io.CloseableKt { *; }
-keep class kotlin.io.TextStreamsKt { *; }
-keep class kotlin.Pair { *; }
-keep class kotlin.Triple { *; }
-keep class kotlin.TuplesKt { *; }
-keep class kotlin.Result { *; }
-keep class kotlin.Result$Failure { *; }
-keep class kotlin.ResultKt { *; }
-keep class kotlin.Unit { *; }
-keep class kotlin.Metadata { *; }
-keep class kotlin.jvm.JvmClassMappingKt { *; }
-keep class kotlin.jvm.functions.** { *; }
-keep class kotlin.jvm.internal.DefaultConstructorMarker { *; }
-keep class kotlin.jvm.internal.Intrinsics { *; }
-keep class kotlin.jvm.internal.Reflection { *; }
-keep class kotlin.jvm.internal.Ref$** { *; }
-keep class kotlin.jvm.internal.Lambda { *; }
-keep class kotlin.reflect.KClass { *; }
-keep class kotlin.coroutines.Continuation { *; }
-keep class kotlin.coroutines.intrinsics.IntrinsicsKt { *; }
-keep class kotlin.coroutines.jvm.internal.Boxing { *; }
-keep class kotlin.coroutines.jvm.internal.ContinuationImpl { *; }
-keep class kotlin.coroutines.jvm.internal.SpillingKt { *; }
-keep class kotlin.coroutines.jvm.internal.SuspendLambda { *; }
-keep class kotlin.coroutines.jvm.internal.BaseContinuationImpl { *; }
-keep class kotlinx.coroutines.BuildersKt { *; }
-keep class kotlinx.coroutines.Dispatchers { *; }

# kotlinx.serialization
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
