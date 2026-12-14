package com.example.data

import com.example.domain.LinkErrorCode
import com.example.domain.LinkErrorMapper
import com.example.domain.LinkFailure
import com.example.domain.LinkTokenParser
import com.example.domain.TimeProvider
import com.example.domain.TokenParseResult
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout

sealed interface LinkActionResult {
    data class Success(val busKey: String, val orgId: String) : LinkActionResult
    data class Failure(val failure: LinkFailure) : LinkActionResult
}

/**
 * ONLY file in app/src/main permitted to execute Firestore write operations.
 * Allowed writes:
 * (1) redeemLinkToken: single get on driverLinkCodes/{CODE} + ONE atomic WriteBatch of two updates
 *     (driverLinkCodes/{CODE}.usesLeft - 1, busSummaries/{busKey}.driverUids arrayUnion(uid) + lastLinkCode + updatedAtMs)
 * (2) selfUnlinkBus: busSummaries/{busKey} update removing uid from driverUids + updatedAtMs.
 */
class DriverLinkRepository(
    private val dbProvider: () -> FirebaseFirestore?,
    private val timeProvider: TimeProvider,
    private val isOnlineProvider: () -> Boolean,
    private val onWritePermissionDenied: (orgId: String, collectionPath: String) -> Unit = { _, _ -> }
) {
    private val linkMutex = Mutex()

    suspend fun redeemLinkToken(
        rawInput: String,
        uid: String,
        currentlyLinkedBusKeys: Set<String>
    ): LinkActionResult {
        if (!linkMutex.tryLock()) {
            // Double-tap safe: ignore concurrent duplicate tap while a redeem is already running
            return LinkActionResult.Failure(
                LinkErrorMapper.fromLinkStatus(
                    LinkErrorCode.UNKNOWN,
                    "Link request already in progress"
                )
            )
        }
        try {
            if (uid.isBlank()) {
                return LinkActionResult.Failure(LinkErrorMapper.fromLinkStatus(LinkErrorCode.UNAUTHENTICATED))
            }
            val parsed = LinkTokenParser.parse(rawInput)
            if (parsed !is TokenParseResult.Valid) {
                return LinkActionResult.Failure(LinkErrorMapper.fromTokenError(parsed))
            }
            if (!isOnlineProvider()) {
                return LinkActionResult.Failure(LinkErrorMapper.fromLinkStatus(LinkErrorCode.OFFLINE))
            }
            val db = dbProvider()
                ?: return LinkActionResult.Failure(
                    LinkErrorMapper.fromLinkStatus(
                        LinkErrorCode.UNKNOWN,
                        "FIREBASE_NOT_CONFIGURED"
                    )
                )

            val codePath = "organisations/${parsed.orgId}/driverLinkCodes/${parsed.code}"
            val codeRef = db.collection("organisations")
                .document(parsed.orgId)
                .collection("driverLinkCodes")
                .document(parsed.code)

            val codeSnap = try {
                withTimeout(OPERATION_TIMEOUT_MS) {
                    codeRef.get().await()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.GET, codePath)
                val failure = FirestoreThrowableMapper.fromWriteThrowable(e)
                if (failure.code == LinkErrorCode.NO_ACTIVE_DRIVER_MEMBERSHIP) {
                    onWritePermissionDenied(parsed.orgId, "organisations/{orgId}/driverLinkCodes")
                }
                return LinkActionResult.Failure(failure)
            }

            if (!codeSnap.exists()) {
                return LinkActionResult.Failure(LinkErrorMapper.fromLinkStatus(LinkErrorCode.CODE_NOT_FOUND))
            }

            val codeData = codeSnap.data.orEmpty()
            val docOrgId = (codeData["orgId"] as? String)?.trim()?.takeIf { it.isNotEmpty() }
            if (docOrgId != null && docOrgId != parsed.orgId) {
                return LinkActionResult.Failure(LinkErrorMapper.fromLinkStatus(LinkErrorCode.WRONG_ORG))
            }

            val revoked = (codeData["revoked"] as? Boolean) == true ||
                (codeData["status"] as? String)?.uppercase() in setOf("REVOKED", "CANCELLED", "INACTIVE")
            if (revoked) {
                return LinkActionResult.Failure(LinkErrorMapper.fromLinkStatus(LinkErrorCode.CODE_REVOKED))
            }

            val nowMs = timeProvider.nowMs()
            val expiresAtMs = (codeData["expiresAtMs"] as? Number)?.toLong() ?: 0L
            if (expiresAtMs <= nowMs) {
                return LinkActionResult.Failure(LinkErrorMapper.fromLinkStatus(LinkErrorCode.CODE_EXPIRED))
            }

            val usesLeft = (codeData["usesLeft"] as? Number)?.toLong() ?: 0L
            if (usesLeft <= 0L) {
                return LinkActionResult.Failure(LinkErrorMapper.fromLinkStatus(LinkErrorCode.CODE_USED_UP))
            }

            val busKey = (codeData["busKey"] as? String)?.trim()?.takeIf { it.isNotEmpty() }
                ?: return LinkActionResult.Failure(LinkErrorMapper.fromLinkStatus(LinkErrorCode.BUS_NOT_FOUND))

            if (busKey in currentlyLinkedBusKeys) {
                return LinkActionResult.Failure(LinkErrorMapper.fromLinkStatus(LinkErrorCode.ALREADY_LINKED))
            }

            val busPath = "organisations/${parsed.orgId}/busSummaries/$busKey"
            val busRef = db.collection("organisations")
                .document(parsed.orgId)
                .collection("busSummaries")
                .document(busKey)

            return try {
                withTimeout(OPERATION_TIMEOUT_MS) {
                    val writeBatch = db.batch()
                    writeBatch.update(codeRef, "usesLeft", FieldValue.increment(-1L))
                    writeBatch.update(
                        busRef,
                        mapOf(
                            "driverUids" to FieldValue.arrayUnion(uid),
                            "lastLinkCode" to parsed.code,
                            "updatedAtMs" to nowMs
                        )
                    )
                    writeBatch.commit().await()
                }
                LinkActionResult.Success(busKey = busKey, orgId = parsed.orgId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.WRITE, "$codePath -> $busPath")
                val failure = FirestoreThrowableMapper.fromWriteThrowable(e)
                if (failure.code == LinkErrorCode.NO_ACTIVE_DRIVER_MEMBERSHIP) {
                    onWritePermissionDenied(parsed.orgId, "organisations/{orgId}/driverLinkCodes -> busSummaries")
                }
                LinkActionResult.Failure(failure)
            }
        } finally {
            linkMutex.unlock()
        }
    }

    suspend fun selfUnlinkBus(
        orgId: String,
        busKey: String,
        uid: String
    ): Result<Unit> {
        if (uid.isBlank() || orgId.isBlank() || busKey.isBlank()) {
            return Result.failure(IllegalArgumentException("Missing orgId, busKey, or uid for unlink"))
        }
        if (!isOnlineProvider()) {
            return Result.failure(LinkFailureException(LinkErrorMapper.fromLinkStatus(LinkErrorCode.OFFLINE)))
        }
        val db = dbProvider()
            ?: return Result.failure(
                LinkFailureException(
                    LinkErrorMapper.fromLinkStatus(LinkErrorCode.UNKNOWN, "FIREBASE_NOT_CONFIGURED")
                )
            )
        val busPath = "organisations/$orgId/busSummaries/$busKey"
        val busRef = db.collection("organisations")
            .document(orgId)
            .collection("busSummaries")
            .document(busKey)
        return try {
            withTimeout(OPERATION_TIMEOUT_MS) {
                busRef.update(
                    mapOf(
                        "driverUids" to FieldValue.arrayRemove(uid),
                        "updatedAtMs" to timeProvider.nowMs()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, busPath)
            val failure = FirestoreThrowableMapper.fromWriteThrowable(e)
            if (failure.code == LinkErrorCode.NO_ACTIVE_DRIVER_MEMBERSHIP) {
                onWritePermissionDenied(orgId, "organisations/{orgId}/busSummaries")
            }
            Result.failure(LinkFailureException(failure))
        }
    }

    class LinkFailureException(val failure: LinkFailure) : Exception(failure.messageEn)

    companion object {
        const val OPERATION_TIMEOUT_MS = 12_000L
    }
}
