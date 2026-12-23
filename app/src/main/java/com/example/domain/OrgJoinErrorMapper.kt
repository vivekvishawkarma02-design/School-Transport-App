package com.example.domain

import com.google.firebase.FirebaseNetworkException
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.TimeoutCancellationException

enum class OrgJoinErrorCode(val diagnosticCode: String) {
    ORG_NOT_FOUND("ERR_ORG_NOT_FOUND"),
    INVALID_ORG_CODE("ERR_ORG_CODE_INVALID"),
    INVITE_NOT_FOUND("ERR_INVITE_NOT_FOUND"),
    INVITE_ALREADY_USED("ERR_INVITE_ALREADY_USED"),
    INVITE_EXPIRED("ERR_INVITE_EXPIRED"),
    INVALID_INVITE_CODE("ERR_INVITE_CODE_INVALID"),
    PERMISSION_DENIED("ERR_JOIN_PERMISSION_DENIED"),
    OFFLINE("ERR_JOIN_OFFLINE"),
    TIMEOUT("ERR_JOIN_TIMEOUT"),
    UNAUTHENTICATED("ERR_JOIN_UNAUTHENTICATED"),
    WRONG_ORG_FOR_BUS("ERR_BUS_WRONG_ORG"),
    MEMBERSHIP_REQUIRED("ERR_MEMBERSHIP_REQUIRED"),
    SETUP_INCOMPLETE("ERR_SETUP_INCOMPLETE"),
    UNKNOWN("ERR_JOIN_UNKNOWN")
}

data class OrgJoinFailure(
    val code: OrgJoinErrorCode,
    val diagnosticCode: String = code.diagnosticCode,
    val titleEn: String,
    val titleHi: String,
    val messageEn: String,
    val messageHi: String
)

object OrgJoinErrorMapper {

    fun fromSchoolCodeError(reason: SchoolCodeErrorReason): OrgJoinFailure = when (reason) {
        SchoolCodeErrorReason.EMPTY -> OrgJoinFailure(
            code = OrgJoinErrorCode.INVALID_ORG_CODE,
            titleEn = "Enter school code",
            titleHi = "स्कूल का कोड डालें",
            messageEn = "Please enter the school code shared by your school.",
            messageHi = "कृपया स्कूल द्वारा दिया गया स्कूल कोड दर्ज करें।"
        )
        SchoolCodeErrorReason.TOO_SHORT,
        SchoolCodeErrorReason.TOO_LONG -> OrgJoinFailure(
            code = OrgJoinErrorCode.INVALID_ORG_CODE,
            titleEn = "Check school code length",
            titleHi = "स्कूल कोड की लंबाई जांचें",
            messageEn = "School code should be 4 to 30 letters or numbers.",
            messageHi = "स्कूल कोड 4 से 30 अक्षरों या अंकों का होना चाहिए।"
        )
        SchoolCodeErrorReason.INVALID_CHARS -> OrgJoinFailure(
            code = OrgJoinErrorCode.INVALID_ORG_CODE,
            titleEn = "Invalid characters in code",
            titleHi = "कोड में गलत अक्षर हैं",
            messageEn = "Use only English letters A–Z and digits 0–9 for the school code.",
            messageHi = "स्कूल कोड में केवल A–Z अक्षर और 0–9 अंक ही डालें।"
        )
    }

    fun fromInviteCodeError(reason: InviteCodeErrorReason): OrgJoinFailure = when (reason) {
        InviteCodeErrorReason.EMPTY -> OrgJoinFailure(
            code = OrgJoinErrorCode.INVALID_INVITE_CODE,
            titleEn = "Enter invite code",
            titleHi = "निमंत्रण कोड डालें",
            messageEn = "Please enter the one-time invite code given by your school.",
            messageHi = "कृपया स्कूल द्वारा दिया गया निमंत्रण कोड डालें।"
        )
        InviteCodeErrorReason.TOO_SHORT,
        InviteCodeErrorReason.TOO_LONG -> OrgJoinFailure(
            code = OrgJoinErrorCode.INVALID_INVITE_CODE,
            titleEn = "Invite code too short",
            titleHi = "निमंत्रण कोड अधूरा है",
            messageEn = "Invite code must be at least 6 letters or numbers.",
            messageHi = "निमंत्रण कोड कम से कम 6 अक्षरों या अंकों का होना चाहिए।"
        )
        InviteCodeErrorReason.INVALID_CHARS -> OrgJoinFailure(
            code = OrgJoinErrorCode.INVALID_INVITE_CODE,
            titleEn = "Invalid invite code characters",
            titleHi = "निमंत्रण कोड में गलत अक्षर हैं",
            messageEn = "Invite code can only contain letters A–Z and digits 0–9.",
            messageHi = "निमंत्रण कोड में केवल A–Z अक्षर और 0–9 अंक ही हो सकते हैं।"
        )
    }

    fun fromCode(code: OrgJoinErrorCode, extra: String? = null): OrgJoinFailure = when (code) {
        OrgJoinErrorCode.ORG_NOT_FOUND -> OrgJoinFailure(
            code = code,
            titleEn = "School code not found",
            titleHi = "स्कूल कोड नहीं मिला",
            messageEn = "School code not found. Check the spelling with your school office and try again.",
            messageHi = "स्कूल कोड नहीं मिला। अपने स्कूल कार्यालय से कोड की जाँच कर फिर से प्रयास करें।"
        )
        OrgJoinErrorCode.INVITE_NOT_FOUND -> OrgJoinFailure(
            code = code,
            titleEn = "Invite code not found",
            titleHi = "निमंत्रण कोड नहीं मिला",
            messageEn = "This invite code was not found for the selected school. Ask your school for a fresh code.",
            messageHi = "चयनित स्कूल के लिए यह निमंत्रण कोड नहीं मिला। स्कूल से नया कोड मांगें।"
        )
        OrgJoinErrorCode.INVITE_ALREADY_USED -> OrgJoinFailure(
            code = code,
            titleEn = "Invite code already used",
            titleHi = "कोड पहले ही उपयोग हो चुका है",
            messageEn = "This one-time invite code has already been used. Ask your school for a new invite or send a join request.",
            messageHi = "यह निमंत्रण कोड पहले ही उपयोग किया जा चुका है। स्कूल से नया कोड मांगें या जुड़ने का अनुरोध भेजें।"
        )
        OrgJoinErrorCode.INVITE_EXPIRED -> OrgJoinFailure(
            code = code,
            titleEn = "Invite code expired",
            titleHi = "निमंत्रण कोड की वैधता समाप्त",
            messageEn = "This invite code has expired. Please ask your school for a new invite code or submit a join request.",
            messageHi = "इस निमंत्रण कोड की समय-सीमा समाप्त हो चुकी है। कृपया नया कोड मांगें या जुड़ने का अनुरोध भेजें।"
        )
        OrgJoinErrorCode.PERMISSION_DENIED -> OrgJoinFailure(
            code = code,
            titleEn = "Permission denied",
            titleHi = "अनुमति अस्वीकृत",
            messageEn = "Access denied by school rules. Make sure you are signed in with the right Google account and the code is valid.",
            messageHi = "स्कूल नियमों के कारण अनुमति नहीं मिली। जांचें कि आप सही Google खाते से साइन इन हैं और कोड सही है।"
        )
        OrgJoinErrorCode.OFFLINE -> OrgJoinFailure(
            code = code,
            titleEn = "You are offline",
            titleHi = "इंटरनेट उपलब्ध नहीं है",
            messageEn = "An internet connection is needed to look up or join a school.",
            messageHi = "स्कूल से जुड़ने या कोड जांचने के लिए इंटरनेट कनेक्शन जरूरी है।"
        )
        OrgJoinErrorCode.TIMEOUT -> OrgJoinFailure(
            code = code,
            titleEn = "Connection timed out",
            titleHi = "कनेक्शन समय समाप्त",
            messageEn = "Taking too long to reach the server. Check your mobile data and try again.",
            messageHi = "सर्वर से जुड़ने में समय लग रहा है। इंटरनेट जांचें और दोबारा कोशिश करें।"
        )
        OrgJoinErrorCode.UNAUTHENTICATED -> OrgJoinFailure(
            code = code,
            titleEn = "Sign in required",
            titleHi = "साइन इन आवश्यक है",
            messageEn = "Please sign in with Google before joining a school.",
            messageHi = "स्कूल से जुड़ने से पहले कृपया Google से साइन इन करें।"
        )
        OrgJoinErrorCode.WRONG_ORG_FOR_BUS -> OrgJoinFailure(
            code = code,
            titleEn = "Bus belongs to another school",
            titleHi = "यह बस दूसरे स्कूल की है",
            messageEn = extra ?: "This bus code belongs to a different school than the one currently selected. Switch school above first.",
            messageHi = extra ?: "यह बस कोड किसी दूसरे स्कूल का है। ऊपर से सही स्कूल चुनें या सही बस कोड डालें।"
        )
        OrgJoinErrorCode.MEMBERSHIP_REQUIRED -> OrgJoinFailure(
            code = code,
            titleEn = "Join your school first",
            titleHi = "पहले अपने स्कूल से जुड़ें",
            messageEn = "You need an active school membership before linking a bus.",
            messageHi = "बस जोड़ने से पहले आपका स्कूल का सक्रिय सदस्य होना जरूरी है।"
        )
        OrgJoinErrorCode.SETUP_INCOMPLETE -> OrgJoinFailure(
            code = code,
            titleEn = "App setup incomplete",
            titleHi = "ऐप का सेटअप अधूरा है",
            messageEn = "App setup is incomplete. Please contact your school.",
            messageHi = "ऐप का सेटअप अधूरा है, कृपया स्कूल से संपर्क करें।"
        )
        else -> OrgJoinFailure(
            code = code,
            diagnosticCode = extra ?: code.diagnosticCode,
            titleEn = "Could not complete request",
            titleHi = "अनुरोध पूरा नहीं हो सका",
            messageEn = extra ?: "Something went wrong. Please try again.",
            messageHi = extra ?: "कुछ समस्या आ गई। कृपया फिर से कोशिश करें।"
        )
    }

    fun fromThrowable(throwable: Throwable): OrgJoinFailure {
        val causes = generateSequence(throwable) { it.cause }.toList()
        if (causes.any { it is TimeoutCancellationException }) {
            return fromCode(OrgJoinErrorCode.TIMEOUT)
        }
        val fs = causes.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
        if (fs != null) {
            return when (fs.code) {
                FirebaseFirestoreException.Code.PERMISSION_DENIED -> fromCode(OrgJoinErrorCode.PERMISSION_DENIED)
                FirebaseFirestoreException.Code.UNAVAILABLE -> fromCode(OrgJoinErrorCode.OFFLINE)
                FirebaseFirestoreException.Code.DEADLINE_EXCEEDED -> fromCode(OrgJoinErrorCode.TIMEOUT)
                FirebaseFirestoreException.Code.UNAUTHENTICATED -> fromCode(OrgJoinErrorCode.UNAUTHENTICATED)
                FirebaseFirestoreException.Code.NOT_FOUND -> fromCode(OrgJoinErrorCode.ORG_NOT_FOUND)
                else -> fromCode(OrgJoinErrorCode.UNKNOWN, "FIRESTORE_${fs.code.name}")
            }
        }
        if (causes.any { it is FirebaseNetworkException }) {
            return fromCode(OrgJoinErrorCode.OFFLINE)
        }
        if (causes.any { it is IllegalStateException && it.message?.contains("FIREBASE_NOT_CONFIGURED") == true }) {
            return fromCode(OrgJoinErrorCode.SETUP_INCOMPLETE)
        }
        return fromCode(OrgJoinErrorCode.UNKNOWN, throwable.message)
    }
}
