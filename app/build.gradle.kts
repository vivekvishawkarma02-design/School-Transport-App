import com.google.gms.googleservices.GoogleServicesPlugin.MissingGoogleServicesStrategy

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.google.devtools.ksp)
  alias(libs.plugins.secrets)
  alias(libs.plugins.google.services)
}

android {
  namespace = "com.example"
  compileSdk { version = release(36) { minorApiLevel = 1 } }

  defaultConfig {
    applicationId = "com.vivek.schooltransport"
    minSdk = 24
    targetSdk = 36
    buildConfigField("boolean", "PRE_TRIP_VOICE",
        (project.findProperty("preTripVoice")?.toString() == "true").toString())
    val versionCodeProp = (project.findProperty("versionCode") as? String)?.toIntOrNull() ?: 1
    val versionNameProp = (project.findProperty("versionName") as? String)?.takeIf { it.isNotBlank() } ?: "1.0.0"
    versionCode = versionCodeProp
    versionName = versionNameProp

    val googleWebClientId = System.getenv("GOOGLE_WEB_CLIENT_ID")
      ?: project.findProperty("GOOGLE_WEB_CLIENT_ID")?.toString()
      ?: ""
    val privacyPolicyUrl = project.findProperty("PRIVACY_POLICY_URL")?.toString() ?: ""
    val termsUrl = project.findProperty("TERMS_URL")?.toString() ?: ""
    val supportEmail = project.findProperty("SUPPORT_EMAIL")?.toString() ?: ""
    val locationNoticeUrl = project.findProperty("LOCATION_NOTICE_URL")?.toString() ?: ""

    fun readSecretProp(key: String): String =
      (System.getenv(key) ?: project.findProperty(key)?.toString() ?: "").trim()

    val admobAppIdTransport = readSecretProp("ADMOB_APP_ID_TRANSPORT")
    val admobBannerTransport = readSecretProp("ADMOB_BANNER_TRANSPORT")
    val admobInterstitialTransport = readSecretProp("ADMOB_INTERSTITIAL_TRANSPORT")
    val admobAppOpenTransport = readSecretProp("ADMOB_APPOPEN_TRANSPORT")
    val admobRewardedTransport = readSecretProp("ADMOB_REWARDED_TRANSPORT")
    val testAdMobAppId = "ca-app-pub-3940256099942544~3347511713"

    buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", "\"${googleWebClientId.replace("\"", "\\\"")}\"")
    buildConfigField("String", "PRIVACY_POLICY_URL", "\"${privacyPolicyUrl.replace("\"", "\\\"")}\"")
    buildConfigField("String", "TERMS_URL", "\"${termsUrl.replace("\"", "\\\"")}\"")
    buildConfigField("String", "SUPPORT_EMAIL", "\"${supportEmail.replace("\"", "\\\"")}\"")
    buildConfigField("String", "LOCATION_NOTICE_URL", "\"${locationNoticeUrl.replace("\"", "\\\"")}\"")
    buildConfigField("String", "ADMOB_APP_ID_TRANSPORT", "\"${admobAppIdTransport.replace("\"", "\\\"")}\"")
    buildConfigField("String", "ADMOB_BANNER_TRANSPORT", "\"${admobBannerTransport.replace("\"", "\\\"")}\"")
    buildConfigField("String", "ADMOB_INTERSTITIAL_TRANSPORT", "\"${admobInterstitialTransport.replace("\"", "\\\"")}\"")
    buildConfigField("String", "ADMOB_APPOPEN_TRANSPORT", "\"${admobAppOpenTransport.replace("\"", "\\\"")}\"")
    buildConfigField("String", "ADMOB_REWARDED_TRANSPORT", "\"${admobRewardedTransport.replace("\"", "\\\"")}\"")

    manifestPlaceholders["ADMOB_APPLICATION_ID"] = admobAppIdTransport.ifBlank { testAdMobAppId }

    if (!file("google-services.json").exists()) {
      resValue("string", "default_web_client_id", googleWebClientId)
      // When google-services.json is absent (local/CI builds without Firebase), Crashlytics
      // Gradle plugin is not applied; provide a deterministic placeholder build ID so
      // Crashlytics does not throw IllegalStateException if initialized.
      resValue("string", "com.crashlytics.android.build_id", "00000000-0000-0000-0000-000000000000")
    }

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
  }

  // Do not remove or modify these signingConfigs. They are necessary for building, installing,
  // and updating Android apps in AI Studio.
  signingConfigs {
    create("release") {
      val keystorePath = System.getenv("KEYSTORE_PATH") ?: "${rootDir}/my-upload-key.jks"
      storeFile = file(keystorePath)
      storePassword = System.getenv("STORE_PASSWORD")
      keyAlias = "upload"
      keyPassword = System.getenv("KEY_PASSWORD")
    }
    create("debugConfig") {
      storeFile = file("${rootDir}/debug.keystore")
      storePassword = "android"
      keyAlias = "androiddebugkey"
      keyPassword = "android"
    }
  }

  buildTypes {
    release {
      isCrunchPngs = false
      isMinifyEnabled = true
      isShrinkResources = true
      buildConfigField("Boolean", "ALLOW_TEST_TAGS", "false")
      buildConfigField("Boolean", "USE_FIRESTORE_DATA_SOURCE", "true")
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      // Do not remove or modify this signingConfig assignment. It is necessary for Android apps in
      // AI Studio.
      signingConfig = signingConfigs.getByName("release")
    }
    debug {
      buildConfigField("Boolean", "ALLOW_TEST_TAGS", "true")
      buildConfigField("Boolean", "USE_FIRESTORE_DATA_SOURCE", "false")
      manifestPlaceholders["ADMOB_APPLICATION_ID"] = "ca-app-pub-3940256099942544~3347511713"
      // Do not remove or modify this signingConfig assignment. It is necessary for Android apps in
      // AI Studio.
      signingConfig = signingConfigs.getByName("debugConfig")
    }
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_21
    targetCompatibility = JavaVersion.VERSION_21
  }
  buildFeatures {
    compose = true
    buildConfig = true
    resValues = true
  }
  testOptions {
    unitTests {
      isIncludeAndroidResources = true
      all {
        val cachedM2 = file("/home/appuser/.m2/repository")
        if (cachedM2.exists()) {
          it.systemProperty("robolectric.dependency.repo.url", cachedM2.toURI().toString())
          it.systemProperty("robolectric.dependency.repo.id", "local-m2")
        }
      }
    }
  }
  dependenciesInfo {
    includeInApk = false
    includeInBundle = true
  }
}

// Configure the Secrets Gradle Plugin to use .env and .env.example files
// to match the convention used in Web projects.
secrets {
  propertiesFileName = ".env"
  defaultPropertiesFileName = ".env.example"
  ignoreList.addAll(
    listOf(
      "FIREBASE_APPCHECK_DEBUG_TOKEN",
      "ADMOB_APP_ID_TRANSPORT",
      "ADMOB_BANNER_TRANSPORT",
      "ADMOB_INTERSTITIAL_TRANSPORT",
      "ADMOB_APPOPEN_TRANSPORT",
      "ADMOB_REWARDED_TRANSPORT"
    )
  )
}

googleServices { missingGoogleServicesStrategy = MissingGoogleServicesStrategy.WARN }

// Apply the Firebase Crashlytics Gradle plugin only when google-services.json is present.
// google-services itself stays applied above with MissingGoogleServicesStrategy.WARN +
// googleServices.missing.passthrough=true so non-Firebase builds remain intact.
if (file("google-services.json").exists()) {
  apply(plugin = "com.google.firebase.crashlytics")
}

// Some unused dependencies are commented out below instead of being removed.
// This makes it easy to add them back in the future if needed.
dependencies {
  implementation(platform(libs.androidx.compose.bom))
  implementation(platform(libs.firebase.bom))
  // implementation(libs.accompanist.permissions)
  implementation(libs.androidx.activity.compose)
  // implementation(libs.androidx.camera.camera2)
  // implementation(libs.androidx.camera.core)
  // implementation(libs.androidx.camera.lifecycle)
  // implementation(libs.androidx.camera.view)
  implementation(libs.androidx.compose.material.icons.core)
  implementation(libs.androidx.compose.material.icons.extended)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.graphics)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.datastore.preferences)
  implementation(libs.androidx.biometric)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  implementation(libs.androidx.navigation.compose)
  // implementation(libs.androidx.room.ktx)
  // implementation(libs.androidx.room.runtime)
  implementation(libs.coil.compose)
  // implementation(libs.converter.moshi)
  // implementation(libs.firebase.ai)
  implementation(libs.firebase.firestore)
  implementation(libs.firebase.auth)
  implementation(libs.firebase.config)
  implementation(libs.firebase.crashlytics)
  implementation(libs.androidx.credentials)
  implementation(libs.androidx.credentials.play.services)
  implementation(libs.googleid)
  implementation(libs.firebase.appcheck.playintegrity)
  // implementation(libs.firebase.appcheck.recaptcha)
  debugImplementation(libs.firebase.appcheck.debug)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.coroutines.core)
  implementation(libs.kotlinx.coroutines.play.services)
  // implementation(libs.logging.interceptor)
  // implementation(libs.moshi.kotlin)
  // implementation(libs.okhttp)
  implementation(libs.play.services.location)
  implementation(libs.play.services.ads)
  implementation(libs.user.messaging.platform)
  // implementation(libs.retrofit)
  testImplementation(libs.androidx.compose.ui.test.junit4)
  testImplementation(libs.androidx.core)
  testImplementation(libs.androidx.junit)
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation(libs.robolectric)
  androidTestImplementation(platform(libs.androidx.compose.bom))
  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  androidTestImplementation(libs.androidx.espresso.core)
  androidTestImplementation(libs.androidx.junit)
  androidTestImplementation(libs.androidx.runner)
  debugImplementation(libs.androidx.compose.ui.test.manifest)
  debugImplementation(libs.androidx.compose.ui.tooling)
  // "ksp"(libs.androidx.room.compiler)
  // "ksp"(libs.moshi.kotlin.codegen)
}
