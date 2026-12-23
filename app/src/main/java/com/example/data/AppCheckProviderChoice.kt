package com.example.data

import com.google.firebase.appcheck.AppCheckProviderFactory

/**
 * Source-set-scoped provider selector so `firebase-appcheck-debug` is referenced only
 * from the `debug` source set and never bundled in `release` builds.
 */
interface AppCheckProviderChoice {
    fun providerFactory(): AppCheckProviderFactory
    fun enabledState(): AppCheckState
}
