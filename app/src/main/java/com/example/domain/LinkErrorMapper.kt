package com.example.domain

enum class LinkErrorCode(val diagnosticCode: String) {
    BARE_CODE_NO_ORG("ERR_TOKEN_BARE_CODE"),
    INVALID_TOKEN("ERR_TOKEN_INVALID"),
    CODE_NOT_FOUND("ERR_CODE_NOT_FOUND"),
    CODE_EXPIRED("ERR_CODE_EXPIRED"),
    CODE_USED_UP("ERR_CODE_USED_UP"),
    CODE_REVOKED("ERR_CODE_REVOKED"),
    WRONG_ORG("ERR_CODE_WRONG_ORG"),
    ALREADY_LINKED("ERR_ALREADY_LINKED"),
    BUS_NOT_FOUND("ERR_BUS_NOT_FOUND"),
    DRIVER_LIMIT_REACHED("ERR_DRIVER_LIMIT_REACHED"),
    NO_ACTIVE_DRIVER_MEMBERSHIP("E-ACCESS-01"),
    PERMISSION_DENIED("FIRESTORE_PERMISSION_DENIED"),
    TIMEOUT("ERR_TIMEOUT_12S"),
    OFFLINE("ERR_OFFLINE"),
    UNAUTHENTICATED("ERR_UNAUTHENTICATED"),
    UNKNOWN("ERR_UNKNOWN")
}

data class LinkFailure(
    val code: LinkErrorCode,
    val diagnosticCode: String,
    val titleEn: String,
    val titleHi: String,
    val messageEn: String,
    val messageHi: String
)

object LinkErrorMapper {

    fun fromTokenError(result: TokenParseResult): LinkFailure = when (result) {
        is TokenParseResult.BareCodeWithoutOrg -> LinkFailure(
            code = LinkErrorCode.BARE_CODE_NO_ORG,
            diagnosticCode = LinkErrorCode.BARE_CODE_NO_ORG.diagnosticCode,
            titleEn = "Full code needed",
            titleHi = "पूरा लिंक कोड चाहिए",
            messageEn = "You entered only \"${result.bareCode}\". A bare code cannot be linked — please paste the full code with school ID (example: school01~${result.bareCode}).",
            messageHi = "आपने केवल \"${result.bareCode}\" डाला है। बिना स्कूल ID के कोड नहीं जुड़ सकता — कृपया पूरा कोड पेस्ट करें (उदाहरण: school01~${result.bareCode})।"
        )
        is TokenParseResult.Invalid -> when (result.reason) {
            TokenErrorReason.EMPTY -> LinkFailure(
                code = LinkErrorCode.INVALID_TOKEN,
                diagnosticCode = "ERR_TOKEN_EMPTY",
                titleEn = "Enter link code",
                titleHi = "लिंक कोड दर्ज करें",
                messageEn = "Paste the bus link code sent by your school.",
                messageHi = "अपने स्कूल द्वारा भेजा गया बस लिंक कोड पेस्ट करें।"
            )
            TokenErrorReason.MISSING_ORG_OR_CODE -> LinkFailure(
                code = LinkErrorCode.INVALID_TOKEN,
                diagnosticCode = "ERR_TOKEN_MISSING_PARTS",
                titleEn = "Incomplete link code",
                titleHi = "अधूरा लिंक कोड",
                messageEn = "The code must have both school ID and code separated by ~ (example: school01~ABCD2345).",
                messageHi = "कोड में ~ से पहले स्कूल ID और बाद में 6-8 अक्षर होने चाहिए (जैसे: school01~ABCD2345)।"
            )
            TokenErrorReason.INVALID_CODE_LENGTH -> LinkFailure(
                code = LinkErrorCode.INVALID_TOKEN,
                diagnosticCode = "ERR_TOKEN_CODE_LENGTH",
                titleEn = "Code length mismatch",
                titleHi = "कोड की लंबाई गलत है",
                messageEn = "The code after ~ must be 6 to 8 characters long.",
                messageHi = "~ के बाद वाला कोड 6 से 8 अक्षरों का होना चाहिए।"
            )
            TokenErrorReason.INVALID_CODE_CHARS -> LinkFailure(
                code = LinkErrorCode.INVALID_TOKEN,
                diagnosticCode = "ERR_TOKEN_INVALID_CHARS",
                titleEn = "Invalid characters in code",
                titleHi = "कोड में अमान्य अक्षर हैं",
                messageEn = "Letters I, O and digits 0, 1 are never used in school codes. Check for typos and try again.",
                messageHi = "स्कूल कोड में I, O, 0 या 1 नहीं होते। कृपया कोड जांचकर दोबारा कोशिश करें।"
            )
            TokenErrorReason.NO_TOKEN_FOUND -> LinkFailure(
                code = LinkErrorCode.INVALID_TOKEN,
                diagnosticCode = LinkErrorCode.INVALID_TOKEN.diagnosticCode,
                titleEn = "No link code found",
                titleHi = "लिंक कोड नहीं मिला",
                messageEn = "Could not find a code like schoolId~CODE in the text. Ask your school transport office for the full message.",
                messageHi = "पेस्ट किए गए संदेश में schoolId~CODE जैसा कोड नहीं मिला। कृपया स्कूल से पूरा संदेश मांगें।"
            )
        }
        is TokenParseResult.Valid -> error("Valid token cannot map to LinkFailure")
    }

    fun fromLinkStatus(code: LinkErrorCode, extraDetail: String? = null): LinkFailure = when (code) {
        LinkErrorCode.CODE_NOT_FOUND -> LinkFailure(
            code = code,
            diagnosticCode = code.diagnosticCode,
            titleEn = "Code not found",
            titleHi = "कोड नहीं मिला",
            messageEn = "This link code does not exist for that school. Double-check the message from your school.",
            messageHi = "यह लिंक कोड इस स्कूल के लिए मौजूद नहीं है। कृपया स्कूल से मिला संदेश दोबारा जांचें।"
        )
        LinkErrorCode.CODE_EXPIRED -> LinkFailure(
            code = code,
            diagnosticCode = code.diagnosticCode,
            titleEn = "Code expired",
            titleHi = "कोड की समय-सीमा समाप्त",
            messageEn = "This link code has expired (codes are valid for 7 days). Please ask your school for a new code.",
            messageHi = "इस कोड की 7 दिन की वैधता समाप्त हो चुकी है। कृपया स्कूल से नया कोड मांगें।"
        )
        LinkErrorCode.CODE_USED_UP -> LinkFailure(
            code = code,
            diagnosticCode = code.diagnosticCode,
            titleEn = "Code already used",
            titleHi = "कोड पहले ही उपयोग हो चुका है",
            messageEn = "All uses for this code have been used up. Please ask your school for another link code.",
            messageHi = "इस कोड की उपयोग सीमा पूरी हो चुकी है। कृपया स्कूल से नया कोड मांगें।"
        )
        LinkErrorCode.CODE_REVOKED -> LinkFailure(
            code = code,
            diagnosticCode = code.diagnosticCode,
            titleEn = "Code cancelled by school",
            titleHi = "स्कूल द्वारा कोड रद्द",
            messageEn = "The school has cancelled this link code. Ask your transport coordinator for an active code.",
            messageHi = "स्कूल ने यह लिंक कोड रद्द कर दिया है। कृपया नया सक्रिय कोड मांगें।"
        )
        LinkErrorCode.WRONG_ORG -> LinkFailure(
            code = code,
            diagnosticCode = code.diagnosticCode,
            titleEn = "Wrong school code",
            titleHi = "गलत स्कूल कोड",
            messageEn = "This code belongs to a different school ID and cannot be used here.",
            messageHi = "यह कोड किसी दूसरे स्कूल ID का है और यहां उपयोग नहीं हो सकता।"
        )
        LinkErrorCode.ALREADY_LINKED -> LinkFailure(
            code = code,
            diagnosticCode = code.diagnosticCode,
            titleEn = "Already linked",
            titleHi = "यह बस पहले से जुड़ी है",
            messageEn = "Your account is already linked to this bus. You can view it on the Home tab.",
            messageHi = "आपका खाता पहले से इस बस से जुड़ा है। आप इसे होम टैब पर देख सकते हैं।"
        )
        LinkErrorCode.BUS_NOT_FOUND -> LinkFailure(
            code = code,
            diagnosticCode = extraDetail ?: code.diagnosticCode,
            titleEn = "Bus record not ready",
            titleHi = "बस विवरण उपलब्ध नहीं",
            messageEn = "The bus for this code could not be found. Ask the school admin to publish the bus summary first.",
            messageHi = "इस कोड से जुड़ी बस का विवरण नहीं मिला। कृपया स्कूल एडमिन से बस सारांश पब्लिश करने को कहें।"
        )
        LinkErrorCode.DRIVER_LIMIT_REACHED -> LinkFailure(
            code = code,
            diagnosticCode = extraDetail ?: code.diagnosticCode,
            titleEn = "Driver slots full",
            titleHi = "ड्राइवर स्लॉट पूरे हो चुके हैं",
            messageEn = "This bus already has the maximum 2 drivers linked. Ask your school to unlink an old driver first.",
            messageHi = "इस बस में पहले से अधिकतम 2 ड्राइवर जुड़े हैं। पहले पुराने ड्राइवर को हटाने के लिए स्कूल से कहें।"
        )
        LinkErrorCode.NO_ACTIVE_DRIVER_MEMBERSHIP -> LinkFailure(
            code = code,
            diagnosticCode = extraDetail ?: code.diagnosticCode,
            titleEn = "School access inactive",
            titleHi = "स्कूल एक्सेस चालू नहीं है",
            messageEn = "Your school must approve you as a Driver or Helper first. Ask your school office or open your approval status.",
            messageHi = "पहले स्कूल द्वारा आपको ड्राइवर या हेल्पर के रूप में स्वीकृत करना जरूरी है। स्कूल कार्यालय से पूछें या अपनी स्वीकृति स्थिति देखें।"
        )
        LinkErrorCode.PERMISSION_DENIED -> LinkFailure(
            code = code,
            diagnosticCode = extraDetail ?: code.diagnosticCode,
            titleEn = "Access denied by school rules",
            titleHi = "अनुमति अस्वीकृत",
            messageEn = "Permission denied (${extraDetail ?: code.diagnosticCode}). Make sure you signed in with the right Google account and the code matches your school.",
            messageHi = "अनुमति अस्वीकृत (${extraDetail ?: code.diagnosticCode})। जांचें कि आप सही Google खाते से साइन इन हैं और कोड सही स्कूल का है।"
        )
        LinkErrorCode.TIMEOUT -> LinkFailure(
            code = code,
            diagnosticCode = extraDetail ?: code.diagnosticCode,
            titleEn = "Connection timed out",
            titleHi = "कनेक्शन समय समाप्त",
            messageEn = "Taking longer than 12 seconds to reach the server. Check your mobile data and tap Retry.",
            messageHi = "सर्वर से जुड़ने में 12 सेकंड से अधिक समय लगा। इंटरनेट जांचें और फिर से कोशिश करें।"
        )
        LinkErrorCode.OFFLINE -> LinkFailure(
            code = code,
            diagnosticCode = extraDetail ?: code.diagnosticCode,
            titleEn = "You are offline",
            titleHi = "इंटरनेट उपलब्ध नहीं",
            messageEn = "Linking or unlinking a bus requires an internet connection.",
            messageHi = "बस जोड़ने या हटाने के लिए इंटरनेट कनेक्शन जरूरी है।"
        )
        LinkErrorCode.UNAUTHENTICATED -> LinkFailure(
            code = code,
            diagnosticCode = extraDetail ?: code.diagnosticCode,
            titleEn = "Sign in required",
            titleHi = "साइन इन आवश्यक है",
            messageEn = "Please sign in with Google before linking a bus.",
            messageHi = "बस जोड़ने से पहले कृपया Google से साइन इन करें।"
        )
        else -> LinkFailure(
            code = LinkErrorCode.UNKNOWN,
            diagnosticCode = extraDetail ?: LinkErrorCode.UNKNOWN.diagnosticCode,
            titleEn = "Could not complete request",
            titleHi = "अनुरोध पूरा नहीं हो सका",
            messageEn = extraDetail ?: "Something went wrong. Please try again.",
            messageHi = extraDetail ?: "कुछ समस्या आ गई। कृपया फिर से कोशिश करें।"
        )
    }
}
