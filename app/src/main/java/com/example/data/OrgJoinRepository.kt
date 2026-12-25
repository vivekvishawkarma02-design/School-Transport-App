package com.example.data

import com.example.domain.InviteDocValidationResult
import com.example.domain.OrgJoinErrorCode
import com.example.domain.OrgJoinErrorMapper
import com.example.domain.OrgJoinFailure
import com.example.domain.OrgJoinPayloadBuilder
import com.example.domain.OrgJoinTolerantParsers
import com.example.domain.SchoolCodeErrorReason
import com.example.domain.SchoolCodeNormalizer
import com.example.domain.InviteCodeResult
import com.example.domain.TimeProvider
import com.example.model.OrgCodeLookupResult
import com.example.model.OrgMembership
import com.example.model.PendingJoinRequest
import com.example.model.TransportJoinRoleChoice
import com.example.model.UserJoinProfile
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout

sealed interface OrgLookupOutcome {
    data class Found(val org: OrgCodeLookupResult) : OrgLookupOutcome
    data class Failure(val failure: OrgJoinFailure) : OrgLookupOutcome
}

sealed interface OrgJoinActionOutcome {
    data object Success : OrgJoinActionOutcome
    data class Failure(val failure: OrgJoinFailure) : OrgJoinActionOutcome
}

sealed interface InviteRedeemOutcome {
    data class Success(val membership: OrgMembership) : InviteRedeemOutcome
    data class Failure(val failure: OrgJoinFailure) : InviteRedeemOutcome
}

/**
 * ONLY new writer file allowed in T5 (alongside T1-T4 repositories).
 * Strictly replicates the main School Report Card app's Join-Organisation Firestore operations (A-F):
 * - orgCodes/{CODE}: single get only (list is denied)
 * - users/{uid}: get / create-if-missing / update pendingRequests or memberships / own single-doc listener
 * - organisations/{orgId}/joinRequests/{uid}: get / set or update / delete in WriteBatch / own single-doc listener
 * - organisations/{orgId}/members/{uid}: single get (read) & set inside invite Transaction
 * - organisations/{orgId}/inviteCodes/{INV}: read + update inside ONE Firestore Transaction
 */
class FirestoreOrgJoinStore(
    private val dbProvider: () -> FirebaseFirestore?
) : OrgJoinStore {

    private fun requireDb(): FirebaseFirestore =
        dbProvider() ?: throw IllegalStateException("FIREBASE_NOT_CONFIGURED")

    private fun userRef(db: FirebaseFirestore, uid: String): DocumentReference =
        db.collection("users").document(uid)

    private fun orgCodeRef(db: FirebaseFirestore, code: String): DocumentReference =
        db.collection("orgCodes").document(SchoolCodeNormalizer.orgCodeDocId(code))

    private fun joinReqRef(db: FirebaseFirestore, orgId: String, uid: String): DocumentReference =
        db.collection("organisations").document(orgId)
            .collection("joinRequests").document(uid)

    private fun memberRef(db: FirebaseFirestore, orgId: String, uid: String): DocumentReference =
        db.collection("organisations").document(orgId)
            .collection("members").document(uid)

    private fun inviteRef(db: FirebaseFirestore, orgId: String, inv: String): DocumentReference =
        db.collection("organisations").document(orgId)
            .collection("inviteCodes").document(inv)

    override suspend fun getOrgCodeDoc(code: String): Map<String, Any?>? {
        val db = requireDb()
        val snap = orgCodeRef(db, code).get().await()
        return if (snap.exists()) snap.data else null
    }

    override suspend fun getUserDoc(uid: String): Map<String, Any?>? {
        val db = requireDb()
        val snap = userRef(db, uid).get().await()
        return if (snap.exists()) snap.data else null
    }

    override suspend fun createUserDocIfMissing(uid: String, fields: Map<String, Any>): Boolean {
        val db = requireDb()
        val ref = userRef(db, uid)
        val snap = ref.get().await()
        if (snap.exists()) return false
        ref.set(fields).await()
        return true
    }

    override suspend fun getJoinRequestDoc(orgId: String, uid: String): Map<String, Any?>? {
        val db = requireDb()
        val snap = joinReqRef(db, orgId, uid).get().await()
        return if (snap.exists()) snap.data else null
    }

    override suspend fun getMemberDoc(orgId: String, uid: String): Map<String, Any?>? {
        val db = requireDb()
        val snap = memberRef(db, orgId, uid).get().await()
        return if (snap.exists()) snap.data else null
    }

    override suspend fun submitJoinRequestBatch(
        orgId: String,
        uid: String,
        joinRequestExists: Boolean,
        joinRequestFields: Map<String, Any>,
        userPendingRequests: List<Map<String, Any>>,
        updatedAtToken: Any
    ) {
        val db = requireDb()
        val batch = db.batch()
        val jrRef = joinReqRef(db, orgId, uid)
        val uRef = userRef(db, uid)

        if (joinRequestExists) {
            batch.update(jrRef, joinRequestFields)
        } else {
            batch.set(jrRef, joinRequestFields)
        }
        batch.update(
            uRef,
            mapOf(
                "pendingRequests" to userPendingRequests,
                "updatedAt" to updatedAtToken
            )
        )
        batch.commit().await()
    }

    override suspend fun cancelJoinRequestBatch(
        orgId: String,
        uid: String,
        userPendingRequests: List<Map<String, Any>>,
        updatedAtToken: Any
    ) {
        val db = requireDb()
        val batch = db.batch()
        batch.delete(joinReqRef(db, orgId, uid))
        batch.update(
            userRef(db, uid),
            mapOf(
                "pendingRequests" to userPendingRequests,
                "updatedAt" to updatedAtToken
            )
        )
        batch.commit().await()
    }

    override suspend fun clearPendingRequestsBestEffortOnDelete(
        uid: String,
        pendingOrgIds: List<String>,
        updatedAtToken: Any
    ) {
        val db = dbProvider() ?: return
        val uRef = userRef(db, uid)
        // Best-effort per pending org delete so one stale org permission error never blocks deleting the rest
        for (orgId in pendingOrgIds) {
            try {
                joinReqRef(db, orgId, uid).delete().await()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.DELETE, "organisations/$orgId/joinRequests/$uid")
            }
        }
        try {
            val snap = uRef.get().await()
            if (snap.exists()) {
                uRef.update(
                    mapOf(
                        "pendingRequests" to emptyList<Map<String, Any>>(),
                        "updatedAt" to updatedAtToken
                    )
                ).await()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$uid")
        }
    }

    override suspend fun <T> runInviteTransaction(
        orgId: String,
        inviteCode: String,
        uid: String,
        block: (InviteTransactionContext) -> T
    ): T {
        val db = requireDb()
        val iRef = inviteRef(db, orgId, inviteCode)
        val mRef = memberRef(db, orgId, uid)
        val uRef = userRef(db, uid)

        return db.runTransaction { tx ->
            val inviteSnap = tx.get(iRef)
            val userSnap = tx.get(uRef)
            val ctx = object : InviteTransactionContext {
                override fun getInviteDoc(): Map<String, Any?>? =
                    if (inviteSnap.exists()) inviteSnap.data else null

                override fun getUserDoc(): Map<String, Any?>? =
                    if (userSnap.exists()) userSnap.data else null

                override fun updateInviteDoc(fields: Map<String, Any>) {
                    tx.update(iRef, fields)
                }

                override fun setMemberDoc(fields: Map<String, Any>) {
                    tx.set(mRef, fields)
                }

                override fun updateUserDoc(fields: Map<String, Any>) {
                    tx.update(uRef, fields)
                }
            }
            block(ctx)
        }.await()
    }

    override fun observeUserDoc(uid: String): Flow<Result<Map<String, Any?>?>> = callbackFlow {
        val db = dbProvider()
        if (db == null || uid.isBlank()) {
            trySend(Result.success(null))
            awaitClose { }
            return@callbackFlow
        }
        val reg = userRef(db, uid).addSnapshotListener { snap, error ->
            if (error != null) {
                handleFirestoreError(error, OperationType.GET, "users/$uid")
                trySend(Result.failure(error))
                return@addSnapshotListener
            }
            trySend(Result.success(if (snap != null && snap.exists()) snap.data else null))
        }
        awaitClose { reg.remove() }
    }

    override fun observeJoinRequestDoc(orgId: String, uid: String): Flow<Result<Map<String, Any?>?>> =
        callbackFlow {
            val db = dbProvider()
            if (db == null || orgId.isBlank() || uid.isBlank()) {
                trySend(Result.success(null))
                awaitClose { }
                return@callbackFlow
            }
            val reg = joinReqRef(db, orgId, uid).addSnapshotListener { snap, error ->
                if (error != null) {
                    handleFirestoreError(error, OperationType.GET, "organisations/$orgId/joinRequests/$uid")
                    trySend(Result.failure(error))
                    return@addSnapshotListener
                }
                trySend(Result.success(if (snap != null && snap.exists()) snap.data else null))
            }
            awaitClose { reg.remove() }
        }
}

class OrgJoinRepository(
    private val store: OrgJoinStore,
    private val timeProvider: TimeProvider,
    private val isOnlineProvider: () -> Boolean,
    private val serverTimestampToken: () -> Any = { FieldValue.serverTimestamp() }
) {
    private val mutationMutex = Mutex()

    suspend fun lookupSchoolCode(rawCode: String): OrgLookupOutcome {
        val candidates = SchoolCodeNormalizer.schoolCodeLookupCandidates(rawCode)
        if (candidates.isEmpty()) {
            val reason = SchoolCodeNormalizer.schoolCodeLookupError(rawCode)
                ?: SchoolCodeErrorReason.INVALID_CHARS
            return OrgLookupOutcome.Failure(
                OrgJoinErrorMapper.fromSchoolCodeError(reason)
            )
        }
        if (!isOnlineProvider()) {
            return OrgLookupOutcome.Failure(OrgJoinErrorMapper.fromCode(OrgJoinErrorCode.OFFLINE))
        }
        var activeDocId = candidates.first().docId
        return try {
            for (candidate in candidates) {
                activeDocId = candidate.docId
                val data = withTimeout(OPERATION_TIMEOUT_MS) {
                    store.getOrgCodeDoc(candidate.docId)
                }
                if (data != null) {
                    val parsed = OrgJoinTolerantParsers.parseOrgCodeDoc(candidate.displayCode, data)
                    return if (parsed == null) {
                        OrgLookupOutcome.Failure(OrgJoinErrorMapper.fromCode(OrgJoinErrorCode.ORG_NOT_FOUND))
                    } else {
                        OrgLookupOutcome.Found(parsed)
                    }
                }
            }
            OrgLookupOutcome.Failure(OrgJoinErrorMapper.fromCode(OrgJoinErrorCode.ORG_NOT_FOUND))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "orgCodes/$activeDocId")
            OrgLookupOutcome.Failure(OrgJoinErrorMapper.fromThrowable(e))
        }
    }

    suspend fun fetchUserProfileOnce(uid: String): Result<UserJoinProfile> {
        if (uid.isBlank()) return Result.success(UserJoinProfile())
        return try {
            val raw = withTimeout(OPERATION_TIMEOUT_MS) { store.getUserDoc(uid) }
            Result.success(OrgJoinTolerantParsers.parseUserDoc(uid, raw))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "users/$uid")
            Result.failure(e)
        }
    }

    suspend fun fetchJoinRequestOnce(
        orgId: String,
        uid: String,
        orgName: String,
        orgCode: String
    ): Result<PendingJoinRequest?> {
        if (orgId.isBlank() || uid.isBlank()) return Result.success(null)
        return try {
            val raw = withTimeout(OPERATION_TIMEOUT_MS) { store.getJoinRequestDoc(orgId, uid) }
            Result.success(OrgJoinTolerantParsers.parseJoinRequestDoc(orgId, orgName, orgCode, raw))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "organisations/$orgId/joinRequests/$uid")
            Result.failure(e)
        }
    }

    suspend fun isMemberActiveOnce(orgId: String, uid: String): Result<Boolean> {
        if (orgId.isBlank() || uid.isBlank()) return Result.success(false)
        return try {
            val raw = withTimeout(OPERATION_TIMEOUT_MS) { store.getMemberDoc(orgId, uid) }
            Result.success(OrgJoinTolerantParsers.isMemberDocActive(raw))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "organisations/$orgId/members/$uid")
            Result.failure(e)
        }
    }

    fun observeUserProfile(uid: String): Flow<Result<UserJoinProfile>> =
        if (uid.isBlank()) {
            flowOf(Result.success(UserJoinProfile()))
        } else {
            store.observeUserDoc(uid).map { res ->
                res.map { raw -> OrgJoinTolerantParsers.parseUserDoc(uid, raw) }
            }
        }

    fun observeOwnJoinRequest(
        orgId: String,
        uid: String,
        orgName: String,
        orgCode: String
    ): Flow<Result<PendingJoinRequest?>> =
        if (orgId.isBlank() || uid.isBlank()) {
            flowOf(Result.success(null))
        } else {
            store.observeJoinRequestDoc(orgId, uid).map { res ->
                res.map { raw -> OrgJoinTolerantParsers.parseJoinRequestDoc(orgId, orgName, orgCode, raw) }
            }
        }

    suspend fun submitJoinRequest(
        uid: String,
        email: String,
        org: OrgCodeLookupResult,
        fullName: String,
        phone: String,
        roleChoice: com.example.model.TransportJoinRoleChoice,
        freeMessage: String,
        remoteConfigRole: String?,
        joinRoleMode: String = OrgJoinPayloadBuilder.ROLE_MODE_SINGLE
    ): OrgJoinActionOutcome {
        if (!mutationMutex.tryLock()) {
            return OrgJoinActionOutcome.Failure(
                OrgJoinErrorMapper.fromCode(OrgJoinErrorCode.UNKNOWN, "Request already in progress")
            )
        }
        try {
            if (uid.isBlank()) {
                return OrgJoinActionOutcome.Failure(OrgJoinErrorMapper.fromCode(OrgJoinErrorCode.UNAUTHENTICATED))
            }
            if (!isOnlineProvider()) {
                return OrgJoinActionOutcome.Failure(OrgJoinErrorMapper.fromCode(OrgJoinErrorCode.OFFLINE))
            }

            val ts = serverTimestampToken()
            val cleanName = OrgJoinPayloadBuilder.truncate(fullName, OrgJoinPayloadBuilder.MAX_NAME_LEN)
                .ifBlank { OrgJoinPayloadBuilder.truncate(email.substringBefore("@"), OrgJoinPayloadBuilder.MAX_NAME_LEN) }
            val cleanPhone = OrgJoinPayloadBuilder.cleanPhone(phone)
            val composedMsg = OrgJoinPayloadBuilder.composeJoinMessage(roleChoice, cleanPhone, freeMessage)
            val effectiveRole = OrgJoinPayloadBuilder.resolveRoleForSubmission(
                remoteConfigRole = remoteConfigRole,
                joinRoleMode = joinRoleMode,
                choice = roleChoice
            )

            return try {
                withTimeout(OPERATION_TIMEOUT_MS) {
                    // Ensure users/{uid} exists (create-only; never overwrite existing)
                    val userCreateMap = OrgJoinPayloadBuilder.buildUserCreateFields(
                        uid = uid,
                        name = cleanName,
                        email = email,
                        serverTimestampToken = ts
                    )
                    store.createUserDocIfMissing(uid, userCreateMap)

                    val userRaw = store.getUserDoc(uid)
                    val existingProfile = OrgJoinTolerantParsers.parseUserDoc(uid, userRaw)
                    val existingJoinDoc = store.getJoinRequestDoc(org.orgId, uid)
                    val joinDocExists = existingJoinDoc != null

                    val joinReqFields = if (joinDocExists) {
                        OrgJoinPayloadBuilder.buildJoinRequestUpdateFields(
                            name = cleanName,
                            phone = cleanPhone,
                            message = composedMsg,
                            requestedRole = effectiveRole,
                            serverTimestampToken = ts
                        )
                    } else {
                        OrgJoinPayloadBuilder.buildJoinRequestSetFields(
                            uid = uid,
                            name = cleanName,
                            email = email,
                            phone = cleanPhone,
                            message = composedMsg,
                            requestedRole = effectiveRole,
                            serverTimestampToken = ts
                        )
                    }

                    val updatedPendingList = OrgJoinPayloadBuilder.buildUserPendingRequestsWithReplacement(
                        existingEntries = existingProfile.rawPendingRequestMaps,
                        orgId = org.orgId,
                        orgName = org.orgName,
                        orgCode = org.orgCode,
                        requestedRole = effectiveRole,
                        phone = cleanPhone,
                        message = composedMsg
                    )

                    store.submitJoinRequestBatch(
                        orgId = org.orgId,
                        uid = uid,
                        joinRequestExists = joinDocExists,
                        joinRequestFields = joinReqFields,
                        userPendingRequests = updatedPendingList,
                        updatedAtToken = ts
                    )
                }
                OrgJoinActionOutcome.Success
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.WRITE, "organisations/${org.orgId}/joinRequests/$uid")
                OrgJoinActionOutcome.Failure(OrgJoinErrorMapper.fromThrowable(e))
            }
        } finally {
            mutationMutex.unlock()
        }
    }

    suspend fun cancelJoinRequest(orgId: String, uid: String): OrgJoinActionOutcome {
        if (!mutationMutex.tryLock()) {
            return OrgJoinActionOutcome.Failure(
                OrgJoinErrorMapper.fromCode(OrgJoinErrorCode.UNKNOWN, "Action already in progress")
            )
        }
        try {
            if (uid.isBlank()) {
                return OrgJoinActionOutcome.Failure(OrgJoinErrorMapper.fromCode(OrgJoinErrorCode.UNAUTHENTICATED))
            }
            if (!isOnlineProvider()) {
                return OrgJoinActionOutcome.Failure(OrgJoinErrorMapper.fromCode(OrgJoinErrorCode.OFFLINE))
            }

            return try {
                val ts = serverTimestampToken()
                withTimeout(OPERATION_TIMEOUT_MS) {
                    val userRaw = store.getUserDoc(uid)
                    val existingProfile = OrgJoinTolerantParsers.parseUserDoc(uid, userRaw)
                    val filteredPending = OrgJoinPayloadBuilder.buildUserPendingRequestsRemovingOrg(
                        existingEntries = existingProfile.rawPendingRequestMaps,
                        orgId = orgId
                    )
                    store.cancelJoinRequestBatch(
                        orgId = orgId,
                        uid = uid,
                        userPendingRequests = filteredPending,
                        updatedAtToken = ts
                    )
                }
                OrgJoinActionOutcome.Success
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.DELETE, "organisations/$orgId/joinRequests/$uid")
                OrgJoinActionOutcome.Failure(OrgJoinErrorMapper.fromThrowable(e))
            }
        } finally {
            mutationMutex.unlock()
        }
    }

    suspend fun redeemInviteCode(
        rawSchoolCode: String,
        rawInviteCode: String,
        uid: String,
        name: String,
        email: String,
        knownOrg: OrgCodeLookupResult? = null
    ): InviteRedeemOutcome {
        if (!mutationMutex.tryLock()) {
            return InviteRedeemOutcome.Failure(
                OrgJoinErrorMapper.fromCode(OrgJoinErrorCode.UNKNOWN, "Redeem already in progress")
            )
        }
        try {
            if (uid.isBlank()) {
                return InviteRedeemOutcome.Failure(OrgJoinErrorMapper.fromCode(OrgJoinErrorCode.UNAUTHENTICATED))
            }
            val invResult = SchoolCodeNormalizer.normalizeInviteCode(rawInviteCode)
            if (invResult !is InviteCodeResult.Valid) {
                return InviteRedeemOutcome.Failure(
                    OrgJoinErrorMapper.fromInviteCodeError((invResult as InviteCodeResult.Invalid).reason)
                )
            }
            if (!isOnlineProvider()) {
                return InviteRedeemOutcome.Failure(OrgJoinErrorMapper.fromCode(OrgJoinErrorCode.OFFLINE))
            }

            val org = if (knownOrg != null) {
                knownOrg
            } else {
                when (val lookup = lookupSchoolCode(rawSchoolCode)) {
                    is OrgLookupOutcome.Found -> lookup.org
                    is OrgLookupOutcome.Failure -> return InviteRedeemOutcome.Failure(lookup.failure)
                }
            }

            val invCode = invResult.code
            val ts = serverTimestampToken()
            val cleanName = OrgJoinPayloadBuilder.truncate(name, OrgJoinPayloadBuilder.MAX_NAME_LEN)
                .ifBlank { OrgJoinPayloadBuilder.truncate(email.substringBefore("@"), OrgJoinPayloadBuilder.MAX_NAME_LEN) }

            return try {
                val membership = withTimeout(OPERATION_TIMEOUT_MS) {
                    // Ensure users/{uid} doc exists before transaction updates it
                    store.createUserDocIfMissing(
                        uid = uid,
                        fields = OrgJoinPayloadBuilder.buildUserCreateFields(
                            uid = uid,
                            name = cleanName,
                            email = email,
                            serverTimestampToken = ts
                        )
                    )
                    store.runInviteTransaction(org.orgId, invCode, uid) { tx ->
                        val inviteData = tx.getInviteDoc()
                        when (val v = OrgJoinTolerantParsers.validateInviteDoc(inviteData, timeProvider.nowMs())) {
                            InviteDocValidationResult.NotFound -> throw InviteRejectException(
                                OrgJoinErrorMapper.fromCode(OrgJoinErrorCode.INVITE_NOT_FOUND)
                            )
                            InviteDocValidationResult.AlreadyUsed -> throw InviteRejectException(
                                OrgJoinErrorMapper.fromCode(OrgJoinErrorCode.INVITE_ALREADY_USED)
                            )
                            InviteDocValidationResult.Expired -> throw InviteRejectException(
                                OrgJoinErrorMapper.fromCode(OrgJoinErrorCode.INVITE_EXPIRED)
                            )
                            is InviteDocValidationResult.Valid -> {
                                val userRaw = tx.getUserDoc()
                                val userProfile = OrgJoinTolerantParsers.parseUserDoc(uid, userRaw)

                                tx.updateInviteDoc(
                                    mapOf(
                                        "usedByUid" to uid,
                                        "usedAt" to ts
                                    )
                                )
                                tx.setMemberDoc(
                                    OrgJoinPayloadBuilder.buildMemberSetFields(
                                        uid = uid,
                                        name = cleanName,
                                        email = email,
                                        presetRole = v.presetRole,
                                        allSchools = v.allSchools,
                                        schools = v.schools,
                                        permissions = v.permissions,
                                        inviteCode = invCode,
                                        serverTimestampToken = ts
                                    )
                                )
                                val mergedMemberships = OrgJoinPayloadBuilder.buildUserMembershipsWithUpsert(
                                    existingEntries = userProfile.rawMembershipMaps,
                                    orgId = org.orgId,
                                    orgName = org.orgName,
                                    orgCode = org.orgCode,
                                    role = v.presetRole,
                                    status = "active"
                                )
                                val filteredPending = OrgJoinPayloadBuilder.buildUserPendingRequestsRemovingOrg(
                                    existingEntries = userProfile.rawPendingRequestMaps,
                                    orgId = org.orgId
                                )
                                tx.updateUserDoc(
                                    mapOf(
                                        "memberships" to mergedMemberships,
                                        "pendingRequests" to filteredPending,
                                        "updatedAt" to ts
                                    )
                                )
                                OrgMembership(
                                    orgId = org.orgId,
                                    orgName = org.orgName,
                                    orgCode = org.orgCode,
                                    role = v.presetRole,
                                    status = "active"
                                )
                            }
                        }
                    }
                }
                InviteRedeemOutcome.Success(membership)
            } catch (e: CancellationException) {
                throw e
            } catch (e: InviteRejectException) {
                InviteRedeemOutcome.Failure(e.failure)
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.WRITE, "organisations/${org.orgId}/inviteCodes/$invCode")
                InviteRedeemOutcome.Failure(OrgJoinErrorMapper.fromThrowable(e))
            }
        } finally {
            mutationMutex.unlock()
        }
    }

    /**
     * Best-effort cleanup during Account Deletion:
     * deletes user's own pending joinRequests/{uid} docs and clears users/{uid}.pendingRequests.
     * Does NOT attempt to delete organisations/{orgId}/members/{uid} (only the school removes members).
     */
    suspend fun cleanupPendingRequestsForAccountDeletion(uid: String) {
        if (uid.isBlank() || !isOnlineProvider()) return
        try {
            val rawUser = withTimeout(OPERATION_TIMEOUT_MS) { store.getUserDoc(uid) }
            val profile = OrgJoinTolerantParsers.parseUserDoc(uid, rawUser)
            val orgIds = profile.pendingRequests.map { it.orgId }.filter { it.isNotBlank() }.distinct()
            withTimeout(OPERATION_TIMEOUT_MS) {
                store.clearPendingRequestsBestEffortOnDelete(
                    uid = uid,
                    pendingOrgIds = orgIds,
                    updatedAtToken = serverTimestampToken()
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "users/$uid (deletion join cleanup)")
        }
    }

    private class InviteRejectException(val failure: OrgJoinFailure) : Exception(failure.messageEn)

    companion object {
        const val OPERATION_TIMEOUT_MS = 12_000L
    }
}
