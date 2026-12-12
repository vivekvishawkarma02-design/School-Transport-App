package com.example

import com.example.data.FirestoreThrowableMapper
import com.example.domain.LinkErrorCode
import com.example.domain.LinkErrorMapper
import com.example.domain.TokenParseResult
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.TimeoutCancellationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LinkErrorMapperTest {

    @Test
    fun `maps bare code error clearly in English and Hindi`() {
        val failure = LinkErrorMapper.fromTokenError(TokenParseResult.BareCodeWithoutOrg("ABCD2345"))
        assertEquals(LinkErrorCode.BARE_CODE_NO_ORG, failure.code)
        assertEquals("ERR_TOKEN_BARE_CODE", failure.diagnosticCode)
        assertTrue(failure.messageEn.contains("ABCD2345"))
        assertTrue(failure.messageHi.contains("ABCD2345"))
    }

    @Test
    fun `distinct messages for expired used-up revoked wrong-org already-linked`() {
        val expired = LinkErrorMapper.fromLinkStatus(LinkErrorCode.CODE_EXPIRED)
        val usedUp = LinkErrorMapper.fromLinkStatus(LinkErrorCode.CODE_USED_UP)
        val revoked = LinkErrorMapper.fromLinkStatus(LinkErrorCode.CODE_REVOKED)
        val wrongOrg = LinkErrorMapper.fromLinkStatus(LinkErrorCode.WRONG_ORG)
        val already = LinkErrorMapper.fromLinkStatus(LinkErrorCode.ALREADY_LINKED)

        val messages = setOf(
            expired.messageEn,
            usedUp.messageEn,
            revoked.messageEn,
            wrongOrg.messageEn,
            already.messageEn
        )
        assertEquals(5, messages.size)
        assertNotEquals(expired.diagnosticCode, usedUp.diagnosticCode)
    }

    @Test
    fun `maps Firestore PERMISSION_DENIED to specific human message and explicit diagnostic code`() {
        val ex = FirebaseFirestoreException(
            "Missing or insufficient permissions.",
            FirebaseFirestoreException.Code.PERMISSION_DENIED
        )
        val failure = FirestoreThrowableMapper.fromThrowable(ex)
        assertEquals(LinkErrorCode.PERMISSION_DENIED, failure.code)
        assertEquals("FIRESTORE_PERMISSION_DENIED", failure.diagnosticCode)
        assertTrue(failure.messageEn.contains("FIRESTORE_PERMISSION_DENIED"))
        assertTrue(failure.messageHi.contains("FIRESTORE_PERMISSION_DENIED"))
    }

    @Test
    fun `maps Firestore UNAVAILABLE and DEADLINE_EXCEEDED correctly`() {
        val offline = FirestoreThrowableMapper.fromThrowable(
            FirebaseFirestoreException("Unavailable", FirebaseFirestoreException.Code.UNAVAILABLE)
        )
        assertEquals(LinkErrorCode.OFFLINE, offline.code)
        assertEquals("FIRESTORE_UNAVAILABLE", offline.diagnosticCode)

        val timeout = FirestoreThrowableMapper.fromThrowable(
            FirebaseFirestoreException("Deadline", FirebaseFirestoreException.Code.DEADLINE_EXCEEDED)
        )
        assertEquals(LinkErrorCode.TIMEOUT, timeout.code)
        assertEquals("FIRESTORE_DEADLINE_EXCEEDED", timeout.diagnosticCode)
    }

    @Test
    fun `maps TimeoutCancellationException to TIMEOUT`() {
        val ex = runCatching {
            kotlinx.coroutines.runBlocking {
                kotlinx.coroutines.withTimeout(1L) {
                    kotlinx.coroutines.delay(500L)
                }
            }
        }.exceptionOrNull()!!
        assertTrue(ex is TimeoutCancellationException)
        val failure = FirestoreThrowableMapper.fromThrowable(ex)
        assertEquals(LinkErrorCode.TIMEOUT, failure.code)
        assertEquals("ERR_TIMEOUT_12S", failure.diagnosticCode)
    }
}
