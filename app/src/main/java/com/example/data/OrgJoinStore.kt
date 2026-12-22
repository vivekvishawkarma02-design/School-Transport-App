package com.example.data

import com.example.domain.InviteDocValidationResult
import com.example.domain.OrgJoinPayloadBuilder
import com.example.domain.OrgJoinTolerantParsers
import com.example.domain.SchoolCodeNormalizer
import com.example.domain.TimeProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

fun interface OrgJoinListenerHandle {
    fun remove()
}

interface InviteTransactionContext {
    fun getInviteDoc(): Map<String, Any?>?
    fun getUserDoc(): Map<String, Any?>?
    fun updateInviteDoc(fields: Map<String, Any>)
    fun setMemberDoc(fields: Map<String, Any>)
    fun updateUserDoc(fields: Map<String, Any>)
}

interface OrgJoinStore {
    suspend fun getOrgCodeDoc(code: String): Map<String, Any?>?
    suspend fun getUserDoc(uid: String): Map<String, Any?>?
    suspend fun createUserDocIfMissing(uid: String, fields: Map<String, Any>): Boolean
    suspend fun getJoinRequestDoc(orgId: String, uid: String): Map<String, Any?>?
    suspend fun getMemberDoc(orgId: String, uid: String): Map<String, Any?>?

    suspend fun submitJoinRequestBatch(
        orgId: String,
        uid: String,
        joinRequestExists: Boolean,
        joinRequestFields: Map<String, Any>,
        userPendingRequests: List<Map<String, Any>>,
        updatedAtToken: Any
    )

    suspend fun cancelJoinRequestBatch(
        orgId: String,
        uid: String,
        userPendingRequests: List<Map<String, Any>>,
        updatedAtToken: Any
    )

    suspend fun clearPendingRequestsBestEffortOnDelete(
        uid: String,
        pendingOrgIds: List<String>,
        updatedAtToken: Any
    )

    suspend fun <T> runInviteTransaction(
        orgId: String,
        inviteCode: String,
        uid: String,
        block: (InviteTransactionContext) -> T
    ): T

    fun observeUserDoc(uid: String): Flow<Result<Map<String, Any?>?>>
    fun observeJoinRequestDoc(orgId: String, uid: String): Flow<Result<Map<String, Any?>?>>
}

class DemoOrgJoinStore(
    private val timeProvider: TimeProvider,
    private val isMembershipRemovedProvider: () -> Boolean = { DemoAccessSimulation.isRemoved() }
) : OrgJoinStore {
    private val userDocs = LinkedHashMap<String, MutableMap<String, Any?>>()
    private val joinRequestDocs = LinkedHashMap<String, MutableMap<String, Any?>>()
    private val memberDocs = LinkedHashMap<String, MutableMap<String, Any?>>()
    private val inviteDocs = LinkedHashMap<String, MutableMap<String, Any?>>()

    private val userStreams = LinkedHashMap<String, MutableStateFlow<Result<Map<String, Any?>?>>>()
    private val joinRequestStreams = LinkedHashMap<String, MutableStateFlow<Result<Map<String, Any?>?>>>()
    private val requestSubmittedAtMs = LinkedHashMap<String, Long>()

    init {
        resetDemoState()
    }

    fun resetDemoState() {
        userDocs.clear()
        joinRequestDocs.clear()
        memberDocs.clear()
        requestSubmittedAtMs.clear()
        inviteDocs.clear()
        inviteDocs["$DEMO_ORG_ID/$DEMO_INVITE_CODE"] = linkedMapOf(
            "presetRole" to "OTHER",
            "allSchools" to false,
            "schools" to listOf("sch_greenfield"),
            "permissions" to mapOf("canViewTransport" to true, "roleLabel" to "Driver"),
            "expiresAt" to (timeProvider.nowMs() + 30L * 86_400_000L),
            "usedByUid" to ""
        )
        userStreams.values.forEach { it.value = Result.success(null) }
        joinRequestStreams.values.forEach { it.value = Result.success(null) }
    }

    override suspend fun getOrgCodeDoc(code: String): Map<String, Any?>? {
        if (SchoolCodeNormalizer.orgCodeDocId(code) != SchoolCodeNormalizer.orgCodeDocId(DEMO_ORG_CODE)) return null
        return linkedMapOf(
            "orgId" to DEMO_ORG_ID,
            "name" to DEMO_ORG_NAME,
            "ownerUid" to "demo_admin_owner",
            "createdAt" to (timeProvider.nowMs() - 86_400_000L)
        )
    }

    override suspend fun getUserDoc(uid: String): Map<String, Any?>? {
        maybeAutoApproveDemoRequests(uid)
        return userDocs[uid]?.toMap()
    }

    override suspend fun createUserDocIfMissing(uid: String, fields: Map<String, Any>): Boolean {
        if (userDocs.containsKey(uid)) return false
        val copy = LinkedHashMap<String, Any?>()
        fields.forEach { (k, v) -> copy[k] = resolveDemoToken(v) }
        userDocs[uid] = copy
        emitUser(uid)
        return true
    }

    override suspend fun getJoinRequestDoc(orgId: String, uid: String): Map<String, Any?>? {
        maybeAutoApproveDemoRequests(uid)
        return joinRequestDocs["$orgId/$uid"]?.toMap()
    }

    override suspend fun getMemberDoc(orgId: String, uid: String): Map<String, Any?>? {
        if (isMembershipRemovedProvider()) return null
        maybeAutoApproveDemoRequests(uid)
        return memberDocs["$orgId/$uid"]?.toMap()
    }

    override suspend fun submitJoinRequestBatch(
        orgId: String,
        uid: String,
        joinRequestExists: Boolean,
        joinRequestFields: Map<String, Any>,
        userPendingRequests: List<Map<String, Any>>,
        updatedAtToken: Any
    ) {
        val key = "$orgId/$uid"
        val reqMap = (if (joinRequestExists) joinRequestDocs[key] else null) ?: LinkedHashMap()
        joinRequestFields.forEach { (k, v) ->
            reqMap[k] = resolveDemoToken(v)
        }
        joinRequestDocs[key] = reqMap
        requestSubmittedAtMs[key] = timeProvider.nowMs()

        val uMap = userDocs.getOrPut(uid) {
            linkedMapOf("uid" to uid, "memberships" to emptyList<Map<String, Any>>())
        }
        uMap["pendingRequests"] = userPendingRequests
        uMap["updatedAt"] = timeProvider.nowMs()

        emitJoinReq(orgId, uid)
        emitUser(uid)
    }

    override suspend fun cancelJoinRequestBatch(
        orgId: String,
        uid: String,
        userPendingRequests: List<Map<String, Any>>,
        updatedAtToken: Any
    ) {
        val key = "$orgId/$uid"
        joinRequestDocs.remove(key)
        requestSubmittedAtMs.remove(key)
        userDocs[uid]?.let { uMap ->
            uMap["pendingRequests"] = userPendingRequests
            uMap["updatedAt"] = timeProvider.nowMs()
        }
        emitJoinReq(orgId, uid)
        emitUser(uid)
    }

    override suspend fun clearPendingRequestsBestEffortOnDelete(
        uid: String,
        pendingOrgIds: List<String>,
        updatedAtToken: Any
    ) {
        for (orgId in pendingOrgIds) {
            val key = "$orgId/$uid"
            joinRequestDocs.remove(key)
            requestSubmittedAtMs.remove(key)
            emitJoinReq(orgId, uid)
        }
        userDocs[uid]?.let { uMap ->
            uMap["pendingRequests"] = emptyList<Map<String, Any>>()
            uMap["updatedAt"] = timeProvider.nowMs()
        }
        emitUser(uid)
    }

    override suspend fun <T> runInviteTransaction(
        orgId: String,
        inviteCode: String,
        uid: String,
        block: (InviteTransactionContext) -> T
    ): T {
        val invKey = "$orgId/$inviteCode"
        val memKey = "$orgId/$uid"
        val ctx = object : InviteTransactionContext {
            override fun getInviteDoc(): Map<String, Any?>? = inviteDocs[invKey]?.toMap()
            override fun getUserDoc(): Map<String, Any?>? = userDocs[uid]?.toMap()
            override fun updateInviteDoc(fields: Map<String, Any>) {
                val target = inviteDocs.getOrPut(invKey) { LinkedHashMap() }
                fields.forEach { (k, v) -> target[k] = resolveDemoToken(v) }
            }

            override fun setMemberDoc(fields: Map<String, Any>) {
                val target = LinkedHashMap<String, Any?>()
                fields.forEach { (k, v) -> target[k] = resolveDemoToken(v) }
                memberDocs[memKey] = target
            }

            override fun updateUserDoc(fields: Map<String, Any>) {
                val target = userDocs.getOrPut(uid) { LinkedHashMap() }
                fields.forEach { (k, v) -> target[k] = resolveDemoToken(v) }
            }
        }
        val result = block(ctx)
        emitUser(uid)
        return result
    }

    override fun observeUserDoc(uid: String): Flow<Result<Map<String, Any?>?>> {
        val flow = userStreams.getOrPut(uid) {
            MutableStateFlow(Result.success(userDocs[uid]?.toMap()))
        }
        return flow.map {
            maybeAutoApproveDemoRequests(uid)
            Result.success(userDocs[uid]?.toMap())
        }
    }

    override fun observeJoinRequestDoc(orgId: String, uid: String): Flow<Result<Map<String, Any?>?>> {
        val key = "$orgId/$uid"
        val flow = joinRequestStreams.getOrPut(key) {
            MutableStateFlow(Result.success(joinRequestDocs[key]?.toMap()))
        }
        return flow.map {
            maybeAutoApproveDemoRequests(uid)
            Result.success(joinRequestDocs[key]?.toMap())
        }
    }

    fun maybeAutoApproveDemoRequests(uid: String) {
        val key = "$DEMO_ORG_ID/$uid"
        val submittedAt = requestSubmittedAtMs[key] ?: return
        val req = joinRequestDocs[key] ?: return
        val status = (req["status"] as? String).orEmpty()
        if (!status.equals("pending", ignoreCase = true)) return
        if (timeProvider.nowMs() - submittedAt < AUTO_APPROVE_DELAY_MS) return

        val now = timeProvider.nowMs()
        val role = (req["requestedRole"] as? String)?.ifBlank { "OTHER" } ?: "OTHER"
        val name = (req["name"] as? String).orEmpty()
        val email = (req["email"] as? String).orEmpty()
        val phone = (req["phone"] as? String).orEmpty()

        req["status"] = "approved"
        req["updatedAt"] = now

        memberDocs[key] = linkedMapOf(
            "uid" to uid,
            "name" to name,
            "email" to email,
            "mobile" to phone,
            "role" to role,
            "status" to "active",
            "createdAt" to now,
            "updatedAt" to now
        )

        val uMap = userDocs.getOrPut(uid) { linkedMapOf("uid" to uid) }
        val existingMem = OrgJoinTolerantParsers.parseUserDoc(uid, uMap).rawMembershipMaps
        val updatedMem = OrgJoinPayloadBuilder.buildUserMembershipsWithUpsert(
            existingEntries = existingMem,
            orgId = DEMO_ORG_ID,
            orgName = DEMO_ORG_NAME,
            orgCode = DEMO_ORG_CODE,
            role = role,
            status = "active"
        )
        val existingPending = OrgJoinTolerantParsers.parseUserDoc(uid, uMap).rawPendingRequestMaps
        val updatedPending = OrgJoinPayloadBuilder.buildUserPendingRequestsRemovingOrg(
            existingEntries = existingPending,
            orgId = DEMO_ORG_ID
        )
        uMap["memberships"] = updatedMem
        uMap["pendingRequests"] = updatedPending
        uMap["updatedAt"] = now

        emitJoinReq(DEMO_ORG_ID, uid)
        emitUser(uid)
    }

    private fun resolveDemoToken(value: Any): Any =
        if (value == DEMO_SERVER_TS) timeProvider.nowMs() else value

    private fun emitUser(uid: String) {
        userStreams[uid]?.value = Result.success(userDocs[uid]?.toMap())
    }

    private fun emitJoinReq(orgId: String, uid: String) {
        joinRequestStreams["$orgId/$uid"]?.value = Result.success(joinRequestDocs["$orgId/$uid"]?.toMap())
    }

    companion object {
        const val DEMO_ORG_CODE = "DEMO01"
        const val DEMO_ORG_ID = "demo_school_01"
        const val DEMO_ORG_NAME = "Demo Public School"
        const val DEMO_INVITE_CODE = "DEMOINV1"
        const val AUTO_APPROVE_DELAY_MS = 5_000L
        const val DEMO_SERVER_TS = "__DEMO_SERVER_TS__"
    }
}
