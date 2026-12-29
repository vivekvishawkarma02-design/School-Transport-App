package com.example.domain

import com.example.model.BusSummary

data class TransportRegionalLangOption(
    val code: String,
    val nativeLabel: String
)

/**
 * Pure Kotlin domain engine for Transport App:
 * - Auto-resolution of School / Academic / Coaching operating mode
 * - 13 Indian Regional Language selector metadata
 * - Route Dispatch AI Helper
 */
object TransportServiceModeResolver {
    fun resolveFromCloudFields(
        institutionEnvironment: String?,
        classGroupTemplateKeys: List<String>
    ): TransportServiceMode {
        val hasAcademyKey = classGroupTemplateKeys.any {
            it.trim().startsWith("academy_", ignoreCase = true)
        }
        val hasCoachingKey = classGroupTemplateKeys.any {
            it.trim().startsWith("coaching_", ignoreCase = true)
        }
        if (hasAcademyKey) return TransportServiceMode.ACADEMY_SHUTTLE
        if (hasCoachingKey) return TransportServiceMode.COACHING_BATCH_SHUTTLE
        return TransportServiceMode.fromWire(institutionEnvironment)
    }

    fun inferFromBusSummary(bus: BusSummary?): TransportServiceMode {
        if (bus == null) return TransportServiceMode.SCHOOL_SHUTTLE
        val tokens = buildString {
            append(bus.schoolDisplayName).append(' ')
            append(bus.busName).append(' ')
            bus.routes.forEach { r ->
                append(r.routeName).append(' ')
                r.stops.forEach { s ->
                    s.students.forEach { stu ->
                        append(stu.className).append(' ')
                    }
                }
            }
        }.lowercase()
        return when {
            tokens.contains("academy year") || tokens.contains("academic wing") || tokens.contains("semester") ->
                TransportServiceMode.ACADEMY_SHUTTLE
            tokens.contains("jee") || tokens.contains("neet") || tokens.contains("coaching") ||
                tokens.contains("foundation 8") || tokens.contains("foundation 9") || tokens.contains("test series") ->
                TransportServiceMode.COACHING_BATCH_SHUTTLE
            else -> TransportServiceMode.SCHOOL_SHUTTLE
        }
    }
}

object DriverRouteGameAndCommunityEngine {
    val regionalLanguages: List<TransportRegionalLangOption> = listOf(
        TransportRegionalLangOption("en", "English"),
        TransportRegionalLangOption("hi", "हिंदी"),
        TransportRegionalLangOption("mr", "मराठी"),
        TransportRegionalLangOption("gu", "ગુજરાતી"),
        TransportRegionalLangOption("bn", "বাংলা"),
        TransportRegionalLangOption("ta", "தமிழ்"),
        TransportRegionalLangOption("te", "తెలుగు"),
        TransportRegionalLangOption("kn", "ಕನ್ನಡ"),
        TransportRegionalLangOption("ml", "മലയാളം"),
        TransportRegionalLangOption("pa", "ਪੰਜਾਬੀ"),
        TransportRegionalLangOption("or", "ଓଡ଼ିଆ"),
        TransportRegionalLangOption("as", "অসমীয়া"),
        TransportRegionalLangOption("ur", "اردو")
    )

    /** Top 7 languages shown in UI pickers: English + Hindi + top 5 regional Indian languages. */
    val featuredRegionalLanguages: List<TransportRegionalLangOption> = listOf("en", "hi", "bn", "mr", "te", "ta", "gu")
        .mapNotNull { code -> regionalLanguages.find { it.code == code } }

    fun answerRouteAssistant(
        query: String,
        mode: TransportServiceMode,
        totalBuses: Int,
        studentsCount: Int
    ): String {
        val q = query.trim().lowercase()
        return when {
            q.isBlank() ->
                "Ask about ${mode.labelEn}, batch slots, offline boarding queue, or pre-trip vehicle checks."
            q.contains("offline") || q.contains("network") ->
                "Offline boarding & end-trip logs stay cached safely on device and upload automatically once connection resumes."
            q.contains("batch") || q.contains("coaching") ->
                "Coaching Batch Shuttle mode tracks morning batches, doubt slots & evening drops for $studentsCount student(s) across $totalBuses bus(es)."
            q.contains("student") || q.contains("bus") ->
                "Currently monitoring $totalBuses vehicles covering $studentsCount student links in ${mode.labelEn}."
            else ->
                "${mode.labelEn}: $totalBuses bus(es), $studentsCount student(s). Ask about offline queue, safety checks, or batch shuttles."
        }
    }
}
