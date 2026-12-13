package com.example

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.initializer
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.data.DataSourceKind
import com.example.data.FirebaseRuntime
import com.example.data.GoogleAuthHelper
import com.example.data.TripLifecyclePhase
import com.example.domain.BoardingStateMachine
import com.example.model.RouteShift
import com.example.ui.LocalAppStrings
import com.example.ui.ProvideAppLanguage
import com.example.ui.TransportViewModel
import com.example.ui.components.FloatingTransportBottomBar
import com.example.ui.components.MainTab
import com.example.ui.components.TopSuccessBanner
import com.example.ui.components.TransportBackdrop
import com.example.ui.components.TransportCard
import com.example.ui.screens.AddBusScreen
import com.example.ui.screens.AllStudentsScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.BoardingScreen
import com.example.ui.screens.EndOfTripSummaryScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LinkCheckScreen
import com.example.ui.screens.RunningTripScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.StopDetailScreen
import com.example.ui.screens.TripConsentFlowScreen
import com.example.ui.screens.TripHistoryDetailScreen
import com.example.ui.screens.TripHistoryScreen
import com.example.ui.theme.SchoolTransportTheme

object AppRoutes {
    const val HOME = "home"
    const val STUDENTS = "students"
    const val SETTINGS = "settings"
    const val ADD_BUS = "add_bus"
    const val LINK_CHECK = "link_check"
    const val STOP_DETAIL = "stop_detail/{routeIndex}/{stopOrder}"
    const val TRIP_CONSENT = "trip_consent/{busKey}/{shift}"
    const val TRIP_RUNNING = "trip_running"
    const val BOARDING_BASE = "boarding"
    const val BOARDING = "boarding?stopOrder={stopOrder}"
    const val TRIP_SUMMARY = "trip_summary"
    const val TRIP_HISTORY = "trip_history"
    const val TRIP_HISTORY_DETAIL = "trip_history_detail"

    fun stopDetail(routeIndex: Int, stopOrder: Int): String =
        "stop_detail/$routeIndex/$stopOrder"

    fun tripConsent(busKey: String, shift: RouteShift): String =
        "trip_consent/${Uri.encode(busKey)}/${shift.name}"

    fun boarding(stopOrder: Int? = null): String =
        if (stopOrder != null) "$BOARDING_BASE?stopOrder=$stopOrder" else BOARDING_BASE
}

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val viewModel: TransportViewModel = viewModel(
                factory = androidx.lifecycle.viewmodel.viewModelFactory {
                    initializer { TransportViewModel(applicationContext) }
                }
            )
            SchoolTransportRoot(activity = this, viewModel = viewModel)
        }
    }
}

@Composable
private fun SchoolTransportRoot(
    activity: FragmentActivity,
    viewModel: TransportViewModel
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

    // Foreground-only listener lifecycle
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> viewModel.onForegroundChanged(true)
                Lifecycle.Event.ON_STOP -> viewModel.onForegroundChanged(false)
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
        if (firebaseAuth != null && firebaseAuth.currentUser == null) {
            GoogleAuthHelper.attemptAutoSignIn(context)
        }
        isCheckingAutoSignIn = false
    }

    SchoolTransportTheme(themeMode = prefs.themeMode) {
        ProvideAppLanguage(language = prefs.language) {
            val strings = LocalAppStrings.current
            if (session.uid.isBlank()) {
                AuthScreen(
                    isCheckingAutoSignIn = isCheckingAutoSignIn,
                    useFirestoreDataSource = config.useFirestoreDataSource,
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
                    AppRoutes.STUDENTS,
                    AppRoutes.SETTINGS
                )
                val selectedTab = when (currentRoute) {
                    AppRoutes.STUDENTS -> MainTab.STUDENTS
                    AppRoutes.SETTINGS -> MainTab.SETTINGS
                    else -> MainTab.HOME
                }

                TransportBackdrop(modifier = Modifier.fillMaxSize()) {
                    Scaffold(
                        containerColor = Color.Transparent,
                        bottomBar = {
                            if (showFloatingBar) {
                                FloatingTransportBottomBar(
                                    selectedTab = selectedTab,
                                    onSelectTab = { tab ->
                                        val dest = when (tab) {
                                            MainTab.HOME -> AppRoutes.HOME
                                            MainTab.STUDENTS -> AppRoutes.STUDENTS
                                            MainTab.SETTINGS -> AppRoutes.SETTINGS
                                        }
                                        navController.navigate(dest) {
                                            popUpTo(AppRoutes.HOME) { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    }
                                )
                            }
                        }
                    ) { _ ->
                        Box(modifier = Modifier.fillMaxSize()) {
                            NavHost(
                                navController = navController,
                                startDestination = AppRoutes.HOME
                            ) {
                                composable(AppRoutes.HOME) {
                                    HomeScreen(
                                        dataState = dataState,
                                        selectedBus = selectedBus,
                                        isDemoSource = !config.useFirestoreDataSource ||
                                            dataState.diagnostics.dataSourceKind == DataSourceKind.DEMO,
                                        onSelectBus = { viewModel.selectBus(it) },
                                        onNavigateAddBus = {
                                            viewModel.resetAddBusState()
                                            navController.navigate(AppRoutes.ADD_BUS)
                                        },
                                        onOpenStop = { routeIdx, stopOrder ->
                                            navController.navigate(AppRoutes.stopDetail(routeIdx, stopOrder))
                                        },
                                        onRetry = { viewModel.retrySync() },
                                        onOpenLinkCheck = { navController.navigate(AppRoutes.LINK_CHECK) },
                                        onDismissRemovedNotice = { viewModel.dismissRemovedBusNotice() },
                                        currentUid = session.uid,
                                        tripState = tripState,
                                        otherDriverRunningTrip = otherDriverRunningTrip,
                                        isCheckingLiveConflict = isCheckingLiveConflict,
                                        isNetworkOnline = isNetworkOnline,
                                        onStartTripClick = { bus, shift ->
                                            viewModel.prepareStartTrip(bus) {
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
                                        boardingDiagnostics = boardingDiagnostics,
                                        tripHistoryDiagnostics = tripHistoryDiagnostics,
                                        onOpenBoarding = {
                                            viewModel.openBoardingForSelectedBus()
                                            navController.navigate(AppRoutes.boarding())
                                        },
                                        onOpenTripHistory = {
                                            viewModel.openTripHistory()
                                            navController.navigate(AppRoutes.TRIP_HISTORY)
                                        }
                                    )
                                }

                                composable(AppRoutes.STUDENTS) {
                                    AllStudentsScreen(
                                        selectedBus = selectedBus,
                                        isDemoSource = !config.useFirestoreDataSource ||
                                            dataState.diagnostics.dataSourceKind == DataSourceKind.DEMO,
                                        onNavigateAddBus = {
                                            viewModel.resetAddBusState()
                                            navController.navigate(AppRoutes.ADD_BUS)
                                        }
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
                                        onNavigateAddBus = {
                                            viewModel.resetAddBusState()
                                            navController.navigate(AppRoutes.ADD_BUS)
                                        },
                                        onSelfUnlinkCurrentBus = {
                                            viewModel.selfUnlinkSelectedBus(strings.str(R.string.bus_unlinked_success))
                                        },
                                        onOpenLinkCheck = { navController.navigate(AppRoutes.LINK_CHECK) },
                                        onSignOut = { viewModel.signOut() },
                                        onStartDeletion = { viewModel.startAccountDeletion() },
                                        onCompleteDeletionReauth = { token ->
                                            viewModel.completeDeletionReauth(token)
                                        },
                                        onResetDeletionState = { viewModel.resetDeletionState() }
                                    )
                                }

                                composable(AppRoutes.ADD_BUS) {
                                    AddBusScreen(
                                        addBusState = addBusState,
                                        isDemoMode = !config.useFirestoreDataSource,
                                        onSubmitToken = { raw ->
                                            viewModel.linkBus(
                                                rawInput = raw,
                                                successMessage = strings.str(R.string.bus_linked_success),
                                                onSuccess = { navController.popBackStack() }
                                            )
                                        },
                                        onResetError = { viewModel.resetAddBusState() },
                                        onBack = { navController.popBackStack() }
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
                                    val route = selectedBus?.routes?.getOrNull(routeIndex)
                                    val stop = route?.stops?.firstOrNull { it.order == stopOrder }
                                    val isLinkedDriver = selectedBus != null && session.uid in selectedBus!!.driverUids
                                    StopDetailScreen(
                                        stop = stop,
                                        routeName = route?.routeName.orEmpty(),
                                        onBack = { navController.popBackStack() },
                                        onOpenBoardingAtStop = if (isLinkedDriver && stop != null) {
                                            {
                                                viewModel.openBoardingForSelectedBus(shiftOverride = route?.shift)
                                                navController.navigate(AppRoutes.boarding(stopOrder))
                                            }
                                        } else {
                                            null
                                        }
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
                                        isIgnoringBatteryOptimizations = viewModel.isIgnoringBatteryOptimizations()
                                    )
                                }

                                composable(
                                    route = AppRoutes.TRIP_CONSENT,
                                    arguments = listOf(
                                        navArgument("busKey") { type = NavType.StringType },
                                        navArgument("shift") { type = NavType.StringType }
                                    )
                                ) { entry ->
                                    val busKey = entry.arguments?.getString("busKey").orEmpty()
                                    val shiftName = entry.arguments?.getString("shift").orEmpty()
                                    val shift = enumValues<RouteShift>().firstOrNull { it.name == shiftName }
                                        ?: RouteShift.MORNING
                                    val bus = dataState.buses.firstOrNull { it.busKey == busKey } ?: selectedBus
                                    if (bus == null) {
                                        LaunchedEffect(Unit) { navController.popBackStack() }
                                    } else {
                                        TripConsentFlowScreen(
                                            bus = bus,
                                            shift = shift,
                                            locationNoticeUrl = config.locationNoticeUrl,
                                            isDemoMode = !config.useFirestoreDataSource ||
                                                dataState.diagnostics.dataSourceKind == DataSourceKind.DEMO,
                                            onAllReadyStartTrip = {
                                                viewModel.startConfirmedTrip(bus, shift) {
                                                    navController.navigate(AppRoutes.TRIP_RUNNING) {
                                                        popUpTo(AppRoutes.TRIP_CONSENT) { inclusive = true }
                                                    }
                                                }
                                            },
                                            onBack = { navController.popBackStack() }
                                        )
                                    }
                                }

                                composable(AppRoutes.TRIP_RUNNING) {
                                    LaunchedEffect(tripState.phase, isFinishingTripFromScreen, endSummaryToDisplay) {
                                        if (tripState.phase == TripLifecyclePhase.IDLE &&
                                            !isFinishingTripFromScreen &&
                                            endSummaryToDisplay == null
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
                                        onEndTripConfirmed = {
                                            viewModel.endRunningTrip(
                                                onlineMessage = strings.str(R.string.trip_ended_banner),
                                                offlineQueuedMessage = strings.str(R.string.trip_ended_offline_banner),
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
                                        onBack = { navController.popBackStack() }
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
                                        },
                                        onMarkStopAllBoarded = { stop ->
                                            viewModel.markStopAllBoarded(stop)
                                        },
                                        onMarkSchoolDropAll = { schoolStopOrder ->
                                            viewModel.markSchoolDropAll(schoolStopOrder)
                                        },
                                        onUndoLast = { viewModel.undoLastBoardingMark() },
                                        onDismissConflict = { viewModel.dismissConflictNotice() },
                                        onBack = { navController.popBackStack() }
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
                                        EndOfTripSummaryScreen(
                                            summary = summary,
                                            busName = matchingBus?.busName?.ifBlank { summary.busKey } ?: summary.busKey,
                                            routeStops = routeStops,
                                            onDone = {
                                                viewModel.dismissEndSummary()
                                                navController.popBackStack()
                                            }
                                        )
                                    }
                                }

                                composable(AppRoutes.TRIP_HISTORY) {
                                    TripHistoryScreen(
                                        historyState = historyState,
                                        busName = selectedBus?.busName?.ifBlank { selectedBus?.busKey.orEmpty() }.orEmpty(),
                                        isDemoMode = !config.useFirestoreDataSource ||
                                            dataState.diagnostics.dataSourceKind == DataSourceKind.DEMO,
                                        onRefresh = { viewModel.refreshTripHistory() },
                                        onSelectTrip = { trip ->
                                            viewModel.selectHistoryTrip(trip)
                                            navController.navigate(AppRoutes.TRIP_HISTORY_DETAIL)
                                        },
                                        onBack = { navController.popBackStack() }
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
                                            }
                                        )
                                    }
                                }
                            }

                            TopSuccessBanner(
                                message = bannerMessage,
                                onDismiss = { viewModel.dismissBanner() },
                                modifier = Modifier.align(Alignment.TopCenter)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AppLockGateScreen(
    activity: FragmentActivity,
    onUnlocked: () -> Unit
) {
    val strings = LocalAppStrings.current

    fun launchBiometricPrompt() {
        val authenticators = BiometricManager.Authenticators.BIOMETRIC_STRONG or
            BiometricManager.Authenticators.BIOMETRIC_WEAK or
            BiometricManager.Authenticators.DEVICE_CREDENTIAL
        val manager = BiometricManager.from(activity)
        if (manager.canAuthenticate(authenticators) != BiometricManager.BIOMETRIC_SUCCESS) {
            onUnlocked()
            return
        }
        val executor = ContextCompat.getMainExecutor(activity)
        val prompt = BiometricPrompt(
            activity,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    onUnlocked()
                }
            }
        )
        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle(strings.str(R.string.app_lock_prompt_title))
            .setSubtitle(strings.str(R.string.app_lock_prompt_subtitle))
            .setAllowedAuthenticators(authenticators)
            .build()
        prompt.authenticate(promptInfo)
    }

    LaunchedEffect(Unit) {
        launchBiometricPrompt()
    }

    TransportBackdrop(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            TransportCard {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(40.dp)
                    )
                    Text(
                        text = strings.str(R.string.app_lock_locked_title),
                        style = MaterialTheme.typography.titleLarge
                    )
                    Button(
                        onClick = { launchBiometricPrompt() },
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text(strings.str(R.string.app_lock_unlock_button))
                    }
                }
            }
        }
    }
}
