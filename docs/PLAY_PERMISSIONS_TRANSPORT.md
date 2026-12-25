# Play Permissions Audit — School Transport (`com.vivek.schooltransport`)

यह दस्तावेज़ केवल **वास्तविक कोड और `AndroidManifest.xml`** में जाँचे गए तथ्यों पर आधारित है। जो Play नीति या Console घोषणा कोड से सत्यापित नहीं हो सकती, वहाँ `[OWNER TO CONFIRM — Play Console / Play नीति पन्ने पर देखें]` लिखा गया है।

> **Manifest जाँच (कोई बदलाव नहीं किया गया):** `app/src/main/AndroidManifest.xml` में ठीक **8 permissions** हैं।
> - `ACCESS_BACKGROUND_LOCATION`: **अनुपस्थित (घोषित नहीं है)**
> - `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`: **अनुपस्थित (घोषित नहीं है)**
> - `READ_EXTERNAL_STORAGE` / `READ_MEDIA_IMAGES` / `READ_MEDIA_VIDEO` / `CAMERA` / `READ_CONTACTS` / `READ_SMS`: **अनुपस्थित**

---

## 1. सभी 8 Manifest Permissions की तालिका

| # | Permission | Manifest पंक्ति | प्रकार | कहाँ / किस स्क्रीन पर माँगी या उपयोग होती है (`file:line`) | इसके बिना कौन-सी सुविधा रुकती है | मना करने (Deny) पर ऐप का व्यवहार |
|---|---|---|---|---|---|---|
| 1 | `android.permission.INTERNET` | `AndroidManifest.xml:5` | Install-time (Normal) | Firebase Auth (`GoogleAuthHelper.kt:86,151`), Firestore (`FirestoreBusDataSource.kt:24`, `OrgJoinRepository.kt:56`, `DriverLinkRepository.kt:28`, `BusLiveRepository.kt:82`, `ChildBusStatusRepository.kt:74`, `BusTripRepository.kt:64`), Remote Config (`AppConfigManager.kt:7`), Crashlytics (`CrashReporter.kt:25`), AdMob/UMP (`AdManager.kt:74`, `ConsentManager.kt:80`) | Google Sign-In, स्कूल जॉइन, बस लिंक, लाइव GPS भेजना, बोर्डिंग सिंक, ट्रिप हिस्ट्री सिंक, विज्ञापन लोड होना | Runtime prompt नहीं होता। नेटवर्क न होने पर `OfflineBanner` दिखता है, `BusLive` GPS पिंग `OfflineSkipped` होते हैं (`BusLiveRepository.kt:222-224`), `childBusStatus` व `busTrips` लोकल DataStore queue में सहेजे जाते हैं। |
| 2 | `android.permission.ACCESS_NETWORK_STATE` | `AndroidManifest.xml:6` | Install-time (Normal) | `NetworkConnectivityMonitor.kt:22,49` (`ConnectivityManager.registerDefaultNetworkCallback`), `ReliabilityEffects.kt:74-88`, `FirebaseRuntime.isNetworkConnected` | लाइव ऑनलाइन/ऑफ़लाइन स्थिति जानना और कनेक्शन लौटते ही पेंडिंग सिंक (boardings / trip summary / pending end) अपने-आप चलाना | Runtime prompt नहीं होता। `ConnectivityManager` अनुपलब्ध होने पर गैर-घातक त्रुटि लॉग होती है और ऐप क्रैश नहीं होता (`NetworkConnectivityMonitor.kt:51-61`)। |
| 3 | `android.permission.ACCESS_FINE_LOCATION` | `AndroidManifest.xml:7` | Runtime (Dangerous) | **प्रमुख खुलासा (Prominent Disclosure) के बाद:** `TripConsentScreen.kt:95,123-124,163,184-189,215`; स्थिति जाँच: `ReliabilityEffects.kt:116-119`, `LinkCheckScreen.kt:124-126`, `SettingsScreen.kt:1059-1061`, `ReliabilityDialogs.kt:403-405`; GPS संग्रह: `LocationSource.kt:71-75,127-161` | **लाइव GPS ट्रिप** शुरू करना और अभिभावकों को सटीक बस लोकेशन भेजना। (Manual mode ट्रिप इसके बिना भी चलती है: `TripConsentScreen.kt:159-160`।) | क्रैश नहीं होता। GPS ट्रिप शुरू नहीं होती और `TripGateStep.PERMISSION_DENIED` स्क्रीन दिखती है (`TripConsentScreen.kt:125-128,211-228`) जिसमें **Open App Settings**, **Retry**, और **Back** बटन हैं। ट्रिप के बीच में अनुमति हटने पर `SecurityException` पकड़कर `LOCATION_PERMISSION_REVOKED` लॉग होता है और `GPS_WEAK` दिखता है, कोई spin-loop नहीं (`LocationSource.kt:91-101,162-171`)। |
| 4 | `android.permission.ACCESS_COARSE_LOCATION` | `AndroidManifest.xml:8` | Runtime (Dangerous) | `ACCESS_FINE_LOCATION` के साथ ही माँगी जाती है: `TripConsentScreen.kt:184-189` (`RequestMultiplePermissions`). | Android 12+ पर `ACCESS_FINE_LOCATION` माँगने के लिए सिस्टम आवश्यकता | यदि उपयोगकर्ता **केवल Approximate (Coarse)** अनुमति देता है और Precise (Fine) नहीं देता, तो `fineGranted == false` होने पर ऐप क्रैश नहीं होता और `TripGateStep.PERMISSION_DENIED` पर रोकता है (`TripConsentScreen.kt`) — वहाँ T17 की 3-state जाँच (`PermissionDeniedReason.LOCATION_COARSE_ONLY`) के तहत अलग **"Precise Location Is Turned Off / Use precise location"** मार्गदर्शन तथा **Open App Settings / Retry / Back** बटन दिखते हैं। |
| 5 | `android.permission.FOREGROUND_SERVICE` | `AndroidManifest.xml:9` | Install-time (Normal) | `BusTripForegroundService.kt:107-116,209-226` (केवल सक्रिय GPS ट्रिप में `TripStateMachine.kt:383`) | सक्रिय GPS ट्रिप के दौरान ऐप के पीछे होने या स्क्रीन बंद होने पर निरंतर ट्रिप नोटिफिकेशन व सेवा चलाना | Runtime prompt नहीं होता। Android द्वारा सेवा शुरू करने में अपवाद आने पर `FGS_START_FAILED` गैर-घातक रूप से लॉग होता है (`BusTripForegroundService.kt:117-126,216-225`)। |
| 6 | `android.permission.FOREGROUND_SERVICE_LOCATION` | `AndroidManifest.xml:10` | Install-time (Normal, API 34+ FGS type) | `AndroidManifest.xml:44-47` (`foregroundServiceType="location"`) और `BusTripForegroundService.kt:108-113` (`ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION`) | Android 14+ पर `location` प्रकार की foreground service चलाकर लाइव GPS ट्रिप जारी रखना | Runtime prompt नहीं होता। केवल तब शुरू होती है जब `TripConsentFlowScreen` में सहमति व `ACCESS_FINE_LOCATION` मिल चुका हो और `tripMode == GPS` हो। |
| 7 | `android.permission.POST_NOTIFICATIONS` | `AndroidManifest.xml:11` | Runtime (Dangerous, API 33+) | `TripConsentScreen.kt:97-99,129-132,164-165,196-209,216-217`; स्थिति जाँच: `LinkCheckScreen.kt:129-131`, `SettingsScreen.kt:1064-1066`, `ReliabilityDialogs.kt:408-410`; नोटिफिकेशन चैनल/बिल्ड: `BusTripForegroundService.kt:140-200` | Android 13+ पर लाइव ट्रिप के दौरान स्थायी नोटिफिकेशन और उसका **Stop** बटन दिखना | Android 13+ पर यदि मना कर दिया जाए, तो क्रैश नहीं होता; `TripConsentScreen.kt:115-117` ट्रिप शुरू होने से पहले `TripGateStep.PERMISSION_DENIED` स्क्रीन दिखाता है (**Open App Settings / Retry / Back**)। Android 12 या पुराने संस्करणों पर यह जाँच स्किप होती है (`Build.VERSION.SDK_INT >= TIRAMISU`)। |
| 8 | `com.google.android.gms.permission.AD_ID` | `AndroidManifest.xml:12` | Install-time (Play Services) | Google Mobile Ads SDK द्वारा उपयोग (`AdManager.kt:74`, `BannerAd.kt:128`, `TransportAdsConfig.kt:31-65`). Manifest में `DELAY_APP_MEASUREMENT_INIT = "true"` सेट है (`AndroidManifest.xml:28-30`)। | `FREE` / `OVER_LIMIT` वाहनों पर विज्ञापन (जब `plan_gating_enabled = true`, `ads_enabled_transport = true`, और UMP consent मिला हो) | `plan_gating_enabled = false` (डिफ़ॉल्ट), `ads_enabled_transport = false`, या `PAID` वाहन पर `MobileAds.initialize` / UMP कॉल ही नहीं होते (`PlanAndAdsCoordinator.kt:180-182`, `TransportAdsPolicy.kt:78-89`)। UMP consent न मिलने पर विज्ञापन अनुरोध नहीं जाते और rewarded gate `FAIL_OPEN_ALLOWED` हो जाता है (`TransportAdsPolicy.kt:175-183`)। |

---

## 2. लोकेशन और Foreground Service सुरक्षा जाँच

- **Manifest घोषणा (`app/src/main/AndroidManifest.xml:44-47`):**
  - Service: `.location.BusTripForegroundService`
  - `android:exported="false"` (बाहरी ऐप्स इसे शुरू नहीं कर सकते)
  - `android:foregroundServiceType="location"`
- **`ACCESS_BACKGROUND_LOCATION` नहीं है:** ऐप कभी भी "Allow all the time" लोकेशन नहीं माँगता। `TripConsentScreen` का संदेश `"While using the app"` के लिए मार्गदर्शन करता है (`values/strings.xml:169`, `values-hi/strings.xml:168`)।
- **सेवा केवल सक्रिय GPS ट्रिप के दौरान चलती है:**
  - `TripStateMachine.startTrip` (`TripStateMachine.kt:251-311`) में `TripMode.MANUAL` होने पर `BusTripForegroundService` और `locationCollector` **शुरू नहीं होते**।
  - `TripMode.GPS` होने पर ही `onStartPlatformService` कॉल होता है (`TripStateMachine.kt:383`)।
  - ट्रिप समाप्त/रद्द होने पर `TripStateMachine.endTrip` (`TripStateMachine.kt:988-997`) **पहले** `locationJob` व `autoEndWatchdogJob` रद्द करता है और `onStopPlatformService()` कॉल करता है, **उसके बाद** `repo.endTrip(...)` लिखता है।
  - नोटिफिकेशन के **Stop** बटन (`ACTION_STOP_TRIP`, `BusTripForegroundService.kt:96-100`) पर `TripControllerRegistry.requestStopFromNotification`, `stopForegroundCompat()`, और `stopSelf()` चलता है।
- **Force-stop / Reboot पर व्यवहार:**
  - `BusTripForegroundService.onStartCommand` `START_NOT_STICKY` लौटाता है (`BusTripForegroundService.kt:100,127`), इसलिए सिस्टम बंद होने या फ़ोन रीस्टार्ट पर सेवा अपने-आप दोबारा शुरू नहीं होती।
  - सक्रिय ट्रिप की स्थिति DataStore (`bus_trip_budget`) में `PersistedActiveTrip` के रूप में रहती है (`SharedWriteBudget.kt:24-36,120-187`)। ऐप दोबारा खुलने पर `TripRecoveryCard` (**Resume trip** / **End now**) दिखता है (`ReliabilityDialogs.kt:77-120`, `TripStateMachine.kt:188-213,394-420`)।
- **बैटरी ऑप्टिमाइज़ेशन (Play-अनुपालक):**
  - ऐप `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` **नहीं माँगता**।
  - केवल सूचनात्मक कार्ड/सेटिंग रो है जो `Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS` खोलती है (fallback: app details settings; `ReliabilityDialogs.kt:321-330`)।

---

## 3. Play Console में घोषणा के लिए ज़रूरी बातें

### कोड से सत्यापित तथ्य
1. **Prominent Disclosure (लोकेशन):** ट्रिप शुरू होने से पहले `TripConsentFlowScreen` स्पष्ट रूप से दिखाता है कि कौन-सा डेटा साझा होता है, क्या साझा नहीं होता, और ट्रिप बंद करने पर साझा होना कैसे रुकता है (`TripConsentScreen.kt:248-392`)।
2. **Location FGS वीडियो डेमो के लिए प्रवाह:** Consent स्क्रीन → Location Permission (`While using the app`) → Notification Permission (Android 13+) → Start Trip → स्थायी नोटिफिकेशन और Stop बटन → End Trip (नोटिफिकेशन हटना व `busLive` में `lat`/`lng` `FieldValue.delete()`)।
3. **Foreground Service प्रकार:** केवल `location` (कोई `dataSync`, `mediaPlayback`, या अन्य प्रकार नहीं)।
4. **AD_ID और विज्ञापन:** `DELAY_APP_MEASUREMENT_INIT = "true"` सेट है; `AdManager.kt:69-72` में `TAG_FOR_CHILD_DIRECTED_TREATMENT_FALSE` और `MAX_AD_CONTENT_RATING_G` सेट है; `ConsentManager.kt:78` में `setTagForUnderAgeOfConsent(false)` सेट है।

### Owner द्वारा पुष्टि की जाने वाली बातें
- **`location` Foreground Service declaration स्वीकृति व डेमो वीडियो अपलोड:** `[OWNER TO CONFIRM — Play Console / Play नीति पन्ने पर देखें]`
- **Advertising ID (`AD_ID`) declaration (Play Console → App content → Advertising ID):** `[OWNER TO CONFIRM — Play Console / Play नीति पन्ने पर देखें]` (ध्यान दें: रिलीज बिल्ड में `ADMOB_APP_ID_TRANSPORT` खाली होने पर विज्ञापन निष्क्रिय रहते हैं, लेकिन `AD_ID` permission manifest में मौजूद है।)
- **Target audience & Families policy (यह ड्राइवर/स्टाफ़ ऐप है, बच्चों के लिए नहीं):** `[OWNER TO CONFIRM — Play Console / Play नीति पन्ने पर देखें]`
- **Privacy Policy URL, Terms URL, Location Notice URL, और Support Email लाइव होना:** अभी `app/build.gradle.kts:27-30` में डिफ़ॉल्ट खाली हैं; Remote Config से भरने होंगे (`AppConfigManager.kt:41-44`)। `[OWNER TO CONFIRM — Play Console / Play नीति पन्ने पर देखें]`
- **Android 13+ `POST_NOTIFICATIONS` अस्वीकार करने पर व्यवहार:** वर्तमान में `TripConsentScreen.kt:115-117` नोटिफिकेशन मना होने पर GPS ट्रिप शुरू नहीं होने देता ताकि ड्राइवर को लाइव शेयरिंग का स्पष्ट संकेत रहे। Play समीक्षा में यह स्वीकार्य है या वैकल्पिक रखना बेहतर होगा: `[OWNER TO CONFIRM — Play Console / Play नीति पन्ने पर देखें]`
- **Coarse-only (Approximate) लोकेशन अस्वीकृति:** वर्तमान में ऐप सटीक बस पिन के लिए `ACCESS_FINE_LOCATION` माँगता है। Play की location minimization नीति के अनुसार उपयुक्तता: `[OWNER TO CONFIRM — Play Console / Play नीति पन्ने पर देखें]`
