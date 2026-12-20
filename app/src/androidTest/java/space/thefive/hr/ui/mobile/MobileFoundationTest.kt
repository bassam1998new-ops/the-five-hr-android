package space.thefive.hr.mobile

import androidx.compose.runtime.mutableStateOf
import space.thefive.hr.ui.mobile.fixtureSession
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import space.thefive.hr.ui.setReadyContent
import org.junit.Rule
import org.junit.Test
import org.junit.Assert.assertEquals
import space.thefive.hr.R
import space.thefive.hr.ui.TestLocaleTheme
import space.thefive.hr.ui.testText

class MobileFoundationTest {
    @get:Rule val compose = createComposeRule()

    @Test fun homeUsesVerifiedSectionsAndAccountSignOut() {
        val account = mutableStateOf(false)
        val signOut = mutableStateOf(0)
        val session = fixtureSession()
        val fixture = VerifiedHome("fixture", "fixture@example.invalid", "org", "Fixture",
            "employee", "aal1", mapOf("home" to true, "leave-mine" to true))
        compose.setReadyContent {
            TestLocaleTheme {
                if (account.value) MobileAccountSettings(fixture, { account.value = false }, { signOut.value++ })
                else MobileHome(fixture, session, arabic = false, onLanguage = {}, onRefresh = {}, onAccountSettings = { account.value = true }, onLeave = {}, onApprovals = {}, onPeople = {}, onDocuments = {}, onProfile = {}, onAttendance = {}, onPayroll = {}, onNotifications = {}, unread = 0, onDina = {}, onSessionRejected = {}, onCheckin = {}, onTeams = {})
            }
        }
        compose.onNodeWithText(testText(R.string.settings_signout)).assertDoesNotExist()
        compose.onNodeWithText(testText(R.string.approval_title)).assertDoesNotExist()
        compose.onNodeWithText(testText(R.string.people_title)).assertDoesNotExist()
        compose.onNode(hasText(testText(R.string.foundation_account_settings)) and hasClickAction()).performClick()
        compose.onNode(hasText(testText(R.string.settings_signout)) and hasClickAction()).performScrollTo().performClick()
        compose.runOnIdle { assertEquals(1, signOut.value) }
    }
}
