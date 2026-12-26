-keep class org.videolan.libvlc.** { *; }
-keep class org.libtorrent4j.** { *; }
-keep class org.libtorrent4j.swig.** { *; }
-keep class fi.iki.elonen.** { *; }
-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod
-keepclassmembers class * {
    @kotlinx.serialization.SerialName <fields>;
}
-keepclassmembers class **$$serializer { *; }
-dontwarn org.libtorrent4j.**
-dontwarn org.videolan.libvlc.**
