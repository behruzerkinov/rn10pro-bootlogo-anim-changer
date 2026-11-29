# Strip debug/verbose logging in release builds
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
}

# Keep Kotlinx Serialization & Data models
-keepattributes *Annotation*,InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class dev.sweetlogostudio.app.data.model.**$$serializer { *; }
-keepclassmembers class dev.sweetlogostudio.app.data.model.** {
    *** Companion;
}

# Keep APNG4Android / WebP / GIF native JNI methods
-keep class com.github.penfeizhou.animation.** { *; }
-dontwarn com.github.penfeizhou.animation.**

# Keep libsu & Miuix blur
-keep class com.topjohnwu.superuser.** { *; }
-keep class top.yukonga.miuix.kmp.blur.** { *; }
