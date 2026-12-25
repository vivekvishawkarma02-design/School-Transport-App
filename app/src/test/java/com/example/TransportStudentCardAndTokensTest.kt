package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.data.AppLanguage
import com.example.data.BoardingSyncDiagnostics
import com.example.model.BusStudent
import com.example.ui.ProvideAppLanguage
import com.example.ui.components.HomeBoardingAndHistoryCard
import com.example.ui.screens.BoardingScreen
import com.example.ui.screens.BoardingScreenState
import com.example.ui.screens.StudentReadOnlyCard
import com.example.ui.theme.SchoolTransportTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Verifies [StudentReadOnlyCard] displays student details + linked guardian badge cleanly
 * on AllStudentsScreen & StopDetailScreen while keeping shape tokens & a11y comments clean.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TransportStudentCardAndTokensTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `StudentReadOnlyCard shows child details stop and guardian count cleanly`() {
        val student = BusStudent(
            childKey = "c1",
            childName = "Rohan VERMA",
            className = "6th",
            section = "A",
            rollNo = "12",
            guardianCount = 2
        )
        composeRule.setContent {
            ProvideAppLanguage(language = AppLanguage.ENGLISH) {
                SchoolTransportTheme {
                    StudentReadOnlyCard(
                        student = student,
                        subtitleExtra = "Morning · Gate 1"
                    )
                }
            }
        }
        composeRule.onNodeWithText("Rohan VERMA").assertIsDisplayed()
        composeRule.onNodeWithText("Morning · Gate 1").assertIsDisplayed()
        composeRule.onNodeWithText("2 parent linked").assertIsDisplayed()
    }

    @Test
    fun `BoardingScreen exposes retry sync action when queued marks await online flush`() {
        var retryClicks = 0
        composeRule.setContent {
            ProvideAppLanguage(language = AppLanguage.ENGLISH) {
                SchoolTransportTheme {
                    BoardingScreen(
                        state = BoardingScreenState(
                            busName = "Bus 04",
                            isNetworkOnline = true,
                            isDemoMode = false,
                            syncDiagnostics = BoardingSyncDiagnostics(
                                pendingCount = 3,
                                failedCount = 0,
                                isSyncing = false
                            )
                        ),
                        onSelectShift = {},
                        onRefresh = {},
                        onRetrySync = { retryClicks++ },
                        onMarkStudent = { _, _, _ -> },
                        onMarkStopAllBoarded = {},
                        onMarkSchoolDropAll = {},
                        onUndoLast = {},
                        onDismissConflict = {},
                        onBack = {},
                        hasActiveOrgMembership = true,
                        isAssignedToBus = true
                    )
                }
            }
        }
        composeRule.onNodeWithTag("boarding_retry_sync_button").assertIsDisplayed().performClick()
        assertEquals(1, retryClicks)
    }

    @Test
    fun `HomeBoardingAndHistoryCard surfaces retry button when failed marks exist online`() {
        var retryClicks = 0
        composeRule.setContent {
            ProvideAppLanguage(language = AppLanguage.ENGLISH) {
                SchoolTransportTheme {
                    HomeBoardingAndHistoryCard(
                        diagnostics = BoardingSyncDiagnostics(
                            pendingCount = 1,
                            failedCount = 1,
                            isSyncing = false
                        ),
                        pendingTripsCount = 0,
                        isNetworkOnline = true,
                        isLinkedDriver = true,
                        onOpenBoarding = {},
                        onOpenHistory = {},
                        onRetrySync = { retryClicks++ }
                    )
                }
            }
        }
        composeRule.onNodeWithTag("home_boarding_retry_sync_button").assertIsDisplayed().performClick()
        assertEquals(1, retryClicks)
    }
}
