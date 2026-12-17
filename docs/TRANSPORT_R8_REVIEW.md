# R8 / ProGuard Review (`app/proguard-rules.pro`)

Release builds (`bundleRelease`) enable `isMinifyEnabled = true` and `isShrinkResources = true`, producing `app/build/outputs/mapping/release/mapping.txt`.

## Reflection & Keep-Rule Audit

| Category | Rules Applied | Why Needed |
|---|---|---|
| Stack Traces & Deobfuscation | `-keepattributes SourceFile,LineNumberTable`, `-renamesourcefileattribute SourceFile` | Ensures Crashlytics and Play Console decode obfuscated stack traces using `mapping.txt`. |
| Domain & Firestore Models | `-keep @androidx.annotation.Keep class * { *; }`, `-keepclassmembers class com.example.model.** { <init>(...); <fields>; }`, `@DocumentId` / `@PropertyName` / `@ServerTimestamp` | Protects Kotlin data classes and default constructors from R8 shrinking/renaming. |
| Firebase SDKs | Keep rules for `com.google.firebase.auth.**`, `remoteconfig.**`, `crashlytics.**`, `appcheck.**`, `-dontwarn com.google.firebase.firestore.**` | Prevents stripping of dynamically loaded Firebase provider/service classes. |
| Credential Manager & Google ID | `-keep class androidx.credentials.** { *; }`, `-keep class com.google.android.libraries.identity.googleid.** { *; }` | Required because Play Services Credential Manager instantiates providers via reflection. |
| Biometric | `-keep class androidx.biometric.** { *; }` | Preserves `BiometricPrompt` callbacks and Fragment lifecycle hooks. |
| Play Services Location & Service | `-keep class com.google.android.gms.location.** { *; }`, `-dontwarn com.google.android.gms.location.**`, `-keep class com.example.location.BusTripForegroundService { *; }` | Keeps `FusedLocationProviderClient` callbacks and manifest-registered foreground `Service` intact under R8. |
| Google Mobile Ads (AdMob) & UMP | `-keep class com.google.android.gms.ads.** { *; }`, `-keep class com.google.android.ump.** { *; }`, `-dontwarn com.google.android.gms.ads.**`, `-dontwarn com.google.android.ump.**` | Protects AdMob SDK/reflection mediation hooks and UMP consent forms under R8 release shrinking. |
| Kotlin Coroutines | `MainDispatcherFactory`, `CoroutineExceptionHandler` | Preserves `ServiceLoader` discovery in `META-INF/services`. |
| Release Log Stripping | `-assumenosideeffects class android.util.Log { v; d; i; }` | Defense in depth alongside `BuildConfig.DEBUG` guards and `LogScrubber` so verbose/debug/info logs are removed from release DEX bytecode. |

## Release Verification Checklist
- Confirm `BuildConfig.ALLOW_TEST_TAGS == false` in `release` buildType (zero test tags compiled into release UI).
- Confirm `LogScrubber` + `BuildConfig.DEBUG` guard every `Log.*` call (only `FirestoreErrorLogger` and `CrashReporter`) and `Log.v/d/i` are stripped by R8 in release builds.
- Confirm `app/build/outputs/mapping/release/mapping.txt` is uploaded alongside `app-release.aab` in `.github/workflows/release-aab.yml`.
- Upload `mapping.txt` to Google Play Console (App bundle explorer -> Deobfuscation file) for crash symbolication.
