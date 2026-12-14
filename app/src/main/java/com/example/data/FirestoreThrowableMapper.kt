package com.example.data

import com.example.domain.LinkErrorCode
import com.example.domain.LinkErrorMapper
import com.example.domain.LinkFailure
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.TimeoutCancellationException

object FirestoreThrowableMapper {
    fun fromThrowable(throwable: Throwable): LinkFailure {
        val causes = generateSequence(throwable) { it.cause }.toList()
        if (causes.any { it is TimeoutCancellationException }) {
            return LinkErrorMapper.fromLinkStatus(LinkErrorCode.TIMEOUT)
        }
        val firestoreException = causes.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
        if (firestoreException != null) {
            return when (firestoreException.code) {
                FirebaseFirestoreException.Code.PERMISSION_DENIED -> LinkErrorMapper.fromLinkStatus(
                    LinkErrorCode.PERMISSION_DENIED,
                    "FIRESTORE_PERMISSION_DENIED"
                )
                FirebaseFirestoreException.Code.UNAVAILABLE -> LinkErrorMapper.fromLinkStatus(
                    LinkErrorCode.OFFLINE,
                    "FIRESTORE_UNAVAILABLE"
                )
                FirebaseFirestoreException.Code.DEADLINE_EXCEEDED -> LinkErrorMapper.fromLinkStatus(
                    LinkErrorCode.TIMEOUT,
                    "FIRESTORE_DEADLINE_EXCEEDED"
                )
                FirebaseFirestoreException.Code.NOT_FOUND -> LinkErrorMapper.fromLinkStatus(
                    LinkErrorCode.BUS_NOT_FOUND,
                    "FIRESTORE_NOT_FOUND"
                )
                FirebaseFirestoreException.Code.FAILED_PRECONDITION -> LinkErrorMapper.fromLinkStatus(
                    LinkErrorCode.DRIVER_LIMIT_REACHED,
                    "FIRESTORE_FAILED_PRECONDITION"
                )
                FirebaseFirestoreException.Code.UNAUTHENTICATED -> LinkErrorMapper.fromLinkStatus(
                    LinkErrorCode.UNAUTHENTICATED,
                    "FIRESTORE_UNAUTHENTICATED"
                )
                else -> LinkErrorMapper.fromLinkStatus(
                    LinkErrorCode.UNKNOWN,
                    "FIRESTORE_${firestoreException.code.name}"
                )
            }
        }
        if (causes.any { it is FirebaseNetworkException }) {
            return LinkErrorMapper.fromLinkStatus(LinkErrorCode.OFFLINE, "FIREBASE_NETWORK_EXCEPTION")
        }
        return LinkErrorMapper.fromLinkStatus(LinkErrorCode.UNKNOWN, throwable.message ?: "ERR_UNKNOWN")
    }

    fun fromWriteThrowable(throwable: Throwable): LinkFailure {
        val causes = generateSequence(throwable) { it.cause }.toList()
        val fs = causes.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
        if (fs != null && fs.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
            return LinkErrorMapper.fromLinkStatus(LinkErrorCode.NO_ACTIVE_DRIVER_MEMBERSHIP)
        }
        return fromThrowable(throwable)
    }
}
