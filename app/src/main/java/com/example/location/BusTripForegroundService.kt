package com.example.location

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.CrashReporter
import com.example.data.DataStoreTripBudgetStore
import com.example.data.FirebaseRuntime
import com.example.data.SharedWriteBudget
import com.example.data.TripEndReason
import com.example.data.TripStateMachine
import com.example.domain.SystemTimeProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Process-scoped holder keeping the active TripStateMachine shared cleanly across
 * TransportViewModel, BusTripForegroundService, and MainActivity.
 */
object TripControllerRegistry {
    @Volatile
    private var stateMachine: TripStateMachine? = null

    private val processScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _autoEndedMessageFlag = MutableStateFlow(false)
    val autoEndedMessageFlag: StateFlow<Boolean> = _autoEndedMessageFlag.asStateFlow()

    @Volatile
    var accessDeniedListener: (orgId: String, collectionPath: String) -> Unit = { _, _ -> }

    fun getOrCreate(context: Context): TripStateMachine {
        stateMachine?.let { return it }
        synchronized(this) {
            stateMachine?.let { return it }
            val appContext = context.applicationContext
            val budget = SharedWriteBudget(DataStoreTripBudgetStore(appContext), SystemTimeProvider)
            val created = TripStateMachine(
                scope = processScope,
                timeProvider = SystemTimeProvider,
                budget = budget,
                isOnlineProvider = { FirebaseRuntime.isNetworkConnected(appContext) },
                onStartPlatformService = { busName ->
                    BusTripForegroundService.startService(appContext, busName)
                },
                onStopPlatformService = {
                    BusTripForegroundService.stopService(appContext)
                },
                onTripAutoEndedNotice = {
                    _autoEndedMessageFlag.value = true
                },
                onAccessDeniedCallback = { orgId, collectionPath ->
                    accessDeniedListener(orgId, collectionPath)
                }
            )
            stateMachine = created
            return created
        }
    }

    fun consumeAutoEndedNotice() {
        _autoEndedMessageFlag.value = false
    }

    fun requestStopFromNotification(context: Context) {
        val sm = getOrCreate(context)
        processScope.launch {
            sm.endTrip(TripEndReason.NOTIFICATION_STOP)
        }
    }
}

class BusTripForegroundService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP_TRIP -> {
                TripControllerRegistry.requestStopFromNotification(applicationContext)
                stopForegroundCompat()
                stopSelf()
                return START_NOT_STICKY
            }
            else -> {
                val busName = intent?.getStringExtra(EXTRA_BUS_NAME).orEmpty()
                ensureNotificationChannel()
                val notification = buildOngoingNotification(busName)
                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        ServiceCompat.startForeground(
                            this,
                            NOTIFICATION_ID,
                            notification,
                            ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
                        )
                    } else {
                        startForeground(NOTIFICATION_ID, notification)
                    }
                } catch (e: Exception) {
                    CrashReporter.recordNonFatal(
                        context = applicationContext,
                        tag = "BusTripFgs",
                        errorCode = "FGS_START_FAILED",
                        operation = "service",
                        rawPathOrHint = "location_service",
                        throwable = e
                    )
                }
                return START_NOT_STICKY
            }
        }
    }

    private fun stopForegroundCompat() {
        try {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        } catch (_: Exception) {
            // Ignore in test sandbox
        }
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val existing = manager.getNotificationChannel(CHANNEL_ID)
            if (existing == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.trip_notification_channel_name),
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = getString(R.string.trip_notification_channel_desc)
                    setShowBadge(false)
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    private fun buildOngoingNotification(busName: String): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            1001,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, BusTripForegroundService::class.java).apply {
            action = ACTION_STOP_TRIP
        }
        val stopPending = PendingIntent.getService(
            this,
            1002,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = if (busName.isNotBlank()) {
            getString(R.string.trip_notification_title_with_bus, busName)
        } else {
            getString(R.string.trip_notification_title)
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentTitle(title)
            .setContentText(getString(R.string.trip_notification_body))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_NAVIGATION)
            .setContentIntent(openPending)
            .addAction(
                android.R.drawable.ic_media_pause,
                getString(R.string.trip_notification_stop_action),
                stopPending
            )
            .build()
    }

    companion object {
        const val CHANNEL_ID = "trip_live_channel"
        const val NOTIFICATION_ID = 4092
        const val ACTION_START_TRIP = "com.example.action.START_TRIP"
        const val ACTION_STOP_TRIP = "com.example.action.STOP_TRIP"
        const val EXTRA_BUS_NAME = "extra_bus_name"

        fun startService(context: Context, busName: String) {
            val intent = Intent(context.applicationContext, BusTripForegroundService::class.java).apply {
                action = ACTION_START_TRIP
                putExtra(EXTRA_BUS_NAME, busName)
            }
            try {
                ContextCompat.startForegroundService(context.applicationContext, intent)
            } catch (e: Exception) {
                CrashReporter.recordNonFatal(
                    context = context.applicationContext,
                    tag = "BusTripFgs",
                    errorCode = "FGS_START_FAILED",
                    operation = "service",
                    rawPathOrHint = "location_service",
                    throwable = e
                )
            }
        }

        fun stopService(context: Context) {
            val intent = Intent(context.applicationContext, BusTripForegroundService::class.java)
            try {
                context.applicationContext.stopService(intent)
            } catch (_: Exception) {
                // Ignore
            }
        }
    }
}
