package com.example.domain

/**
 * Shared 520-effect contextual micro-feedback catalog (20 domains x 26 actions).
 */
enum class TransportFeedbackEmotion { CELEBRATION, FAREWELL_SAD, SUCCESS, MILESTONE, WARNING, ERROR, INFO }
enum class TransportParticleStyle { CONFETTI, SPARKLES, STARS, PETALS, HEARTS, RAINDROPS, FALLING_LEAVES, RIPPLE, PULSE, SHIELD_GLOW }

data class TransportFeedbackEffectSpec(
    val id: String,
    val domain: String,
    val action: String,
    val emotion: TransportFeedbackEmotion,
    val particleStyle: TransportParticleStyle,
    val durationMs: Int,
    val particleCount: Int,
    val primaryColorHex: Long,
    val accentColorHex: Long,
    val labelEn: String,
    val labelHi: String
)

object TransportFeedbackEffectsCatalog {
    val domains = listOf(
        "STUDENT", "ATTENDANCE", "EXAM_PAPER", "REPORT_CARD", "FEES",
        "RECEIPT", "AI_CONNECTOR", "AI_CALLING", "SUBSCRIPTION", "ARCHIVE_3YR",
        "TRANSPORT", "PARENT_LINK", "STAFF", "TIMETABLE", "HOMEWORK",
        "NOTICE", "LIBRARY", "THEME", "LANGUAGE", "SECURITY"
    )
    private data class Tpl(val code: String, val emo: TransportFeedbackEmotion, val style: TransportParticleStyle, val ms: Int, val n: Int, val c1: Long, val c2: Long, val en: String, val hi: String)
    private val actions = listOf(
        Tpl("CREATED", TransportFeedbackEmotion.CELEBRATION, TransportParticleStyle.CONFETTI, 1400, 36, 0xFF10B981, 0xFFF59E0B, "Created", "बनाया गया"),
        Tpl("GENERATED", TransportFeedbackEmotion.CELEBRATION, TransportParticleStyle.SPARKLES, 1600, 42, 0xFF6366F1, 0xFFFACC15, "Generated", "तैयार हुआ"),
        Tpl("PUBLISHED", TransportFeedbackEmotion.CELEBRATION, TransportParticleStyle.STARS, 1500, 34, 0xFF0EA5E9, 0xFF34D399, "Published", "प्रकाशित हुआ"),
        Tpl("APPROVED", TransportFeedbackEmotion.MILESTONE, TransportParticleStyle.PETALS, 1450, 30, 0xFF22C55E, 0xFFA7F3D0, "Approved", "स्वीकृत हुआ"),
        Tpl("COMPLETED", TransportFeedbackEmotion.CELEBRATION, TransportParticleStyle.CONFETTI, 1650, 48, 0xFF8B5CF6, 0xFFF472B6, "Completed", "पूर्ण हुआ"),
        Tpl("MILESTONE", TransportFeedbackEmotion.MILESTONE, TransportParticleStyle.STARS, 1800, 50, 0xFFEAB308, 0xFFF97316, "Milestone Reached", "बड़ा लक्ष्य पूरा"),
        Tpl("PAYMENT_RECEIVED", TransportFeedbackEmotion.CELEBRATION, TransportParticleStyle.SPARKLES, 1500, 38, 0xFF059669, 0xFFFBBF24, "Recorded", "दर्ज हुआ"),
        Tpl("THANKED", TransportFeedbackEmotion.SUCCESS, TransportParticleStyle.HEARTS, 1300, 22, 0xFFEC4899, 0xFFFDA4AF, "Acknowledged", "धन्यवाद दर्ज"),
        Tpl("SAVED", TransportFeedbackEmotion.SUCCESS, TransportParticleStyle.RIPPLE, 900, 14, 0xFF2563EB, 0xFF93C5FD, "Saved", "सहेजा गया"),
        Tpl("UPDATED", TransportFeedbackEmotion.SUCCESS, TransportParticleStyle.PULSE, 950, 16, 0xFF0284C7, 0xFF7DD3FC, "Updated", "अपडेट हुआ"),
        Tpl("SYNCED", TransportFeedbackEmotion.SUCCESS, TransportParticleStyle.SHIELD_GLOW, 1000, 18, 0xFF0D9488, 0xFF5EEAD4, "Synced", "सिंक हुआ"),
        Tpl("EXPORTED", TransportFeedbackEmotion.MILESTONE, TransportParticleStyle.SPARKLES, 1200, 26, 0xFF4F46E5, 0xFFA5B4FC, "Exported", "एक्सपोर्ट हुआ"),
        Tpl("IMPORTED", TransportFeedbackEmotion.MILESTONE, TransportParticleStyle.CONFETTI, 1350, 32, 0xFF7C3AED, 0xFFDDD6FE, "Loaded", "लोड हुआ"),
        Tpl("PRINTED", TransportFeedbackEmotion.SUCCESS, TransportParticleStyle.PETALS, 1250, 24, 0xFF0369A1, 0xFFBAE6FD, "Ready", "तैयार"),
        Tpl("SENT", TransportFeedbackEmotion.SUCCESS, TransportParticleStyle.SPARKLES, 1100, 20, 0xFF14B8A6, 0xFF99F6E4, "Sent", "भेजा गया"),
        Tpl("VERIFIED", TransportFeedbackEmotion.SUCCESS, TransportParticleStyle.SHIELD_GLOW, 1150, 22, 0xFF16A34A, 0xFF86EFAC, "Checked", "जांचा गया"),
        Tpl("LINKED", TransportFeedbackEmotion.MILESTONE, TransportParticleStyle.HEARTS, 1300, 26, 0xFF9333EA, 0xFFE9D5FF, "Connected", "जुड़ गया"),
        Tpl("BACKUP_DONE", TransportFeedbackEmotion.MILESTONE, TransportParticleStyle.SHIELD_GLOW, 1450, 30, 0xFF047857, 0xFF6EE7B7, "Backup Safe", "बैकअप सुरक्षित"),
        Tpl("STUDENT_LEFT", TransportFeedbackEmotion.FAREWELL_SAD, TransportParticleStyle.FALLING_LEAVES, 1800, 24, 0xFF64748B, 0xFF94A3B8, "Farewell Recorded", "विदाई दर्ज"),
        Tpl("DELETED", TransportFeedbackEmotion.FAREWELL_SAD, TransportParticleStyle.RAINDROPS, 1500, 20, 0xFF475569, 0xFF94A3B8, "Removed", "हटाया गया"),
        Tpl("CANCELLED", TransportFeedbackEmotion.FAREWELL_SAD, TransportParticleStyle.FALLING_LEAVES, 1400, 18, 0xFF78716C, 0xFFA8A29E, "Cancelled", "रद्द किया गया"),
        Tpl("ARCHIVED", TransportFeedbackEmotion.INFO, TransportParticleStyle.FALLING_LEAVES, 1300, 18, 0xFF0F766E, 0xFF99F6E4, "Archived", "संग्रहीत हुआ"),
        Tpl("REMINDER_DUE", TransportFeedbackEmotion.WARNING, TransportParticleStyle.PULSE, 1100, 12, 0xFFD97706, 0xFFFDE68A, "Action Needed", "ध्यान दें"),
        Tpl("QUOTA_ALERT", TransportFeedbackEmotion.WARNING, TransportParticleStyle.RIPPLE, 1150, 14, 0xFFEA580C, 0xFFFED7AA, "Limit Warning", "सीमा चेतावनी"),
        Tpl("FAILED", TransportFeedbackEmotion.ERROR, TransportParticleStyle.RAINDROPS, 1200, 16, 0xFFDC2626, 0xFFFCA5A5, "Needs Retry", "पुनः प्रयास करें"),
        Tpl("THEME_SWITCH", TransportFeedbackEmotion.CELEBRATION, TransportParticleStyle.SPARKLES, 1100, 28, 0xFF8B5CF6, 0xFF38BDF8, "Look Applied", "नया लुक लागू")
    )

    val allEffects: List<TransportFeedbackEffectSpec> by lazy {
        buildList(domains.size * actions.size) {
            domains.forEach { d ->
                val pretty = d.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() }
                actions.forEach { a ->
                    add(TransportFeedbackEffectSpec("${d}_${a.code}", d, a.code, a.emo, a.style, a.ms, a.n, a.c1, a.c2, "$pretty · ${a.en}", "$pretty · ${a.hi}"))
                }
            }
        }
    }
    private val byId by lazy { allEffects.associateBy { it.id } }
    fun find(domain: String, action: String): TransportFeedbackEffectSpec =
        byId["${domain.uppercase()}_${action.uppercase()}"] ?: allEffects.first()
}
