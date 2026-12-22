package com.example

import com.example.domain.OrgJoinPayloadBuilder
import com.example.domain.OrgJoinTolerantParsers
import com.example.domain.SchoolCodeNormalizer
import com.example.domain.SchoolCodeResult
import com.example.model.TransportJoinRoleChoice
import com.google.firebase.Timestamp
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Date
import kotlin.random.Random

class OrgJoinMapperFuzzTest {

    @Test
    fun `fuzz normalizers payload builders and tolerant parsers across 400 adversarial cases without throwing`() {
        val rng = Random(20261213)
        val alphabet = listOf(
            "a", "Z", "0", "9", " ", "-", "_", "\u200B", "\uFEFF", "ｄ", "０", "१", "९", "@", "$", "~", "🎉", "\n"
        )

        // Must match Main repo's firestore.rules n2(I) constraint for orgCodes/{I}
        val mainN2Regex = Regex("""^[a-z0-9][a-z0-9\-]{2,28}[a-z0-9]$""")

        repeat(400) { idx ->
            val rawCode = buildString {
                val len = rng.nextInt(0, 40)
                repeat(len) { append(alphabet[rng.nextInt(alphabet.size)]) }
            }
            val normRes = SchoolCodeNormalizer.normalizeSchoolCode(if (idx % 19 == 0) null else rawCode)
            if (normRes is SchoolCodeResult.Valid) {
                val docId = SchoolCodeNormalizer.orgCodeDocId(normRes.code)
                assertTrue("Expected n2 match for fuzz docId=$docId", mainN2Regex.matches(docId))
            }
            SchoolCodeNormalizer.normalizeInviteCode(if (idx % 23 == 0) null else rawCode)

            val weirdOrgDoc: Map<String, Any?>? = when (idx % 5) {
                0 -> null
                1 -> mapOf("orgId" to 12345, "name" to listOf("bad"), "createdAt" to "not_a_num")
                2 -> mapOf("orgId" to "org_$idx", "name" to "", "createdAt" to -50L)
                3 -> mapOf("orgId" to " org_$idx ", "orgName" to "School $idx", "createdAt" to Date(1700000000000L))
                else -> mapOf("orgId" to "o_$idx", "name" to "S", "createdAt" to Timestamp(1700000000L, 0))
            }
            OrgJoinTolerantParsers.parseOrgCodeDoc("CODE$idx", weirdOrgDoc)

            val weirdMemberships: Any? = when (idx % 4) {
                0 -> "corrupt_string"
                1 -> listOf(null, 42, mapOf("orgId" to "", "status" to null), mapOf(123 to "x"))
                2 -> listOf(mapOf("orgId" to "org_$idx", "orgName" to 999, "role" to null, "status" to "ACTIVE"))
                else -> emptyList<Any>()
            }
            val weirdPending: Any? = when (idx % 4) {
                0 -> 9999
                1 -> listOf("bad", mapOf("orgId" to "o_$idx", "status" to "REJECTED", "rejectionReason" to 42))
                2 -> listOf(mapOf("orgId" to "o_$idx", "createdAt" to 1700000000L, "updatedAt" to "1700000005000"))
                else -> null
            }
            val userDoc: Map<String, Any?>? = if (idx % 11 == 0) {
                null
            } else {
                mapOf(
                    "uid" to (if (idx % 3 == 0) 123 else "u_$idx"),
                    "name" to (if (idx % 7 == 0) null else "Name ".repeat(rng.nextInt(1, 35))),
                    "email" to "x".repeat(rng.nextInt(0, 220)),
                    "memberships" to weirdMemberships,
                    "pendingRequests" to weirdPending
                )
            }
            val parsedUser = OrgJoinTolerantParsers.parseUserDoc("u_$idx", userDoc)
            assertTrue(parsedUser.uid.isNotBlank())

            val weirdJoinReq: Map<String, Any?>? = if (idx % 9 == 0) null else mapOf(
                "status" to (if (idx % 2 == 0) listOf("bad") else "PENDING"),
                "requestedRole" to rng.nextInt(),
                "phone" to "९८७".repeat(rng.nextInt(1, 20)),
                "message" to "msg ".repeat(rng.nextInt(0, 130)),
                "rejectionReason" to if (idx % 4 == 0) null else "Reason $idx",
                "createdAt" to (if (idx % 2 == 0) 1700000000L else "bad")
            )
            OrgJoinTolerantParsers.parseJoinRequestDoc("org_$idx", "Fallback", "C$idx", weirdJoinReq)

            val weirdInvite: Map<String, Any?>? = when (idx % 5) {
                0 -> null
                1 -> mapOf("usedByUid" to "someone", "expiresAt" to Long.MAX_VALUE)
                2 -> mapOf("usedByUid" to "", "expiresAt" to "invalid")
                3 -> mapOf("usedByUid" to 123, "expiresAt" to 9999999999999L, "schools" to listOf(1, "s1", null), "permissions" to "not_map")
                else -> mapOf("usedByUid" to "", "expiresAt" to 2000000000000L, "presetRole" to "", "permissions" to mapOf(1 to 2, "ok" to true))
            }
            OrgJoinTolerantParsers.validateInviteDoc(weirdInvite, 1700000000000L)
            OrgJoinTolerantParsers.isMemberDocActive(weirdInvite)
            OrgJoinTolerantParsers.parseTimestampMs(weirdJoinReq?.get("createdAt"))

            val composed = OrgJoinPayloadBuilder.composeJoinMessage(
                roleChoice = TransportJoinRoleChoice.entries[idx % TransportJoinRoleChoice.entries.size],
                phone = "९८७".repeat(rng.nextInt(0, 25)),
                freeMessage = rawCode.repeat(rng.nextInt(0, 20))
            )
            assertTrue(composed.length <= OrgJoinPayloadBuilder.MAX_MESSAGE_LEN)
        }
    }
}
