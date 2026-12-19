package space.thefive.hr.ui.mobile

import androidx.compose.ui.test.junit4.createComposeRule
import space.thefive.hr.mobile.MobileAccountSettings
import space.thefive.hr.mobile.MobileHome
import space.thefive.hr.mobile.MobileHttpResult
import space.thefive.hr.mobile.MobileNotifications
import space.thefive.hr.mobile.MobilePayroll
import space.thefive.hr.mobile.MobileProfile
import space.thefive.hr.mobile.MeTransport
import space.thefive.hr.mobile.MobileSession
import space.thefive.hr.mobile.NativeAuth
import space.thefive.hr.mobile.SessionTokens
import space.thefive.hr.mobile.TokenStore
import space.thefive.hr.mobile.VerifiedHome
import space.thefive.hr.ui.TestLocaleTheme
import space.thefive.hr.ui.setReadyContent
import org.json.JSONArray
import space.thefive.hr.ui.testLocale
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Rule
import org.junit.Test

/** Walks the connected screens with fixture data and saves one screenshot per step.
 * This is the phone walkthrough a person would do, minus the camera and the network. */
class MobileWalkthroughTest {
    @get:Rule val compose = createComposeRule()
    private val org = "11111111-2222-4333-8444-555555555555"

    private fun session(): MobileSession {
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
            override suspend fun get(access: String, workplace: String?) = MobileHttpResult(200, me())
            override suspend fun notifications(access: String, workplace: String, filter: String) =
                MobileHttpResult(200, notifications())
            override suspend fun payslips(access: String, workplace: String) = MobileHttpResult(200, payslips())
            override suspend fun profile(access: String, workplace: String) = MobileHttpResult(200, profile())
        }
        return MobileSession(auth, store, transport).also {
            runBlocking { it.signIn("fixture@example.invalid", "fixture", false); it.selectWorkspace(org) }
        }
    }

    private fun me() = JSONObject().put("orgId", org).put("workplace", org)
        .put("email", "fixture@example.invalid").put("company", "Fixture company")
        .put("role", "employee").put("aal", "aal1").put("userId", "fixture-user")
        .put("sections", JSONObject().put("home", true).put("leave-mine", true)
            .put("attendance", true).put("payroll", true).put("people", true)
            .put("documents", true).put("approvals", true).put("ai", true)).toString()

    private fun notifications() = JSONObject().put("orgId", org).put("unread", 2).put("rows",
        JSONArray().put(JSONObject().put("id", "9f8f8f8f-8f8f-4f8f-8f8f-8f8f8f8f8f8f")
            .put("title", "Payslip ready").put("body", "Your November payslip is ready")
            .put("link", "/payslips-mine/2026-11").put("tone", "brand").put("tier", "info")
            .put("createdAt", "2026-12-19T09:00:00Z").put("read", false))
            .put(JSONObject().put("id", "8f8f8f8f-8f8f-4f8f-8f8f-8f8f8f8f8f8f")
                .put("title", "Leave approved").put("body", "Your leave on 21 December was approved")
                .put("link", "leaves").put("tone", "done").put("tier", "info")
                .put("createdAt", "2026-12-18T09:00:00Z").put("read", true))).toString()

    private fun payslips() = JSONObject().put("orgId", org).put("preparing", JSONObject().put("period", "2026-12"))
        .put("payDay", 30).put("paid", JSONArray()
            .put(JSONObject().put("period", "2026-11").put("net", 12500).put("currency", "EGP").put("paidAt", "2026-11-30"))
            .put(JSONObject().put("period", "2026-10").put("net", 12000).put("currency", "EGP").put("paidAt", "2026-10-30")))
        .toString()

    private fun profile() = JSONObject().put("orgId", org).put("item", JSONObject()
        .put("name", "Fixture person").put("position", "Designer").put("department", "Design")
        .put("branch", "Cairo").put("startDate", "2024-01-01").put("workEmail", "fixture@example.invalid")
        .put("phone", "+201000000000")).toString()

    private fun home() = VerifiedHome("fixture-user", "fixture@example.invalid", org, "Fixture company",
        "employee", "aal1", mapOf("home" to true, "leave-mine" to true, "attendance" to true,
            "payroll" to true, "people" to true, "documents" to true, "approvals" to true, "ai" to true))

    @Test fun walkEveryScreenAndSaveAPictureOfIt() {
        val session = session()
        val verified = home()
        val tag = testLocale().language

        compose.setReadyContent { TestLocaleTheme {
            MobileHome(verified, tag == "ar", {}, {}, {}, {}, {}, {}, {}, {},
                onAttendance = {}, onPayroll = {}, onNotifications = {}, unread = 2, onDina = {})
        } }
        Screenshot.capture(compose, "$tag-01-home")

        compose.setReadyContent { TestLocaleTheme {
            MobileNotifications(session, org, "fixture-user", {}, {}, {})
        } }
        Screenshot.capture(compose, "$tag-02-notifications")
        compose.onNodeWithText("Payslip ready").performClick()
        Screenshot.capture(compose, "$tag-03-notification-open")

        compose.setReadyContent { TestLocaleTheme {
            MobilePayroll(session, org, "fixture-user", {}, {})
        } }
        Screenshot.capture(compose, "$tag-04-payroll")

        compose.setReadyContent { TestLocaleTheme {
            MobileProfile(session, org, "fixture-user", {}, {})
        } }
        Screenshot.capture(compose, "$tag-05-profile")

        compose.setReadyContent { TestLocaleTheme {
            MobileAccountSettings(verified, {}, {})
        } }
        Screenshot.capture(compose, "$tag-06-settings")
    }
}
