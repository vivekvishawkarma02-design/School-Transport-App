package com.example.data

import android.content.Context
import androidx.compose.runtime.Composable

object DebugCrashBridgeProvider : DebugCrashBridge {
    override fun installIfDebug(context: Context) = Unit

    @Composable
    override fun CrashRecoveryHost() = Unit
}
