package space.thefive.hr.mobile

import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.LayoutDirection
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import space.thefive.hr.ui.components.LocalFiveHrDirection
import space.thefive.hr.ui.components.LocalFiveHrResources
import space.thefive.hr.ui.theme.TheFiveHrTheme
import java.util.Locale

/** The screens as pictures, rendered on the JVM: no emulator, no adb, no boot race.
 * Each PNG lands in app/build/outputs/roborazzi and is uploaded like any other artifact. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class MobileScreenshotTest {
    @get:Rule val compose = createComposeRule()
    private val org = "11111111-2222-4333-8444-555555555555"
    private val user = "fixture-user"

    @Before fun record() {
        System.setProperty("roborazzi.test.record", "true")
    }

    private fun session(): MobileSession {
        val auth = object : NativeAuth {
            override suspend fun signIn(email: String, password: String) = SessionTokens("access", "refresh")
            override suspend fun refresh(refresh: String) = SessionTokens("access", "refresh")
            override suspend fun revoke(tokens: SessionTokens) {}
            override suspend fun clearLocal() {}
        }
        val store = object : TokenStore {
            override fun read(): String? = null
            override fun save(refresh: String) {}
            override fun clear() {}
        }
        val transport = object : MeTransport {
            override suspend fun get(access: String, workplace: String?) = MobileHttpResult(200, "{}")
            override suspend fun home(access: String, workplace: String) = MobileHttpResult(200, homeJson())
            override suspend fun teams(access: String, workplace: String) = MobileHttpResult(200, teamsJson())
            override suspend fun workplace(access: String, workplace: String) = MobileHttpResult(200, officeJson().toString())
            override suspend fun hiring(access: String, workplace: String) = MobileHttpResult(200, hiringJson().toString())
            override suspend fun payrollOverview(access: String, workplace: String) =
                MobileHttpResult(200, payrollOverviewJson().toString())
            override suspend fun teamMessages(access: String, workplace: String, id: String, before: String?) =
                MobileHttpResult(200, teamMessagesJson(id))
            override suspend fun notifications(access: String, workplace: String, filter: String) =
                MobileHttpResult(200, notifications())
            override suspend fun payslips(access: String, workplace: String) = MobileHttpResult(200, payslips())
            override suspend fun profile(access: String, workplace: String) = MobileHttpResult(200, profile())
            override suspend fun leave(access: String, workplace: String) = MobileHttpResult(200, leave())
            override suspend fun leaveTypes(access: String, workplace: String) = MobileHttpResult(200, leaveTypes())
            override suspend fun attendance(access: String, workplace: String, month: String) =
                MobileHttpResult(200, attendance(month))
            override suspend fun approvals(access: String, workplace: String) =
                MobileHttpResult(200, approvals())
            override suspend fun people(access: String, workplace: String, page: Int) =
                MobileHttpResult(200, people())
            override suspend fun docs(access: String, workplace: String, page: Int) =
                MobileHttpResult(200, documents())

            /** The screens that name a route themselves: account, team chat and one conversation. */
            override suspend fun call(access: String, workplace: String, path: String, method: String,
                body: String?, idempotencyKey: String?): MobileHttpResult = when {
                path == "/api/mobile/v1/account" -> MobileHttpResult(200, accountJson())
                path == "/api/mobile/v1/teams" -> MobileHttpResult(200, lane6TeamsJson())
                path == "/api/mobile/v1/workplace" -> MobileHttpResult(200, officeJson().toString())
                path == "/api/mobile/v1/payroll/home" -> MobileHttpResult(200, payrollHomeJson())
                path.startsWith("/api/mobile/v1/teams/") && path.endsWith("/messages") ->
                    MobileHttpResult(200, lane6ThreadJson(
                        path.removePrefix("/api/mobile/v1/teams/").removeSuffix("/messages")))
                else -> MobileHttpResult(404, "")
            }
        }
        return MobileSession(auth, store, transport).also {
            runBlocking { it.signIn("fixture@example.invalid", "fixture", false); it.selectWorkspace(org) }
        }
    }

    private fun notifications() = JSONObject().put("orgId", org).put("unread", 2).put("rows", JSONArray()
        .put(JSONObject().put("id", "9f8f8f8f-8f8f-4f8f-8f8f-8f8f8f8f8f8f")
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
        .put("phone", "+201000000000").put("managerName", "Omar Farouk").put("code", "EMP-0042")
        .put("paymentMethod", "bank").put("account", "····4521")
        .put("emergency", JSONObject().put("name", "Mona Adel").put("phone", "+201200000000"))).toString()

    private fun leave() = JSONObject().put("orgId", org).put("view", "mine").put("hasMore", false)
        .put("balances", JSONArray()
            .put(JSONObject().put("name", "Annual").put("used", 7).put("allowance", 21).put("remaining", 14))
            .put(JSONObject().put("name", "Sick").put("used", 2).put("allowance", 7).put("remaining", 5))
            .put(JSONObject().put("name", "Casual").put("used", 1).put("allowance", 6).put("remaining", 5)))
        .put("items", JSONArray()
            .put(JSONObject().put("id", "0a0a0a0a-1b1b-4c1c-8d1d-0e0e0e0e0e0e").put("employeeName", JSONObject.NULL)
                .put("typeName", "Annual").put("startDate", "2026-12-21").put("endDate", "2026-12-23")
                .put("days", 3.0).put("status", "approved"))
            .put(JSONObject().put("id", "0b0b0b0b-1b1b-4c1c-8d1d-0e0e0e0e0e0e").put("employeeName", JSONObject.NULL)
                .put("typeName", "Sick").put("startDate", "2026-11-10").put("endDate", "2026-11-10")
                .put("days", 1.0).put("status", "pending"))).toString()

    private fun leaveTypes() = JSONObject().put("orgId", org).put("items", JSONArray()
        .put(JSONObject().put("id", "0c0c0c0c-1b1b-4c1c-8d1d-0e0e0e0e0e0e").put("name", "Annual"))
        .put(JSONObject().put("id", "0d0d0d0d-1b1b-4c1c-8d1d-0e0e0e0e0e0e").put("name", "Sick"))).toString()

    private fun attendance(month: String) = JSONObject().put("orgId", org).put("month", month)
        .put("today", JSONObject().put("status", "checked_in").put("checkedInAt", "09:04")
            .put("checkedOutAt", JSONObject.NULL))
        .put("summary", JSONObject().put("present", 14).put("absent", 1).put("leave", 2)
            .put("unverified", 0).put("hours", "112.5"))
        .put("days", JSONArray()
            .put(JSONObject().put("date", "$month-17").put("status", "present").put("in", "09:02")
                .put("out", "17:31").put("minutes", 509))
            .put(JSONObject().put("date", "$month-16").put("status", "present").put("in", "09:11")
                .put("out", "17:40").put("minutes", 509))
            .put(JSONObject().put("date", "$month-15").put("status", "leave").put("in", JSONObject.NULL)
                .put("out", JSONObject.NULL).put("minutes", JSONObject.NULL))
            .put(JSONObject().put("date", "$month-14").put("status", "absent").put("in", JSONObject.NULL)
                .put("out", JSONObject.NULL).put("minutes", JSONObject.NULL))
            .put(JSONObject().put("date", "$month-13").put("status", "present").put("in", "08:58")
                .put("out", "17:05").put("minutes", 487))).toString()

    private fun approvals() = JSONObject().put("orgId", org).put("userId", user).put("limit", 15)
        .put("waiting", JSONArray()
            .put(JSONObject().put("id", "1a1a1a1a-2b2b-4c2c-8d2d-3e3e3e3e3e3e")
                .put("action", "leave.approve").put("risk", "standard")
                .put("requestedAt", "2026-12-18T08:12:00Z"))
            .put(JSONObject().put("id", "1b1b1b1b-2b2b-4c2c-8d2d-3e3e3e3e3e3e")
                .put("action", "payroll.export").put("risk", "high_impact")
                .put("requestedAt", "2026-12-17T14:40:00Z")))
        .put("toCheck", JSONArray())
        .put("history", JSONArray()
            .put(JSONObject().put("id", "1c1c1c1c-2b2b-4c2c-8d2d-3e3e3e3e3e3e")
                .put("action", "leave.approve").put("risk", "standard")
                .put("requestedAt", "2026-12-10T10:00:00Z").put("outcome", "approved")
                .put("check", "verified"))).toString()

    private fun people() = JSONObject().put("orgId", org).put("page", 1).put("pageSize", 25)
        .put("scope", "team").put("canOpenDetail", true).put("hasMore", false)
        .put("items", JSONArray()
            .put(JSONObject().put("id", "2a2a2a2a-3b3b-4c3c-8d3d-4e4e4e4e4e4e").put("name", "Fixture person")
                .put("position", "Designer").put("department", "Design").put("branch", "Cairo")
                .put("status", "active"))
            .put(JSONObject().put("id", "2b2b2b2b-3b3b-4c3c-8d3d-4e4e4e4e4e4e").put("name", "Second fixture")
                .put("position", "Engineer").put("department", "Engineering").put("branch", "Cairo")
                .put("status", "on_leave"))).toString()

    private fun documents() = JSONObject().put("orgId", org).put("page", 1).put("pageSize", 25)
        .put("hasMore", false)
        .put("items", JSONArray()
            .put(JSONObject().put("id", "3a3a3a3a-4b4b-4c4c-8d4d-5e5e5e5e5e5e").put("name", "Employment contract")
                .put("docType", "contract").put("expiresAt", JSONObject.NULL).put("status", "valid")
                .put("daysUntil", JSONObject.NULL))
            .put(JSONObject().put("id", "3b3b3b3b-4b4b-4c4c-8d4d-5e5e5e5e5e5e").put("name", "Residence permit")
                .put("docType", "permit").put("expiresAt", "2027-01-15").put("status", "expiring")
                .put("daysUntil", 27))
            .put(JSONObject().put("id", "3c3c3c3c-4b4b-4c4c-8d4d-5e5e5e5e5e5e").put("name", "Medical certificate")
                .put("docType", "medical").put("expiresAt", "2026-09-01").put("status", "expired")
                .put("daysUntil", -109))).toString()

    private fun payrollOverviewJson() = JSONObject().put("period", "2026-12")
        .put("current", JSONObject().put("id", "run-dec").put("period", "2026-12").put("status", "draft")
            .put("people", 24).put("net", 486350.5).put("currency", "EGP").put("paidAt", JSONObject.NULL))
        .put("completed", JSONArray()
            .put(JSONObject().put("id", "run-nov").put("period", "2026-11").put("status", "paid")
                .put("people", 24).put("net", 481900.0).put("currency", "EGP").put("paidAt", "2026-11-30T09:00:00Z"))
            .put(JSONObject().put("id", "run-oct").put("period", "2026-10").put("status", "paid")
                .put("people", 23).put("net", 470250.75).put("currency", "EGP").put("paidAt", "2026-10-30T09:00:00Z")))

    private fun hiringJson() = JSONObject().put("allowed", true).put("reason", JSONObject.NULL)
        .put("stages", JSONArray()
            .put(JSONObject().put("key", "new").put("label", "New"))
            .put(JSONObject().put("key", "screen").put("label", "Screening"))
            .put(JSONObject().put("key", "offer").put("label", "Offer")))
        .put("candidates", JSONArray()
            .put(JSONObject().put("id", "c1").put("name", "Nour Adel").put("title", "Designer")
                .put("stageKey", "new").put("roleTitle", "Product designer").put("daysInStage", 4))
            .put(JSONObject().put("id", "c2").put("name", "Hassan Kamal").put("title", "Engineer")
                .put("stageKey", "new").put("roleTitle", "Backend engineer").put("daysInStage", 2))
            .put(JSONObject().put("id", "c3").put("name", "Mariam Fouad").put("title", "Analyst")
                .put("stageKey", "screen").put("roleTitle", "Data analyst").put("daysInStage", 9))
            .put(JSONObject().put("id", "c4").put("name", "Tarek Sami").put("title", "Designer")
                .put("stageKey", JSONObject.NULL).put("roleTitle", "").put("daysInStage", JSONObject.NULL)))

    private fun officeJson() = JSONObject().put("visible", true).put("reason", JSONObject.NULL)
        .put("canSetup", false)
        .put("spaces", JSONArray().put(JSONObject().put("id", "space-1").put("name", "Cairo").put("enabled", true)))
        .put("rooms", JSONArray()
            .put(JSONObject().put("id", "r1").put("name", "Studio").put("description", "Ideas happen here").put("kind", "open"))
            .put(JSONObject().put("id", "r2").put("name", "Quiet room").put("description", "Deep work").put("kind", "focus"))
            .put(JSONObject().put("id", "r3").put("name", "The lounge").put("description", "Coffee and talk").put("kind", "lounge")))

    /** The live team chat's read: conversations with their counts, as the screen parses them. */
    private fun lane6TeamsJson() = JSONObject().put("orgId", org).put("unread", 3).put("mentions", 1)
        .put("conversations", JSONArray()
            .put(JSONObject().put("id", "4a4a4a4a-5b5b-4c4c-8d4d-6e6e6e6e6e6e").put("kind", "channel")
                .put("title", "General").put("unread", 2).put("mentions", 1).put("members", 12)
                .put("last", "Sara: timesheets close at 5 today").put("lastAt", "2026-12-19T10:20:00Z"))
            .put(JSONObject().put("id", "5b5b5b5b-6c6c-4d4d-8e4e-7f7f7f7f7f7f").put("kind", "direct")
                .put("title", "Omar Farouk").put("unread", 1).put("mentions", 0).put("members", 2)
                .put("last", "Thanks, sending mine now").put("lastAt", "2026-12-19T10:24:00Z"))).toString()

    private fun lane6ThreadJson(id: String) = JSONObject().put("orgId", org)
        .put("conversationId", id).put("title", "General").put("canPost", true)
        .put("members", JSONArray().put(JSONObject().put("id", "7c7c7c7c-1d1d-4e4e-8f8f-2a2a2a2a2a2a")
            .put("name", "Sara Hassan").put("role", "hr")))
        .put("messages", JSONArray()
            .put(JSONObject().put("id", "9a9a9a9a-1b1b-4c1c-8d1d-2e2e2e2e2e2e").put("author", "Sara Hassan")
                .put("body", "Timesheets close at 5 today, @Fixture person please send yours")
                .put("at", "2026-12-19T10:20:00Z").put("mine", false).put("mentionsMe", true)
                .put("mentions", JSONArray().put("Fixture person"))
                .put("attachments", JSONArray().put(JSONObject()
                    .put("id", "7c7c7c7c-1d1d-4e4e-8f8f-2a2a2a2a2a2a").put("name", "timesheet.pdf")
                    .put("kind", "file").put("size", 20480))))
            .put(JSONObject().put("id", "9b9b9b9b-1b1b-4c1c-8d1d-2e2e2e2e2e2e").put("author", "Fixture person")
                .put("body", "Sending mine now").put("at", "2026-12-19T10:24:00Z").put("mine", true)))
        .toString()

    /** The payroll home the hub reads: a period, the numbers, and the company's pay day. */
    private fun payrollHomeJson() = JSONObject().put("orgId", org).put("period", "2026-12")
        .put("currency", "EGP").put("canManage", true)
        .put("company", JSONObject().put("name", "Fixture company").put("payDay", 28)
            .put("nextPayDate", "2026-12-28"))
        .put("kpis", JSONObject().put("employees", 18).put("netThisMonth", 18450)
            .put("paidRunsThisMonth", 1))
        .put("recentRuns", JSONArray()).toString()

    /** The account read lane 7 built: no plan, no seats, no language. */
    private fun accountJson() = JSONObject().put("orgId", org).put("role", "hr")
        .put("user", JSONObject().put("id", user).put("name", "Fixture person")
            .put("email", "fixture@example.invalid"))
        .put("company", JSONObject().put("name", "Fixture company"))
        .put("mfa", JSONObject().put("enrolled", false))
        .put("sessions", JSONArray()
            .put(JSONObject().put("id", "session-1").put("device", "Pixel 7")
                .put("lastSeenAt", "2026-12-21T00:10:00Z").put("current", true))
            .put(JSONObject().put("id", "session-2").put("device", "Laptop")
                .put("lastSeenAt", "2026-12-20T18:00:00Z").put("current", false)))
        .toString()

    private fun teamsJson() = JSONObject().put("orgId", org).put("conversations", JSONArray()
        .put(JSONObject().put("id", "4a4a4a4a-5b5b-4c4c-8d4d-6e6e6e6e6e6e").put("kind", "channel")
            .put("title", "General").put("topic", "Company wide").put("unread", true)
            .put("lastMessage", JSONObject().put("id", "9a9a9a9a-1b1b-4c1c-8d1d-2e2e2e2e2e2e")
                .put("body", "Timesheets close at 5 today").put("at", "2026-12-19T10:20:00Z").put("mine", false)))
        .put(JSONObject().put("id", "5b5b5b5b-6c6c-4d4d-8e4e-7f7f7f7f7f7f").put("kind", "dm")
            .put("title", "Omar Farouk").put("topic", JSONObject.NULL).put("unread", false)
            .put("lastMessage", JSONObject.NULL))).toString()

    private fun teamMessagesJson(id: String) = JSONObject().put("orgId", org).put("conversationId", id)
        .put("messages", JSONArray()
            .put(JSONObject().put("id", "9a9a9a9a-1b1b-4c1c-8d1d-2e2e2e2e2e2e")
                .put("body", "Timesheets close at 5 today").put("at", "2026-12-19T10:20:00Z").put("mine", false))
            .put(JSONObject().put("id", "9b9b9b9b-1b1b-4c1c-8d1d-2e2e2e2e2e2e")
                .put("body", "Thanks, sending mine now").put("at", "2026-12-19T10:24:00Z").put("mine", true))).toString()

    private fun homeJson() = JSONObject().put("orgId", org).put("name", "Fixture person")
        .put("today", JSONObject().put("status", "not_started").put("checkedInAt", JSONObject.NULL)
            .put("checkedOutAt", JSONObject.NULL))
        .put("leaveBalance", JSONObject().put("name", "Annual").put("remaining", 14).put("allowance", 21))
        .put("latestPayslip", JSONObject().put("period", "2026-11").put("net", 12500)
            .put("currency", "EGP").put("paidAt", "2026-11-30"))
        .put("documents", JSONObject().put("count", 5).put("expiring", 1))
        .put("requests", JSONObject().put("pending", 1))
        .put("recent", JSONArray()
            .put(JSONObject().put("id", "n1").put("title", "November payslip is ready")
                .put("body", "Paid 30 November").put("tone", "brand")
                .put("createdAt", "2026-12-19T09:00:00Z").put("read", false))
            .put(JSONObject().put("id", "n2").put("title", "Leave approved: 21-23 Dec")
                .put("body", "Approved by HR, 2 December").put("tone", "done")
                .put("createdAt", "2026-12-18T09:00:00Z").put("read", true))
            .put(JSONObject().put("id", "n3").put("title", "Residence permit expires in 27 days")
                .put("body", "Upload the new one before 15 January").put("tone", "attention")
                .put("createdAt", "2026-12-17T09:00:00Z").put("read", true))).toString()

    private fun home() = VerifiedHome(user, "fixture@example.invalid", org, "Fixture company",
        "employee", "aal1", mapOf("home" to true, "leave-mine" to true, "attendance" to true,
            "payroll" to true, "people" to true, "documents" to true, "approvals" to true, "ai" to true))

    /** A registry with no host: the screen may ask for a file picker, and nothing is picked here. */
    private val resultOwner = object : androidx.activity.result.ActivityResultRegistryOwner {
        override val activityResultRegistry = object : androidx.activity.result.ActivityResultRegistry() {
            override fun <I, O> onLaunch(requestCode: Int,
                contract: androidx.activity.result.contract.ActivityResultContract<I, O>, input: I,
                options: androidx.core.app.ActivityOptionsCompat?) = Unit
        }
    }

    /** The app's own theme and resources, in English, at a fixed phone size. */
    @Composable
    private fun AppTheme(content: @Composable () -> Unit) {
        val context = LocalContext.current
        val base = LocalConfiguration.current
        val local = remember(context, base) {
            context.createConfigurationContext(Configuration(base).apply {
                setLocale(Locale.ENGLISH)
                setLayoutDirection(Locale.ENGLISH)
            })
        }
        CompositionLocalProvider(
            androidx.activity.compose.LocalActivityResultRegistryOwner provides resultOwner,
            LocalContext provides local,
            LocalConfiguration provides local.resources.configuration,
            LocalFiveHrResources provides local.resources,
            LocalFiveHrDirection provides LayoutDirection.Ltr,
            androidx.compose.ui.platform.LocalLayoutDirection provides LayoutDirection.Ltr,
        ) { TheFiveHrTheme(isRtlOverride = false, content = content) }
    }

    private fun shot(name: String, screen: @Composable () -> Unit) {
        compose.setContent { AppTheme { screen() } }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
    }

    @Composable
    private fun homeScreen() {
        MobileHome(home(), session(), false, {}, {}, {}, {}, {}, {}, {}, {},
            onAttendance = {}, onPayroll = {}, onNotifications = {}, unread = 2, onDina = {},
            onSessionRejected = {}, onCheckin = {}, onTeams = {})
    }

    @Test fun homeDefault() {
        shot("01-home") { homeScreen() }
    }

    /** A small phone: 360dp wide is where the bottom bar used to clip. */
    @Test @Config(qualifiers = "w360dp-h740dp-xhdpi")
    fun homeNarrow() {
        shot("01b-home-narrow") { homeScreen() }
    }

    @Test fun notificationsScreen() {
        val session = session()
        shot("02-notifications") { MobileNotifications(session, org, user, {}, {}, {}) }
    }

    @Test fun payrollScreen() {
        val session = session()
        shot("03-payroll") { MobilePayroll(session, org, user, {}, {}) }
    }

    @Test fun profileScreen() {
        val session = session()
        shot("04-profile") { MobileProfile(session, org, user, {}, {}) }
    }

    @Test fun accountScreen() {
        val session = session()
        shot("05-account") { Lane6AccountScreen(lane6Api(session, org, user), {}, {}, {}, {}, {}, {}) }
    }

    @Test fun leaveScreen() {
        val session = session()
        shot("06-leave") { MobileLeave(session, org, {}, {}) }
    }

    @Test fun attendanceScreen() {
        val session = session()
        shot("07-attendance") { MobileAttendance(session, org, user, {}, {}, {}) }
    }

    @Test fun documentsScreen() {
        val session = session()
        shot("09-documents") { MobileDocuments(session, org, user, {}, {}) }
    }

    @Test fun peopleScreen() {
        val session = session()
        shot("10-people") { MobilePeople(session, org, user, {}, {}) }
    }

    @Test @Config(qualifiers = "w360dp-h740dp-xhdpi")
    fun dinaNarrowScreen() {
        val session = session()
        shot("11b-dina-narrow") { MobileDina(session, org, user, false, {}, {}) }
    }

    @Test fun dinaScreen() {
        val session = session()
        compose.setContent { AppTheme { MobileDina(session, org, user, false, {}, {}) } }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(3000)
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/11-dina.png")
    }

    @Test fun checkinLandingScreen() {
        val session = session()
        shot("13-check-in") { MobileCheckin(session, org, user, PunchKind.In, {}, {}, {}) }
    }

    @Test fun checkinVerifyingScreen() {
        val session = session()
        compose.setContent { AppTheme { MobileCheckin(session, org, user, PunchKind.In, {}, {}, {}) } }
        compose.waitForIdle()
        compose.onNodeWithTag("mobile-checkin-start").performClick()
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/14-check-in-verifying.png")
    }

    @Test fun payrollHrScreen() {
        val session = session()
        shot("20-payroll-hr") { MobilePayrollHub(SessionPayrollGateway(session), org, {}, {}) }
    }

    @Test fun hiringScreen() {
        val session = session()
        shot("19-hiring") { MobileHiring(session, org, user, {}, {}) }
    }

    @Test fun officeScreen() {
        val session = session()
        shot("18-office") {
            MobileWorkplaceFloorScreen(SessionWorkplaceApi(session), org, {}, {}, {}, {})
        }
    }

    @Test fun teamsScreen() {
        val session = session()
        shot("15-teams") { Lane6Teams(lane6Api(session, org, user), {}, {}) }
    }

    @Test fun teamsConversationScreen() {
        val session = session()
        compose.setContent { AppTheme { Lane6Teams(lane6Api(session, org, user), {}, {}) } }
        compose.waitForIdle()
        compose.onNodeWithTag("lane6-chat-4a4a4a4a-5b5b-4c4c-8d4d-6e6e6e6e6e6e").performClick()
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/16-team-conversation.png")
    }

    @Test fun signInScreen() {
        shot("12-sign-in") { MobileEntry(false, {}) }
    }
}
