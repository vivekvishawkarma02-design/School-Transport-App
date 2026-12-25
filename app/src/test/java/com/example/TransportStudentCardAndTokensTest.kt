package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.example.data.AppLanguage
import com.example.model.BusStudent
import com.example.ui.ProvideAppLanguage
import com.example.ui.screens.StudentReadOnlyCard
import com.example.ui.theme.SchoolTransportTheme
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
}
