package com.example

import com.example.data.BoardingSyncDiagnostics
import com.example.data.DriverAccessState
import com.example.data.DriverUiDataState
import com.example.data.ListenerDiagnostics
import com.example.data.TripHistoryDiagnostics
import com.example.data.TripSessionState
import com.example.domain.LinkErrorCode
import com.example.domain.LinkFailure
import com.example.domain.OrgJoinErrorCode
import com.example.model.BusStatus
import com.example.model.BusSummary
import com.example.model.BusTripSummary
import com.example.model.JoinApprovalState
import com.example.model.RouteShift
import com.example.model.TripEndedBy
import com.example.ui.OrgJoinUiState
import com.example.ui.design.EmptyReason
import com.example.ui.design.ScreenState
import com.example.ui.design.calculateInSampleSize
import com.example.ui.mapAllStudentsState
import com.example.ui.mapBoardingState
import com.example.ui.mapHomeAndBusesState
import com.example.ui.mapLinkCheckState
import com.example.ui.mapTripHistoryState
import com.example.ui.screens.BoardingScreenState
import com.example.ui.screens.TripHistoryUiState
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenStateMappersTest {

    private fun sampleBus(): BusSummary = BusSummary(
        schemaVersion = 1,
        orgId = "org_1",
        busKey = "bus_07",
        busName = "Bus 07",
        driverUids = listOf("uid_driver"),
        status = BusStatus.ACTIVE,
        routes = emptyList()
    )

    private fun sampleTrip(): BusTripSummary = BusTripSummary(
        orgId = "org_1",
        busKey = "bus_07",
        tripId = "trip_1",
        driverUid = "uid_driver",
        shift = RouteShift.MORNING,
        date = "2026-12-18",
        startedAtMs = 1_700_000_000_000L,
        endedAtMs = 1_700_001_800_000L,
        endedBy = TripEndedBy.DRIVER,
        distanceKm = 8.4,
        pingsSent = 15,
        stopsReached = emptyList(),
        boardedCount = 12,
        droppedCount = 12,
        absentCount = 1,
        expireAtMs = 1_700_693_000_000L
    )

    private fun failure(
        code: LinkErrorCode,
        diagnosticCode: String = code.diagnosticCode
    ): LinkFailure = LinkFailure(
        code = code,
        diagnosticCode = diagnosticCode,
        titleEn = "Error",
        titleHi = "त्रुटि",
        messageEn = "Failure",
        messageHi = "विफलता"
    )

    @Test
    fun `mapHomeAndBusesState covers all screen states and suppresses verbose error text`() {
        val bus = sampleBus()

        assertEquals(
            ScreenState.Loading,
            mapHomeAndBusesState(
                dataState = DriverUiDataState(isLoading = true),
                hasActiveOrgMembership = true,
                pendingOrgName = null,
                isNetworkOnline = true,
                isDemoSource = false
            )
        )

        assertEquals(
            ScreenState.PermissionDenied(LinkErrorCode.PERMISSION_DENIED.diagnosticCode),
            mapHomeAndBusesState(
                dataState = DriverUiDataState(failure = failure(LinkErrorCode.PERMISSION_DENIED)),
                hasActiveOrgMembership = true,
                pendingOrgName = null,
                isNetworkOnline = true,
                isDemoSource = false
            )
        )

        assertEquals(
            ScreenState.PermissionDenied("E-ACCESS-01"),
            mapHomeAndBusesState(
                dataState = DriverUiDataState(),
                hasActiveOrgMembership = true,
                pendingOrgName = null,
                isNetworkOnline = true,
                isDemoSource = false,
                accessState = DriverAccessState(isPausedForAccess = true)
            )
        )

        assertEquals(
            ScreenState.Offline(cached = false),
            mapHomeAndBusesState(
                dataState = DriverUiDataState(failure = failure(LinkErrorCode.OFFLINE)),
                hasActiveOrgMembership = true,
                pendingOrgName = null,
                isNetworkOnline = false,
                isDemoSource = false
            )
        )

        assertEquals(
            ScreenState.Error("ERR_TIMEOUT_12S"),
            mapHomeAndBusesState(
                dataState = DriverUiDataState(failure = failure(LinkErrorCode.TIMEOUT)),
                hasActiveOrgMembership = true,
                pendingOrgName = null,
                isNetworkOnline = true,
                isDemoSource = false
            )
        )

        assertEquals(
            ScreenState.Error(null),
            mapHomeAndBusesState(
                dataState = DriverUiDataState(
                    failure = failure(LinkErrorCode.UNKNOWN, diagnosticCode = "Raw multi word stack message")
                ),
                hasActiveOrgMembership = true,
                pendingOrgName = null,
                isNetworkOnline = true,
                isDemoSource = false
            )
        )

        assertEquals(
            ScreenState.WaitingApproval(orgName = "Demo School", isBusUnassigned = false),
            mapHomeAndBusesState(
                dataState = DriverUiDataState(),
                hasActiveOrgMembership = false,
                pendingOrgName = " Demo School ",
                isNetworkOnline = true,
                isDemoSource = false
            )
        )

        assertEquals(
            ScreenState.Empty(EmptyReason.NO_SCHOOL_JOINED),
            mapHomeAndBusesState(
                dataState = DriverUiDataState(),
                hasActiveOrgMembership = false,
                pendingOrgName = null,
                isNetworkOnline = true,
                isDemoSource = false
            )
        )

        assertEquals(
            ScreenState.Empty(EmptyReason.NO_BUS_LINKED),
            mapHomeAndBusesState(
                dataState = DriverUiDataState(),
                hasActiveOrgMembership = true,
                pendingOrgName = null,
                isNetworkOnline = true,
                isDemoSource = false
            )
        )

        assertEquals(
            ScreenState.Offline(cached = true),
            mapHomeAndBusesState(
                dataState = DriverUiDataState(buses = listOf(bus), isFromCache = true),
                hasActiveOrgMembership = true,
                pendingOrgName = null,
                isNetworkOnline = true,
                isDemoSource = false
            )
        )

        assertEquals(
            ScreenState.Content,
            mapHomeAndBusesState(
                dataState = DriverUiDataState(buses = listOf(bus)),
                hasActiveOrgMembership = true,
                pendingOrgName = null,
                isNetworkOnline = false,
                isDemoSource = true
            )
        )
    }

    @Test
    fun `mapAllStudentsState covers loading permission error empty offline and content`() {
        val bus = sampleBus()

        assertEquals(
            ScreenState.Loading,
            mapAllStudentsState(
                selectedBus = null,
                totalStudentCount = 0,
                filteredStudentCount = 0,
                query = "",
                isLoading = true,
                hasActiveOrgMembership = true
            )
        )

        assertEquals(
            ScreenState.PermissionDenied("PERMISSION_DENIED"),
            mapAllStudentsState(
                selectedBus = bus,
                totalStudentCount = 1,
                filteredStudentCount = 1,
                query = "",
                isLoading = false,
                hasActiveOrgMembership = true,
                errorCode = "PERMISSION_DENIED"
            )
        )

        assertEquals(
            ScreenState.Offline(cached = false),
            mapAllStudentsState(
                selectedBus = null,
                totalStudentCount = 0,
                filteredStudentCount = 0,
                query = "",
                isLoading = false,
                hasActiveOrgMembership = true,
                isNetworkOnline = false,
                isDemoSource = false,
                errorCode = "ERR_OFFLINE",
                failureCode = LinkErrorCode.OFFLINE
            )
        )

        assertEquals(
            ScreenState.Error("ERR_SYNC_500"),
            mapAllStudentsState(
                selectedBus = null,
                totalStudentCount = 0,
                filteredStudentCount = 0,
                query = "",
                isLoading = false,
                hasActiveOrgMembership = true,
                errorCode = "ERR_SYNC_500"
            )
        )

        assertEquals(
            ScreenState.WaitingApproval(orgName = "North Academy"),
            mapAllStudentsState(
                selectedBus = null,
                totalStudentCount = 0,
                filteredStudentCount = 0,
                query = "",
                isLoading = false,
                hasActiveOrgMembership = false,
                pendingOrgName = "North Academy"
            )
        )

        assertEquals(
            ScreenState.Empty(EmptyReason.NO_SCHOOL_JOINED),
            mapAllStudentsState(
                selectedBus = null,
                totalStudentCount = 0,
                filteredStudentCount = 0,
                query = "",
                isLoading = false,
                hasActiveOrgMembership = false
            )
        )

        assertEquals(
            ScreenState.Empty(EmptyReason.NO_BUS_LINKED),
            mapAllStudentsState(
                selectedBus = null,
                totalStudentCount = 0,
                filteredStudentCount = 0,
                query = "",
                isLoading = false,
                hasActiveOrgMembership = true
            )
        )

        assertEquals(
            ScreenState.Empty(EmptyReason.NO_STUDENTS_ON_BUS),
            mapAllStudentsState(
                selectedBus = bus,
                totalStudentCount = 0,
                filteredStudentCount = 0,
                query = "",
                isLoading = false,
                hasActiveOrgMembership = true
            )
        )

        assertEquals(
            ScreenState.Empty(EmptyReason.NO_SEARCH_MATCH),
            mapAllStudentsState(
                selectedBus = bus,
                totalStudentCount = 3,
                filteredStudentCount = 0,
                query = "zzz",
                isLoading = false,
                hasActiveOrgMembership = true
            )
        )

        assertEquals(
            ScreenState.Offline(cached = true),
            mapAllStudentsState(
                selectedBus = bus,
                totalStudentCount = 2,
                filteredStudentCount = 2,
                query = "",
                isLoading = false,
                hasActiveOrgMembership = true,
                isNetworkOnline = false,
                isDemoSource = false
            )
        )

        assertEquals(
            ScreenState.Content,
            mapAllStudentsState(
                selectedBus = bus,
                totalStudentCount = 2,
                filteredStudentCount = 2,
                query = "",
                isLoading = false,
                hasActiveOrgMembership = true
            )
        )
    }

    @Test
    fun `mapTripHistoryState covers loading permission error offline cached empty and content`() {
        val trip = sampleTrip()

        assertEquals(
            ScreenState.Loading,
            mapTripHistoryState(TripHistoryUiState(isRefreshing = true))
        )

        assertEquals(
            ScreenState.PermissionDenied(LinkErrorCode.PERMISSION_DENIED.diagnosticCode),
            mapTripHistoryState(
                historyState = TripHistoryUiState(trips = listOf(trip)),
                diagnostics = TripHistoryDiagnostics(lastErrorCode = LinkErrorCode.PERMISSION_DENIED.diagnosticCode)
            )
        )

        assertEquals(
            ScreenState.PermissionDenied("E-ACCESS-01"),
            mapTripHistoryState(
                historyState = TripHistoryUiState(),
                accessState = DriverAccessState(isPausedForAccess = true)
            )
        )

        assertEquals(
            ScreenState.Error(null),
            mapTripHistoryState(
                historyState = TripHistoryUiState(errorMessage = "Something went wrong on server")
            )
        )

        assertEquals(
            ScreenState.Error("ERR_HISTORY_01"),
            mapTripHistoryState(
                historyState = TripHistoryUiState(),
                diagnostics = TripHistoryDiagnostics(lastErrorCode = "ERR_HISTORY_01")
            )
        )

        assertEquals(
            ScreenState.Offline(cached = true),
            mapTripHistoryState(
                historyState = TripHistoryUiState(trips = listOf(trip), isOfflineCachedFallback = true)
            )
        )

        assertEquals(
            ScreenState.Offline(cached = false),
            mapTripHistoryState(
                historyState = TripHistoryUiState(trips = emptyList(), isOfflineCachedFallback = true)
            )
        )

        assertEquals(
            ScreenState.Empty(EmptyReason.NO_TRIPS),
            mapTripHistoryState(TripHistoryUiState())
        )

        assertEquals(
            ScreenState.Content,
            mapTripHistoryState(TripHistoryUiState(trips = listOf(trip)))
        )
    }

    @Test
    fun `mapBoardingState covers permission waiting approval unassigned loading empty offline content`() {
        assertEquals(
            ScreenState.PermissionDenied("E-ACCESS-01"),
            mapBoardingState(
                state = BoardingScreenState(
                    syncDiagnostics = BoardingSyncDiagnostics(
                        lastErrorCode = LinkErrorCode.NO_ACTIVE_DRIVER_MEMBERSHIP.diagnosticCode
                    )
                ),
                hasFilteredStudents = false,
                query = ""
            )
        )

        assertEquals(
            ScreenState.WaitingApproval(orgName = "Demo School", isBusUnassigned = false),
            mapBoardingState(
                state = BoardingScreenState(),
                hasFilteredStudents = false,
                query = "",
                hasActiveOrgMembership = false,
                approvalState = JoinApprovalState.PENDING,
                pendingOrgName = "Demo School"
            )
        )

        assertEquals(
            ScreenState.WaitingApproval(orgName = null, isBusUnassigned = true),
            mapBoardingState(
                state = BoardingScreenState(),
                hasFilteredStudents = false,
                query = "",
                hasActiveOrgMembership = true,
                approvalState = JoinApprovalState.ACTIVE,
                isAssignedToBus = false
            )
        )

        assertEquals(
            ScreenState.Loading,
            mapBoardingState(
                state = BoardingScreenState(isLoading = true),
                hasFilteredStudents = false,
                query = ""
            )
        )

        assertEquals(
            ScreenState.Empty(EmptyReason.NO_STUDENTS_ON_BUS),
            mapBoardingState(
                state = BoardingScreenState(),
                hasFilteredStudents = false,
                query = ""
            )
        )

        assertEquals(
            ScreenState.Offline(cached = true),
            mapBoardingState(
                state = BoardingScreenState(isNetworkOnline = false, isDemoMode = false),
                hasFilteredStudents = true,
                query = ""
            )
        )

        assertEquals(
            ScreenState.Content,
            mapBoardingState(
                state = BoardingScreenState(isNetworkOnline = true, isDemoMode = false),
                hasFilteredStudents = true,
                query = ""
            )
        )
    }

    @Test
    fun `mapLinkCheckState covers loading error permission empty offline and content`() {
        assertEquals(
            ScreenState.Loading,
            mapLinkCheckState(dataState = DriverUiDataState(isLoading = true))
        )

        assertEquals(
            ScreenState.PermissionDenied(OrgJoinErrorCode.PERMISSION_DENIED.diagnosticCode),
            mapLinkCheckState(
                dataState = DriverUiDataState(
                    diagnostics = ListenerDiagnostics(errorCode = OrgJoinErrorCode.PERMISSION_DENIED.diagnosticCode)
                )
            )
        )

        assertEquals(
            ScreenState.Error("ERR_NET_42"),
            mapLinkCheckState(
                dataState = DriverUiDataState(
                    diagnostics = ListenerDiagnostics(errorCode = "ERR_NET_42", errorMessage = "raw details")
                )
            )
        )

        assertEquals(
            ScreenState.PermissionDenied("E-ACCESS-01"),
            mapLinkCheckState(
                dataState = DriverUiDataState(),
                accessState = DriverAccessState(isPausedForAccess = true)
            )
        )

        assertEquals(
            ScreenState.Empty(EmptyReason.NO_DIAGNOSTICS),
            mapLinkCheckState(dataState = DriverUiDataState())
        )

        assertEquals(
            ScreenState.Offline(cached = true),
            mapLinkCheckState(
                dataState = DriverUiDataState(
                    diagnostics = ListenerDiagnostics(lastUpdatedMs = 1_700_000_000_000L, isFromCache = true)
                )
            )
        )

        assertEquals(
            ScreenState.Content,
            mapLinkCheckState(
                dataState = DriverUiDataState(),
                tripState = TripSessionState(tripId = "T1"),
                orgJoinState = OrgJoinUiState(approvalState = JoinApprovalState.NONE)
            )
        )
    }

    @Test
    fun `calculateInSampleSize chooses largest power of two covering requested bounds`() {
        assertEquals(8, calculateInSampleSize(942, 942, 64, 64))
        assertEquals(4, calculateInSampleSize(942, 942, 128, 128))
        assertEquals(4, calculateInSampleSize(942, 942, 192, 192))
        assertEquals(2, calculateInSampleSize(942, 942, 256, 256))
        assertEquals(2, calculateInSampleSize(1376, 768, 640, 344))
        assertEquals(1, calculateInSampleSize(1376, 768, 1560, 516))
        assertEquals(1, calculateInSampleSize(0, 0, 100, 100))
        assertEquals(1, calculateInSampleSize(100, 100, 0, 50))
    }

    @Test
    fun `new T10 source files contain no forbidden references or raw styling`() {
        val appDir = listOf(File(".").canonicalFile, File("app").canonicalFile)
            .first { File(it, "src/main").isDirectory }
        val files = listOf(
            File(appDir, "src/main/java/com/example/ui/design/ScreenStateModel.kt"),
            File(appDir, "src/main/java/com/example/ui/ScreenStateMappers.kt"),
            File(appDir, "src/main/java/com/example/ui/design/SampledDrawableImage.kt")
        )
        for (file in files) {
            assertTrue("Expected file to exist: ${file.path}", file.isFile)
            val content = file.readText()
            assertFalse("${file.name} must not reference firestore", content.contains("firestore", ignoreCase = true))
            assertFalse("${file.name} must not use Brush.", content.contains("Brush."))
            assertFalse("${file.name} must not use AlertDialog(", content.contains("AlertDialog("))
            assertFalse("${file.name} must not use !!", content.contains("!!"))
            assertFalse("${file.name} must not use raw Color(0x", content.contains("Color(0x"))
        }
    }
}
