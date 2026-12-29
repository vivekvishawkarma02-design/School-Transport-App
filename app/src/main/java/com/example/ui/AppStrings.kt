package com.example.ui

import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.example.data.AppLanguage
import com.example.ui.i18n.TransportLangCatalogRegistry
import com.example.ui.i18n.transportUiFmt
import com.example.ui.i18n.transportUiStr
import com.example.ui.theme.LocalTransportArchSpec
import com.example.ui.theme.transportTypographyFor
import java.util.Locale

@Immutable
data class LocalizedResources(
    val context: Context,
    val isHindi: Boolean,
    val languageCode: String = if (isHindi) "hi" else "en"
) {
    fun str(resId: Int): String = context.getString(resId)
    fun str(resId: Int, vararg args: Any): String = context.getString(resId, *args)
    fun tr(hi: String, en: String): String = when {
        languageCode == "en" -> en
        languageCode == "hi" -> hi
        else -> TransportLangCatalogRegistry.translate(languageCode, hi, en)
    }
    fun trFmt(hiTpl: String, enTpl: String, vararg args: Any?): String {
        var s = tr(hiTpl, enTpl)
        for (i in args.indices) s = s.replace("{$i}", args[i]?.toString().orEmpty())
        return s
    }
}

val LocalAppStrings = compositionLocalOf<LocalizedResources> {
    error("LocalAppStrings not provided")
}

@Composable
fun ProvideAppLanguage(
    language: AppLanguage,
    regionalCode: String = "en",
    content: @Composable () -> Unit
) {
    val baseContext = LocalContext.current
    val archSpec = LocalTransportArchSpec.current
    val cleanRegional = regionalCode.trim().lowercase(Locale.US).ifBlank { "en" }
    val resolvedCode = when (language) {
        AppLanguage.ENGLISH -> if (cleanRegional != "en") cleanRegional else "en"
        AppLanguage.HINDI -> "hi"
        AppLanguage.SYSTEM -> {
            if (cleanRegional != "en") cleanRegional
            else (baseContext.resources.configuration.locales[0] ?: Locale.getDefault()).language.lowercase(Locale.US).ifBlank { "en" }
        }
    }
    TransportLangCatalogRegistry.setActiveCode(resolvedCode)
    val baseConfig = LocalConfiguration.current
    val (localized, localizedContext, localizedConfig) = remember(baseContext, baseConfig, resolvedCode) {
        val targetLocale = Locale.forLanguageTag(resolvedCode)
        Locale.setDefault(targetLocale)
        val config = Configuration(baseConfig).apply {
            setLocale(targetLocale)
            setLayoutDirection(targetLocale)
        }
        val resCtx = baseContext.createConfigurationContext(config)
        val res = resCtx.resources
        val wrapped: Context = object : ContextWrapper(baseContext) {
            override fun getResources() = res
        }
        Triple(
            LocalizedResources(
                context = resCtx,
                isHindi = resolvedCode == "hi",
                languageCode = resolvedCode
            ),
            wrapped,
            config
        )
    }
    val layoutDirection = if (resolvedCode == "ur") LayoutDirection.Rtl else LayoutDirection.Ltr
    val typography = remember(archSpec, resolvedCode) {
        transportTypographyFor(archSpec, isHindi = resolvedCode == "hi" || resolvedCode == "mr")
    }
    CompositionLocalProvider(
        LocalAppStrings provides localized,
        LocalContext provides localizedContext,
        LocalConfiguration provides localizedConfig,
        LocalLayoutDirection provides layoutDirection
    ) {
        MaterialTheme(
            colorScheme = MaterialTheme.colorScheme,
            shapes = MaterialTheme.shapes,
            typography = typography
        ) {
            key(resolvedCode, content)
        }
    }
}

@Composable
private fun key(code: String, content: @Composable () -> Unit) {
    androidx.compose.runtime.key(code) { content() }
}
