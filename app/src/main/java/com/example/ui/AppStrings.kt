package com.example.ui

import android.content.Context
import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.example.data.AppLanguage
import java.util.Locale

@Immutable
data class LocalizedResources(
    val context: Context,
    val isHindi: Boolean
) {
    fun str(resId: Int): String = context.getString(resId)
    fun str(resId: Int, vararg args: Any): String = context.getString(resId, *args)
}

val LocalAppStrings = compositionLocalOf<LocalizedResources> {
    error("LocalAppStrings not provided")
}

@Composable
fun ProvideAppLanguage(
    language: AppLanguage,
    content: @Composable () -> Unit
) {
    val baseContext = LocalContext.current
    val localized = remember(baseContext, language) {
        val targetLocale = when (language) {
            AppLanguage.ENGLISH -> Locale("en")
            AppLanguage.HINDI -> Locale("hi")
            AppLanguage.SYSTEM -> baseContext.resources.configuration.locales[0] ?: Locale.getDefault()
        }
        val config = Configuration(baseContext.resources.configuration).apply {
            setLocale(targetLocale)
        }
        val localizedContext = baseContext.createConfigurationContext(config)
        LocalizedResources(
            context = localizedContext,
            isHindi = targetLocale.language.equals("hi", ignoreCase = true)
        )
    }
    CompositionLocalProvider(LocalAppStrings provides localized) {
        content()
    }
}
