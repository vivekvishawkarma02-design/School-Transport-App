package com.example.model

enum class TransportJoinRoleChoice(val labelEn: String, val labelHi: String) {
    DRIVER("Driver", "ड्राइवर"),
    HELPER_CONDUCTOR("Helper/Conductor", "हेल्पर / कंडक्टर"),
    TRANSPORT_IN_CHARGE("Transport in-charge", "ट्रांसपोर्ट प्रभारी")
}

enum class JoinApprovalState {
    NONE,
    PENDING,
    APPROVED_SYNCING,
    ACTIVE,
    REJECTED,
    REMOVED
}

data class OrgCodeLookupResult(
    val orgId: String,
    val orgName: String,
    val orgCode: String,
    val ownerUid: String = "",
    val createdAtMs: Long? = null
)

data class OrgMembership(
    val orgId: String,
    val orgName: String,
    val orgCode: String = "",
    val role: String = "OTHER",
    val status: String = "active"
) {
    val isActive: Boolean
        get() = status.equals("active", ignoreCase = true)

    val orgIdTail: String
        get() = if (orgId.length > 6) orgId.takeLast(6) else orgId.ifBlank { "—" }
}

data class PendingJoinRequest(
    val orgId: String,
    val orgName: String = "",
    val orgCode: String = "",
    val requestedRole: String = "OTHER",
    val status: String = "pending",
    val phone: String = "",
    val message: String = "",
    val rejectionReason: String = "",
    val reviewedByUid: String = "",
    val createdAtMs: Long? = null,
    val updatedAtMs: Long? = null
) {
    val isPending: Boolean
        get() = status.equals("pending", ignoreCase = true)

    val isApproved: Boolean
        get() = status.equals("approved", ignoreCase = true)

    val isRejected: Boolean
        get() = status.equals("rejected", ignoreCase = true)
}

data class UserJoinProfile(
    val uid: String = "",
    val name: String = "",
    val email: String = "",
    val memberships: List<OrgMembership> = emptyList(),
    val pendingRequests: List<PendingJoinRequest> = emptyList(),
    val rawPendingRequestMaps: List<Map<String, Any?>> = emptyList(),
    val rawMembershipMaps: List<Map<String, Any?>> = emptyList()
)

data class OrgJoinListenerDiagnostics(
    val usersDocListenerActive: Boolean = false,
    val joinRequestDocListenerActive: Boolean = false,
    val activeJoinRequestOrgId: String? = null,
    val lastErrorCode: String? = null
) {
    fun summaryText(): String {
        val active = mutableListOf<String>()
        if (usersDocListenerActive) active += "users/{uid}"
        if (joinRequestDocListenerActive && !activeJoinRequestOrgId.isNullOrBlank()) {
            active += "joinRequests/${activeJoinRequestOrgId.takeLast(6)}/{uid}"
        }
        return if (active.isEmpty()) "None" else active.joinToString(", ")
    }
}
