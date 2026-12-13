package com.example

import com.example.domain.BusLinkGateResult
import com.example.domain.InviteCodeErrorReason
import com.example.domain.InviteCodeResult
import com.example.domain.OrgJoinPayloadBuilder
import com.example.domain.OrgJoinStatusResolver
import com.example.domain.SchoolCodeErrorReason
import com.example.domain.SchoolCodeNormalizer
import com.example.domain.SchoolCodeResult
import com.example.model.JoinApprovalState
import com.example.model.OrgMembership
import com.example.model.PendingJoinRequest
import com.example.model.TransportJoinRoleChoice
import com.example.model.UserJoinProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OrgJoinLogicTest {

    @Test
    fun `school code normalizer handles spaces hyphens lowercase fullwidth and Hindi digits`() {
        assertEquals(SchoolCodeResult.Valid("DEMO01"), SchoolCodeNormalizer.normalizeSchoolCode(" demo - 01 "))
        assertEquals(SchoolCodeResult.Valid("SCH2026"), SchoolCodeNormalizer.normalizeSchoolCode("ｓｃｈ－२०२६"))
        assertEquals(SchoolCodeResult.Valid("ABCD1234"), SchoolCodeNormalizer.normalizeSchoolCode("ab\u200Bcd_12 34"))
    }

    @Test
    fun `school code normalizer rejects empty short long and invalid characters`() {
        assertEquals(SchoolCodeResult.Invalid(SchoolCodeErrorReason.EMPTY), SchoolCodeNormalizer.normalizeSchoolCode("   "))
        assertEquals(SchoolCodeResult.Invalid(SchoolCodeErrorReason.TOO_SHORT), SchoolCodeNormalizer.normalizeSchoolCode("ABC"))
        assertEquals(
            SchoolCodeResult.Invalid(SchoolCodeErrorReason.TOO_LONG),
            SchoolCodeNormalizer.normalizeSchoolCode("ABCDEFGHIJKLMNOPQ")
        )
        assertEquals(
            SchoolCodeResult.Invalid(SchoolCodeErrorReason.INVALID_CHARS),
            SchoolCodeNormalizer.normalizeSchoolCode("SCH@01")
        )
    }

    @Test
    fun `invite code normalizer validates length 6 to 32`() {
        assertEquals(InviteCodeResult.Valid("DEMOINV1"), SchoolCodeNormalizer.normalizeInviteCode(" demo - inv१ "))
        assertEquals(InviteCodeResult.Invalid(InviteCodeErrorReason.EMPTY), SchoolCodeNormalizer.normalizeInviteCode(""))
        assertEquals(InviteCodeResult.Invalid(InviteCodeErrorReason.TOO_SHORT), SchoolCodeNormalizer.normalizeInviteCode("12345"))
        assertEquals(
            InviteCodeResult.Invalid(InviteCodeErrorReason.TOO_LONG),
            SchoolCodeNormalizer.normalizeInviteCode("A".repeat(33))
        )
    }

    @Test
    fun `resolveRequestedRole only emits allowed roles and falls back to OTHER`() {
        assertEquals("OTHER", OrgJoinPayloadBuilder.resolveRequestedRole(null))
        assertEquals("OTHER", OrgJoinPayloadBuilder.resolveRequestedRole(""))
        assertEquals("OTHER", OrgJoinPayloadBuilder.resolveRequestedRole("ADMIN"))
        assertEquals("DRIVER", OrgJoinPayloadBuilder.resolveRequestedRole(" driver "))
        assertEquals("HELPER", OrgJoinPayloadBuilder.resolveRequestedRole("helper"))
        assertEquals("OTHER", OrgJoinPayloadBuilder.resolveRequestedRole("OTHER"))
    }

    @Test
    fun `payload builders enforce field limits and exact contract keys`() {
        val longName = "N".repeat(200)
        val longEmail = "e".repeat(200)
        val longPhone = "9".repeat(80)
        val msg = OrgJoinPayloadBuilder.composeJoinMessage(
            roleChoice = TransportJoinRoleChoice.DRIVER,
            phone = "९८७६५४३२१०",
            freeMessage = "M".repeat(500)
        )
        assertTrue(msg.startsWith("Role requested: Driver — 9876543210 | "))
        assertEquals(400, msg.length)

        val setFields = OrgJoinPayloadBuilder.buildJoinRequestSetFields(
            uid = "u1",
            name = longName,
            email = longEmail,
            phone = longPhone,
            message = msg,
            requestedRole = "OTHER",
            serverTimestampToken = "TS"
        )
        assertEquals(
            setOf("uid", "name", "email", "phone", "message", "requestedRole", "status", "rejectionReason", "createdAt", "updatedAt"),
            setFields.keys
        )
        assertEquals(120, (setFields["name"] as String).length)
        assertEquals(160, (setFields["email"] as String).length)
        assertEquals(40, (setFields["phone"] as String).length)

        val updateFields = OrgJoinPayloadBuilder.buildJoinRequestUpdateFields(
            name = longName,
            phone = longPhone,
            message = msg,
            requestedRole = "DRIVER",
            serverTimestampToken = "TS2"
        )
        assertEquals(
            setOf("name", "phone", "message", "requestedRole", "status", "rejectionReason", "reviewedByUid", "updatedAt"),
            updateFields.keys
        )
    }

    @Test
    fun `pendingRequests replacement preserves other orgs and removes cleanly`() {
        val existing = listOf(
            mapOf("orgId" to "org_a", "orgName" to "School A", "status" to "pending"),
            mapOf("orgId" to "org_b", "orgName" to "School B", "status" to "rejected")
        )
        val replaced = OrgJoinPayloadBuilder.buildUserPendingRequestsWithReplacement(
            existingEntries = existing,
            orgId = "org_b",
            orgName = "School B",
            orgCode = "SCHB",
            requestedRole = "OTHER",
            phone = "999",
            message = "Role requested: Driver"
        )
        assertEquals(2, replaced.size)
        assertEquals("org_a", replaced[0]["orgId"])
        assertEquals("org_b", replaced[1]["orgId"])
        assertEquals("pending", replaced[1]["status"])

        val removed = OrgJoinPayloadBuilder.buildUserPendingRequestsRemovingOrg(replaced, "org_b")
        assertEquals(1, removed.size)
        assertEquals("org_a", removed[0]["orgId"])
    }

    @Test
    fun `member fields copy permissions as is and set teacherProfileCompleted properly`() {
        val perms = mapOf("busView" to true, "nested" to mapOf("x" to 1), "nilVal" to null)
        val nonTeacher = OrgJoinPayloadBuilder.buildMemberSetFields(
            uid = "u1",
            name = "Driver A",
            email = "a@b.com",
            presetRole = "OTHER",
            allSchools = false,
            schools = listOf("s1"),
            permissions = perms,
            inviteCode = "INV123",
            serverTimestampToken = "TS"
        )
        assertEquals(true, nonTeacher["teacherProfileCompleted"])
        assertEquals(mapOf("busView" to true, "nested" to mapOf("x" to 1)), nonTeacher["permissions"])

        val teacher = OrgJoinPayloadBuilder.buildMemberSetFields(
            uid = "u1",
            name = "Teacher",
            email = "t@b.com",
            presetRole = "TEACHER",
            allSchools = true,
            schools = emptyList(),
            permissions = emptyMap(),
            inviteCode = "INV999",
            serverTimestampToken = "TS"
        )
        assertEquals(false, teacher["teacherProfileCompleted"])
    }

    @Test
    fun `approval state resolver handles pending approved active rejected cancelled and removed`() {
        val baseProfile = UserJoinProfile(uid = "u1")
        assertEquals(
            JoinApprovalState.PENDING,
            OrgJoinStatusResolver.resolveApprovalState(
                orgId = "org1",
                userProfile = baseProfile,
                joinRequestDocExists = true,
                joinRequestDoc = PendingJoinRequest(orgId = "org1", status = "pending"),
                directMemberDocActive = false,
                locallyCancelled = false
            )
        )
        assertEquals(
            JoinApprovalState.APPROVED_SYNCING,
            OrgJoinStatusResolver.resolveApprovalState(
                orgId = "org1",
                userProfile = baseProfile,
                joinRequestDocExists = true,
                joinRequestDoc = PendingJoinRequest(orgId = "org1", status = "approved"),
                directMemberDocActive = false,
                locallyCancelled = false
            )
        )
        assertEquals(
            JoinApprovalState.ACTIVE,
            OrgJoinStatusResolver.resolveApprovalState(
                orgId = "org1",
                userProfile = baseProfile.copy(memberships = listOf(OrgMembership("org1", "School 1", status = "active"))),
                joinRequestDocExists = false,
                joinRequestDoc = null,
                directMemberDocActive = false,
                locallyCancelled = false
            )
        )
        assertEquals(
            JoinApprovalState.REJECTED,
            OrgJoinStatusResolver.resolveApprovalState(
                orgId = "org1",
                userProfile = baseProfile,
                joinRequestDocExists = true,
                joinRequestDoc = PendingJoinRequest(orgId = "org1", status = "rejected", rejectionReason = "Wrong phone"),
                directMemberDocActive = false,
                locallyCancelled = false
            )
        )
        assertEquals(
            JoinApprovalState.REMOVED,
            OrgJoinStatusResolver.resolveApprovalState(
                orgId = "org1",
                userProfile = baseProfile,
                joinRequestDocExists = false,
                joinRequestDoc = null,
                directMemberDocActive = false,
                locallyCancelled = false
            )
        )
        assertEquals(
            JoinApprovalState.NONE,
            OrgJoinStatusResolver.resolveApprovalState(
                orgId = "org1",
                userProfile = baseProfile,
                joinRequestDocExists = false,
                joinRequestDoc = null,
                directMemberDocActive = false,
                locallyCancelled = true
            )
        )
    }

    @Test
    fun `bus link gate blocks zero memberships and mismatches between multi-org selection and token`() {
        val noMem = OrgJoinStatusResolver.checkBusLinkGate(emptyList(), null, "org1~ABCD2345")
        assertTrue(noMem is BusLinkGateResult.BlockedNoMembership)

        val memberships = listOf(
            OrgMembership("org1", "School One", status = "active"),
            OrgMembership("org2", "School Two", status = "active")
        )
        assertEquals("org2", OrgJoinStatusResolver.selectEffectiveOrgId(memberships, "org2"))
        assertEquals("org1", OrgJoinStatusResolver.selectEffectiveOrgId(memberships, "unknown"))
        assertNull(OrgJoinStatusResolver.selectEffectiveOrgId(emptyList(), "org1"))

        val allowed = OrgJoinStatusResolver.checkBusLinkGate(memberships, "org2", "org2~ABCD2345")
        assertEquals(BusLinkGateResult.Allowed("org2"), allowed)

        val wrong = OrgJoinStatusResolver.checkBusLinkGate(memberships, "org2", "org1~ABCD2345")
        assertTrue(wrong is BusLinkGateResult.BlockedWrongOrg)
        wrong as BusLinkGateResult.BlockedWrongOrg
        assertEquals("org2", wrong.chosenOrgId)
        assertEquals("org1", wrong.tokenOrgId)
    }

    @Test
    fun `org join listener diagnostics summary reflects active docs cleanly`() {
        val diag = com.example.model.OrgJoinListenerDiagnostics(
            usersDocListenerActive = true,
            joinRequestDocListenerActive = true,
            activeJoinRequestOrgId = "demo_school_01"
        )
        val summary = diag.summaryText()
        assertTrue(summary.contains("users/{uid}"))
        assertTrue(summary.contains("joinRequests/ool_01/{uid}"))
        assertFalse(summary.isBlank())
    }
}
