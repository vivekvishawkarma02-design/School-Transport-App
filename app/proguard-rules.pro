# School Transport R8 / ProGuard Configuration
# Documented in docs/TRANSPORT_R8_REVIEW.md

# Preserve line numbers and source filenames for Crashlytics & mapping.txt deobfuscation
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Preserve annotations used by Firestore, Jetpack, and R8
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# Keep @Keep annotated classes and members
-keep @androidx.annotation.Keep class * { *; }
-keepclassmembers class * {
    @androidx.annotation.Keep *;
}

# Domain & DTO models used with reflection / state restoration
-keepclassmembers class com.example.model.** {
    <init>(...);
    <fields>;
}

# Firebase Firestore reflection / CustomClassMapper
-keepclassmembers class * {
    @com.google.firebase.firestore.DocumentId <fields>;
    @com.google.firebase.firestore.PropertyName <fields>;
    @com.google.firebase.firestore.PropertyName <methods>;
    @com.google.firebase.firestore.ServerTimestamp <fields>;
}
-dontwarn com.google.firebase.firestore.**

# Credential Manager & Google Identity Services (reflection / Play Services bridge)
-keep class androidx.credentials.** { *; }
-keep class com.google.android.libraries.identity.googleid.** { *; }
-dontwarn androidx.credentials.**

# Firebase Auth, Remote Config, Crashlytics, App Check
-keep class com.google.firebase.auth.** { *; }
-keep class com.google.firebase.remoteconfig.** { *; }
-keep class com.google.firebase.crashlytics.** { *; }
-keep class com.google.firebase.appcheck.** { *; }

# Biometric prompt callbacks
-keep class androidx.biometric.** { *; }

# Play Services Location (FusedLocationProviderClient) & Foreground Service
-keep class com.google.android.gms.location.** { *; }
-dontwarn com.google.android.gms.location.**
-keep class com.example.location.BusTripForegroundService { *; }

# Kotlin Coroutines reflection/ServiceLoader
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-dontwarn kotlinx.coroutines.**

# Google Mobile Ads & UMP SDK (T7)
-keep class com.google.android.gms.ads.** { *; }
-dontwarn com.google.android.gms.ads.**
-keep class com.google.android.ump.** { *; }
-dontwarn com.google.android.ump.**

# Defense in depth: strip verbose/debug/info logs from release builds
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}

