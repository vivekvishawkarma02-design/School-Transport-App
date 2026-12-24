package com.example.data

import android.content.Context
import androidx.compose.runtime.Composable
import com.example.ui.DebugCrashDialogHost

object DebugCrashBridgeProvider : DebugCrashBridge {
    override fun installIfDebug(context: Context) {
        DebugCrashStore.install(context)
    }

    @Composable
    override fun CrashRecoveryHost() {
        DebugCrashDialogHost()
    }
}
