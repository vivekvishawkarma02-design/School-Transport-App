package com.example

import com.example.data.DemoOrgJoinStore
import com.example.data.InviteRedeemOutcome
import com.example.data.InviteTransactionContext
import com.example.data.OrgJoinActionOutcome
import com.example.data.OrgJoinRepository
import com.example.data.OrgJoinStore
import com.example.data.OrgLookupOutcome
import com.example.domain.OrgJoinErrorCode
import com.example.domain.TimeProvider
import com.example.model.JoinApprovalState
import com.example.model.OrgCodeLookupResult
import com.example.model.TransportJoinRoleChoice
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OrgJoinRepositoryTest {

    private class FakeOrgJoinStore : OrgJoinStore {
        val orgCodes = LinkedHashMap<String, Map<String, Any?>>()
        val users = LinkedHashMap<String, MutableMap<String, Any?>>()
        val joinRequests = LinkedHashMap<String, MutableMap<String, Any?>>()
        val members = LinkedHashMap<String, MutableMap<String, Any?>>()
        val invites = LinkedHashMap<String, MutableMap<String, Any?>>()
        var lastJoinReqWasSet: Boolean? = null
        var deletedMembersDuringCleanup = 0

        var lastOrgCodeDocId: String? = null
        val orgCodeDocCalls = mutableListOf<String>()
        override suspend fun getOrgCodeDoc(code: String): Map<String, Any?>? {
            lastOrgCodeDocId = code
            orgCodeDocCalls += code
            return orgCodes[code]?.toMap()
        }
        override suspend fun getUserDoc(uid: String) = users[uid]?.toMap()
        override suspend fun createUserDocIfMissing(uid: String, fields: Map<String, Any>): Boolean {
            if (users.containsKey(uid)) return false
            users[uid] = fields.toMutableMap()
            return true
        }

        override suspend fun getJoinRequestDoc(orgId: String, uid: String) =
            joinRequests["$orgId/$uid"]?.toMap()

        override suspend fun getMemberDoc(orgId: String, uid: String) =
            members["$orgId/$uid"]?.toMap()

        override suspend fun submitJoinRequestBatch(
            orgId: String,
            uid: String,
            joinRequestExists: Boolean,
            joinRequestFields: Map<String, Any>,
            userPendingRequests: List<Map<String, Any>>,
            updatedAtToken: Any
        ) {
            lastJoinReqWasSet = !joinRequestExists
            val key = "$orgId/$uid"
            val target = if (joinRequestExists) joinRequests.getOrPut(key) { LinkedHashMap() } else LinkedHashMap()
            target.putAll(joinRequestFields)
            joinRequests[key] = target
            users.getOrPut(uid) { LinkedHashMap() }.apply {
                this["pendingRequests"] = userPendingRequests
                this["updatedAt"] = updatedAtToken
            }
        }

        override suspend fun cancelJoinRequestBatch(
            orgId: String,
            uid: String,
            userPendingRequests: List<Map<String, Any>>,
            updatedAtToken: Any
        ) {
            joinRequests.remove("$orgId/$uid")
            users[uid]?.apply {
                this["pendingRequests"] = userPendingRequests
                this["updatedAt"] = updatedAtToken
            }
        }

        override suspend fun clearPendingRequestsBestEffortOnDelete(
            uid: String,
            pendingOrgIds: List<String>,
            updatedAtToken: Any
        ) {
            for (orgId in pendingOrgIds) {
                joinRequests.remove("$orgId/$uid")
            }
            users[uid]?.apply {
                this["pendingRequests"] = emptyList<Map<String, Any>>()
                this["updatedAt"] = updatedAtToken
            }
        }

        override suspend fun <T> runInviteTransaction(
            orgId: String,
            inviteCode: String,
            uid: String,
            block: (InviteTransactionContext) -> T
        ): T {
            val iKey = "$orgId/$inviteCode"
            val mKey = "$orgId/$uid"
            val ctx = object : InviteTransactionContext {
                override fun getInviteDoc() = invites[iKey]?.toMap()
                override fun getUserDoc() = users[uid]?.toMap()
                override fun updateInviteDoc(fields: Map<String, Any>) {
                    invites.getOrPut(iKey) { LinkedHashMap() }.putAll(fields)
                }

                override fun setMemberDoc(fields: Map<String, Any>) {
                    members[mKey] = fields.toMutableMap()
                }

                override fun updateUserDoc(fields: Map<String, Any>) {
                    users.getOrPut(uid) { LinkedHashMap() }.putAll(fields)
                }
            }
            return block(ctx)
        }

        override fun observeUserDoc(uid: String): Flow<Result<Map<String, Any?>?>> =
            MutableStateFlow(Result.success(users[uid]?.toMap()))

        override fun observeJoinRequestDoc(orgId: String, uid: String): Flow<Result<Map<String, Any?>?>> =
            MutableStateFlow(Result.success(joinRequests["$orgId/$uid"]?.toMap()))
    }

    @Test
    fun `lookupSchoolCode returns found or friendly not found or offline error`() = runTest {
        val store = FakeOrgJoinStore()
        store.orgCodes["sch01"] = mapOf("orgId" to "org_1", "name" to "Sunrise Public School")
        store.orgCodes["sunrisepublicschooldemo00028"] = mapOf("orgId" to "org_28", "name" to "Long Code School")

        val offlineRepo = OrgJoinRepository(store, TimeProvider { 1_000L }, { false }) { "TS" }
        val offlineRes = offlineRepo.lookupSchoolCode("SCH01") as OrgLookupOutcome.Failure
        assertEquals(OrgJoinErrorCode.OFFLINE, offlineRes.failure.code)

        val repo = OrgJoinRepository(store, TimeProvider { 1_000L }, { true }) { "TS" }
        val found = repo.lookupSchoolCode(" sch-01 ") as OrgLookupOutcome.Found
        assertEquals("sch01", store.lastOrgCodeDocId)
        assertEquals("SCH01", found.org.orgCode)
        assertEquals("org_1", found.org.orgId)
        assertEquals("Sunrise Public School", found.org.orgName)

        val found28 = repo.lookupSchoolCode("SUNRISEPUBLICSCHOOLDEMO00028") as OrgLookupOutcome.Found
        assertEquals("sunrisepublicschooldemo00028", store.lastOrgCodeDocId)
        assertEquals("SUNRISEPUBLICSCHOOLDEMO00028", found28.org.orgCode)
        assertEquals("org_28", found28.org.orgId)

        val notFound = repo.lookupSchoolCode("UNKNOWN9") as OrgLookupOutcome.Failure
        assertEquals("unknown9", store.lastOrgCodeDocId)
        assertEquals(OrgJoinErrorCode.ORG_NOT_FOUND, notFound.failure.code)
        assertTrue(notFound.failure.titleEn.contains("School code not found"))
    }

    @Test
    fun `lookupSchoolCode reads hyphenated docId first with single read and falls back to stripped docId only when missing`() = runTest {
        val store = FakeOrgJoinStore()
        store.orgCodes["example-school-code-2026"] = mapOf(
            "orgId" to "org_legacy_hyphen",
            "name" to "Legacy Hyphen School"
        )
        store.orgCodes["sch01"] = mapOf(
            "orgId" to "org_stripped",
            "name" to "Stripped Code School"
        )
        store.orgCodes["xk9m4p7q"] = mapOf(
            "orgId" to "org_new8",
            "name" to "Eight Char School"
        )
        store.orgCodes["a-b-2026"] = mapOf(
            "orgId" to "org_collapsed",
            "name" to "Collapsed Hyphen School"
        )
        val repo = OrgJoinRepository(store, TimeProvider { 1_000L }, { true }) { "TS" }

        // 1) Hyphenated doc exists -> exact 1 read (no fallback read!)
        store.orgCodeDocCalls.clear()
        val foundHyphen = repo.lookupSchoolCode("example-school-code-2026") as OrgLookupOutcome.Found
        assertEquals(listOf("example-school-code-2026"), store.orgCodeDocCalls)
        assertEquals("EXAMPLE-SCHOOL-CODE-2026", foundHyphen.org.orgCode)
        assertEquals("org_legacy_hyphen", foundHyphen.org.orgId)

        // 2) Unicode dashes + mixed case hit same hyphenated doc in 1 read
        store.orgCodeDocCalls.clear()
        val foundUnicode = repo.lookupSchoolCode(" Example\u2013School\u2014Code\u22122026 ") as OrgLookupOutcome.Found
        assertEquals(listOf("example-school-code-2026"), store.orgCodeDocCalls)
        assertEquals("EXAMPLE-SCHOOL-CODE-2026", foundUnicode.org.orgCode)

        // 3) Double + leading/trailing hyphens collapse cleanly
        store.orgCodeDocCalls.clear()
        val foundCollapsed = repo.lookupSchoolCode(" --a--b-2026-- ") as OrgLookupOutcome.Found
        assertEquals(listOf("a-b-2026"), store.orgCodeDocCalls)
        assertEquals("A-B-2026", foundCollapsed.org.orgCode)

        // 4) Hyphenated doc missing -> 2nd read on stripped docId succeeds
        store.orgCodeDocCalls.clear()
        val foundFallback = repo.lookupSchoolCode(" sch-01 ") as OrgLookupOutcome.Found
        assertEquals(listOf("sch-01", "sch01"), store.orgCodeDocCalls)
        assertEquals("SCH01", foundFallback.org.orgCode)
        assertEquals("org_stripped", foundFallback.org.orgId)

        // 5) 8-char code without hyphen -> single read only
        store.orgCodeDocCalls.clear()
        val found8 = repo.lookupSchoolCode("xk9m4p7q") as OrgLookupOutcome.Found
        assertEquals(listOf("xk9m4p7q"), store.orgCodeDocCalls)
        assertEquals("XK9M4P7Q", found8.org.orgCode)

        // 6) Invalid 3-char & 31-char hyphenated codes -> rejected before any Firestore read
        store.orgCodeDocCalls.clear()
        val err3 = repo.lookupSchoolCode("a-b") as OrgLookupOutcome.Failure
        val err31 = repo.lookupSchoolCode("a".repeat(25) + "-12345") as OrgLookupOutcome.Failure
        assertEquals(OrgJoinErrorCode.INVALID_ORG_CODE, err3.failure.code)
        assertEquals(OrgJoinErrorCode.INVALID_ORG_CODE, err31.failure.code)
        assertTrue(store.orgCodeDocCalls.isEmpty())
    }

    @Test
    fun `submitJoinRequest creates then updates existing joinRequest without overwriting user or other pending orgs`() = runTest {
        val store = FakeOrgJoinStore()
        store.users["uid_1"] = linkedMapOf(
            "uid" to "uid_1",
            "name" to "Driver Existing",
            "memberships" to listOf(mapOf("orgId" to "org_active", "orgName" to "Active School", "status" to "active")),
            "pendingRequests" to listOf(mapOf("orgId" to "org_other", "orgName" to "Other School", "status" to "pending"))
        )
        val repo = OrgJoinRepository(store, TimeProvider { 5_000L }, { true }) { "TS_NEW" }
        val org = OrgCodeLookupResult(orgId = "org_target", orgName = "Target School", orgCode = "TRG1")

        // First submission: creates joinRequests/{uid}
        val r1 = repo.submitJoinRequest(
            uid = "uid_1",
            email = "driver@example.org",
            org = org,
            fullName = "Ramesh Kumar",
            phone = "9876543210",
            roleChoice = TransportJoinRoleChoice.DRIVER,
            freeMessage = "Morning bus 7",
            remoteConfigRole = "OTHER"
        )
        assertEquals(OrgJoinActionOutcome.Success, r1)
        assertEquals(true, store.lastJoinReqWasSet)
        assertNotNull(store.joinRequests["org_target/uid_1"])
        assertEquals("TS_NEW", store.joinRequests["org_target/uid_1"]?.get("createdAt"))

        // Existing memberships and other org pending requests remain intact
        val parsedProfile = repo.fetchUserProfileOnce("uid_1").getOrThrow()
        assertEquals(1, parsedProfile.memberships.size)
        assertEquals(2, parsedProfile.pendingRequests.size)
        assertEquals("Driver Existing", parsedProfile.name)

        // Simulate rejection then resend: must UPDATE existing doc (never set over createdAt)
        store.joinRequests["org_target/uid_1"]?.put("status", "rejected")
        store.joinRequests["org_target/uid_1"]?.put("rejectionReason", "Check phone")
        val r2 = repo.submitJoinRequest(
            uid = "uid_1",
            email = "driver@example.org",
            org = org,
            fullName = "Ramesh Kumar",
            phone = "9876500000",
            roleChoice = TransportJoinRoleChoice.HELPER_CONDUCTOR,
            freeMessage = "Updated phone",
            remoteConfigRole = "DRIVER"
        )
        assertEquals(OrgJoinActionOutcome.Success, r2)
        assertEquals(false, store.lastJoinReqWasSet)
        assertEquals("DRIVER", store.joinRequests["org_target/uid_1"]?.get("requestedRole"))
        assertEquals("TS_NEW", store.joinRequests["org_target/uid_1"]?.get("createdAt"))
    }

    @Test
    fun `cancelJoinRequest deletes request doc and clears only matching org from user pendingRequests`() = runTest {
        val store = FakeOrgJoinStore()
        val repo = OrgJoinRepository(store, TimeProvider { 5_000L }, { true }) { "TS" }
        val orgA = OrgCodeLookupResult("org_a", "School A", "SCHA")
        val orgB = OrgCodeLookupResult("org_b", "School B", "SCHB")

        repo.submitJoinRequest("u1", "driver@example.com", orgA, "A", "111", TransportJoinRoleChoice.DRIVER, "", "OTHER")
        repo.submitJoinRequest("u1", "driver@example.com", orgB, "A", "111", TransportJoinRoleChoice.DRIVER, "", "OTHER")

        val cancelRes = repo.cancelJoinRequest("org_a", "u1")
        assertEquals(OrgJoinActionOutcome.Success, cancelRes)
        assertNull(store.joinRequests["org_a/u1"])
        assertNotNull(store.joinRequests["org_b/u1"])
        val prof = repo.fetchUserProfileOnce("u1").getOrThrow()
        assertEquals(listOf("org_b"), prof.pendingRequests.map { it.orgId })
    }

    @Test
    fun `redeemInviteCode validates missing used expired and writes atomic success`() = runTest {
        val store = FakeOrgJoinStore()
        store.orgCodes["sch1"] = mapOf("orgId" to "org_1", "name" to "Alpha School")
        val nowMs = 1_700_000_010_000L
        val repo = OrgJoinRepository(store, TimeProvider { nowMs }, { true }) { "TS" }

        // Missing invite
        val missing = repo.redeemInviteCode("SCH1", "NOPE999", "u1", "Driver", "driver@example.com") as InviteRedeemOutcome.Failure
        assertEquals(OrgJoinErrorCode.INVITE_NOT_FOUND, missing.failure.code)

        // Used invite
        store.invites["org_1/USED01"] = linkedMapOf("usedByUid" to "other_uid", "expiresAt" to 1_700_000_099_000L)
        val used = repo.redeemInviteCode("SCH1", "USED01", "u1", "Driver", "driver@example.com") as InviteRedeemOutcome.Failure
        assertEquals(OrgJoinErrorCode.INVITE_ALREADY_USED, used.failure.code)

        // Expired invite (epoch ms)
        store.invites["org_1/EXPD01"] = linkedMapOf("usedByUid" to "", "expiresAt" to 1_700_000_005_000L)
        val expired = repo.redeemInviteCode("SCH1", "EXPD01", "u1", "Driver", "driver@example.com") as InviteRedeemOutcome.Failure
        assertEquals(OrgJoinErrorCode.INVITE_EXPIRED, expired.failure.code)

        // Expired invite (epoch seconds)
        store.invites["org_1/EXPD02"] = linkedMapOf("usedByUid" to "", "expiresAt" to 1_700_000_005L)
        val expiredSec = repo.redeemInviteCode("SCH1", "EXPD02", "u1", "Driver", "driver@example.com") as InviteRedeemOutcome.Failure
        assertEquals(OrgJoinErrorCode.INVITE_EXPIRED, expiredSec.failure.code)

        // Valid invite
        store.invites["org_1/GOOD01"] = linkedMapOf(
            "usedByUid" to "",
            "expiresAt" to 1_700_000_050_000L,
            "presetRole" to "OTHER",
            "allSchools" to true,
            "schools" to listOf("s_main"),
            "permissions" to mapOf("transport" to true)
        )
        val success = repo.redeemInviteCode("SCH1", "good-01", "u1", "Driver One", "driver@example.com") as InviteRedeemOutcome.Success
        assertEquals("org_1", success.membership.orgId)
        assertEquals("u1", store.invites["org_1/GOOD01"]?.get("usedByUid"))
        assertEquals(true, store.members["org_1/u1"]?.get("teacherProfileCompleted"))
        assertEquals(mapOf("transport" to true), store.members["org_1/u1"]?.get("permissions"))
        val prof = repo.fetchUserProfileOnce("u1").getOrThrow()
        assertEquals(1, prof.memberships.size)
        assertTrue(prof.memberships.first().isActive)
    }

    @Test
    fun `demo store auto-approves pending request after 5 seconds and supports DEMOINV1`() = runTest {
        var now = 1_000_000L
        val clock = TimeProvider { now }
        val demoStore = DemoOrgJoinStore(clock)
        val repo = OrgJoinRepository(
            store = demoStore,
            timeProvider = clock,
            isOnlineProvider = { true },
            serverTimestampToken = { DemoOrgJoinStore.DEMO_SERVER_TS }
        )

        val org = (repo.lookupSchoolCode("demo-01") as OrgLookupOutcome.Found).org
        assertEquals(DemoOrgJoinStore.DEMO_ORG_ID, org.orgId)

        assertEquals(
            OrgJoinActionOutcome.Success,
            repo.submitJoinRequest("demo_u1", "demo@example.com", org, "Demo Driver", "9999999999", TransportJoinRoleChoice.DRIVER, "", "OTHER")
        )
        // Before 5s: still pending
        now += 3_000L
        assertFalse(repo.isMemberActiveOnce(org.orgId, "demo_u1").getOrThrow())

        // After 5s: auto-approved to active
        now += 2_500L
        assertTrue(repo.isMemberActiveOnce(org.orgId, "demo_u1").getOrThrow())
        val profileAfter = repo.fetchUserProfileOnce("demo_u1").getOrThrow()
        assertTrue(profileAfter.memberships.any { it.orgId == org.orgId && it.isActive })

        // Reset and redeem DEMOINV1 immediately
        demoStore.resetDemoState()
        val inviteRes = repo.redeemInviteCode("DEMO01", "demoinv1", "demo_u2", "Demo Two", "demo2@example.com")
        assertTrue(inviteRes is InviteRedeemOutcome.Success)
    }

    @Test
    fun `account deletion cleanup deletes pending requests only and never touches member docs`() = runTest {
        val store = FakeOrgJoinStore()
        val repo = OrgJoinRepository(store, TimeProvider { 5_000L }, { true }) { "TS" }
        val org = OrgCodeLookupResult("org_1", "School One", "SCH1")

        repo.submitJoinRequest("u_del", "driver@example.com", org, "Driver", "999", TransportJoinRoleChoice.DRIVER, "", "OTHER")
        store.members["org_2/u_del"] = linkedMapOf("uid" to "u_del", "status" to "active")

        repo.cleanupPendingRequestsForAccountDeletion("u_del")
        assertNull(store.joinRequests["org_1/u_del"])
        assertTrue(repo.fetchUserProfileOnce("u_del").getOrThrow().pendingRequests.isEmpty())
        assertNotNull(store.members["org_2/u_del"])
    }
}
