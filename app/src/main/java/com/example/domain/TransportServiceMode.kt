package com.example.domain

/**
 * Operating mode for transport drivers supporting both regular K-12 School routes
 * and Coaching / Academy batch shuttles.
 */
enum class TransportServiceMode(
    val wireValue: String,
    val labelEn: String,
    val labelHi: String
) {
    SCHOOL_SHUTTLE("school", "School Route", "स्कूल रूट"),
    COACHING_BATCH_SHUTTLE("coaching", "Coaching Batch Shuttle", "कोचिंग बैच शटल");

    companion object {
        fun fromWire(raw: String?): TransportServiceMode = when (raw?.trim()?.lowercase()) {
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
    ): List<TransportBatchSlotGroup> = if (mode == TransportServiceMode.COACHING_BATCH_SHUTTLE) {
        listOf(
            TransportBatchSlotGroup("Morning Batch (6–10 AM)", "सुबह बैच (6–10 AM)", totalBuses),
            TransportBatchSlotGroup("Afternoon Doubt Slot", "दोपहर डाउट स्लॉट", totalBuses),
            TransportBatchSlotGroup("Evening Test-Series Drop", "शाम टेस्ट-सीरीज़ ड्रॉप", totalStudents)
        )
    } else {
        listOf(
            TransportBatchSlotGroup("Morning Pickup Shift", "सुबह पिकअप शिफ़्ट", totalBuses),
            TransportBatchSlotGroup("Afternoon Drop Shift", "दोपहर ड्रॉप शिफ़्ट", totalStudents)
        )
    }
}
