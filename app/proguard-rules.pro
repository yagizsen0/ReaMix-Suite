# ==============================================================================
# ReaMix Remote — Production R8 / ProGuard Rules (Google Play Release)
# ==============================================================================

# Preserve stack trace line numbers & generic/annotation metadata for Play Console
-keepattributes SourceFile,LineNumberTable
-keepattributes Signature,InnerClasses,EnclosingMethod
-keepattributes RuntimeVisibleAnnotations,RuntimeVisibleParameterAnnotations,AnnotationDefault
-renamesourcefileattribute SourceFile

# Kotlin Metadata & Intrinsics
-keep class kotlin.Metadata { *; }
-keepclassmembers class **$WhenMappings {
    <fields>;
}
-keepclassmembers class kotlin.Metadata {
    public <methods>;
}

# Keep all ReaMix data models & parsers (reflection/JSON/enum safety)
-keep class com.reamix.remote.data.model.** { *; }
-keepclassmembers enum com.reamix.remote.data.model.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}
-keep class com.reamix.remote.data.parser.** { *; }

# Gson / Kotlinx Serialization safety (if added or used transitively)
-keepattributes *Annotation*
-keepclassmembers class * {
    @com.google.gson.annotations.SerializedName <fields>;
}
-keepclassmembers class * {
    @kotlinx.serialization.SerialName <fields>;
}
-dontwarn kotlinx.serialization.**
-dontwarn com.google.gson.**

# OkHttp & Okio
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-keepnames class okhttp3.internal.publicsuffix.PublicSuffixDatabase

# Kotlin Coroutines
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-keepclassmembers class kotlinx.coroutines.** {
    volatile <fields>;
}
-dontwarn kotlinx.coroutines.flow.**

# Jetpack DataStore (Preferences / Protobuf)
-keepclassmembers class * extends androidx.datastore.preferences.protobuf.GeneratedMessageLite {
    <fields>;
}
-keep class androidx.datastore.preferences.protobuf.** { *; }

# CameraX (Camera2 Config Provider & PreviewView)
-keep class androidx.camera.camera2.Camera2Config$DefaultProvider { *; }
-keep class * implements androidx.camera.core.CameraXConfig$Provider { *; }
-keep class androidx.camera.view.** { *; }
-dontwarn androidx.camera.**

# Google ML Kit Barcode Scanning & Play Services Vision
-keep class com.google.mlkit.vision.barcode.** { *; }
-keep class com.google.android.libraries.barhopper.** { *; }
-keepclassmembers class com.google.mlkit.** { *; }
-dontwarn com.google.mlkit.**
-dontwarn com.google.android.gms.**
-dontwarn com.google.errorprone.annotations.**
