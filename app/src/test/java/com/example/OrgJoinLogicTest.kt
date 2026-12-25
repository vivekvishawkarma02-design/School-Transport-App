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
            SchoolCodeNormalizer.normalizeSchoolCode("A".repeat(31))
        )
        assertEquals(
            SchoolCodeResult.Invalid(SchoolCodeErrorReason.INVALID_CHARS),
            SchoolCodeNormalizer.normalizeSchoolCode("SCH@01")
        )
    }

    @Test
    fun `orgCodeDocId lowercases normalized school codes and satisfies Main n2 regex across 4 to 30`() {
        // Must match Main repo's firestore.rules n2(I) constraint for orgCodes/{I}
        val mainN2Regex = Regex("""^[a-z0-9][a-z0-9\-]{2,28}[a-z0-9]$""")

        assertEquals(4, SchoolCodeNormalizer.MIN_ORG_CODE_LEN)
        assertEquals(30, SchoolCodeNormalizer.MAX_ORG_CODE_LEN)
        assertEquals(6, SchoolCodeNormalizer.MIN_INVITE_CODE_LEN)
        assertEquals(32, SchoolCodeNormalizer.MAX_INVITE_CODE_LEN)

        // Exact boundaries: 4 and 30 valid; 3 and 31 invalid
        assertEquals(SchoolCodeResult.Invalid(SchoolCodeErrorReason.TOO_SHORT), SchoolCodeNormalizer.normalizeSchoolCode("ABC"))
        val len4 = SchoolCodeNormalizer.normalizeSchoolCode("Ab-1_2") as SchoolCodeResult.Valid
        assertEquals("AB12", len4.code)
        assertEquals("ab12", SchoolCodeNormalizer.orgCodeDocId(len4.code))
        assertTrue(mainN2Regex.matches(SchoolCodeNormalizer.orgCodeDocId(len4.code)))

        val len30 = SchoolCodeNormalizer.normalizeSchoolCode("a".repeat(15) + "B".repeat(15)) as SchoolCodeResult.Valid
        assertEquals(30, len30.code.length)
        assertEquals("a".repeat(15) + "b".repeat(15), SchoolCodeNormalizer.orgCodeDocId(len30.code))
        assertTrue(mainN2Regex.matches(SchoolCodeNormalizer.orgCodeDocId(len30.code)))
        assertEquals(SchoolCodeResult.Invalid(SchoolCodeErrorReason.TOO_LONG), SchoolCodeNormalizer.normalizeSchoolCode("A".repeat(31)))

        // Devanagari digits + mixed case + separators
        val devanagari = SchoolCodeNormalizer.normalizeSchoolCode(" sCh-१२_३४ ") as SchoolCodeResult.Valid
        assertEquals("SCH1234", devanagari.code)
        assertEquals("sch1234", SchoolCodeNormalizer.orgCodeDocId(devanagari.code))
        assertTrue(mainN2Regex.matches(SchoolCodeNormalizer.orgCodeDocId(devanagari.code)))

        // 28-char synthetic example (test-only)
        val example28 = SchoolCodeNormalizer.normalizeSchoolCode("SUNRISEPUBLICSCHOOLDEMO00028") as SchoolCodeResult.Valid
        assertEquals(28, example28.code.length)
        assertEquals("SUNRISEPUBLICSCHOOLDEMO00028", example28.code)
        assertEquals("sunrisepublicschooldemo00028", SchoolCodeNormalizer.orgCodeDocId(example28.code))
        assertTrue(mainN2Regex.matches(SchoolCodeNormalizer.orgCodeDocId(example28.code)))

        // Every valid normalized length 4..30 must satisfy Main's n2 regex once lowercased
        for (len in SchoolCodeNormalizer.MIN_ORG_CODE_LEN..SchoolCodeNormalizer.MAX_ORG_CODE_LEN) {
            val raw = "A1".repeat((len + 1) / 2).take(len)
            val valid = SchoolCodeNormalizer.normalizeSchoolCode(raw) as SchoolCodeResult.Valid
            val docId = SchoolCodeNormalizer.orgCodeDocId(valid.code)
            assertTrue("Expected n2 match for len=$len ($docId)", mainN2Regex.matches(docId))
        }
    }

    @Test
    fun `hyphen preserving normalizer supports legacy hyphenated codes double dashes unicode dashes and length bounds`() {
        val mainN2Regex = Regex("""^[a-z0-9][a-z0-9\-]{2,28}[a-z0-9]$""")

        // Legacy hyphenated school code preserved cleanly (uppercase display, lowercase docId)
        val example = SchoolCodeNormalizer.normalizeSchoolCodePreservingHyphens(" example-school-code-2026 ")
            as SchoolCodeResult.Valid
        assertEquals("EXAMPLE-SCHOOL-CODE-2026", example.code)
        val exampleDocId = SchoolCodeNormalizer.orgCodeDocId(example.code)
        assertEquals("example-school-code-2026", exampleDocId)
        assertTrue(mainN2Regex.matches(exampleDocId))

        // Lookup candidate order: hyphen-preserved first, stripped second
        val candidates = SchoolCodeNormalizer.schoolCodeLookupCandidates("example-school-code-2026")
        assertEquals(
            listOf("example-school-code-2026", "exampleschoolcode2026"),
            candidates.map { it.docId }
        )
        assertEquals(
            listOf("EXAMPLE-SCHOOL-CODE-2026", "EXAMPLESCHOOLCODE2026"),
            candidates.map { it.displayCode }
        )

        // Double hyphens collapse to single; leading/trailing hyphens stripped; spaces removed
        val doubleAndEdges = SchoolCodeNormalizer.normalizeSchoolCodePreservingHyphens(" --a--b - 2026-- ")
            as SchoolCodeResult.Valid
        assertEquals("A-B-2026", doubleAndEdges.code)
        assertEquals("a-b-2026", SchoolCodeNormalizer.orgCodeDocId(doubleAndEdges.code))

        // Full-width, Devanagari digits, and Unicode dashes (en-dash, em-dash, minus, hyphen, fullwidth hyphen)
        assertEquals(
            SchoolCodeResult.Valid("SCH-2026"),
            SchoolCodeNormalizer.normalizeSchoolCodePreservingHyphens("ｓｃｈ－२०२६")
        )
        assertEquals(
            SchoolCodeResult.Valid("AB-12-34-56-78"),
            SchoolCodeNormalizer.normalizeSchoolCodePreservingHyphens("ab\u201312\u201434\u221256\u201078")
        )

        // 8-char code without hyphen produces a single lookup candidate (no duplicate read)
        val plain8 = SchoolCodeNormalizer.schoolCodeLookupCandidates("XK9M4P7Q")
        assertEquals(listOf("xk9m4p7q"), plain8.map { it.docId })

        // Only hyphens -> EMPTY
        assertEquals(
            SchoolCodeResult.Invalid(SchoolCodeErrorReason.EMPTY),
            SchoolCodeNormalizer.normalizeSchoolCodePreservingHyphens("---")
        )

        // 3 chars -> TOO_SHORT; 4 chars with hyphen -> Valid; 30 chars with hyphen -> Valid; 31 chars with hyphen -> TOO_LONG
        assertEquals(
            SchoolCodeResult.Invalid(SchoolCodeErrorReason.TOO_SHORT),
            SchoolCodeNormalizer.normalizeSchoolCodePreservingHyphens("A-B")
        )
        assertTrue(SchoolCodeNormalizer.schoolCodeLookupCandidates("A-B").isEmpty())

        val len4Hyphen = SchoolCodeNormalizer.normalizeSchoolCodePreservingHyphens("a-bc") as SchoolCodeResult.Valid
        assertEquals("A-BC", len4Hyphen.code)
        assertTrue(mainN2Regex.matches(SchoolCodeNormalizer.orgCodeDocId(len4Hyphen.code)))

        val len30HyphenRaw = "a".repeat(25) + "-1234"
        assertEquals(30, len30HyphenRaw.length)
        assertEquals(
            SchoolCodeResult.Valid("A".repeat(25) + "-1234"),
            SchoolCodeNormalizer.normalizeSchoolCodePreservingHyphens(len30HyphenRaw)
        )

        val len31HyphenRaw = "a".repeat(25) + "-12345"
        assertEquals(31, len31HyphenRaw.length)
        assertEquals(
            SchoolCodeResult.Invalid(SchoolCodeErrorReason.TOO_LONG),
            SchoolCodeNormalizer.normalizeSchoolCodePreservingHyphens(len31HyphenRaw)
        )
        // Must stay rejected for lookup even though stripping the hyphen would leave 30 chars
        assertTrue(SchoolCodeNormalizer.schoolCodeLookupCandidates(len31HyphenRaw).isEmpty())
        assertEquals(SchoolCodeErrorReason.TOO_LONG, SchoolCodeNormalizer.schoolCodeLookupError(len31HyphenRaw))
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
            email = "driver@example.com",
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
            email = "teacher@example.com",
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
