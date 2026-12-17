package com.example.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * Observes live default-network connectivity changes (minSdk 24+) so the UI
 * updates offline banners immediately and flushes queued writes on reconnect.
 */
object NetworkConnectivityMonitor {

    fun observeIsOnline(context: Context): Flow<Boolean> {
        val appContext = context.applicationContext
        return callbackFlow {
            trySend(FirebaseRuntime.isNetworkConnected(appContext))
            val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            if (cm == null) {
                awaitClose { }
                return@callbackFlow
            }

            val callback = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    trySend(FirebaseRuntime.isNetworkConnected(appContext))
                }

                override fun onLost(network: Network) {
                    trySend(FirebaseRuntime.isNetworkConnected(appContext))
                }

                override fun onCapabilitiesChanged(
                    network: Network,
                    networkCapabilities: NetworkCapabilities
                ) {
                    val hasInternet = networkCapabilities.hasCapability(
                        NetworkCapabilities.NET_CAPABILITY_INTERNET
                    )
                    trySend(hasInternet && FirebaseRuntime.isNetworkConnected(appContext))
                }
            }

            val registered = try {
                cm.registerDefaultNetworkCallback(callback)
                true
            } catch (e: Exception) {
                CrashReporter.recordNonFatal(
                    context = appContext,
                    tag = "NetworkMonitor",
                    errorCode = "NETWORK_CALLBACK_REGISTER_FAILED",
                    operation = "connectivity",
                    rawPathOrHint = "network",
                    throwable = e
                )
                false
            }

            awaitClose {
                if (registered) {
                    try {
                        cm.unregisterNetworkCallback(callback)
                    } catch (_: Exception) {
                        // Already unregistered or unavailable in sandbox
                    }
                }
            }
        }.distinctUntilChanged()
    }
}
