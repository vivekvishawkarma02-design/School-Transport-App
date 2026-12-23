package com.example.data

import com.google.firebase.appcheck.AppCheckProviderFactory
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory

object AppCheckProviderChoiceProvider : AppCheckProviderChoice {
    override fun providerFactory(): AppCheckProviderFactory =
        DebugAppCheckProviderFactory.getInstance()

    override fun enabledState(): AppCheckState = AppCheckState.ENABLED_DEBUG
}
