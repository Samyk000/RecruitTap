# RecruitTape Release R8 / ProGuard Rules

# Preserve line numbers for crash diagnostics
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Sherpa-ONNX JNI classes (called directly from native libsherpa-onnx-jni.so)
-keep class com.k2fsa.sherpa.onnx.** { *; }
-dontwarn com.k2fsa.sherpa.onnx.**

# Llamatik JNI classes (LlamaBridge / WhisperBridge / GenStream)
-keep class com.llamatik.library.platform.** { *; }
-dontwarn com.llamatik.library.platform.**

# Room database & generated implementations
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-keepclassmembers class * {
    @androidx.room.Dao <methods>;
}

# OkHttp / Kotlin reflection safety
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.apache.commons.compress.**
