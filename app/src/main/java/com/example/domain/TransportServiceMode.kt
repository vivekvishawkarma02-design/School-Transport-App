package com.example.domain

/**
 * Operating mode for transport drivers supporting K-12 School routes,
 * Academic Institute shuttles, and Coaching batch shuttles.
 */
enum class TransportServiceMode(
    val wireValue: String,
    val labelEn: String,
    val labelHi: String
) {
    SCHOOL_SHUTTLE("school", "School Bus", "स्कूल बस"),
    ACADEMY_SHUTTLE("academy", "Academic Shuttle", "एकेडमिक शटल"),
    COACHING_BATCH_SHUTTLE("coaching", "Coaching Batch Van", "कोचिंग बैच वैन");

    companion object {
        fun fromWire(raw: String?): TransportServiceMode = when (raw?.trim()?.lowercase()) {
            "academy", "academic" -> ACADEMY_SHUTTLE
            "coaching" -> COACHING_BATCH_SHUTTLE
            else -> SCHOOL_SHUTTLE
        }
    }
}

data class TransportBatchSlotGroup(
    val slotLabelEn: String,
    val slotLabelHi: String,
    val assignedCount: Int
)

object TransportServiceModePlanner {
    fun buildSlotSummaries(
        mode: TransportServiceMode,
        totalBuses: Int,
        totalStudents: Int
    ): List<TransportBatchSlotGroup> = when (mode) {
        TransportServiceMode.COACHING_BATCH_SHUTTLE -> listOf(
            TransportBatchSlotGroup("Morning Batch (6–10 AM)", "सुबह बैच (6–10 AM)", totalBuses),
            TransportBatchSlotGroup("Afternoon Doubt Slot", "दोपहर डाउट स्लॉट", totalBuses),
            TransportBatchSlotGroup("Evening Test-Series Drop", "शाम टेस्ट-सीरीज़ ड्रॉप", totalStudents)
        )
        TransportServiceMode.ACADEMY_SHUTTLE -> listOf(
            TransportBatchSlotGroup("Morning Campus Pickup", "सुबह कैंपस पिकअप", totalBuses),
            TransportBatchSlotGroup("Midday Lab / Wing Shuttle", "दोपहर लैब / विंग शटल", totalBuses),
            TransportBatchSlotGroup("Evening Semester Drop", "शाम सेमेस्टर ड्रॉप", totalStudents)
        )
        TransportServiceMode.SCHOOL_SHUTTLE -> listOf(
            TransportBatchSlotGroup("Morning Pickup Shift", "सुबह पिकअप शिफ़्ट", totalBuses),
            TransportBatchSlotGroup("Afternoon Drop Shift", "दोपहर ड्रॉप शिफ़्ट", totalStudents)
        )
    }
}
