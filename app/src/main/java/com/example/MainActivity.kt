package com.example

import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.ads.AdScreenSurface
import com.example.ads.TransportAdsConfig
import com.example.ads.TransportAdsPolicy
import com.example.ads.TransportBannerSlot
import com.example.data.AccountDeletionState
import com.example.data.AppLanguage
import com.example.data.DataSourceKind
import com.example.data.DataSourcePolicy
import com.example.data.DebugCrashBridgeHost
import com.example.data.DriverPreferences
import com.example.data.FirebaseRuntime
import com.example.data.GoogleAuthHelper
import com.example.data.TripLifecyclePhase
import com.example.domain.BoardingStateMachine
import com.example.model.RouteShift
import com.example.model.TripMode
import com.example.ui.LocalAppStrings
import com.example.ui.OrgJoinViewModel
import com.example.ui.ProvideAppLanguage
import com.example.ui.TransportViewModel
import com.example.ui.components.AppLockGateScreen
import com.example.ui.components.GlobalReportProblemDialogHost
import com.example.ui.components.LocalReportProblemOpener
import com.example.ui.components.NetworkConnectivityEffect
import com.example.ui.components.TransportBackdrop
import com.example.ui.components.WindowSecurityEffect
import com.example.ui.components.buildSupportReportFromApp
import com.example.ui.components.canResumeTripImmediately
import com.example.ui.components.classifyBannerFeedback
import com.example.ui.components.openBatteryOptimizationSettings
import com.example.ui.design.FeedbackHost
import com.example.ui.design.FeedbackKind
import com.example.ui.design.LocalFeedbackController
import com.example.ui.design.LocalVibrationEnabled
import com.example.ui.design.MainNavTab
import com.example.ui.design.TripHubScreen
import com.example.ui.design.TransportFiveTabBottomBar
import com.example.ui.design.UiPreferencesStore
import com.example.ui.design.rememberFeedbackController
import com.example.ui.design.rememberVibrationEnabled
import com.example.ui.design.transportEnterTransition
import com.example.ui.design.transportExitTransition
import com.example.ui.design.transportPopEnterTransition
import com.example.ui.design.transportPopExitTransition
import com.example.ui.design.DesignMotion
import com.example.ui.design.DesignSpacing
import com.example.ui.screens.AddBusScreen
import com.example.ui.screens.AllStudentsScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.BoardingScreen
import com.example.ui.screens.DriverAiHelperScreen
import com.example.ui.screens.DriverMessengerScreen
import com.example.ui.screens.DriverUserProfileScreen
import com.example.ui.screens.EndOfTripSummaryScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LinkCheckScreen
import com.example.ui.screens.OrgJoinScreen
import com.example.ui.screens.RunningTripScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.StopDetailScreen
import com.example.ui.screens.TripConsentFlowScreen
import com.example.ui.screens.TripHistoryDetailScreen
import com.example.ui.screens.TripHistoryScreen
import com.example.ui.screens.WaitingApprovalScreen
import com.example.ui.theme.LocalMotionPolicy
import com.example.ui.theme.SchoolTransportTheme
import java.util.Locale
import kotlinx.coroutines.withTimeoutOrNull

internal const val STARTUP_AUTO_SIGN_IN_TIMEOUT_MS = 4_000L

internal suspend fun runStartupAutoSignInWithTimeout(
    timeoutMs: Long = STARTUP_AUTO_SIGN_IN_TIMEOUT_MS,
    shouldAttemptSignIn: Boolean = true,
    attemptSignIn: suspend () -> Boolean,
    onFinished: () -> Unit
): Boolean? {
    return try {
        if (shouldAttemptSignIn) {
            withTimeoutOrNull(timeoutMs) {
                attemptSignIn()
            }
        } else {
            null
        }
    } finally {
        onFinished()
    }
}

object AppRoutes {
    const val HOME = "home"
    const val TRIP_HUB = "trip_hub"
    const val STUDENTS = "students"
    const val SETTINGS = "settings"
    const val ORG_JOIN = "org_join"
    const val ORG_WAITING = "org_waiting"
    const val ADD_BUS = "add_bus"
    const val LINK_CHECK = "link_check"
    const val STOP_DETAIL = "stop_detail/{routeIndex}/{stopOrder}"
    const val TRIP_CONSENT = "trip_consent/{busKey}/{shift}?resume={resume}"
    const val TRIP_RUNNING = "trip_running"
    const val BOARDING_BASE = "boarding"
    const val BOARDING = "boarding?stopOrder={stopOrder}"
    const val TRIP_SUMMARY = "trip_summary"
    const val TRIP_HISTORY = "trip_history"
    const val TRIP_HISTORY_DETAIL = "trip_history_detail"
    const val MESSENGER = "driver_messenger"
    const val AI_HELPER = "driver_ai_helper"
    const val USER_PROFILE = "driver_user_profile"

    fun stopDetail(routeIndex: Int, stopOrder: Int): String =
        "stop_detail/$routeIndex/$stopOrder"

    fun tripConsent(busKey: String, shift: RouteShift, resume: Boolean = false): String =
        "trip_consent/${Uri.encode(busKey)}/${shift.name}?resume=$resume"

    fun boarding(stopOrder: Int? = null): String =
        if (stopOrder != null) "$BOARDING_BASE?stopOrder=$stopOrder" else BOARDING_BASE
}

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        DebugCrashBridgeHost.installIfDebug(applicationContext)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val viewModel: TransportViewModel = viewModel(
                factory = androidx.lifecycle.viewmodel.viewModelFactory {
                    initializer { TransportViewModel(applicationContext) }
                }
            )
            val orgJoinViewModel: OrgJoinViewModel = viewModel(
                factory = androidx.lifecycle.viewmodel.viewModelFactory {
                    initializer { OrgJoinViewModel(applicationContext) }
                }
            )
            SchoolTransportRoot(
                activity = this,
                viewModel = viewModel,
                orgJoinViewModel = orgJoinViewModel
            )
        }
    }
}

@Composable
private fun SchoolTransportRoot(
    activity: FragmentActivity,
    viewModel: TransportViewModel,
    orgJoinViewModel: OrgJoinViewModel
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val prefs by viewModel.prefsState.collectAsStateWithLifecycle()
    val config by viewModel.configState.collectAsStateWithLifecycle()
    val session by viewModel.session.collectAsStateWithLifecycle()
    val dataState by viewModel.dataState.collectAsStateWithLifecycle()
    val selectedBus by viewModel.selectedBus.collectAsStateWithLifecycle()
    val isAppUnlocked by viewModel.isAppUnlocked.collectAsStateWithLifecycle()
    val addBusState by viewModel.addBusState.collectAsStateWithLifecycle()
    val bannerMessage by viewModel.bannerMessage.collectAsStateWithLifecycle()
    val isUnlinking by viewModel.isUnlinking.collectAsStateWithLifecycle()
    val deletionState by viewModel.deletionState.collectAsStateWithLifecycle()
    val tripState by viewModel.tripState.collectAsStateWithLifecycle()
    val otherDriverRunningTrip by viewModel.otherDriverRunningTrip.collectAsStateWithLifecycle()
    val isCheckingLiveConflict by viewModel.isCheckingLiveConflict.collectAsStateWithLifecycle()
    val isNetworkOnline by viewModel.isNetworkOnline.collectAsStateWithLifecycle()
    val boardingScreenState by viewModel.boardingScreenState.collectAsStateWithLifecycle()
    val boardingDiagnostics by viewModel.boardingDiagnostics.collectAsStateWithLifecycle()
    val tripHistoryDiagnostics by viewModel.tripHistoryDiagnostics.collectAsStateWithLifecycle()
    val historyState by viewModel.historyState.collectAsStateWithLifecycle()
    val selectedHistoryTrip by viewModel.selectedHistoryTrip.collectAsStateWithLifecycle()
    val endSummaryToDisplay by viewModel.endSummaryToDisplay.collectAsStateWithLifecycle()
    val isFinishingTripFromScreen by viewModel.isFinishingTripFromScreen.collectAsStateWithLifecycle()
    val isRetryingEndSync by viewModel.isRetryingEndSync.collectAsStateWithLifecycle()
    val accessState by viewModel.accessState.collectAsStateWithLifecycle()
    val planAndAdsState by viewModel.planCoordinator.uiState.collectAsStateWithLifecycle()
    val orgJoinState by orgJoinViewModel.uiState.collectAsStateWithLifecycle()
    val initialJoinRoute by orgJoinViewModel.shouldOpenInitialJoinOrWaiting.collectAsStateWithLifecycle()
    var isAppForeground by remember { mutableStateOf(false) }

    // Foreground-only listener lifecycle
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    isAppForeground = true
                    viewModel.onForegroundChanged(true)
                }
                Lifecycle.Event.ON_STOP -> {
                    isAppForeground = false
                    viewModel.onForegroundChanged(false)
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Observe Firebase Auth session changes
    val firebaseAuth = remember(context) { FirebaseRuntime.authOrNull(context) }
    val firebaseUser by GoogleAuthHelper.authStateFlow(firebaseAuth)
        .collectAsStateWithLifecycle(initialValue = firebaseAuth?.currentUser)

    LaunchedEffect(firebaseUser) {
        val user = firebaseUser
        viewModel.updateFirebaseSession(
            uid = user?.uid,
            displayName = user?.displayName,
            email = user?.email
        )
    }

    // Non-blocking silent auto sign-in on startup
    var isCheckingAutoSignIn by remember { mutableStateOf(firebaseAuth != null && firebaseAuth.currentUser == null) }
    LaunchedEffect(Unit) {
        runStartupAutoSignInWithTimeout(
            shouldAttemptSignIn = firebaseAuth != null && firebaseAuth.currentUser == null,
            attemptSignIn = { GoogleAuthHelper.attemptAutoSignIn(context) },
            onFinished = { isCheckingAutoSignIn = false }
        )
    }

    val isDemoSession = DataSourcePolicy.isDemoSessionActive(
        useFirestoreDataSource = config.useFirestoreDataSource,
        isDemoGuest = session.isDemoGuest
    )
    val isDemoActive = isDemoSession || dataState.diagnostics.dataSourceKind == DataSourceKind.DEMO

    LaunchedEffect(
        session.uid,
        session.displayName,
        session.email,
        isDemoSession,
        config.effectiveJoinRequestedRole,
        config.effectiveJoinRoleMode,
        config.isSetupIncomplete,
        isAppForeground
    ) {
        orgJoinViewModel.syncEnvironment(
            uid = session.uid,
            displayName = session.displayName,
            email = session.email,
            useFirestoreDataSource = !isDemoSession,
            remoteJoinRequestedRole = config.effectiveJoinRequestedRole,
            foreground = isAppForeground,
            remoteJoinRoleMode = config.effectiveJoinRoleMode,
            isSetupIncomplete = config.isSetupIncomplete
        )
    }

    LaunchedEffect(orgJoinViewModel, viewModel) {
        viewModel.pendingJoinCleanupHook = { delUid ->
            orgJoinViewModel.cleanupPendingRequestsForAccountDeletion(delUid)
        }
        viewModel.memberActiveCheckHook = { orgId, uid ->
            orgJoinViewModel.checkMemberActiveOnce(orgId, uid)
        }
        viewModel.activeOrgIdProviderHook = {
            val js = orgJoinViewModel.uiState.value
            js.selectedMembership?.orgId ?: js.waitingOrgId ?: js.activePendingOrRejectedRequest?.orgId
        }
        viewModel.onSessionWipedHook = {
            orgJoinViewModel.wipeOnSignOut()
        }
        orgJoinViewModel.onOrgSwitchedHook = {
            viewModel.clearCachesOnOrgSwitch()
        }
    }

    val isHindiLocale = remember(prefs.language, context) {
        when (prefs.language) {
            AppLanguage.ENGLISH -> false
            AppLanguage.HINDI -> true
            AppLanguage.SYSTEM -> {
                val loc = context.resources.configuration.locales[0] ?: Locale.getDefault()
                loc.language.equals("hi", ignoreCase = true)
            }
        }
    }
    val regionalCode by UiPreferencesStore.rememberRegionalLangCode(context)
    val tallIndicScripts = setOf("hi", "mr", "gu", "bn", "ta", "te", "kn", "ml", "pa", "or", "as", "ur")
    val isTallScript = isHindiLocale || regionalCode in tallIndicScripts
    var vibrationEnabled by rememberVibrationEnabled(context)
    val feedbackController = rememberFeedbackController()
    var showGlobalReportDialog by remember { mutableStateOf(false) }
    var measuredBottomBarHeightPx by remember { mutableStateOf(0) }

    @OptIn(ExperimentalComposeUiApi::class)
    SchoolTransportTheme(themeMode = prefs.themeMode, isHindi = isTallScript) {
        Box(modifier = Modifier.fillMaxSize().semantics { testTagsAsResourceId = true }) {
        ProvideAppLanguage(language = prefs.language, regionalCode = regionalCode) {
            CompositionLocalProvider(
                LocalFeedbackController provides feedbackController,
                LocalVibrationEnabled provides vibrationEnabled,
                com.example.ui.design.LocalDriverDisplayName provides session.displayName.orEmpty(),
                LocalReportProblemOpener provides { showGlobalReportDialog = true }
            ) {
                val strings = LocalAppStrings.current
                WindowSecurityEffect(activity = activity)
                NetworkConnectivityEffect(
                    enabled = session.uid.isNotBlank() && isAppForeground && !isDemoSession
                ) { becameOnline ->
                    if (becameOnline) {
                        val pendingTotal = boardingDiagnostics.pendingCount + tripHistoryDiagnostics.pendingTripsCount
                        viewModel.onForegroundChanged(true)
                        if (dataState.failure != null) viewModel.retrySync()
                        if (pendingTotal > 0) {
                            feedbackController.showInfo(
                                strings.str(R.string.feedback_back_online_syncing),
                                isCritical = false
                            )
                        }
                    } else {
                        viewModel.refreshNetworkConnectivity()
                    }
                }
                LaunchedEffect(bannerMessage) {
                    val msg = bannerMessage
                    if (!msg.isNullOrBlank()) {
                        val kind = classifyBannerFeedback(
                            message = msg,
                            offlineEndMessage = strings.str(R.string.trip_ended_offline_banner),
                            autoEndedMessage = strings.str(R.string.trip_auto_ended_banner),
                            offlineQueuedMessage = strings.str(R.string.feedback_offline_queued)
                        )
                        when (kind) {
                            FeedbackKind.ERROR -> feedbackController.showError(msg, isCritical = true)
                            FeedbackKind.INFO -> feedbackController.showInfo(msg, isCritical = true)
                            else -> feedbackController.showSuccess(msg, isCritical = true)
                        }
                        viewModel.dismissBanner()
                    }
                }

                if (session.uid.isBlank()) {
                    AuthScreen(
                        isCheckingAutoSignIn = isCheckingAutoSignIn,
                        useFirestoreDataSource = config.useFirestoreDataSource,
                        isSetupIncomplete = config.isSetupIncomplete,
                        onFirebaseSignInSuccess = {
                            val user = firebaseAuth?.currentUser
                            viewModel.updateFirebaseSession(
                                uid = user?.uid,
                                displayName = user?.displayName,
                                email = user?.email
                            )
                        },
                        onEnterDemoMode = { viewModel.enterDemoMode() }
                    )
                } else if (prefs.appLockEnabled && !isAppUnlocked) {
                    AppLockGateScreen(
                        activity = activity,
                        onUnlocked = { viewModel.markAppUnlocked() }
                    )
                } else {
                    val navController = rememberNavController()
                    val backStackEntry by navController.currentBackStackEntryAsState()
                    val currentRoute = backStackEntry?.destination?.route ?: AppRoutes.HOME
                    val showFloatingBar = currentRoute in setOf(
                        AppRoutes.HOME,
                        AppRoutes.TRIP_HUB,
                        AppRoutes.STUDENTS,
                        AppRoutes.TRIP_HISTORY,
                        AppRoutes.SETTINGS
                    )
                    val selectedTab = when (currentRoute) {
                        AppRoutes.TRIP_HUB -> MainNavTab.TRIP
                        AppRoutes.STUDENTS -> MainNavTab.CHILDREN
                        AppRoutes.TRIP_HISTORY -> MainNavTab.HISTORY
                        AppRoutes.SETTINGS -> MainNavTab.SETTINGS
                        else -> MainNavTab.HOME
                    }

                    LaunchedEffect(initialJoinRoute) {
                        when (initialJoinRoute) {
                            "waiting" -> {
                                orgJoinViewModel.consumeInitialAutoRoute()
                                navController.navigate(AppRoutes.ORG_WAITING) {
                                    launchSingleTop = true
                                }
                            }
                            "join" -> {
                                orgJoinViewModel.consumeInitialAutoRoute()
                                navController.navigate(AppRoutes.ORG_JOIN) {
                                    launchSingleTop = true
                                }
                            }
                        }
                    }

                    val navigateAddBusGated: () -> Unit = {
                        if (orgJoinState.hasActiveMembership) {
                            viewModel.resetAddBusState()
                            orgJoinViewModel.clearBusGateError()
                            navController.navigate(AppRoutes.ADD_BUS)
                        } else {
                            navController.navigate(AppRoutes.ORG_JOIN) {
                                launchSingleTop = true
                            }
                        }
                    }

                    val adSurface = if (deletionState !is AccountDeletionState.Idle) {
                        AdScreenSurface.SETTINGS_DELETE_ACCOUNT
                    } else {
                        mapRouteToAdSurface(currentRoute)
                    }
                    val consentOk = planAndAdsState.consentState.canRequestAds || planAndAdsState.isDemoMode
                    val isBannerShown = TransportAdsPolicy.shouldShowBanner(
                        plan = planAndAdsState.resolvedPlan,
                        config = planAndAdsState.effectiveConfig,
                        consentCanRequestAds = consentOk,
                        units = TransportAdsConfig.current(),
                        surface = adSurface,
                        isTripRunning = tripState.isTripActiveOrStarting
                    )

                    LaunchedEffect(
                        isAppForeground,
                        session.uid,
                        isAppUnlocked,
                        planAndAdsState.resolvedPlan.effectiveTier,
                        planAndAdsState.effectiveConfig.planGatingEnabled
                    ) {
                        if (isAppForeground && session.uid.isNotBlank() && isAppUnlocked) {
                            viewModel.planCoordinator.onActivityForeground(activity, adSurface)
                        }
                    }

                    val motion = LocalMotionPolicy.current
                    val slidePx = with(LocalDensity.current) { DesignMotion.screenSlideOffset.roundToPx() }
                    val navigateToTab: (MainNavTab) -> Unit = { tab ->
                        if (tab == MainNavTab.TRIP && tripState.isTripActiveOrStarting) {
                            navController.navigate(AppRoutes.TRIP_RUNNING) {
                                launchSingleTop = true
                            }
                        } else {
                            if (tab == MainNavTab.HISTORY) {
                                viewModel.openTripHistory()
                            }
                            val dest = when (tab) {
                                MainNavTab.HOME -> AppRoutes.HOME
                                MainNavTab.TRIP -> AppRoutes.TRIP_HUB
                                MainNavTab.CHILDREN -> AppRoutes.STUDENTS
                                MainNavTab.HISTORY -> AppRoutes.TRIP_HISTORY
                                MainNavTab.SETTINGS -> AppRoutes.SETTINGS
                            }
                            navController.navigate(dest) {
                                popUpTo(AppRoutes.HOME) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        }
                    }

                    TransportBackdrop(modifier = Modifier.fillMaxSize()) {
                        Scaffold(
                            containerColor = Color.Transparent,
                            bottomBar = {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .onGloballyPositioned { coords ->
                                            measuredBottomBarHeightPx = coords.size.height
                                        },
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    if (isBannerShown) {
                                        TransportBannerSlot(
                                            resolvedPlan = planAndAdsState.resolvedPlan,
                                            config = planAndAdsState.effectiveConfig,
                                            consentCanRequestAds = consentOk,
                                            surface = adSurface,
                                            isTripRunning = tripState.isTripActiveOrStarting,
                                            isDemoMode = planAndAdsState.isDemoMode,
                                            modifier = if (!showFloatingBar) Modifier.navigationBarsPadding() else Modifier
                                        )
                                    }
                                    if (showFloatingBar) {
                                        TransportFiveTabBottomBar(
                                            selectedTab = selectedTab,
                                            isTripActive = tripState.isTripActiveOrStarting,
                                            onSelectTab = navigateToTab
                                        )
                                    }
                                }
                            }
                        ) { innerPadding ->
                            val nonTabbedBannerPad = if (isBannerShown && !showFloatingBar) {
                                innerPadding.calculateBottomPadding()
                            } else {
                                0.dp
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(bottom = nonTabbedBannerPad)
                            ) {
                                NavHost(
                                    navController = navController,
                                    startDestination = AppRoutes.HOME,
                                    enterTransition = { transportEnterTransition(motion.reduceMotion, slidePx) },
                                    exitTransition = { transportExitTransition(motion.reduceMotion, slidePx) },
                                    popEnterTransition = { transportPopEnterTransition(motion.reduceMotion, slidePx) },
                                    popExitTransition = { transportPopExitTransition(motion.reduceMotion, slidePx) }
                                ) {
                                    composable(AppRoutes.HOME) {
                                        val isDemoHome = isDemoActive
                                        val recovery = tripState.unclosedTripRecovery
                                        val recoveryBus = recovery?.let { rec -> dataState.buses.firstOrNull { it.busKey == rec.busKey } }
                                        var batteryGuideSeen by UiPreferencesStore.rememberBooleanPref(
                                            DriverPreferences.KEY_BATTERY_OPT_GUIDE_SEEN, false, context
                                        )
                                        val bus = selectedBus
                                        val showBatteryGuide = bus != null && !isDemoHome &&
                                            session.uid.isNotBlank() && session.uid in bus.driverUids &&
                                            !tripState.isTripActiveOrStarting &&
                                            planAndAdsState.resolvedPlan.tripMode == TripMode.GPS &&
                                            !batteryGuideSeen && !viewModel.isIgnoringBatteryOptimizations()
                                        HomeScreen(
                                            dataState = dataState,
                                            selectedBus = bus,
                                            isDemoSource = isDemoHome,
                                            onSelectBus = { viewModel.selectBus(it) },
                                            onNavigateAddBus = navigateAddBusGated,
                                            onOpenStop = { routeIdx, stopOrder ->
                                                navController.navigate(AppRoutes.stopDetail(routeIdx, stopOrder))
                                            },
                                            onRetry = { viewModel.retrySync() },
                                            onRetryBoardingSync = { viewModel.retryBoardingSync() },
                                            onOpenLinkCheck = { navController.navigate(AppRoutes.LINK_CHECK) },
                                        onDismissRemovedNotice = { viewModel.dismissRemovedBusNotice() },
                                        currentUid = session.uid,
                                        tripState = tripState,
                                        otherDriverRunningTrip = otherDriverRunningTrip,
                                        isCheckingLiveConflict = isCheckingLiveConflict,
                                        isNetworkOnline = isNetworkOnline,
                                        onStartTripClick = { bus, shift ->
                                            viewModel.prepareStartTrip(bus, shift) {
                                                navController.navigate(AppRoutes.tripConsent(bus.busKey, shift))
                                            }
                                        },
                                        onViewRunningTrip = {
                                            navController.navigate(AppRoutes.TRIP_RUNNING)
                                        },
                                        onRecoverInterruptedTrip = {
                                            viewModel.recoverInterruptedTrip(
                                                onlineMessage = strings.str(R.string.trip_ended_banner),
                                                offlineQueuedMessage = strings.str(R.string.trip_ended_offline_banner)
                                            )
                                        },
                                        onResumeInterruptedTrip = if (recovery != null && recoveryBus != null) {
                                            {
                                                if (canResumeTripImmediately(context, isDemoHome, recovery.tripMode)) {
                                                    viewModel.resumeInterruptedTrip(
                                                        bus = recoveryBus, shift = recovery.shift,
                                                        onResumed = {
                                                            feedbackController.showSuccess(strings.str(R.string.feedback_trip_resumed), isCritical = true)
                                                            navController.navigate(AppRoutes.TRIP_RUNNING)
                                                        },
                                                        onExpiredEnded = {
                                                            feedbackController.showInfo(strings.str(R.string.trip_auto_ended_banner), isCritical = true)
                                                        }
                                                    )
                                                } else {
                                                    navController.navigate(AppRoutes.tripConsent(recoveryBus.busKey, recovery.shift, resume = true))
                                                }
                                            }
                                        } else null,
                                        isRetryingEndSync = isRetryingEndSync,
                                        onRetryPermanentEndSync = {
                                            viewModel.retryPermanentEndTripSync(
                                                successMessage = strings.str(R.string.trip_end_retry_success),
                                                offlineQueuedMessage = strings.str(R.string.trip_ended_offline_banner),
                                                exhaustedMessage = strings.str(R.string.trip_end_retry_exhausted),
                                                failedMessage = strings.str(R.string.trip_end_permanent_error_title)
                                            )
                                        },
                                        showBatteryOptGuide = showBatteryGuide,
                                        onOpenBatterySettings = {
                                            batteryGuideSeen = true; UiPreferencesStore.setBatteryOptGuideSeen(context, true)
                                            openBatteryOptimizationSettings(context)
                                        },
                                        onDismissBatteryOptGuide = {
                                            batteryGuideSeen = true; UiPreferencesStore.setBatteryOptGuideSeen(context, true)
                                        },
                                        boardingDiagnostics = boardingDiagnostics,
                                        tripHistoryDiagnostics = tripHistoryDiagnostics,
                                        onOpenBoarding = {
                                            viewModel.openBoardingForSelectedBus()
                                            navController.navigate(AppRoutes.boarding())
                                        },
                                        onOpenTripHistory = {
                                            viewModel.openTripHistory()
                                            navController.navigate(AppRoutes.TRIP_HISTORY)
                                        },
                                        onOpenMessenger = {
                                            navController.navigate(AppRoutes.MESSENGER) { launchSingleTop = true }
                                        },
                                        onOpenAiHelper = {
                                            navController.navigate(AppRoutes.AI_HELPER) { launchSingleTop = true }
                                        },
                                        hasActiveOrgMembership = orgJoinState.hasActiveMembership,
                                        pendingOrgName = orgJoinState.activePendingOrRejectedRequest?.orgName
                                            ?.ifBlank { orgJoinState.waitingOrgName },
                                        onNavigateJoinOrg = {
                                            navController.navigate(AppRoutes.ORG_JOIN) {
                                                launchSingleTop = true
                                            }
                                        },
                                        onOpenWaitingStatus = {
                                            navController.navigate(AppRoutes.ORG_WAITING) {
                                                launchSingleTop = true
                                            }
                                        },
                                        accessState = accessState,
                                        onCheckAgainAccess = { viewModel.checkAccessAgain() },
                                        resolvedPlan = planAndAdsState.resolvedPlan,
                                        planGatingEnabled = planAndAdsState.effectiveConfig.planGatingEnabled,
                                        hasAdBannerBelow = isBannerShown,
                                        pendingRewardedGate = planAndAdsState.pendingGate,
                                        onWatchRewardedAd = {
                                            viewModel.planCoordinator.watchRewardedAdInGate(activity)
                                        },
                                        onContinueFailOpenGate = {
                                            viewModel.planCoordinator.continueFromFailOpenGate()
                                        },
                                        onDismissRewardedGate = {
                                            viewModel.planCoordinator.dismissRewardedGate()
                                        },
                                        lastTripSummary = historyState.trips.firstOrNull()
                                    )
                                }

                                composable(AppRoutes.TRIP_HUB) {
                                    TripHubScreen(
                                        selectedBus = selectedBus,
                                        isDemoSource = isDemoActive,
                                        currentUid = session.uid,
                                        tripState = tripState,
                                        otherDriverRunningTrip = otherDriverRunningTrip,
                                        isCheckingLiveConflict = isCheckingLiveConflict,
                                        isNetworkOnline = isNetworkOnline,
                                        resolvedPlan = planAndAdsState.resolvedPlan,
                                        planGatingEnabled = planAndAdsState.effectiveConfig.planGatingEnabled,
                                        hasAdBannerBelow = isBannerShown,
                                        pendingRewardedGate = planAndAdsState.pendingGate,
                                        onStartTripClick = { bus, shift ->
                                            viewModel.prepareStartTrip(bus, shift) {
                                                navController.navigate(AppRoutes.tripConsent(bus.busKey, shift))
                                            }
                                        },
                                        onViewRunningTrip = {
                                            navController.navigate(AppRoutes.TRIP_RUNNING)
                                        },
                                        onOpenBoarding = {
                                            viewModel.openBoardingForSelectedBus()
                                            navController.navigate(AppRoutes.boarding())
                                        },
                                        onGoHome = { navigateToTab(MainNavTab.HOME) },
                                        onWatchRewardedAd = {
                                            viewModel.planCoordinator.watchRewardedAdInGate(activity)
                                        },
                                        onContinueFailOpenGate = {
                                            viewModel.planCoordinator.continueFromFailOpenGate()
                                        },
                                        onDismissRewardedGate = {
                                            viewModel.planCoordinator.dismissRewardedGate()
                                        }
                                    )
                                }

                                composable(AppRoutes.STUDENTS) {
                                    AllStudentsScreen(
                                        selectedBus = selectedBus,
                                        isDemoSource = isDemoActive,
                                        onNavigateAddBus = navigateAddBusGated,
                                        hasActiveOrgMembership = orgJoinState.hasActiveMembership,
                                        onNavigateJoinOrg = {
                                            navController.navigate(AppRoutes.ORG_JOIN) {
                                                launchSingleTop = true
                                            }
                                        },
                                        hasAdBannerBelow = isBannerShown,
                                        isNetworkOnline = isNetworkOnline,
                                        onRetrySync = { viewModel.retrySync() },
                                        showTruncatedNotice = config.busContractV11Enabled && selectedBus?.childKeysTruncated == true,
                                        isLoading = dataState.isLoading, errorCode = dataState.diagnostics.errorCode ?: accessState.lastErrorCode,
                                        isPausedForAccess = accessState.isPausedForAccess, failureCode = dataState.failure?.code,
                                        pendingOrgName = orgJoinState.activePendingOrRejectedRequest?.orgName?.ifBlank { orgJoinState.waitingOrgName },
                                        onOpenWaitingStatus = { navController.navigate(AppRoutes.ORG_WAITING) { launchSingleTop = true } }
                                    )
                                }

                                composable(AppRoutes.SETTINGS) {
                                    SettingsScreen(
                                        session = session,
                                        prefs = prefs,
                                        config = config,
                                        selectedBus = selectedBus,
                                        isUnlinking = isUnlinking,
                                        deletionState = deletionState,
                                        onSetLanguage = { viewModel.setLanguage(it) },
                                        onSetThemeMode = { viewModel.setThemeMode(it) },
                                        onSetAppLock = { viewModel.setAppLockEnabled(it) },
                                        onNavigateAddBus = navigateAddBusGated,
                                        onSelfUnlinkCurrentBus = {
                                            viewModel.selfUnlinkSelectedBus(strings.str(R.string.bus_unlinked_success))
                                        },
                                        onOpenLinkCheck = { navController.navigate(AppRoutes.LINK_CHECK) },
                                        onSignOut = {
                                            orgJoinViewModel.wipeOnSignOut()
                                            viewModel.signOut()
                                        },
                                        onStartDeletion = { viewModel.startAccountDeletion() },
                                        onCompleteDeletionReauth = { token ->
                                            viewModel.completeDeletionReauth(token)
                                        },
                                        onResetDeletionState = { viewModel.resetDeletionState() },
                                        hasActiveOrgMembership = orgJoinState.hasActiveMembership,
                                        memberships = orgJoinState.userProfile.memberships,
                                        pendingRequests = orgJoinState.userProfile.pendingRequests,
                                        onNavigateJoinOrg = {
                                            navController.navigate(AppRoutes.ORG_JOIN) {
                                                launchSingleTop = true
                                            }
                                        },
                                        onOpenWaitingStatus = {
                                            navController.navigate(AppRoutes.ORG_WAITING) {
                                                launchSingleTop = true
                                            }
                                        },
                                        demoMembershipRemoved = accessState.demoMembershipRemoved,
                                        onSetDemoMembershipRemoved = { viewModel.setDemoMembershipRemoved(it) },
                                        hasAdBannerBelow = isBannerShown,
                                        isPrivacyOptionsRequired = planAndAdsState.consentState.isPrivacyOptionsRequired,
                                        onOpenAdPrivacyOptions = {
                                            viewModel.planCoordinator.showPrivacyOptionsForm(activity)
                                        },
                                        demoPlanGatingEnabled = planAndAdsState.demoPlanGatingOverride,
                                        onSetDemoPlanGatingEnabled = {
                                            viewModel.planCoordinator.setDemoPlanGatingOverride(it)
                                        },
                                        demoSimulateRewardedFailure = planAndAdsState.demoSimulateRewardedFailure,
                                        onSetDemoSimulateRewardedFailure = {
                                            viewModel.planCoordinator.setDemoSimulateRewardedFailure(it)
                                        },
                                        vibrationFeedbackEnabled = vibrationEnabled,
                                        onSetVibrationFeedback = { enabled ->
                                            vibrationEnabled = enabled
                                            UiPreferencesStore.saveVibrationEnabled(context, enabled)
                                        },
                                        onOpenUserProfile = {
                                            navController.navigate(AppRoutes.USER_PROFILE) { launchSingleTop = true }
                                        },
                                        onBuildSupportReport = {
                                            buildSupportReportFromApp(
                                                context, session, config, dataState.buses.size, selectedBus,
                                                tripState, boardingDiagnostics, tripHistoryDiagnostics,
                                                accessState, isNetworkOnline, strings.isHindi
                                            )
                                        }
                                    )
                                }

                                composable(AppRoutes.ORG_JOIN) {
                                    OrgJoinScreen(
                                        state = orgJoinState,
                                        onLookupCodeChange = { orgJoinViewModel.onLookupCodeChanged(it) },
                                        onFindSchool = { orgJoinViewModel.findSchoolByCode() },
                                        onConfirmSchool = { orgJoinViewModel.confirmLookedUpSchool() },
                                        onResetSchoolLookup = { orgJoinViewModel.resetSchoolLookup() },
                                        onFormChange = { fullName, phone, role, note ->
                                            orgJoinViewModel.onJoinFormChanged(fullName, phone, role, note)
                                        },
                                        onSubmitJoinRequest = {
                                            val orgName = orgJoinState.lookedUpOrg?.orgName.orEmpty()
                                            orgJoinViewModel.submitJoinRequest {
                                                viewModel.showBanner(
                                                    strings.str(R.string.banner_join_request_sent, orgName)
                                                )
                                                navController.navigate(AppRoutes.ORG_WAITING) {
                                                    popUpTo(AppRoutes.ORG_JOIN) { inclusive = true }
                                                    launchSingleTop = true
                                                }
                                            }
                                        },
                                        onInviteInputsChange = { sCode, iCode ->
                                            orgJoinViewModel.onInviteInputsChanged(sCode, iCode)
                                        },
                                        onRedeemInviteCode = {
                                            orgJoinViewModel.redeemInviteCode { mem ->
                                                viewModel.showBanner(
                                                    strings.str(
                                                        R.string.banner_joined_school,
                                                        mem.orgName.ifBlank { mem.orgId }
                                                    )
                                                )
                                                navController.navigate(AppRoutes.ADD_BUS) {
                                                    popUpTo(AppRoutes.ORG_JOIN) { inclusive = true }
                                                    launchSingleTop = true
                                                }
                                            }
                                        },
                                        onBack = { navController.popBackStack() }
                                    )
                                }

                                composable(AppRoutes.ORG_WAITING) {
                                    WaitingApprovalScreen(
                                        state = orgJoinState,
                                        onVisibilityChanged = { visible ->
                                            orgJoinViewModel.setWaitingScreenVisible(visible)
                                        },
                                        onCheckAgain = {
                                            orgJoinViewModel.checkApprovalStatusAgain { mem ->
                                                viewModel.showBanner(
                                                    strings.str(
                                                        R.string.banner_joined_school,
                                                        mem.orgName.ifBlank { mem.orgId }
                                                    )
                                                )
                                            }
                                        },
                                        onEditAndResend = {
                                            orgJoinViewModel.prepareEditAndResend()
                                            navController.navigate(AppRoutes.ORG_JOIN) {
                                                launchSingleTop = true
                                            }
                                        },
                                        onCancelRequestConfirmed = {
                                            orgJoinViewModel.cancelPendingRequest {
                                                viewModel.showBanner(strings.str(R.string.banner_join_cancelled))
                                                navController.popBackStack()
                                            }
                                        },
                                        onGoAddBus = {
                                            viewModel.resetAddBusState()
                                            orgJoinViewModel.clearBusGateError()
                                            navController.navigate(AppRoutes.ADD_BUS) {
                                                popUpTo(AppRoutes.ORG_WAITING) { inclusive = true }
                                                launchSingleTop = true
                                            }
                                        },
                                        onOpenJoinScreen = {
                                            navController.navigate(AppRoutes.ORG_JOIN) {
                                                popUpTo(AppRoutes.ORG_WAITING) { inclusive = true }
                                                launchSingleTop = true
                                            }
                                        },
                                        onBack = { navController.popBackStack() }
                                    )
                                }

                                composable(AppRoutes.ADD_BUS) {
                                    AddBusScreen(
                                        addBusState = addBusState,
                                        isDemoMode = isDemoSession,
                                        onSubmitToken = { raw ->
                                            val gateErr = orgJoinViewModel.validateBusTokenAgainstSelectedOrg(raw)
                                            if (gateErr == null) {
                                                viewModel.linkBus(
                                                    rawInput = raw,
                                                    successMessage = strings.str(R.string.bus_linked_success),
                                                    onSuccess = { navController.popBackStack() }
                                                )
                                            }
                                        },
                                        onResetError = { viewModel.resetAddBusState() },
                                        onBack = { navController.popBackStack() },
                                        activeMemberships = orgJoinState.activeMemberships,
                                        selectedOrgId = orgJoinState.selectedMembership?.orgId
                                            ?: orgJoinState.selectedOrgId,
                                        onSelectOrg = { orgJoinViewModel.selectOrganisation(it) },
                                        orgMismatchError = orgJoinState.busGateError,
                                        onResetOrgMismatchError = { orgJoinViewModel.clearBusGateError() },
                                        onGoToJoinOrWaiting = {
                                            val targetRoute = if (
                                                orgJoinState.waitingOrgId != null ||
                                                orgJoinState.activePendingOrRejectedRequest != null
                                            ) {
                                                AppRoutes.ORG_WAITING
                                            } else {
                                                AppRoutes.ORG_JOIN
                                            }
                                            navController.navigate(targetRoute) {
                                                launchSingleTop = true
                                            }
                                        }
                                    )
                                }

                                composable(
                                    route = AppRoutes.STOP_DETAIL,
                                    arguments = listOf(
                                        navArgument("routeIndex") { type = NavType.IntType },
                                        navArgument("stopOrder") { type = NavType.IntType }
                                    )
                                ) { entry ->
                                    val routeIndex = entry.arguments?.getInt("routeIndex") ?: 0
                                    val stopOrder = entry.arguments?.getInt("stopOrder") ?: 0
                                    val bus = selectedBus
                                    val route = bus?.routes?.getOrNull(routeIndex)
                                    val stop = route?.stops?.firstOrNull { it.order == stopOrder }
                                    val isLinkedDriver = bus != null && session.uid in bus.driverUids
                                    StopDetailScreen(
                                        stop = stop,
                                        routeName = route?.routeName.orEmpty(),
                                        onBack = { navController.popBackStack() },
                                        onOpenBoardingAtStop = if (isLinkedDriver && stop != null) {
                                            {
                                                viewModel.openBoardingForSelectedBus(shiftOverride = route.shift)
                                                navController.navigate(AppRoutes.boarding(stopOrder))
                                            }
                                        } else {
                                            null
                                        },
                                        isDemoMode = isDemoActive,
                                        orgId = bus?.orgId.orEmpty(),
                                        busName = bus?.busName.orEmpty(),
                                        driverName = session.displayName.orEmpty()
                                    )
                                }

                                composable(AppRoutes.LINK_CHECK) {
                                    LinkCheckScreen(
                                        session = session,
                                        dataState = dataState,
                                        selectedBus = selectedBus,
                                        config = config,
                                        onBack = { navController.popBackStack() },
                                        tripState = tripState,
                                        boardingDiagnostics = boardingDiagnostics,
                                        tripHistoryDiagnostics = tripHistoryDiagnostics,
                                        orgJoinState = orgJoinState,
                                        accessState = accessState,
                                        isIgnoringBatteryOptimizations = viewModel.isIgnoringBatteryOptimizations(),
                                        planAndAdsState = planAndAdsState,
                                        isDemoMode = isDemoActive
                                    )
                                }

                                composable(
                                    route = AppRoutes.TRIP_CONSENT,
                                    arguments = listOf(
                                        navArgument("busKey") { type = NavType.StringType },
                                        navArgument("shift") { type = NavType.StringType },
                                        navArgument("resume") { type = NavType.BoolType; defaultValue = false }
                                    )
                                ) { entry ->
                                    val busKey = entry.arguments?.getString("busKey").orEmpty()
                                    val shiftName = entry.arguments?.getString("shift").orEmpty()
                                    val isResume = entry.arguments?.getBoolean("resume") ?: false
                                    val shift = enumValues<RouteShift>().firstOrNull { it.name == shiftName }
                                        ?: RouteShift.MORNING
                                    val bus = dataState.buses.firstOrNull { it.busKey == busKey } ?: selectedBus
                                    if (bus == null) {
                                        LaunchedEffect(Unit) { navController.popBackStack() }
                                    } else {
                                        val consentPlan = viewModel.planCoordinator.resolveForBus(bus)
                                        val consentMode = if (isResume) tripState.unclosedTripRecovery?.tripMode ?: consentPlan.tripMode else consentPlan.tripMode
                                        TripConsentFlowScreen(
                                            bus = bus,
                                            shift = shift,
                                            locationNoticeUrl = config.locationNoticeUrl,
                                            isDemoMode = isDemoActive,
                                            tripMode = consentMode,
                                            onAllReadyStartTrip = {
                                                val goRunning: (Int) -> Unit = { msgRes ->
                                                    feedbackController.showSuccess(strings.str(msgRes), isCritical = true)
                                                    navController.navigate(AppRoutes.TRIP_RUNNING) {
                                                        popUpTo(AppRoutes.TRIP_CONSENT) { inclusive = true }
                                                    }
                                                }
                                                if (isResume) {
                                                    viewModel.resumeInterruptedTrip(
                                                        bus, shift,
                                                        onResumed = { goRunning(R.string.feedback_trip_resumed) },
                                                        onExpiredEnded = {
                                                            feedbackController.showInfo(strings.str(R.string.trip_auto_ended_banner), isCritical = true)
                                                            navController.popBackStack()
                                                        }
                                                    )
                                                } else {
                                                    viewModel.startConfirmedTrip(bus, shift) { goRunning(R.string.feedback_trip_started) }
                                                }
                                            },
                                            onBack = { navController.popBackStack() }
                                        )
                                    }
                                }

                                composable(AppRoutes.TRIP_RUNNING) {
                                    LaunchedEffect(
                                        tripState.phase,
                                        isFinishingTripFromScreen,
                                        endSummaryToDisplay,
                                        accessState.isPausedForAccess
                                    ) {
                                        if (tripState.phase == TripLifecyclePhase.IDLE &&
                                            !isFinishingTripFromScreen &&
                                            endSummaryToDisplay == null &&
                                            !accessState.isPausedForAccess
                                        ) {
                                            navController.popBackStack()
                                        }
                                    }
                                    RunningTripScreen(
                                        tripState = tripState,
                                        unmarkedOrNotDroppedCount = viewModel.unmarkedOrNotDroppedCountForActiveTrip(),
                                        onOpenBoarding = {
                                            viewModel.openBoardingForSelectedBus(shiftOverride = tripState.shift)
                                            navController.navigate(AppRoutes.boarding())
                                        },
                                        accessState = accessState,
                                        onCheckAgainAccess = { viewModel.checkAccessAgain() },
                                        planGatingEnabled = planAndAdsState.effectiveConfig.planGatingEnabled,
                                        resolvedPlan = planAndAdsState.resolvedPlan,
                                        onMarkManualStopReached = { stopOrder ->
                                            val stopName = tripState.stops.firstOrNull { it.order == stopOrder }
                                                ?.stopName
                                                ?.ifBlank { "#$stopOrder" }
                                                ?: "#$stopOrder"
                                            viewModel.markManualStopReached(stopOrder)
                                            feedbackController.showSuccess(
                                                strings.str(R.string.feedback_stop_arrived_fmt, stopName),
                                                isCritical = true
                                            )
                                        },
                                        onUndoManualStop = {
                                            viewModel.undoLastManualStop()
                                        },
                                        onEndTripConfirmed = {
                                            viewModel.endRunningTrip(
                                                onlineMessage = strings.str(R.string.trip_ended_banner),
                                                offlineQueuedMessage = strings.str(R.string.trip_ended_offline_banner),
                                                permanentFailureMessage = strings.str(R.string.trip_end_permanent_error_title),
                                                onFinished = { producedSummary ->
                                                    if (producedSummary) {
                                                        navController.navigate(AppRoutes.TRIP_SUMMARY) {
                                                            popUpTo(AppRoutes.TRIP_RUNNING) { inclusive = true }
                                                        }
                                                    } else {
                                                        navController.popBackStack()
                                                    }
                                                }
                                            )
                                        },
                                        onBack = { navController.popBackStack() },
                                        boardingCounters = boardingScreenState.counters,
                                        isNetworkOnline = isNetworkOnline,
                                        busContractV11Enabled = config.busContractV11Enabled,
                                        onSelectLiveStatus = { code, note -> viewModel.updateTripLiveStatus(code, note) },
                                        driverDisplayName = session.displayName.orEmpty()
                                    )
                                }

                                composable(
                                    route = AppRoutes.BOARDING,
                                    arguments = listOf(
                                        navArgument("stopOrder") {
                                            type = NavType.IntType
                                            defaultValue = -1
                                        }
                                    )
                                ) { entry ->
                                    val stopOrderArg = entry.arguments?.getInt("stopOrder") ?: -1
                                    BoardingScreen(
                                        state = boardingScreenState,
                                        initialFocusStopOrder = stopOrderArg.takeIf { it >= 0 },
                                        onSelectShift = { viewModel.selectBoardingShift(it) },
                                        onRefresh = { viewModel.refreshBoardingData() },
                                        onRetrySync = { viewModel.retryBoardingSync() },
                                        onMarkStudent = { student, stopOrder, targetStatus ->
                                            viewModel.markStudentStatus(student, stopOrder, targetStatus)
                                            if (!boardingScreenState.isNetworkOnline && !boardingScreenState.isDemoMode) {
                                                feedbackController.showInfo(strings.str(R.string.feedback_offline_queued), isCritical = true)
                                            }
                                        },
                                        onMarkStopAllBoarded = { stop ->
                                            viewModel.markStopAllBoarded(stop)
                                            if (!boardingScreenState.isNetworkOnline && !boardingScreenState.isDemoMode) {
                                                feedbackController.showInfo(strings.str(R.string.feedback_offline_queued), isCritical = true)
                                            }
                                        },
                                        onMarkSchoolDropAll = { schoolStopOrder ->
                                            viewModel.markSchoolDropAll(schoolStopOrder)
                                            if (!boardingScreenState.isNetworkOnline && !boardingScreenState.isDemoMode) {
                                                feedbackController.showInfo(strings.str(R.string.feedback_offline_queued), isCritical = true)
                                            }
                                        },
                                        onUndoLast = { viewModel.undoLastBoardingMark() },
                                        onDismissConflict = { viewModel.dismissConflictNotice() },
                                        onBack = { navController.popBackStack() },
                                        hasActiveOrgMembership = orgJoinState.hasActiveMembership, approvalState = orgJoinState.approvalState,
                                        pendingOrgName = orgJoinState.activePendingOrRejectedRequest?.orgName?.ifBlank { orgJoinState.waitingOrgName },
                                        isAssignedToBus = session.uid.isNotBlank() && selectedBus?.driverUids?.contains(session.uid) == true,
                                        accessState = accessState, onOpenWaitingStatus = { navController.navigate(AppRoutes.ORG_WAITING) { launchSingleTop = true } }
                                    )
                                }

                                composable(AppRoutes.TRIP_SUMMARY) {
                                    val summary = endSummaryToDisplay
                                    if (summary == null) {
                                        LaunchedEffect(Unit) { navController.popBackStack() }
                                    } else {
                                        val matchingBus = dataState.buses.firstOrNull { it.busKey == summary.busKey } ?: selectedBus
                                        val routeStops = matchingBus?.let { bus ->
                                            BoardingStateMachine.resolveStopsForShift(bus, summary.shift).map { it.stop }
                                        }.orEmpty()
                                        LaunchedEffect(summary.tripId) {
                                            when {
                                                tripState.permanentEndSyncFailure != null -> Unit
                                                summary.isPendingUpload -> {
                                                    feedbackController.showInfo(strings.str(R.string.feedback_offline_queued), isCritical = true)
                                                }
                                                else -> {
                                                    feedbackController.showSuccess(strings.str(R.string.feedback_trip_saved), isCritical = true)
                                                }
                                            }
                                        }
                                        EndOfTripSummaryScreen(
                                            summary = summary,
                                            busName = matchingBus?.busName?.ifBlank { summary.busKey } ?: summary.busKey,
                                            routeStops = routeStops,
                                            onDone = {
                                                viewModel.planCoordinator.showPostSummaryInterstitial(activity) {
                                                    viewModel.dismissEndSummary()
                                                    navController.popBackStack()
                                                }
                                            },
                                            isDemoMode = isDemoActive,
                                            permanentEndSyncFailure = tripState.permanentEndSyncFailure,
                                            isRetryingEndSync = isRetryingEndSync,
                                            onRetryPermanentEndSync = {
                                                viewModel.retryPermanentEndTripSync(
                                                    successMessage = strings.str(R.string.trip_end_retry_success),
                                                    offlineQueuedMessage = strings.str(R.string.trip_ended_offline_banner),
                                                    exhaustedMessage = strings.str(R.string.trip_end_retry_exhausted),
                                                    failedMessage = strings.str(R.string.trip_end_permanent_error_title)
                                                )
                                            }
                                        )
                                    }
                                }

                                composable(AppRoutes.MESSENGER) {
                                    val messengerBus = selectedBus
                                    DriverMessengerScreen(
                                        session = session,
                                        orgId = messengerBus?.orgId.orEmpty(),
                                        routeLabel = messengerBus?.busName?.ifBlank { messengerBus.busNumber } ?: "All Bus Routes",
                                        isOnline = isNetworkOnline,
                                        isDemoMode = isDemoActive,
                                        onBack = { navController.popBackStack() },
                                        onOpenUserProfile = {
                                            navController.navigate(AppRoutes.USER_PROFILE) { launchSingleTop = true }
                                        },
                                        onOpenAiHelper = {
                                            navController.navigate(AppRoutes.AI_HELPER) { launchSingleTop = true }
                                        }
                                    )
                                }

                                composable(AppRoutes.AI_HELPER) {
                                    val serviceMode by UiPreferencesStore.rememberTransportServiceMode(context)
                                    DriverAiHelperScreen(
                                        session = session,
                                        mode = serviceMode,
                                        totalBuses = dataState.buses.size,
                                        totalStudents = selectedBus?.childKeys?.size ?: 0,
                                        onBack = { navController.popBackStack() },
                                        onOpenMessenger = {
                                            navController.navigate(AppRoutes.MESSENGER) { launchSingleTop = true }
                                        }
                                    )
                                }

                                composable(AppRoutes.USER_PROFILE) {
                                    DriverUserProfileScreen(
                                        session = session,
                                        onBack = { navController.popBackStack() }
                                    )
                                }

                                composable(AppRoutes.TRIP_HISTORY) {
                                    TripHistoryScreen(
                                        historyState = historyState,
                                        busName = selectedBus?.busName?.ifBlank { selectedBus?.busKey.orEmpty() }.orEmpty(),
                                        isDemoMode = isDemoActive,
                                        onRefresh = { viewModel.refreshTripHistory() },
                                        onSelectTrip = { trip ->
                                            viewModel.selectHistoryTrip(trip)
                                            navController.navigate(AppRoutes.TRIP_HISTORY_DETAIL)
                                        },
                                        onBack = null,
                                        hasBottomChromePadding = isBannerShown,
                                        diagnostics = tripHistoryDiagnostics,
                                        accessState = accessState,
                                        busOrgId = selectedBus?.orgId.orEmpty()
                                    )
                                }

                                composable(AppRoutes.TRIP_HISTORY_DETAIL) {
                                    val trip = selectedHistoryTrip
                                    if (trip == null) {
                                        LaunchedEffect(Unit) { navController.popBackStack() }
                                    } else {
                                        val matchingBus = dataState.buses.firstOrNull { it.busKey == trip.busKey } ?: selectedBus
                                        val routeStops = matchingBus?.let { bus ->
                                            BoardingStateMachine.resolveStopsForShift(bus, trip.shift).map { it.stop }
                                        }.orEmpty()
                                        TripHistoryDetailScreen(
                                            trip = trip,
                                            busName = matchingBus?.busName?.ifBlank { trip.busKey } ?: trip.busKey,
                                            routeStops = routeStops,
                                            onBack = {
                                                viewModel.selectHistoryTrip(null)
                                                navController.popBackStack()
                                            },
                                            isDemoMode = isDemoActive
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            val isRunningRoute = session.uid.isNotBlank() && isAppUnlocked && tripState.isTripActiveOrStarting
            val measuredBottomBarDp = with(LocalDensity.current) { measuredBottomBarHeightPx.toDp() }
            val fallbackBottomPad = if (isRunningRoute) 96.dp else 92.dp
            val feedbackBottomPad = maxOf(fallbackBottomPad, measuredBottomBarDp + 12.dp)
            FeedbackHost(
                controller = feedbackController,
                isTripRunning = isRunningRoute,
                bottomInsetPadding = feedbackBottomPad
            )
            GlobalReportProblemDialogHost(
                visible = showGlobalReportDialog,
                session = session.takeIf { it.uid.isNotBlank() },
                config = config,
                busCount = dataState.buses.size,
                selectedBus = selectedBus,
                tripState = tripState,
                boardingDiagnostics = boardingDiagnostics,
                tripHistoryDiagnostics = tripHistoryDiagnostics,
                accessState = accessState,
                isNetworkOnline = isNetworkOnline,
                onDismiss = { showGlobalReportDialog = false }
            )
            DebugCrashBridgeHost.CrashRecoveryHost()
        }
        }
    }
}
}

private fun mapRouteToAdSurface(route: String): AdScreenSurface = when {
    route == AppRoutes.HOME -> AdScreenSurface.HOME
    route == AppRoutes.TRIP_HUB -> AdScreenSurface.HOME
    route == AppRoutes.STUDENTS -> AdScreenSurface.STUDENTS
    route == AppRoutes.SETTINGS -> AdScreenSurface.SETTINGS
    route == AppRoutes.ORG_JOIN -> AdScreenSurface.ORG_JOIN
    route == AppRoutes.ORG_WAITING -> AdScreenSurface.ORG_WAITING
    route == AppRoutes.ADD_BUS -> AdScreenSurface.ADD_BUS
    route == AppRoutes.LINK_CHECK -> AdScreenSurface.LINK_CHECK
    route == AppRoutes.TRIP_SUMMARY -> AdScreenSurface.END_SUMMARY
    route == AppRoutes.TRIP_HISTORY || route == AppRoutes.TRIP_HISTORY_DETAIL -> AdScreenSurface.TRIP_HISTORY
    route.startsWith("stop_detail") -> AdScreenSurface.STOP_DETAIL
    route.startsWith("trip_consent") -> AdScreenSurface.TRIP_CONSENT
    route == AppRoutes.TRIP_RUNNING -> AdScreenSurface.TRIP_RUNNING
    route.startsWith(AppRoutes.BOARDING_BASE) -> AdScreenSurface.BOARDING
    else -> AdScreenSurface.HOME
}
