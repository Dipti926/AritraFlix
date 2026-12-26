-keep class org.videolan.libvlc.** { *; }
-keepclasseswithmembernames,includedescriptorclasses class com.nuvio.engine.** {
    native <methods>;
}
-keep class com.nuvio.engine.internal.NativeEventPayload { *; }
-keep class com.nuvio.engine.internal.NativeFilePayload { *; }
-keep class com.nuvio.engine.internal.NativeFilesPayload { *; }
-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod
-keepclassmembers class * {
    @kotlinx.serialization.SerialName <fields>;
}
-keepclassmembers class **$$serializer { *; }
-dontwarn org.videolan.libvlc.**
