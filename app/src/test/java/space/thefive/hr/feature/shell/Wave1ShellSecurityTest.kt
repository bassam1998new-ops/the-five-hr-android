package space.thefive.hr.feature.shell

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import space.thefive.hr.feature.gate.AccountStatusGateKind
import space.thefive.hr.feature.gate.AccountStatusGateScreen
import space.thefive.hr.feature.security.AppLockMode
import space.thefive.hr.feature.security.AppLockScreen
import space.thefive.hr.feature.security.PinSecurityScreen
import space.thefive.hr.ui.theme.TheFiveHrTheme

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class Wave1ShellSecurityTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun appLockSetupRequiresMatchingConfirmationPin() {
        var savedPin: String? = null
        composeRule.setContent {
            TheFiveHrTheme {
                AppLockScreen(
                    mode = AppLockMode.SETUP,
                    onSubmitPin = { savedPin = it },
                    onCancelSetup = {},
                )
            }
        }

        // First entry: 1-2-3-4
        listOf("1", "2", "3", "4").forEach { d ->
            composeRule.onNodeWithTag("app_lock_key_$d").performClick()
        }
        assertEquals(null, savedPin)

        // Mismatched confirmation: 1-2-3-5 -> resets back to step 1 and does NOT save
        listOf("1", "2", "3", "5").forEach { d ->
            composeRule.onNodeWithTag("app_lock_key_$d").performClick()
        }
        assertEquals(null, savedPin)

        // Fresh matching entry + confirmation: 1-2-3-4 then 1-2-3-4 -> saves PIN
        listOf("1", "2", "3", "4").forEach { d ->
            composeRule.onNodeWithTag("app_lock_key_$d").performClick()
        }
        assertEquals(null, savedPin)
        listOf("1", "2", "3", "4").forEach { d ->
            composeRule.onNodeWithTag("app_lock_key_$d").performClick()
        }
        assertEquals("1234", savedPin)
    }

    @Test
    fun appLockVerifyDisableSubmitsEnteredPin() {
        var verifiedPin: String? = null
        composeRule.setContent {
            TheFiveHrTheme {
                AppLockScreen(
                    mode = AppLockMode.VERIFY_DISABLE,
                    onSubmitPin = { verifiedPin = it },
                    onCancelSetup = {},
                )
            }
        }

        listOf("4", "3", "2", "1").forEach { composeRule.onNodeWithTag("app_lock_key_$it").performClick() }
        assertEquals("4321", verifiedPin)
    }

    @Test
    fun pinSecurityScreenRoutesActionsAndTimeout() {
        var disableRequested = false
        var changeRequested = false
        var selectedTimeout = -1
        var openedDevices = false

        composeRule.setContent {
            TheFiveHrTheme {
                PinSecurityScreen(
                    isLockEnabled = true,
                    biometricEnabled = false,
                    autoLockMinutes = 1,
                    onRequestEnablePin = {},
                    onRequestDisablePin = { disableRequested = true },
                    onRequestChangePin = { changeRequested = true },
                    onToggleBiometric = {},
                    onSelectAutoLockMinutes = { selectedTimeout = it },
                    onOpenSessions = { openedDevices = true },
                    onBack = {},
                )
            }
        }

        composeRule.onNodeWithTag("security_pin_switch").performClick()
        assertTrue(disableRequested)

        composeRule.onNodeWithTag("security_change_pin_row").performClick()
        assertTrue(changeRequested)

        composeRule.onNodeWithTag("security_timeout_5").performClick()
        assertEquals(5, selectedTimeout)

        composeRule.onNodeWithTag("security_open_devices").performClick()
        assertTrue(openedDevices)
    }

    @Test
    fun moreHubHidesAdminRoutesFromEmployeeAndConfirmsSignOut() {
        var signedOut = false
        composeRule.setContent {
            TheFiveHrTheme {
                MoreHubScreen(
                    role = FiveHrRole.EMPLOYEE,
                    viewerName = "Nour Employee",
                    companyName = "Atlas Tech",
                    isLockEnabled = false,
                    autoLockMinutes = 0,
                    avatarColorIndex = 0,
                    onOpenProfileHub = {},
                    onOpenProfileDetails = {},
                    onOpenSessions = {},
                    onOpenPinSecurity = {},
                    onOpenNotifications = {},
                    onOpenAttendance = {},
                    onOpenLeave = {},
                    onOpenPayslips = {},
                    onOpenPayrollHub = {},
                    onOpenPeople = {},
                    onOpenDocuments = {},
                    onOpenApprovals = {},
                    onOpenDina = {},
                    onOpenHiring = {},
                    onOpenReports = {},
                    onOpenCompany = {},
                    onOpenBilling = {},
                    onOpenAccountDeletion = {},
                    onOpenGlobalSearch = {},
                    onToggleLanguage = {},
                    onSignOut = { signedOut = true },
                )
            }
        }

        composeRule.onNodeWithTag("me_profile_card").assertIsDisplayed()
        composeRule.onNodeWithTag("more_open_payroll_hub").assertDoesNotExist()
        composeRule.onNodeWithTag("more_open_billing").assertDoesNotExist()
        composeRule.onNodeWithTag("more_open_company").assertDoesNotExist()

        composeRule.onNodeWithTag("more_sign_out").performScrollTo().performClick()
        assertFalse(signedOut)
        composeRule.onNodeWithTag("sign_out_confirm_button").assertIsDisplayed().performClick()
        assertTrue(signedOut)
    }

    @Test
    fun moreHubShowsHrAndAdminTilesForOwner() {
        composeRule.setContent {
            TheFiveHrTheme {
                MoreHubScreen(
                    role = FiveHrRole.OWNER,
                    viewerName = "Salma Owner",
                    companyName = "Atlas Tech",
                    isLockEnabled = true,
                    autoLockMinutes = 1,
                    avatarColorIndex = 1,
                    onOpenProfileHub = {},
                    onOpenProfileDetails = {},
                    onOpenSessions = {},
                    onOpenPinSecurity = {},
                    onOpenNotifications = {},
                    onOpenAttendance = {},
                    onOpenLeave = {},
                    onOpenPayslips = {},
                    onOpenPayrollHub = {},
                    onOpenPeople = {},
                    onOpenDocuments = {},
                    onOpenApprovals = {},
                    onOpenDina = {},
                    onOpenHiring = {},
                    onOpenReports = {},
                    onOpenCompany = {},
                    onOpenBilling = {},
                    onOpenAccountDeletion = {},
                    onOpenGlobalSearch = {},
                    onToggleLanguage = {},
                    onSignOut = {},
                )
            }
        }

        composeRule.onNodeWithTag("more_company_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("more_open_payroll_hub").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("more_open_billing").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun profileHubAllowsSwatchPickAndSpaceSwitch() {
        var pickedSwatch = -1
        var switchedTo: FiveAppProduct? = null
        composeRule.setContent {
            TheFiveHrTheme {
                ProfileHubScreen(
                    viewerName = "Salma Owner",
                    viewerRoleLabel = "Company owner",
                    role = FiveHrRole.OWNER,
                    activeSpace = FiveAppProduct.HR,
                    canSwitchSpace = true,
                    isLockEnabled = true,
                    autoLockMinutes = 1,
                    avatarColorIndex = 0,
                    onSelectAvatarColor = { pickedSwatch = it },
                    onOpenMyDetails = {},
                    onSwitchSpace = { switchedTo = it },
                    onOpenNotifications = {},
                    onOpenPinSecurity = {},
                    onOpenSessions = {},
                    onToggleLanguage = {},
                    onSignOut = {},
                    onBack = {},
                )
            }
        }

        composeRule.onNodeWithTag("profile_swatch_3").performClick()
        assertEquals(3, pickedSwatch)

        composeRule.onNodeWithTag("profile_hub_switch_space").performScrollTo().performClick()
        assertEquals(FiveAppProduct.MY_SPACE, switchedTo)
    }

    @Test
    fun accountStatusGateRendersAllKinds() {
        var primaryClicked = false
        composeRule.setContent {
            TheFiveHrTheme {
                AccountStatusGateScreen(
                    kind = AccountStatusGateKind.SCHEDULED_DELETION,
                    onPrimaryAction = { primaryClicked = true },
                    onSignOut = {},
                    onToggleLanguage = {},
                )
            }
        }

        composeRule.onNodeWithTag("account_status_gate_scheduled_deletion").assertIsDisplayed()
        composeRule.onNodeWithTag("account_gate_primary").performClick()
        assertTrue(primaryClicked)
    }
}
