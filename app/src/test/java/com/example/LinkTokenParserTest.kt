package com.example

import com.example.domain.LinkTokenParser
import com.example.domain.TokenErrorReason
import com.example.domain.TokenParseResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LinkTokenParserTest {

    @Test
    fun `parses clean canonical token`() {
        val res = LinkTokenParser.parse("school_01~ABCD2345")
        assertEquals(TokenParseResult.Valid("school_01", "ABCD2345"), res)
    }

    @Test
    fun `extracts token from messy WhatsApp message with spaces lowercase newlines and fullwidth chars`() {
        val whatsapp = """
            Namaste driver ji 🙏
            Bus 07 ke liye code neeche hai:
            　ｓｃｈｏｏｌ－０７ ～ ａｂｃｄ２３４５　
            Please link today before 7 AM.
        """.trimIndent()
        val res = LinkTokenParser.parse(whatsapp)
        assertEquals(TokenParseResult.Valid("school-07", "ABCD2345"), res)
    }

    @Test
    fun `preserves orgId case while uppercasing 6-char Crockford code`() {
        val res = LinkTokenParser.parse("OrgAlpha_9~xy2345")
        assertEquals(TokenParseResult.Valid("OrgAlpha_9", "XY2345"), res)
    }

    @Test
    fun `detects bare code without orgId tilde`() {
        val res = LinkTokenParser.parse("Use code ABCD2345 on your phone")
        assertEquals(TokenParseResult.BareCodeWithoutOrg("ABCD2345"), res)
    }

    @Test
    fun `rejects Crockford forbidden characters I O 0 1`() {
        val resI = LinkTokenParser.parse("school01~ABCDI234")
        val resO = LinkTokenParser.parse("school01~ABCDO234")
        val res0 = LinkTokenParser.parse("school01~ABCD0234")
        val res1 = LinkTokenParser.parse("school01~ABCD1234")
        assertEquals(TokenParseResult.Invalid(TokenErrorReason.INVALID_CODE_CHARS), resI)
        assertEquals(TokenParseResult.Invalid(TokenErrorReason.INVALID_CODE_CHARS), resO)
        assertEquals(TokenParseResult.Invalid(TokenErrorReason.INVALID_CODE_CHARS), res0)
        assertEquals(TokenParseResult.Invalid(TokenErrorReason.INVALID_CODE_CHARS), res1)
    }

    @Test
    fun `rejects too short or too long code`() {
        assertEquals(
            TokenParseResult.Invalid(TokenErrorReason.INVALID_CODE_LENGTH),
            LinkTokenParser.parse("school01~ABC23")
        )
        assertEquals(
            TokenParseResult.Invalid(TokenErrorReason.INVALID_CODE_LENGTH),
            LinkTokenParser.parse("school01~ABCD23456")
        )
    }

    @Test
    fun `handles empty and null input gracefully`() {
        assertTrue(LinkTokenParser.parse(null) is TokenParseResult.Invalid)
        assertEquals(TokenParseResult.Invalid(TokenErrorReason.EMPTY), LinkTokenParser.parse("   \n\t "))
    }

    @Test
    fun `handles dangling tilde cleanly`() {
        assertEquals(
            TokenParseResult.Invalid(TokenErrorReason.MISSING_ORG_OR_CODE),
            LinkTokenParser.parse("~ABCD2345")
        )
        assertEquals(
            TokenParseResult.Invalid(TokenErrorReason.MISSING_ORG_OR_CODE),
            LinkTokenParser.parse("school01~")
        )
    }
}
