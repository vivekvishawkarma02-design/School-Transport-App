package com.example.data

import com.google.firebase.appcheck.AppCheckProviderFactory
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory

object AppCheckProviderChoiceProvider : AppCheckProviderChoice {
    override fun providerFactory(): AppCheckProviderFactory =
        PlayIntegrityAppCheckProviderFactory.getInstance()

    override fun enabledState(): AppCheckState = AppCheckState.ENABLED_PLAY_INTEGRITY
}
