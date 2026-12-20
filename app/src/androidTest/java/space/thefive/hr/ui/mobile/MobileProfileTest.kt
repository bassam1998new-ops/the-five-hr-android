package space.thefive.hr.mobile

import androidx.compose.runtime.mutableStateOf
import space.thefive.hr.ui.mobile.fixtureSession
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import space.thefive.hr.R
import space.thefive.hr.ui.TestLocaleTheme
import space.thefive.hr.ui.setReadyContent
import space.thefive.hr.ui.testLocale
import space.thefive.hr.ui.testText
import space.thefive.hr.ui.components.formatPickerDate
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.concurrent.atomic.AtomicBoolean

class MobileProfileTest {
    @get:Rule val compose = createComposeRule()
    private val org = "verified-workplace"

    private fun body(workplace: String = org, email: Any = "fixture@example.invalid") = JSONObject()
        .put("orgId", workplace)
        .put("item", JSONObject().put("name", "Fixture person").put("position", "Fixture position")
            .put("department", "Fixture department").put("branch", "Fixture branch")
            .put("startDate", "2026-01-02").put("workEmail", email)).toString()

    private fun session(status: Int = 200, payload: String = body()): MobileSession {
        val auth = object : NativeAuth {
            override suspend fun signIn(email: String, password: String) = SessionTokens("fixture-access", "fixture-refresh")
            override suspend fun refresh(refresh: String) = SessionTokens("fixture-access", "fixture-refresh")
            override suspend fun revoke(tokens: SessionTokens) {}
            override suspend fun clearLocal() {}
        }
        val store = object : TokenStore {
            override fun read(): String? = null
            override fun save(refresh: String) {}
            override fun clear() {}
        }
        val transport = object : MeTransport {
            override suspend fun get(access: String, workplace: String?) = error("unexpected bootstrap")
            override suspend fun profile(access: String, workplace: String): MobileHttpResult {
                assertEquals(org, workplace)
                return MobileHttpResult(status, payload)
            }
        }
        return MobileSession(auth, store, transport).also {
            runBlocking { it.signIn("fixture@example.invalid", "fixture", false); it.selectWorkspace(org) }
        }
    }

    @Test fun profileShowsOnlyReadOnlyFields() {
        val session = session()
        compose.setReadyContent { TestLocaleTheme { MobileProfile(session, org, "user", {}, {}) } }
        val card = compose.onNodeWithTag("mobile-profile-card")
        compose.waitUntil(20000) { runCatching { card.isDisplayed() }.getOrDefault(false) }
        card.assertHasNoClickAction()
        val date = formatPickerDate(LocalDate.parse("2026-01-02").atStartOfDay(ZoneOffset.UTC)
            .toInstant().toEpochMilli(), testLocale(), true)
        val fields = listOf(
            R.string.mobile_profile_name to "Fixture person",
            R.string.mobile_profile_position to "Fixture position",
            R.string.mobile_profile_department to "Fixture department",
            R.string.mobile_profile_branch to "Fixture branch",
            R.string.mobile_profile_start_date to date,
            R.string.mobile_profile_work_email to "fixture@example.invalid",
        )
        fields.forEach { (label, value) ->
            compose.onNodeWithText(testText(label)).assertExists()
            compose.onNodeWithText(value).performScrollTo().assertIsDisplayed().assertHasNoClickAction()
        }
    }

    @Test fun nullFieldShowsLocalizedPlaceholder() {
        val session = session(payload = body(email = JSONObject.NULL))
        compose.setReadyContent { TestLocaleTheme { MobileProfile(session, org, "user", {}, {}) } }
        val card = compose.onNodeWithTag("mobile-profile-card")
        compose.waitUntil(20000) { runCatching { card.isDisplayed() }.getOrDefault(false) }
        compose.onNodeWithText(testText(R.string.mobile_profile_not_provided)).performScrollTo().assertIsDisplayed()
    }

    @Test fun foreignWorkplaceIsHidden() {
        val session = session(payload = body("foreign"))
        compose.setReadyContent { TestLocaleTheme { MobileProfile(session, org, "user", {}, {}) } }
        val error = compose.onNodeWithText(testText(R.string.mobile_unavailable), substring = true)
        compose.waitUntil(20000) { runCatching { error.isDisplayed() }.getOrDefault(false) }
        compose.onNodeWithTag("mobile-profile-card").assertDoesNotExist()
        compose.onNodeWithText("Fixture person").assertDoesNotExist()
    }

    @Test fun unexpectedSensitiveFieldIsRejected() {
        val json = JSONObject(body())
        json.getJSONObject("item").put("salary", 1)
        val session = session(payload = json.toString())
        compose.setReadyContent { TestLocaleTheme { MobileProfile(session, org, "user", {}, {}) } }
        val error = compose.onNodeWithText(testText(R.string.mobile_unavailable), substring = true)
        compose.waitUntil(20000) { runCatching { error.isDisplayed() }.getOrDefault(false) }
        compose.onNodeWithTag("mobile-profile-card").assertDoesNotExist()
    }

    @Test fun unauthorizedReturnsToSignIn() {
        val session = session(status = 401)
        val rejected = AtomicBoolean(false)
        compose.setReadyContent { TestLocaleTheme { MobileProfile(session, org, "user", {}, { rejected.set(true) }) } }
        compose.waitUntil(20000) { rejected.get() }
        compose.onNodeWithTag("mobile-profile-card").assertDoesNotExist()
    }

    @Test fun homeOpensProfileOnlyWithVerifiedCapability() {
        val allowed = mutableStateOf(false)
        val opened = AtomicBoolean(false)
        val session = fixtureSession(org)
        compose.setReadyContent {
            TestLocaleTheme {
                val fixture = VerifiedHome("user", "fixture@example.invalid", org, "Fixture",
                    "employee", "aal1", mapOf("home" to true, "profile" to allowed.value))
                MobileHome(fixture, session, arabic = false, onLanguage = {}, onRefresh = {}, onAccountSettings = {}, onLeave = {}, onApprovals = {}, onPeople = {}, onDocuments = {}, onProfile = { opened.set(true) }, onAttendance = {}, onPayroll = {}, onNotifications = {}, unread = 0, onDina = {}, onSessionRejected = {}, onCheckin = {}, onTeams = {})
            }
        }
        val title = testText(R.string.mobile_profile_title)
        compose.onNodeWithText(title).assertDoesNotExist()
        compose.runOnIdle { allowed.value = true }
        compose.onNode(hasText(title) and hasClickAction()).performScrollTo().performClick()
        compose.runOnIdle { assertTrue(opened.get()) }
    }
}
