package com.example.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.example.R
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.crashlytics.FirebaseCrashlytics
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.PersistentCacheSettings
import com.google.firebase.firestore.firestoreSettings
import com.google.firebase.remoteconfig.FirebaseRemoteConfig

object FirebaseRuntime {

    fun isFirebaseConfigured(context: Context): Boolean {
        return try {
            FirebaseApp.getApps(context.applicationContext).isNotEmpty()
        } catch (_: Exception) {
            false
        }
    }

    fun authOrNull(context: Context): FirebaseAuth? {
        if (!isFirebaseConfigured(context)) return null
        return try {
            FirebaseAuth.getInstance()
        } catch (_: Exception) {
            null
        }
    }

    fun firestoreOrNull(context: Context): FirebaseFirestore? {
        if (!isFirebaseConfigured(context)) return null
        return try {
            val databaseId = context.applicationContext.getString(R.string.firestore_database_id)
            val db = FirebaseFirestore.getInstance(databaseId)
            try {
                db.firestoreSettings = firestoreSettings {
                    setLocalCacheSettings(PersistentCacheSettings.newBuilder().build())
                }
            } catch (_: IllegalStateException) {
                // Firestore already started; keep existing persistent settings
            }
            db
        } catch (_: Exception) {
            null
        }
    }

    fun remoteConfigOrNull(context: Context): FirebaseRemoteConfig? {
        if (!isFirebaseConfigured(context)) return null
        return try {
            FirebaseRemoteConfig.getInstance()
        } catch (_: Exception) {
            null
        }
    }

    fun crashlyticsOrNull(context: Context): FirebaseCrashlytics? {
        if (!isFirebaseConfigured(context)) return null
        return try {
            FirebaseCrashlytics.getInstance()
        } catch (_: Exception) {
            null
        }
    }

    fun isNetworkConnected(context: Context): Boolean {
        val cm = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val network = cm.activeNetwork ?: return false
        val capabilities = cm.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }
}
