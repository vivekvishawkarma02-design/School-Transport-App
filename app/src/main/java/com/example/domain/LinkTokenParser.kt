package com.example.domain

import java.text.Normalizer

enum class TokenErrorReason {
    EMPTY,
    NO_TOKEN_FOUND,
    MISSING_ORG_OR_CODE,
    INVALID_CODE_LENGTH,
    INVALID_CODE_CHARS
}

sealed interface TokenParseResult {
    data class Valid(val orgId: String, val code: String) : TokenParseResult {
        val canonicalToken: String get() = "$orgId~$code"
    }

    data class BareCodeWithoutOrg(val bareCode: String) : TokenParseResult

    data class Invalid(val reason: TokenErrorReason) : TokenParseResult
}

object LinkTokenParser {
    const val CROCKFORD_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    const val MIN_CODE_LENGTH = 6
    const val MAX_CODE_LENGTH = 8

    private val ORG_ID_PATTERN = Regex("""^[A-Za-z0-9_-]{2,64}$""")
    private val TOKEN_WITH_TILDE_REGEX =
        Regex("""([A-Za-z0-9_-]{1,64})\s*~\s*([A-Za-z0-9]+)""")
    private val BARE_CROCKFORD_REGEX =
        Regex("""(?<![A-Za-z0-9_~-])([ABCDEFGHJKLMNPQRSTUVWXYZ23456789]{6,8})(?![A-Za-z0-9_-])""")
    private val ZERO_WIDTH_REGEX = Regex("""[\u200B-\u200D\uFEFF\u00AD]""")

    fun normalizeRawInput(raw: String): String {
        val nfkc = Normalizer.normalize(raw, Normalizer.Form.NFKC)
        return nfkc
            .replace(ZERO_WIDTH_REGEX, "")
            .replace('\u00A0', ' ')
            .replace('\u3000', ' ')
            .replace('〜', '~')
            .replace('～', '~')
            .replace('˜', '~')
            .replace('∼', '~')
    }

    fun parse(rawInput: String?): TokenParseResult {
        if (rawInput == null) return TokenParseResult.Invalid(TokenErrorReason.EMPTY)
        val normalized = normalizeRawInput(rawInput).trim()
        if (normalized.isEmpty()) return TokenParseResult.Invalid(TokenErrorReason.EMPTY)

        // First scan for `<orgId>~<CODE>` anywhere inside pasted WhatsApp/SMS text
        val tildeMatches = TOKEN_WITH_TILDE_REGEX.findAll(normalized).toList()
        if (tildeMatches.isNotEmpty()) {
            // Prefer the match that already passes full Crockford validation
            for (match in tildeMatches) {
                val orgId = match.groupValues[1].trim()
                val rawCode = match.groupValues[2].trim().uppercase()
                if (isValidOrgId(orgId) && isValidCode(rawCode)) {
                    return TokenParseResult.Valid(orgId = orgId, code = rawCode)
                }
            }
            // Otherwise diagnose the first tilde match cleanly
            val first = tildeMatches.first()
            val orgId = first.groupValues[1].trim()
            val rawCode = first.groupValues[2].trim().uppercase()
            return diagnoseInvalidPair(orgId, rawCode)
        }

        // Check for dangling tilde like "~ABCD2345" or "school~"
        if (normalized.contains('~')) {
            return TokenParseResult.Invalid(TokenErrorReason.MISSING_ORG_OR_CODE)
        }

        // Check if user pasted a bare 6-8 char Crockford code without `<orgId>~`
        val bareMatch = BARE_CROCKFORD_REGEX.find(normalized.uppercase())
        if (bareMatch != null) {
            return TokenParseResult.BareCodeWithoutOrg(bareMatch.groupValues[1])
        }

        return TokenParseResult.Invalid(TokenErrorReason.NO_TOKEN_FOUND)
    }

    fun isValidOrgId(orgId: String): Boolean = ORG_ID_PATTERN.matches(orgId)

    fun isValidCode(code: String): Boolean {
        val upper = code.uppercase()
        if (upper.length !in MIN_CODE_LENGTH..MAX_CODE_LENGTH) return false
        return upper.all { it in CROCKFORD_ALPHABET }
    }

    private fun diagnoseInvalidPair(orgId: String, code: String): TokenParseResult.Invalid {
        if (!isValidOrgId(orgId) || code.isEmpty()) {
            return TokenParseResult.Invalid(TokenErrorReason.MISSING_ORG_OR_CODE)
        }
        if (code.length !in MIN_CODE_LENGTH..MAX_CODE_LENGTH) {
            return TokenParseResult.Invalid(TokenErrorReason.INVALID_CODE_LENGTH)
        }
        if (!code.all { it in CROCKFORD_ALPHABET }) {
            return TokenParseResult.Invalid(TokenErrorReason.INVALID_CODE_CHARS)
        }
        return TokenParseResult.Invalid(TokenErrorReason.NO_TOKEN_FOUND)
    }
}
