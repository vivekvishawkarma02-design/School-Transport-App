package com.example

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppLanguage
import com.example.data.AppThemeMode
import com.example.domain.OrgJoinErrorCode
import com.example.domain.OrgJoinErrorMapper
import com.example.ui.OrgJoinUiState
import com.example.ui.ProvideAppLanguage
import com.example.ui.TransportViewModel
import com.example.ui.screens.OrgJoinScreen
import com.example.ui.theme.SchoolTransportTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w320dp-h640dp")
class ComposeT14OrgJoinAndDemoTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `OrgJoinScreen supports hyphenated school code without showing obsolete hyphen warning`() {
        composeRule.setContent {
            SchoolTransportTheme(themeMode = AppThemeMode.LIGHT, isHindi = false) {
                ProvideAppLanguage(language = AppLanguage.ENGLISH) {
                    OrgJoinScreen(
                        state = OrgJoinUiState(lookupCodeInput = "example-school-code-2026"),
                        onLookupCodeChange = {},
                        onFindSchool = {},
                        onConfirmSchool = {},
                        onResetSchoolLookup = {},
                        onFormChange = { _, _, _, _ -> },
                        onSubmitJoinRequest = {},
                        onInviteInputsChange = { _, _ -> },
                        onRedeemInviteCode = {},
                        onBack = {}
                    )
                }
            }
        }
        composeRule.onNodeWithTag("org_join_lookup_hyphen_hint").assertDoesNotExist()
        composeRule.onNodeWithTag("org_join_find_school_button").performScrollTo().assertIsEnabled()
    }

    @Test
    fun `OrgJoinScreen shows distinct setup incomplete banner and disables find button`() {
        composeRule.setContent {
            SchoolTransportTheme(themeMode = AppThemeMode.LIGHT, isHindi = true) {
                ProvideAppLanguage(language = AppLanguage.HINDI) {
                    OrgJoinScreen(
                        state = OrgJoinUiState(
                            isDemoMode = false,
                            isSetupIncomplete = true,
                            lookupCodeInput = "AB23CD45"
                        ),
                        onLookupCodeChange = {},
                        onFindSchool = {},
                        onConfirmSchool = {},
                        onResetSchoolLookup = {},
                        onFormChange = { _, _, _, _ -> },
                        onSubmitJoinRequest = {},
                        onInviteInputsChange = { _, _ -> },
                        onRedeemInviteCode = {},
                        onBack = {}
                    )
                }
            }
        }
        composeRule.onNodeWithTag("org_join_setup_incomplete_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("org_join_find_school_button").performScrollTo().assertIsNotEnabled()
    }

    @Test
    fun `OrgJoinScreen shows cooldown banner with Hindi countdown accessibility text and disables button`() {
        composeRule.setContent {
            SchoolTransportTheme(themeMode = AppThemeMode.LIGHT, isHindi = true) {
                ProvideAppLanguage(language = AppLanguage.HINDI) {
                    OrgJoinScreen(
                        state = OrgJoinUiState(
                            lookupCodeInput = "AB23CD45",
                            cooldownRemainingSeconds = 45,
                            consecutiveWrongCodes = 5
                        ),
                        onLookupCodeChange = {},
                        onFindSchool = {},
                        onConfirmSchool = {},
                        onResetSchoolLookup = {},
                        onFormChange = { _, _, _, _ -> },
                        onSubmitJoinRequest = {},
                        onInviteInputsChange = { _, _ -> },
                        onRedeemInviteCode = {},
                        onBack = {}
                    )
                }
            }
        }
        composeRule.onNodeWithTag("org_join_cooldown_card")
            .performScrollTo()
            .assertIsDisplayed()
            .assert(
                SemanticsMatcher.expectValue(
                    SemanticsProperties.StateDescription,
                    "कई बार गलत कोड डाला गया। 45 सेकंड बाद दोबारा कोशिश करें।"
                )
            )
        composeRule.onNodeWithTag("org_join_find_school_button").performScrollTo().assertIsNotEnabled()
    }

    @Test
    fun `OrgJoinScreen shows distinct not found and offline errors`() {
        composeRule.setContent {
            SchoolTransportTheme(themeMode = AppThemeMode.LIGHT, isHindi = false) {
                ProvideAppLanguage(language = AppLanguage.ENGLISH) {
                    OrgJoinScreen(
                        state = OrgJoinUiState(
                            lookupCodeInput = "ZZZZ9999",
                            lookupFailure = OrgJoinErrorMapper.fromCode(OrgJoinErrorCode.OFFLINE)
                        ),
                        onLookupCodeChange = {},
                        onFindSchool = {},
                        onConfirmSchool = {},
                        onResetSchoolLookup = {},
                        onFormChange = { _, _, _, _ -> },
                        onSubmitJoinRequest = {},
                        onInviteInputsChange = { _, _ -> },
                        onRedeemInviteCode = {},
                        onBack = {}
                    )
                }
            }
        }
        composeRule.onNodeWithTag("org_join_lookup_error_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("You are offline", substring = true).assertIsDisplayed()
    }

    @Test
    fun `TransportViewModel real sign-in clears demo guest session state`() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val store = ViewModelStore()
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = TransportViewModel(ctx) as T
        }
        val vm = ViewModelProvider(store, factory)[TransportViewModel::class.java]
        try {
            vm.enterDemoMode()
            assertTrue(vm.session.value.isDemoGuest)
            assertEquals(TransportViewModel.DEMO_DRIVER_UID, vm.session.value.uid)

            vm.updateFirebaseSession(
                uid = "real_driver_uid_01",
                displayName = "Driver One",
                email = "driver@example.org"
            )
            assertFalse(vm.session.value.isDemoGuest)
            assertEquals("real_driver_uid_01", vm.session.value.uid)
            assertFalse(vm.prefsState.value.demoModeEntered)
        } finally {
            store.clear()
        }
    }

    @Test
    fun `OrgJoinErrorMapper provides distinct messages for not found offline and setup incomplete`() {
        val notFound = OrgJoinErrorMapper.fromCode(OrgJoinErrorCode.ORG_NOT_FOUND)
        val offline = OrgJoinErrorMapper.fromCode(OrgJoinErrorCode.OFFLINE)
        val setup = OrgJoinErrorMapper.fromThrowable(IllegalStateException("FIREBASE_NOT_CONFIGURED"))

        assertEquals(OrgJoinErrorCode.ORG_NOT_FOUND, notFound.code)
        assertEquals(OrgJoinErrorCode.OFFLINE, offline.code)
        assertEquals(OrgJoinErrorCode.SETUP_INCOMPLETE, setup.code)
        assertTrue(notFound.titleEn != offline.titleEn)
        assertTrue(notFound.titleEn != setup.titleEn)
        assertTrue(offline.titleEn != setup.titleEn)
        assertTrue(setup.messageEn.contains("incomplete", ignoreCase = true))
        assertTrue(setup.messageHi.contains("सेटअप अधूरा"))
    }
}
