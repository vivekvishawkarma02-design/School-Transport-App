package com.example.domain

data class DriverRouteChallengeQuestion(
    val id: String,
    val category: String,
    val question: String,
    val options: List<String>,
    val correctIndex: Int,
    val tip: String
)

data class TransportRegionalLangOption(
    val code: String,
    val nativeLabel: String
)

/**
 * Pure Kotlin domain engine for Transport App Batch 3:
 * - Offline Driver Vehicle & Road Safety Mini-Game
 * - 13 Indian Regional Language selector metadata
 * - Route Dispatch AI Helper & Community Channels
 */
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

    val safetyQuestions: List<DriverRouteChallengeQuestion> = listOf(
        DriverRouteChallengeQuestion(
            id = "d_fog",
            category = "Weather Safety",
            question = "During dense morning fog on a student shuttle route, which action is safest?",
            options = listOf("Use low-beam fog lights & keep double braking distance", "Drive on high beam at max speed", "Switch off lights when stopped"),
            correctIndex = 0,
            tip = "Low beams avoid glare bounce-back in fog and double gap prevents rear-end skids."
        ),
        DriverRouteChallengeQuestion(
            id = "d_boarding",
            category = "Student Boarding",
            question = "Before releasing the handbrake after pickup at a bus stop, what must happen first?",
            options = listOf("All students seated & door closed cleanly", "Honk loudly at traffic", "Turn off GPS tracker"),
            correctIndex = 0,
            tip = "Securing the door and confirming children are seated avoids sudden jolt injuries."
        ),
        DriverRouteChallengeQuestion(
            id = "d_tyre",
            category = "Pre-Trip Check",
            question = "Under-inflated tyres on a loaded school/coaching van primarily cause:",
            options = listOf("Higher fuel burn & sidewall overheating", "Faster acceleration", "Better braking grip"),
            correctIndex = 0,
            tip = "Checking tyre pressure weekly improves fuel mileage and blowout safety."
        ),
        DriverRouteChallengeQuestion(
            id = "d_crossing",
            category = "Campus Gate",
            question = "What is the recommended maximum speed inside school/coaching gate zones?",
            options = listOf("Under 15 km/h with hazard lights", "40 km/h", "No limit"),
            correctIndex = 0,
            tip = "Keeping below 15 km/h inside campus gates protects students walking between buses."
        )
    )

    fun scoreChallenge(answers: Map<String, Int>): Pair<Int, Int> {
        val correct = safetyQuestions.count { q -> answers[q.id] == q.correctIndex }
        return correct to safetyQuestions.size
    }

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
