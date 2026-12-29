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
-keep class okhttp3.OkHttpClient { *; }
-keep class okhttp3.OkHttpClient$Builder { *; }
-keep class okhttp3.Request { *; }
-keep class okhttp3.Request$Builder { *; }
-keep class okhttp3.RequestBody { *; }
-keep class okhttp3.FormBody { *; }
-keep class okhttp3.FormBody$Builder { *; }
-keep class okhttp3.Response { *; }
-keep class okhttp3.ResponseBody { *; }
-keep class okhttp3.Headers { *; }
-keep class okhttp3.Headers$Builder { *; }
-keep class okhttp3.Interceptor { *; }
-keep class okhttp3.Call { *; }

# Kotlin reflection/metadata attributes needed by kotlinx.serialization, Jackson, Retrofit & .cs3 plugins
-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod, RuntimeVisibleAnnotations
-keepclassmembers class * {
    @kotlinx.serialization.SerialName <fields>;
}
-keepclassmembers class **$$serializer { *; }
-keep class kotlin.Metadata { *; }
-keepclassmembers class kotlin.jvm.internal.DefaultConstructorMarker { *; }
-keep class kotlin.coroutines.Continuation { *; }
-keep class kotlin.coroutines.jvm.internal.ContinuationImpl { *; }
-keep class kotlin.coroutines.jvm.internal.SuspendLambda { *; }
-keep class kotlin.jvm.functions.** { *; }
-keep class kotlin.reflect.KClass { *; }
-keep class kotlin.Unit { *; }
-keep class kotlin.Result { *; }
-keep class kotlin.Result$Failure { *; }
-keep class kotlin.ResultKt { *; }
-keep class kotlinx.coroutines.BuildersKt { *; }
-keep class kotlinx.coroutines.Dispatchers { *; }

# Google Credential Manager & Sign-In
-keep class com.google.android.libraries.identity.googleid.** { *; }
-keep class com.google.android.gms.auth.** { *; }
-dontwarn com.google.android.gms.**

# App domain models serialized to Room/Drive JSON
-keep class com.aritraflix.app.domain.model.** { *; }
-keep class com.aritraflix.app.domain.usecase.CloudSyncBundle { *; }
-keep class com.aritraflix.app.domain.usecase.Cloud*Payload { *; }
