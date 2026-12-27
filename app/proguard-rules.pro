# ViviGpt Release ProGuard / R8 Rules

# Keep line numbers for crash stack traces while hiding source filenames
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Kotlinx Serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class com.nexo.vivigpt.**$$serializer { *; }
-keepclassmembers class com.nexo.vivigpt.** {
    *** Companion;
}
-keepclasseswithmembers class com.nexo.vivigpt.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Room Database
-keep class * extends androidx.room.RoomDatabase { *; }
-keep @androidx.room.Entity class *
-dontwarn androidx.room.paging.**

# OkHttp / Okio
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**

# Firebase AI Logic & App Check
-keep class com.google.firebase.ai.** { *; }
-keep class com.google.firebase.appcheck.** { *; }

# Biometric
-keep class androidx.biometric.** { *; }

# JNI entrypoint for optional native llama.cpp library
-keepclasseswithmembernames,includedescriptorclasses class com.nexo.vivigpt.feature.localmodel.impl.LocalInferenceBridgeImpl {
    native <methods>;
}
