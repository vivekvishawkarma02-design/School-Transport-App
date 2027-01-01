package com.example.ui.i18n

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

/**
 * Runtime 13-language translation lookup registry for Transport App Kotlin UI strings & templates.
 */
object TransportLangCatalogRegistry {

    private val _activeLanguageCode = MutableStateFlow("en")
    val activeLanguageCode: StateFlow<String> = _activeLanguageCode.asStateFlow()

    private val pairMaps = HashMap<String, Map<String, String>>(16)
    private val enMaps = HashMap<String, Map<String, String>>(16)
    private val loaded = HashMap<String, Boolean>(16)

    fun setActiveCode(code: String) {
        val clean = code.trim().lowercase(Locale.US).ifBlank { "en" }
        _activeLanguageCode.value = clean
    }

    @Synchronized
    private fun ensureLoaded(code: String) {
        if (loaded.containsKey(code)) return
        loaded[code] = true
        val raw = loadGeneratedTransportLangPack(code)
        if (raw.isEmpty()) return
        pairMaps[code] = raw
        val byEn = HashMap<String, String>(raw.size)
        for ((k, v) in raw) {
            val sep = k.indexOf("|||")
            if (sep > 0 && v.isNotBlank()) {
                byEn.putIfAbsent(k.substring(0, sep), v)
            }
        }
        enMaps[code] = byEn
    }

    fun translate(langCode: String, hindi: String, english: String): String {
        val clean = langCode.trim().lowercase(Locale.US).ifBlank { "en" }
        if (clean == "en") return english
        if (clean == "hi") return hindi
        TransportModulesTranslations.lookup(clean, english)?.let { if (it.isNotBlank()) return it }
        TransportRemainingTranslations.lookup(clean, english)?.let { if (it.isNotBlank()) return it }
        ensureLoaded(clean)
        pairMaps[clean]?.get("$english|||$hindi")?.let { if (it.isNotBlank()) return it }
        enMaps[clean]?.get(english)?.let { if (it.isNotBlank()) return it }
        return english
    }
}

fun transportUiStr(isHindi: Boolean, hindi: String, english: String): String {
    val active = TransportLangCatalogRegistry.activeLanguageCode.value
    return when {
        active == "en" -> if (isHindi) hindi else english
        active == "hi" -> hindi
        else -> TransportLangCatalogRegistry.translate(active, hindi, english)
    }
}

fun transportUiFmt(isHindi: Boolean, hindiTpl: String, englishTpl: String, vararg args: Any?): String {
    var s = transportUiStr(isHindi, hindiTpl, englishTpl)
    for (i in args.indices) {
        s = s.replace("{$i}", args[i]?.toString().orEmpty())
    }
    return s
}
