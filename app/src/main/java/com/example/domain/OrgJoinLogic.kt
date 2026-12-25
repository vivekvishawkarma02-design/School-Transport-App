package com.example.domain

import com.example.model.JoinApprovalState
import com.example.model.OrgCodeLookupResult
import com.example.model.OrgMembership
import com.example.model.PendingJoinRequest
import com.example.model.TransportJoinRoleChoice
import com.example.model.UserJoinProfile
import com.google.firebase.Timestamp
import java.text.Normalizer
import java.util.Date
import java.util.Locale

enum class SchoolCodeErrorReason {
    EMPTY,
    TOO_SHORT,
    TOO_LONG,
    INVALID_CHARS
}

sealed interface SchoolCodeResult {
    data class Valid(val code: String) : SchoolCodeResult
    data class Invalid(val reason: SchoolCodeErrorReason) : SchoolCodeResult
}

enum class InviteCodeErrorReason {
    EMPTY,
    TOO_SHORT,
    TOO_LONG,
    INVALID_CHARS
}

sealed interface InviteCodeResult {
    data class Valid(val code: String) : InviteCodeResult
    data class Invalid(val reason: InviteCodeErrorReason) : InviteCodeResult
}

data class SchoolCodeLookupCandidate(
    val displayCode: String,
    val docId: String
)

object SchoolCodeNormalizer {
    const val MIN_ORG_CODE_LEN = 4
    const val MAX_ORG_CODE_LEN = 30
    const val MIN_INVITE_CODE_LEN = 6
    const val MAX_INVITE_CODE_LEN = 32

    private val ZERO_WIDTH_REGEX = Regex("""[\u200B-\u200D\uFEFF\u00AD]""")
    private val HYPHEN_CHARS_REGEX = Regex("""[\u002D\u2010\u2011\u2012\u2013\u2014\u2015\u2212\uFE58\uFE63\uFF0D]""")
    private val STRIP_SEPARATORS_REGEX = Regex("""[\s\u002D\u2010\u2011\u2012\u2013\u2014\u2015\u2212\uFE58\uFE63\uFF0D_]+""")
    private val WHITESPACE_REGEX = Regex("""\s+""")
    private val MULTI_HYPHEN_REGEX = Regex("""-{2,}""")
    private val MAIN_ORG_CODE_DOC_ID_REGEX = Regex("""^[a-z0-9][a-z0-9\-]{2,28}[a-z0-9]$""")

    /**
     * Returns true when raw input contains any hyphen/dash character.
     */
    fun containsHyphen(raw: String?): Boolean =
        raw != null && HYPHEN_CHARS_REGEX.containsMatchIn(raw)

    private fun preprocessRawCodeInput(raw: String?): String {
        if (raw == null) return ""
        val nfkc = Normalizer.normalize(raw, Normalizer.Form.NFKC)
        val noZeroWidth = nfkc.replace(ZERO_WIDTH_REGEX, "")
        return buildString(noZeroWidth.length) {
            for (ch in noZeroWidth) {
                when (ch) {
                    in '\u0966'..'\u096F' -> append(('0'.code + (ch.code - '\u0966'.code)).toChar())
                    '\u00A0', '\u3000' -> append(' ')
                    else -> append(ch)
                }
            }
        }.trim()
    }

    fun cleanRawCodeInput(raw: String?): String {
        return preprocessRawCodeInput(raw)
            .replace(STRIP_SEPARATORS_REGEX, "")
            .uppercase(Locale.US)
    }

    /**
     * Normalizes a school code while preserving hyphen separators to match Main's `orgCodes/{docId}` rule:
     * NFKC + zero-width strip + Hindi digit folding -> normalize dashes to `-` -> remove spaces ->
     * collapse multiple `-` to single `-` -> strip leading/trailing `-` -> UPPERCASE for display.
     */
    fun cleanSchoolCodePreservingHyphens(raw: String?): String {
        return preprocessRawCodeInput(raw)
            .replace(HYPHEN_CHARS_REGEX, "-")
            .replace(WHITESPACE_REGEX, "")
            .replace(MULTI_HYPHEN_REGEX, "-")
            .trim('-')
            .uppercase(Locale.US)
    }

    fun normalizeSchoolCode(raw: String?): SchoolCodeResult {
        val cleaned = cleanRawCodeInput(raw)
        if (cleaned.isEmpty()) return SchoolCodeResult.Invalid(SchoolCodeErrorReason.EMPTY)
        if (cleaned.any { it !in 'A'..'Z' && it !in '0'..'9' }) {
            return SchoolCodeResult.Invalid(SchoolCodeErrorReason.INVALID_CHARS)
        }
        if (cleaned.length < MIN_ORG_CODE_LEN) {
            return SchoolCodeResult.Invalid(SchoolCodeErrorReason.TOO_SHORT)
        }
        if (cleaned.length > MAX_ORG_CODE_LEN) {
            return SchoolCodeResult.Invalid(SchoolCodeErrorReason.TOO_LONG)
        }
        return SchoolCodeResult.Valid(cleaned)
    }

    fun normalizeSchoolCodePreservingHyphens(raw: String?): SchoolCodeResult {
        val cleaned = cleanSchoolCodePreservingHyphens(raw)
        if (cleaned.isEmpty()) return SchoolCodeResult.Invalid(SchoolCodeErrorReason.EMPTY)
        val docId = orgCodeDocId(cleaned)
        if (docId.any { it !in 'a'..'z' && it !in '0'..'9' && it != '-' }) {
            return SchoolCodeResult.Invalid(SchoolCodeErrorReason.INVALID_CHARS)
        }
        if (docId.length < MIN_ORG_CODE_LEN) {
            return SchoolCodeResult.Invalid(SchoolCodeErrorReason.TOO_SHORT)
        }
        if (docId.length > MAX_ORG_CODE_LEN) {
            return SchoolCodeResult.Invalid(SchoolCodeErrorReason.TOO_LONG)
        }
        if (!MAIN_ORG_CODE_DOC_ID_REGEX.matches(docId)) {
            return SchoolCodeResult.Invalid(SchoolCodeErrorReason.INVALID_CHARS)
        }
        return SchoolCodeResult.Valid(cleaned)
    }

    /**
     * Ordered Firestore `orgCodes/{docId}` lookup candidates:
     * 1) Hyphen-preserved normalized code (Main `^[a-z0-9][a-z0-9\-]{2,28}[a-z0-9]$`)
     * 2) Existing stripped-separator code (only when valid, distinct, and primary was not rejected for length).
     */
    fun schoolCodeLookupCandidates(raw: String?): List<SchoolCodeLookupCandidate> {
        val primary = normalizeSchoolCodePreservingHyphens(raw)
        val stripped = normalizeSchoolCode(raw)
        val candidates = ArrayList<SchoolCodeLookupCandidate>(2)
        if (primary is SchoolCodeResult.Valid) {
            val primaryDocId = orgCodeDocId(primary.code)
            candidates += SchoolCodeLookupCandidate(displayCode = primary.code, docId = primaryDocId)
            if (stripped is SchoolCodeResult.Valid) {
                val strippedDocId = orgCodeDocId(stripped.code)
                if (strippedDocId != primaryDocId) {
                    candidates += SchoolCodeLookupCandidate(displayCode = stripped.code, docId = strippedDocId)
                }
            }
        } else if (
            primary is SchoolCodeResult.Invalid &&
            primary.reason == SchoolCodeErrorReason.INVALID_CHARS &&
            stripped is SchoolCodeResult.Valid
        ) {
            candidates += SchoolCodeLookupCandidate(displayCode = stripped.code, docId = orgCodeDocId(stripped.code))
        }
        return candidates
    }

    fun schoolCodeLookupError(raw: String?): SchoolCodeErrorReason? {
        if (schoolCodeLookupCandidates(raw).isNotEmpty()) return null
        return (normalizeSchoolCodePreservingHyphens(raw) as? SchoolCodeResult.Invalid)?.reason
    }

    fun matchesSchoolCode(rawInput: String?, canonicalOrgCode: String): Boolean {
        val canonicalDocId = orgCodeDocId(canonicalOrgCode)
        if (canonicalDocId.isEmpty()) return false
        return schoolCodeLookupCandidates(rawInput).any { it.docId == canonicalDocId }
    }

    /** Lowercases a normalized org code strictly for Firestore `orgCodes/{docId}` lookups (Main n2 rule). */
    fun orgCodeDocId(normalized: String): String =
        normalized.trim().lowercase(Locale.US)

    fun normalizeInviteCode(raw: String?): InviteCodeResult {
        val cleaned = cleanRawCodeInput(raw)
        if (cleaned.isEmpty()) return InviteCodeResult.Invalid(InviteCodeErrorReason.EMPTY)
        if (cleaned.any { it !in 'A'..'Z' && it !in '0'..'9' }) {
            return InviteCodeResult.Invalid(InviteCodeErrorReason.INVALID_CHARS)
        }
        if (cleaned.length < MIN_INVITE_CODE_LEN) {
            return InviteCodeResult.Invalid(InviteCodeErrorReason.TOO_SHORT)
        }
        if (cleaned.length > MAX_INVITE_CODE_LEN) {
            return InviteCodeResult.Invalid(InviteCodeErrorReason.TOO_LONG)
        }
        return InviteCodeResult.Valid(cleaned)
    }
}

object OrgJoinPayloadBuilder {
    const val MAX_NAME_LEN = 120
    const val MAX_EMAIL_LEN = 160
    const val MAX_PHONE_LEN = 40
    const val MAX_MESSAGE_LEN = 400
    const val ROLE_MODE_SINGLE = "single"
    const val ROLE_MODE_BY_CHOICE = "by_choice"
    val ALLOWED_REMOTE_ROLES = setOf("OTHER", "DRIVER", "HELPER")

    fun resolveRequestedRole(remoteConfigRole: String?): String {
        val clean = remoteConfigRole?.trim()?.uppercase(Locale.US).orEmpty()
        return if (clean in ALLOWED_REMOTE_ROLES) clean else "OTHER"
    }

    fun resolveJoinRoleMode(rawMode: String?): String {
        val clean = rawMode?.trim()?.lowercase(Locale.US).orEmpty()
        return if (clean == ROLE_MODE_BY_CHOICE) ROLE_MODE_BY_CHOICE else ROLE_MODE_SINGLE
    }

    fun resolveRoleForSubmission(
        remoteConfigRole: String?,
        joinRoleMode: String?,
        choice: TransportJoinRoleChoice
    ): String {
        return when (resolveJoinRoleMode(joinRoleMode)) {
            ROLE_MODE_BY_CHOICE -> when (choice) {
                TransportJoinRoleChoice.DRIVER -> "DRIVER"
                TransportJoinRoleChoice.HELPER_CONDUCTOR -> "HELPER"
                TransportJoinRoleChoice.TRANSPORT_IN_CHARGE -> "OTHER"
            }
            else -> resolveRequestedRole(remoteConfigRole)
        }
    }

    fun truncate(raw: String?, maxLen: Int): String {
        val cleaned = raw?.trim().orEmpty()
        return if (cleaned.length <= maxLen) cleaned else cleaned.take(maxLen)
    }

    fun cleanPhone(rawPhone: String?): String {
        if (rawPhone == null) return ""
        val mapped = buildString(rawPhone.length) {
            for (ch in rawPhone) {
                when (ch) {
                    in '\u0966'..'\u096F' -> append(('0'.code + (ch.code - '\u0966'.code)).toChar())
                    else -> append(ch)
                }
            }
        }
        return truncate(mapped, MAX_PHONE_LEN)
    }

    fun composeJoinMessage(
        roleChoice: TransportJoinRoleChoice,
        phone: String?,
        freeMessage: String?
    ): String {
        val cleanPhone = cleanPhone(phone)
        val cleanNote = freeMessage?.trim().orEmpty()
        val prefix = if (cleanPhone.isNotEmpty()) {
            "Role requested: ${roleChoice.labelEn} — $cleanPhone"
        } else {
            "Role requested: ${roleChoice.labelEn}"
        }
        val combined = if (cleanNote.isNotEmpty()) {
            "$prefix | $cleanNote"
        } else {
            prefix
        }
        return truncate(combined, MAX_MESSAGE_LEN)
    }

    fun buildUserCreateFields(
        uid: String,
        name: String,
        email: String,
        serverTimestampToken: Any
    ): Map<String, Any> = linkedMapOf(
        "uid" to uid,
        "name" to truncate(name, MAX_NAME_LEN),
        "email" to truncate(email, MAX_EMAIL_LEN),
        "memberships" to emptyList<Map<String, Any>>(),
        "pendingRequests" to emptyList<Map<String, Any>>(),
        "createdAt" to serverTimestampToken,
        "updatedAt" to serverTimestampToken
    )

    fun buildJoinRequestSetFields(
        uid: String,
        name: String,
        email: String,
        phone: String,
        message: String,
        requestedRole: String,
        serverTimestampToken: Any
    ): Map<String, Any> = linkedMapOf(
        "uid" to uid,
        "name" to truncate(name, MAX_NAME_LEN),
        "email" to truncate(email, MAX_EMAIL_LEN),
        "phone" to cleanPhone(phone),
        "message" to truncate(message, MAX_MESSAGE_LEN),
        "requestedRole" to requestedRole,
        "status" to "pending",
        "rejectionReason" to "",
        "createdAt" to serverTimestampToken,
        "updatedAt" to serverTimestampToken
    )

    fun buildJoinRequestUpdateFields(
        name: String,
        phone: String,
        message: String,
        requestedRole: String,
        serverTimestampToken: Any
    ): Map<String, Any> = linkedMapOf(
        "name" to truncate(name, MAX_NAME_LEN),
        "phone" to cleanPhone(phone),
        "message" to truncate(message, MAX_MESSAGE_LEN),
        "requestedRole" to requestedRole,
        "status" to "pending",
        "rejectionReason" to "",
        "reviewedByUid" to "",
        "updatedAt" to serverTimestampToken
    )

    fun buildUserPendingRequestsWithReplacement(
        existingEntries: List<Map<String, Any?>>,
        orgId: String,
        orgName: String,
        orgCode: String,
        requestedRole: String,
        phone: String,
        message: String
    ): List<Map<String, Any>> {
        val kept = existingEntries.mapNotNull { entry ->
            val entryOrg = (entry["orgId"] as? String)?.trim().orEmpty()
            if (entryOrg.isEmpty() || entryOrg == orgId) null else sanitizeAnyMap(entry)
        }
        val newEntry: Map<String, Any> = linkedMapOf(
            "orgId" to orgId,
            "orgName" to orgName,
            "orgCode" to orgCode,
            "requestedRole" to requestedRole,
            "status" to "pending",
            "phone" to cleanPhone(phone),
            "message" to truncate(message, MAX_MESSAGE_LEN),
            "rejectionReason" to ""
        )
        return kept + newEntry
    }

    fun buildUserPendingRequestsRemovingOrg(
        existingEntries: List<Map<String, Any?>>,
        orgId: String
    ): List<Map<String, Any>> = existingEntries.mapNotNull { entry ->
        val entryOrg = (entry["orgId"] as? String)?.trim().orEmpty()
        if (entryOrg.isEmpty() || entryOrg == orgId) null else sanitizeAnyMap(entry)
    }

    fun buildMemberSetFields(
        uid: String,
        name: String,
        email: String,
        presetRole: String,
        allSchools: Boolean,
        schools: List<String>,
        permissions: Map<String, Any?>,
        inviteCode: String,
        serverTimestampToken: Any
    ): Map<String, Any> {
        val copiedPermissions = LinkedHashMap<String, Any>()
        permissions.forEach { (k, v) ->
            if (v != null) {
                copiedPermissions[k] = v
            }
        }
        return linkedMapOf(
            "uid" to uid,
            "name" to truncate(name, MAX_NAME_LEN),
            "email" to truncate(email, MAX_EMAIL_LEN),
            "mobile" to "",
            "role" to presetRole,
            "status" to "active",
            "allSchools" to allSchools,
            "schools" to schools,
            "permissions" to copiedPermissions,
            "teacherProfileCompleted" to (presetRole != "TEACHER"),
            "teacherPhotoBase64" to "",
            "requestedSubjects" to emptyList<Any>(),
            "requestedClasses" to emptyList<Any>(),
            "assignedClassSubjects" to emptyList<Any>(),
            "inviteCodeUsed" to inviteCode,
            "lastActiveAt" to serverTimestampToken,
            "createdAt" to serverTimestampToken,
            "updatedAt" to serverTimestampToken
        )
    }

    fun buildUserMembershipsWithUpsert(
        existingEntries: List<Map<String, Any?>>,
        orgId: String,
        orgName: String,
        orgCode: String,
        role: String,
        status: String = "active"
    ): List<Map<String, Any>> {
        val kept = existingEntries.mapNotNull { entry ->
            val entryOrg = (entry["orgId"] as? String)?.trim().orEmpty()
            if (entryOrg.isEmpty() || entryOrg == orgId) null else sanitizeAnyMap(entry)
        }
        val newEntry: Map<String, Any> = linkedMapOf(
            "orgId" to orgId,
            "orgName" to orgName,
            "orgCode" to orgCode,
            "role" to role,
            "status" to status
        )
        return kept + newEntry
    }

    private fun sanitizeAnyMap(raw: Map<String, Any?>): Map<String, Any> {
        val out = LinkedHashMap<String, Any>()
        raw.forEach { (k, v) ->
            if (v != null) out[k] = v
        }
        return out
    }
}

sealed interface InviteDocValidationResult {
    data class Valid(
        val presetRole: String,
        val allSchools: Boolean,
        val schools: List<String>,
        val permissions: Map<String, Any?>
    ) : InviteDocValidationResult

    data object NotFound : InviteDocValidationResult
    data object AlreadyUsed : InviteDocValidationResult
    data object Expired : InviteDocValidationResult
}

object OrgJoinTolerantParsers {

    fun parseOrgCodeDoc(code: String, data: Map<String, Any?>?): OrgCodeLookupResult? {
        if (data == null) return null
        val orgId = (data["orgId"] as? String)?.trim().orEmpty()
        if (orgId.isEmpty()) return null
        val orgName = ((data["name"] as? String) ?: (data["orgName"] as? String))?.trim()
            ?.takeIf { it.isNotEmpty() } ?: orgId
        val ownerUid = (data["ownerUid"] as? String)?.trim().orEmpty()
        val createdAtMs = parseTimestampMs(data["createdAt"])
        return OrgCodeLookupResult(
            orgId = orgId,
            orgName = orgName,
            orgCode = code,
            ownerUid = ownerUid,
            createdAtMs = createdAtMs
        )
    }

    fun parseUserDoc(uid: String, data: Map<String, Any?>?): UserJoinProfile {
        if (data == null) return UserJoinProfile(uid = uid)
        val rawMemberships = extractMapList(data["memberships"])
        val rawPending = extractMapList(data["pendingRequests"])

        val memberships = rawMemberships.mapNotNull { entry ->
            val orgId = (entry["orgId"] as? String)?.trim().orEmpty()
            if (orgId.isEmpty()) return@mapNotNull null
            OrgMembership(
                orgId = orgId,
                orgName = ((entry["orgName"] as? String) ?: (entry["name"] as? String))?.trim()
                    ?.takeIf { it.isNotEmpty() } ?: orgId,
                orgCode = (entry["orgCode"] as? String)?.trim().orEmpty(),
                role = (entry["role"] as? String)?.trim()?.ifEmpty { "OTHER" } ?: "OTHER",
                status = (entry["status"] as? String)?.trim()?.ifEmpty { "active" } ?: "active"
            )
        }

        val pending = rawPending.mapNotNull { entry ->
            val orgId = (entry["orgId"] as? String)?.trim().orEmpty()
            if (orgId.isEmpty()) return@mapNotNull null
            PendingJoinRequest(
                orgId = orgId,
                orgName = ((entry["orgName"] as? String) ?: (entry["name"] as? String))?.trim()
                    ?.takeIf { it.isNotEmpty() } ?: orgId,
                orgCode = (entry["orgCode"] as? String)?.trim().orEmpty(),
                requestedRole = (entry["requestedRole"] as? String)?.trim()?.ifEmpty { "OTHER" } ?: "OTHER",
                status = (entry["status"] as? String)?.trim()?.ifEmpty { "pending" } ?: "pending",
                phone = (entry["phone"] as? String)?.trim().orEmpty(),
                message = (entry["message"] as? String)?.trim().orEmpty(),
                rejectionReason = (entry["rejectionReason"] as? String)?.trim().orEmpty(),
                createdAtMs = parseTimestampMs(entry["createdAt"]),
                updatedAtMs = parseTimestampMs(entry["updatedAt"])
            )
        }

        return UserJoinProfile(
            uid = (data["uid"] as? String)?.trim()?.ifEmpty { uid } ?: uid,
            name = (data["name"] as? String)?.trim().orEmpty(),
            email = (data["email"] as? String)?.trim().orEmpty(),
            memberships = memberships,
            pendingRequests = pending,
            rawPendingRequestMaps = rawPending,
            rawMembershipMaps = rawMemberships
        )
    }

    fun parseJoinRequestDoc(
        orgId: String,
        fallbackOrgName: String,
        fallbackOrgCode: String,
        data: Map<String, Any?>?
    ): PendingJoinRequest? {
        if (data == null) return null
        val status = (data["status"] as? String)?.trim()?.lowercase(Locale.US)?.ifEmpty { "pending" }
            ?: "pending"
        return PendingJoinRequest(
            orgId = orgId,
            orgName = ((data["orgName"] as? String) ?: fallbackOrgName).ifBlank { orgId },
            orgCode = fallbackOrgCode,
            requestedRole = (data["requestedRole"] as? String)?.trim()?.ifEmpty { "OTHER" } ?: "OTHER",
            status = status,
            phone = (data["phone"] as? String)?.trim().orEmpty(),
            message = (data["message"] as? String)?.trim().orEmpty(),
            rejectionReason = (data["rejectionReason"] as? String)?.trim().orEmpty(),
            reviewedByUid = (data["reviewedByUid"] as? String)?.trim().orEmpty(),
            createdAtMs = parseTimestampMs(data["createdAt"]),
            updatedAtMs = parseTimestampMs(data["updatedAt"])
        )
    }

    fun validateInviteDoc(data: Map<String, Any?>?, nowMs: Long): InviteDocValidationResult {
        if (data == null) return InviteDocValidationResult.NotFound
        val usedByUid = (data["usedByUid"] as? String)?.trim().orEmpty()
        if (usedByUid.isNotEmpty()) return InviteDocValidationResult.AlreadyUsed

        val expiresAtMs = parseTimestampMs(data["expiresAt"])
            ?: return InviteDocValidationResult.Expired
        if (expiresAtMs <= nowMs) return InviteDocValidationResult.Expired

        val presetRole = (data["presetRole"] as? String)?.trim()?.ifEmpty { "OTHER" } ?: "OTHER"
        val allSchools = (data["allSchools"] as? Boolean) == true
        val schools = (data["schools"] as? List<*>)
            ?.mapNotNull { (it as? String)?.trim()?.takeIf { s -> s.isNotEmpty() } }
            ?: emptyList()
        val rawPerm = (data["permissions"] as? Map<*, *>)
        val permissions = LinkedHashMap<String, Any?>()
        rawPerm?.forEach { (k, v) ->
            val key = k as? String
            if (!key.isNullOrBlank()) {
                permissions[key] = v
            }
        }
        return InviteDocValidationResult.Valid(
            presetRole = presetRole,
            allSchools = allSchools,
            schools = schools,
            permissions = permissions
        )
    }

    fun isMemberDocActive(data: Map<String, Any?>?): Boolean {
        if (data == null) return false
        val status = (data["status"] as? String)?.trim().orEmpty()
        return status.equals("active", ignoreCase = true)
    }

    fun parseTimestampMs(raw: Any?): Long? = when (raw) {
        is Timestamp -> raw.toDate().time
        is Date -> raw.time
        is Number -> {
            val v = raw.toLong()
            if (v <= 0L) null else if (v < 10_000_000_000L) v * 1000L else v
        }
        is String -> {
            val trimmed = raw.trim()
            trimmed.toLongOrNull()?.let { n ->
                if (n <= 0L) null else if (n < 10_000_000_000L) n * 1000L else n
            }
        }
        else -> null
    }

    private fun extractMapList(raw: Any?): List<Map<String, Any?>> {
        val list = raw as? List<*> ?: return emptyList()
        return list.mapNotNull { item ->
            val map = item as? Map<*, *> ?: return@mapNotNull null
            val out = LinkedHashMap<String, Any?>()
            map.forEach { (k, v) ->
                val key = k as? String
                if (!key.isNullOrBlank()) {
                    out[key] = v
                }
            }
            out
        }
    }
}

sealed interface BusLinkGateResult {
    data class Allowed(val orgId: String) : BusLinkGateResult
    data object BlockedNoMembership : BusLinkGateResult
    data class BlockedWrongOrg(
        val chosenOrgId: String,
        val chosenOrgName: String,
        val tokenOrgId: String
    ) : BusLinkGateResult
}

object OrgJoinStatusResolver {

    fun resolveApprovalState(
        orgId: String,
        userProfile: UserJoinProfile,
        joinRequestDocExists: Boolean,
        joinRequestDoc: PendingJoinRequest?,
        directMemberDocActive: Boolean,
        locallyCancelled: Boolean
    ): JoinApprovalState {
        if (locallyCancelled) return JoinApprovalState.NONE
        val membershipInUser = userProfile.memberships.firstOrNull { it.orgId == orgId }
        if (directMemberDocActive || membershipInUser?.isActive == true) {
            return JoinApprovalState.ACTIVE
        }
        val reqFromUser = userProfile.pendingRequests.firstOrNull { it.orgId == orgId }
        val effectiveReq = joinRequestDoc ?: reqFromUser
        if (effectiveReq == null) {
            return if (!joinRequestDocExists) JoinApprovalState.REMOVED else JoinApprovalState.NONE
        }
        return when {
            effectiveReq.isRejected -> JoinApprovalState.REJECTED
            effectiveReq.isApproved -> JoinApprovalState.APPROVED_SYNCING
            effectiveReq.isPending -> JoinApprovalState.PENDING
            else -> JoinApprovalState.REMOVED
        }
    }

    fun selectEffectiveOrgId(
        activeMemberships: List<OrgMembership>,
        persistedOrgId: String?
    ): String? {
        val active = activeMemberships.filter { it.isActive }
        if (active.isEmpty()) return null
        return active.firstOrNull { it.orgId == persistedOrgId }?.orgId ?: active.first().orgId
    }

    fun checkBusLinkGate(
        activeMemberships: List<OrgMembership>,
        selectedOrgId: String?,
        rawBusToken: String
    ): BusLinkGateResult {
        val active = activeMemberships.filter { it.isActive }
        if (active.isEmpty()) return BusLinkGateResult.BlockedNoMembership

        val effectiveOrg = active.firstOrNull { it.orgId == selectedOrgId } ?: active.first()
        val parsed = LinkTokenParser.parse(rawBusToken)
        if (parsed is TokenParseResult.Valid && parsed.orgId != effectiveOrg.orgId) {
            return BusLinkGateResult.BlockedWrongOrg(
                chosenOrgId = effectiveOrg.orgId,
                chosenOrgName = effectiveOrg.orgName,
                tokenOrgId = parsed.orgId
            )
        }
        return BusLinkGateResult.Allowed(effectiveOrg.orgId)
    }
}
