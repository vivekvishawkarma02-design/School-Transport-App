package com.example.data

import android.content.Context
import androidx.compose.runtime.Composable

/**
 * Thin variant hook implemented by `debug` (crash capture + recovery UI)
 * and left as an empty no-op in `release`.
 */
interface DebugCrashBridge {
    fun installIfDebug(context: Context)

    @Composable
    fun CrashRecoveryHost()
}

object DebugCrashBridgeHost {
    fun installIfDebug(context: Context) {
        DebugCrashBridgeProvider.installIfDebug(context)
    }

    @Composable
    fun CrashRecoveryHost() {
        DebugCrashBridgeProvider.CrashRecoveryHost()
    }
}
