package space.thefive.hr.ui.mobile

import androidx.compose.ui.test.junit4.createComposeRule
import space.thefive.hr.mobile.Lane6AccountScreen
import space.thefive.hr.mobile.MobileHome
import space.thefive.hr.mobile.lane6Api
import space.thefive.hr.mobile.MobileHttpResult
import space.thefive.hr.mobile.MobileNotifications
import space.thefive.hr.mobile.MobilePayroll
import space.thefive.hr.mobile.AttendanceApi
import space.thefive.hr.mobile.AttendanceDayScreen
import space.thefive.hr.mobile.AttendanceRequestsScreen
import space.thefive.hr.mobile.HiringFlow
import space.thefive.hr.mobile.HiringGateway
import space.thefive.hr.mobile.MobilePayrollEmployees
import space.thefive.hr.mobile.MobilePayrollHistory
import space.thefive.hr.mobile.MobilePayrollPayslips
import space.thefive.hr.mobile.MobilePayrollHub
import space.thefive.hr.mobile.MobilePayrollRun
import space.thefive.hr.mobile.MobileWorkplaceFloorScreen
import space.thefive.hr.mobile.WorkplaceApi
import space.thefive.hr.mobile.Lane6Api
import space.thefive.hr.mobile.Lane6Automations
import space.thefive.hr.mobile.Lane6DaybookScreen
import space.thefive.hr.mobile.Lane6DinaFilesScreen
import space.thefive.hr.mobile.Lane6DinaHub
import space.thefive.hr.mobile.Lane6KnowledgeScreen
import space.thefive.hr.mobile.Lane6Teams
import space.thefive.hr.mobile.Lane6Transport
import space.thefive.hr.mobile.MobilePersonRecord
import space.thefive.hr.mobile.PayrollBytes
import space.thefive.hr.mobile.PayrollGateway
import space.thefive.hr.mobile.PayrollHttp
import space.thefive.hr.mobile.MobileRequestsHost
import space.thefive.hr.mobile.peopleDocsApi
import space.thefive.hr.mobile.RequestsRoute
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
import space.thefive.hr.ui.testText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test

/** Walks the connected screens with fixture data and saves one screenshot per step.
 * This is the phone walkthrough a person would do, minus the camera and the network. */
class MobileWalkthroughTest {
    @get:Rule val compose = createComposeRule()
    private val org = "11111111-2222-4333-8444-555555555555"
    private val personId = "33333333-2222-4333-8444-555555555555"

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
            override suspend fun home(access: String, workplace: String) = MobileHttpResult(200, homeData())
            override suspend fun call(access: String, workplace: String, path: String, method: String,
                body: String?, idempotencyKey: String?): MobileHttpResult =
                if (path == "/api/mobile/v1/account") MobileHttpResult(200, accountData(org))
                else if (path.startsWith("/api/mobile/v1/requests")) MobileHttpResult(200, requestsQueue())
                else if (path.contains("/record")) MobileHttpResult(200, personRecord())
                else MobileHttpResult(404, "")
            override suspend fun payslips(access: String, workplace: String) = MobileHttpResult(200, payslips())
            override suspend fun profile(access: String, workplace: String) = MobileHttpResult(200, profile())
        }
        return MobileSession(auth, store, transport).also {
            runBlocking { it.signIn("fixture@example.invalid", "fixture", false); it.selectWorkspace(org) }
        }
    }

    /** Home's one read, so the walk shows the dashboard and not a failure card. */
    private fun homeData(): String = JSONObject().put("orgId", org)
        .put("today", JSONObject().put("status", "checked_in").put("checkedInAt", "09:02")
            .put("checkedOutAt", JSONObject.NULL))
        .put("leaveBalance", JSONObject().put("name", "Annual").put("remaining", 12).put("allowance", 21))
        .put("latestPayslip", JSONObject().put("period", "2026-11").put("net", 12500.0)
            .put("currency", "EGP").put("paidAt", "2026-11-30"))
        .put("documents", JSONObject().put("count", 4).put("expiring", 1))
        .put("requests", JSONObject().put("pending", 2))
        .put("recent", JSONArray().put(JSONObject().put("id", "r1")
            .put("title", "Payslip ready").put("body", "November is paid").put("tone", "done")
            .put("createdAt", "2026-11-30T09:00:00Z").put("read", false))).toString()

    /** The unified queue, as the workspace side reads it: leave and attendance asks from people. */
    private fun requestsQueue(): String = JSONObject()
        .put("orgId", org).put("userId", "fixture-user").put("side", "workspace")
        .put("items", JSONArray()
            .put(JSONObject().put("kind", "leave").put("id", "lr-1").put("status", "pending")
                .put("title", "Annual leave").put("detail", "21 to 24 December").put("mine", false)
                .put("person", "Mona").put("raisedAt", "2026-12-18T09:00:00Z"))
            .put(JSONObject().put("kind", "attendance").put("id", "ar-1").put("status", "pending")
                .put("title", "Correction").put("detail", "Missing check-out").put("mine", false)
                .put("person", "Ali").put("raisedAt", "2026-12-17T09:00:00Z")))
        .toString()

    /** One person, as the record route sends it: every field the screen knows, absent ones null. */
    private fun personRecord(): String = JSONObject().put("orgId", org)
        .put("item", JSONObject()
            .put("id", personId).put("name", "Mona Adel").put("position", "Designer")
            .put("department", "Design").put("branch", "Cairo").put("status", "active")
            .put("email", "mona@example.invalid").put("phone", "+201000000000")
            .put("nationalId", JSONObject.NULL).put("code", "EMP-104")
            .put("managerId", JSONObject.NULL).put("managerName", "Hassan")
            .put("startDate", "2024-01-01").put("endDate", JSONObject.NULL)
            .put("paymentMethod", JSONObject.NULL).put("account", JSONObject.NULL)
            .put("canEdit", true).put("canEndEmployment", true))
        .toString()

    /** Payroll's home: the run being prepared, what was paid, and the company's own pay day. */
    private fun payrollHome(): String = JSONObject().put("orgId", org)
        .put("period", "2026-12").put("currency", "EGP").put("canManage", true)
        .put("company", JSONObject().put("name", "Fixture company").put("payDay", 30)
            .put("nextPayDate", "2026-12-30"))
        .put("kpis", JSONObject().put("employees", 2).put("netThisMonth", 17000)
            .put("paidRunsThisMonth", 1))
        .put("nextRun", JSONObject().put("id", "44444444-2222-4333-8444-555555555555")
            .put("period", "2026-12").put("status", "draft").put("headcount", 2)
            .put("itemCount", 2).put("gross", 20000).put("net", 17000).put("employerCost", 23000)
            .put("currency", "EGP").put("blocks", JSONArray()))
        .put("recentRuns", JSONArray().put(JSONObject()
            .put("id", "55555555-2222-4333-8444-555555555555").put("period", "2026-11")
            .put("status", "paid").put("headcount", 2).put("itemCount", 2)
            .put("net", 12000).put("currency", "EGP").put("paidAt", "2026-11-30")))
        .toString()

    /** The run being prepared, seen on its own screen: one step done, review current, and a
     *  warning the person is asked to acknowledge before paying. */
    private fun payrollRunBody(runId: String): String = JSONObject().put("orgId", org)
        .put("currency", "EGP").put("current", "review").put("checked", true)
        .put("canProceed", true).put("complete", false).put("canManage", true)
        .put("calculationNote", "Calculated from December attendance.")
        .put("run", JSONObject().put("id", runId).put("period", "2026-12")
            .put("status", "reviewed").put("itemCount", 2).put("headcount", 2)
            .put("companyName", "Fixture company")
            .put("gross", 20000).put("net", 17000).put("employerCost", 23000)
            .put("currency", "EGP"))
        .put("steps", JSONArray()
            .put(JSONObject().put("key", "earnings").put("state", "done"))
            .put(JSONObject().put("key", "review").put("state", "current"))
            .put(JSONObject().put("key", "approve").put("state", "todo"))
            .put(JSONObject().put("key", "pay").put("state", "todo")))
        .put("blocks", JSONArray().put(JSONObject()
            .put("id", "block-1").put("step", "pay").put("severity", "warning")
            .put("title", "One employee has no bank account")
            .put("description", "Add a bank account before paying this run.")
            .put("fix", "employee").put("requiresAcknowledgement", true)))
        .put("items", JSONArray()
            .put(JSONObject().put("id", "item-1").put("employeeId", "person-1")
                .put("name", "Mona Adel").put("net", 9000).put("delivery", "pending")
                .put("payMethod", "bank").put("hasBankAccount", true))
            .put(JSONObject().put("id", "item-2").put("employeeId", "person-2")
                .put("name", "Karim Fouad").put("net", 8000).put("delivery", "pending")
                .put("payMethod", "bank").put("hasBankAccount", false)))
        .toString()

    /** The hiring board: the org's own stages in its own order, and who is on each. The third
     *  person has no application, so they sit in the talent pool and the board says so. */
    private fun hiringBoard(): String = JSONObject().put("allowed", true)
        .put("stages", JSONArray()
            .put(JSONObject().put("key", "applied").put("label", "Applied"))
            .put(JSONObject().put("key", "screen").put("label", "Screening"))
            .put(JSONObject().put("key", "interview").put("label", "Interview"))
            .put(JSONObject().put("key", "offer").put("label", "Offer")))
        .put("candidates", JSONArray()
            .put(JSONObject().put("id", "c1").put("applicationId", "a1")
                .put("name", "Yasmin Hamed").put("title", "Product Designer")
                .put("stageKey", "screen").put("stageLabel", "Screening")
                .put("roleId", "r1").put("roleTitle", "Product Designer")
                .put("source", "LinkedIn").put("daysInStage", 3).put("match", 82)
                .put("applicationVersion", "2026-12-18T09:00:00Z").put("warm", true))
            .put(JSONObject().put("id", "c2").put("applicationId", "a2")
                .put("name", "Omar Sabry").put("title", "Backend Engineer")
                .put("stageKey", "interview").put("stageLabel", "Interview")
                .put("roleId", "r2").put("roleTitle", "Backend Engineer")
                .put("source", "Referral").put("daysInStage", 1).put("match", 76))
            .put(JSONObject().put("id", "c3").put("applicationId", JSONObject.NULL)
                .put("name", "Nour Adel").put("title", "QA Engineer")
                .put("source", "Talent pool").put("match", 64)))
        .toString()

    /** The roles the org is hiring for: one published with a deadline, one still a draft. */
    private fun hiringRoles(): String = JSONObject().put("allowed", true).put("canManage", true)
        .put("roles", JSONArray()
            .put(JSONObject().put("id", "r1").put("title", "Product Designer")
                .put("state", "published").put("city", "Cairo").put("seniority", "Mid")
                .put("department", "Design").put("salaryMin", 18000).put("salaryMax", 24000)
                .put("vacancies", 1).put("applicationCount", 12).put("deadline", "2027-01-15")
                .put("questionCount", 4)
                .put("funnel", JSONObject().put("total", 12).put("offer", 1).put("filled", 0)))
            .put(JSONObject().put("id", "r2").put("title", "Backend Engineer")
                .put("state", "draft").put("city", "Cairo").put("seniority", "Senior")
                .put("department", "Engineering").put("vacancies", 2)
                .put("applicationCount", 5)
                .put("funnel", JSONObject().put("total", 5).put("offer", 0).put("filled", 0))))
        .toString()

    /** One day of attendance, as the workspace reads it: the numbers, the people, and the one
     *  correction waiting on this viewer. */
    private fun attendanceDay(): String = JSONObject().put("orgId", org).put("date", "2026-12-20")
        .put("evaluatedForCairoDate", "2026-12-20").put("canManage", true)
        .put("numbers", JSONObject().put("present", 7).put("late", 2).put("missing", 1)
            .put("pending", 1).put("onLeave", 1))
        .put("people", JSONArray()
            .put(JSONObject().put("employeeId", "person-1").put("name", "Mona Adel")
                .put("state", "late").put("firstIn", "09:26").put("lastOut", JSONObject.NULL)
                .put("minutes", 214).put("lateMin", 26))
            .put(JSONObject().put("employeeId", "person-2").put("name", "Karim Fouad")
                .put("state", "present").put("firstIn", "08:58").put("lastOut", JSONObject.NULL)
                .put("minutes", 242).put("lateMin", 0))
            .put(JSONObject().put("employeeId", "person-3").put("name", "Nour Adel")
                .put("state", "missing_out").put("firstIn", "09:02").put("lastOut", JSONObject.NULL)
                .put("minutes", 238).put("lateMin", 2)))
        .put("needsYou", JSONArray().put(JSONObject()
            .put("correctionId", "corr-1").put("kind", "out").put("time", "18:05")
            .put("date", "2026-12-19").put("status", "pending")
            .put("reason", "Forgot to check out").put("employeeId", "person-3")
            .put("employeeName", "Nour Adel")))
        .toString()

    /** The office as the floor screen draws it: one space, four rooms on a grid, and who is in. */
    private fun officeFloor(): String = JSONObject().put("orgId", org).put("visible", true)
        .put("canSetup", true)
        .put("spaces", JSONArray().put(JSONObject().put("enabled", true).put("name", "Cairo office")))
        .put("floor", JSONObject().put("width", 40).put("height", 24)
            .put("rooms", JSONArray()
                .put(JSONObject().put("id", "room-1").put("name", "Studio").put("kind", "open")
                    .put("privacy", "open").put("capacity", 8)
                    .put("worldX", 2).put("worldY", 2).put("worldWidth", 14).put("worldHeight", 9)
                    .put("occupants", JSONArray().put(JSONObject().put("name", "Mona Adel"))
                        .put(JSONObject().put("name", "Karim Fouad"))))
                .put(JSONObject().put("id", "room-2").put("name", "Focus room").put("kind", "focus")
                    .put("privacy", "private").put("capacity", 2)
                    .put("worldX", 18).put("worldY", 2).put("worldWidth", 8).put("worldHeight", 9)
                    .put("occupants", JSONArray().put(JSONObject().put("name", "Nour Adel"))))
                .put(JSONObject().put("id", "room-3").put("name", "Meeting room").put("kind", "meeting")
                    .put("privacy", "open").put("capacity", 6)
                    .put("worldX", 2).put("worldY", 13).put("worldWidth", 12).put("worldHeight", 8))
                .put(JSONObject().put("id", "room-4").put("name", "Kitchen").put("kind", "open")
                    .put("privacy", "open").put("capacity", 4)
                    .put("worldX", 18).put("worldY", 13).put("worldWidth", 10).put("worldHeight", 8))))
        .put("presence", JSONObject().put("live", true))
        .toString()

    // ---- lane 6: teams and Dina, from the route contracts lane 6 wrote. These are fixture frames:
    // the live routes are not on staging yet, so what they prove is that the screens draw.
    private fun lane6Body(path: String): String = when {
        path == "/api/mobile/v1/teams" -> JSONObject().put("orgId", org).put("unread", 3).put("mentions", 1)
            .put("conversations", JSONArray()
                .put(JSONObject().put("id", "66666666-2222-4333-8444-555555555555")
                    .put("title", "Design team").put("kind", "channel").put("unread", 2)
                    .put("mentions", 1).put("members", 6)
                    .put("last", "Mona: the new screens are up for review")
                    .put("lastAt", "2026-12-20T09:12:00Z"))
                .put(JSONObject().put("id", "77777777-2222-4333-8444-555555555555")
                    .put("title", "Hassan").put("kind", "direct").put("unread", 1)
                    .put("mentions", 0).put("members", 2).put("last", "Can you approve the run?")
                    .put("lastAt", "2026-12-20T08:40:00Z"))
                .put(JSONObject().put("id", "88888888-2222-4333-8444-555555555555")
                    .put("title", "Everyone").put("kind", "team").put("unread", 0)
                    .put("mentions", 0).put("members", 199).put("last", "Payroll closes on the 28th")
                    .put("lastAt", "2026-12-19T16:05:00Z"))).toString()
        path == "/api/mobile/v1/dina" -> JSONObject().put("orgId", org).put("canManage", true)
            .put("automations", JSONObject().put("active", 4).put("needsAttention", 1))
            .put("knowledge", JSONObject().put("items", 12).put("stale", 2))
            .put("files", JSONObject().put("count", 8))
            .put("daybook", JSONObject().put("today", 6)).toString()
        path == "/api/mobile/v1/dina/automations" -> JSONObject().put("orgId", org).put("canManage", true)
            .put("automations", JSONArray()
                .put(JSONObject().put("id", "99999999-2222-4333-8444-555555555555")
                    .put("name", "Welcome a new joiner").put("trigger", "When someone starts")
                    .put("status", "active").put("lastRunAt", "2026-12-19T10:00:00Z").put("runs", 12)
                    .put("needsAttention", false))
                .put(JSONObject().put("id", "aaaaaaaa-2222-4333-8444-555555555555")
                    .put("name", "Chase missing documents").put("trigger", "Every Monday")
                    .put("status", "paused").put("lastRunAt", JSONObject.NULL).put("runs", 3)
                    .put("needsAttention", true))).toString()
        path == "/api/mobile/v1/dina/knowledge" -> JSONObject().put("orgId", org)
            .put("items", JSONArray()
                .put(JSONObject().put("id", "bbbbbbbb-2222-4333-8444-555555555555")
                    .put("title", "Leave policy").put("kind", "policy").put("status", "fresh")
                    .put("updatedAt", "2026-12-01T09:00:00Z").put("owner", "Hassan"))
                .put(JSONObject().put("id", "cccccccc-2222-4333-8444-555555555555")
                    .put("title", "Payroll calendar").put("kind", "guide").put("status", "stale")
                    .put("updatedAt", "2026-09-14T09:00:00Z").put("owner", "Finance"))).toString()
        path == "/api/mobile/v1/dina/files" -> JSONObject().put("orgId", org)
            .put("files", JSONArray()
                .put(JSONObject().put("id", "dddddddd-2222-4333-8444-555555555555")
                    .put("name", "Handbook.pdf").put("kind", "pdf").put("size", 204800)
                    .put("createdAt", "2026-12-02T09:00:00Z").put("source", "documents"))
                .put(JSONObject().put("id", "eeeeeeee-2222-4333-8444-555555555555")
                    .put("name", "December payroll.xlsx").put("kind", "sheet").put("size", 51200)
                    .put("createdAt", "2026-12-18T09:00:00Z").put("source", "payroll"))).toString()
        path == "/api/mobile/v1/dina/daybook" -> JSONObject().put("orgId", org)
            .put("entries", JSONArray()
                .put(JSONObject().put("id", "ffffffff-2222-4333-8444-555555555555")
                    .put("at", "2026-12-20T08:15:00Z").put("kind", "checkin")
                    .put("title", "Reminded three people to check in")
                    .put("body", "Sent at 08:15").put("outcome", "done"))
                .put(JSONObject().put("id", "11111111-3333-4333-8444-555555555555")
                    .put("at", "2026-12-20T07:00:00Z").put("kind", "report")
                    .put("title", "Weekly attendance summary")
                    .put("body", JSONObject.NULL).put("outcome", "waiting"))).toString()
        else -> ""
    }

    private fun lane6ApiForTest(): Lane6Api = Lane6Api(object : Lane6Transport {
        override suspend fun read(path: String): MobileHttpResult {
            val body = lane6Body(path)
            return if (body.isEmpty()) MobileHttpResult(404, "") else MobileHttpResult(200, body)
        }
        override suspend fun write(path: String, body: String, idempotencyKey: String?) =
            MobileHttpResult(404, "")
    }, org, "fixture-user")

    @Test fun teamsScreen() {
        shot("15-teams") { Lane6Teams(lane6ApiForTest(), {}, {}) }
    }

    // One screen per test: the rule sets content once, so five frames in one test fails on the second.
    @Test fun dinaHubScreen() {
        shot("16-dina-hub") { Lane6DinaHub(lane6ApiForTest(), {}, {}, onChat = {}, onAutomations = {},
            onKnowledge = {}, onFiles = {}, onDaybook = {}) }
    }

    @Test fun dinaAutomationsScreen() {
        shot("17-dina-automations") { Lane6Automations(lane6ApiForTest(), {}, {}, onOpen = {}) }
    }

    @Test fun dinaKnowledgeScreen() {
        shot("18-dina-knowledge") { Lane6KnowledgeScreen(lane6ApiForTest(), {}, {}) }
    }

    @Test fun dinaFilesScreen() {
        shot("19-dina-files") { Lane6DinaFilesScreen(lane6ApiForTest(), {}, {}) }
    }

    @Test fun dinaDaybookScreen() {
        shot("20-dina-daybook") { Lane6DaybookScreen(lane6ApiForTest(), {}, {}) }
    }

    /** What payroll has already run, and who is on the payroll. */
    private fun payrollHistory(): String = JSONObject().put("orgId", org).put("currency", "EGP")
        .put("page", 1).put("hasMore", false)
        .put("rows", JSONArray()
            .put(JSONObject().put("id", "55555555-2222-4333-8444-555555555555")
                .put("period", "2026-11").put("status", "paid").put("headcount", 2)
                .put("itemCount", 2).put("net", 12000).put("currency", "EGP")
                .put("paidAt", "2026-11-30"))
            .put(JSONObject().put("id", "66666666-3333-4333-8444-555555555555")
                .put("period", "2026-10").put("status", "paid").put("headcount", 2)
                .put("itemCount", 2).put("net", 12000).put("currency", "EGP")
                .put("paidAt", "2026-10-31"))).toString()

    private fun payrollEmployees(): String = JSONObject().put("orgId", org)
        .put("page", 1).put("hasMore", false)
        .put("rows", JSONArray()
            .put(JSONObject().put("id", "person-1").put("name", "Mona Adel")
                .put("jobTitle", "Designer").put("branch", "Cairo")
                .put("net", 9000).put("currency", "EGP"))
            .put(JSONObject().put("id", "person-2").put("name", "Karim Fouad")
                .put("jobTitle", "Engineer").put("branch", "Cairo")
                .put("net", 8000).put("currency", "EGP"))).toString()

    /** Who a paid run's payslips went to, and how each one landed. */
    private fun payrollPayslips(): String = JSONObject().put("orgId", org)
        .put("currency", "EGP").put("canManage", true)
        .put("runs", JSONArray()
            .put(JSONObject().put("id", "55555555-2222-4333-8444-555555555555").put("period", "2026-11"))
            .put(JSONObject().put("id", "66666666-3333-4333-8444-555555555555").put("period", "2026-10")))
        .put("run", JSONObject().put("id", "55555555-2222-4333-8444-555555555555").put("status", "paid"))
        .put("rows", JSONArray()
            .put(JSONObject().put("id", "item-1").put("name", "Mona Adel").put("net", 9000)
                .put("delivery", "sent").put("emailedAt", "2026-11-30T09:05:00Z"))
            .put(JSONObject().put("id", "item-2").put("name", "Karim Fouad").put("net", 8000)
                .put("delivery", "failed").put("emailedAt", JSONObject.NULL)))
        .toString()

    /** The corrections this person has asked for, one waiting and one already decided. */
    private fun attendanceRequests(): String = JSONObject().put("orgId", org)
        .put("requests", JSONArray()
            .put(JSONObject().put("correctionId", "corr-1").put("kind", "out")
                .put("time", "18:05").put("date", "2026-12-19").put("status", "pending")
                .put("reason", "Forgot to check out"))
            .put(JSONObject().put("correctionId", "corr-2").put("kind", "in")
                .put("time", "08:40").put("date", "2026-12-10").put("status", "approved")
                .put("reason", "Traffic").put("decisionNote", "Approved by Hassan")
                .put("decidedAt", "2026-12-11T09:00:00Z")))
        .toString()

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

    private fun shot(name: String, screen: @androidx.compose.runtime.Composable () -> Unit) {
        compose.setReadyContent { TestLocaleTheme { screen() } }
        Screenshot.capture(compose, testLocale().language + "-" + name)
        Screenshot.hold()
    }

    @Test fun homeScreen() {
        val session = session()
        shot("01-home") { MobileHome(home(), session, arabic = testLocale().language == "ar", onLanguage = {},
            onRefresh = {}, onAccountSettings = {}, onLeave = {}, onApprovals = {}, onPeople = {},
            onDocuments = {}, onProfile = {}, onAttendance = {}, onPayroll = {}, onNotifications = {},
            unread = 2, onDina = {}, onSessionRejected = {}, onCheckin = {}, onTeams = {}) }
    }

    @Test fun notificationsScreen() {
        val session = session()
        shot("02-notifications") { MobileNotifications(session, org, "fixture-user", {}, {}, {}) }
        compose.onNodeWithText("Payslip ready").performClick()
        Screenshot.hold()
        Screenshot.capture(compose, testLocale().language + "-03-notification-open")
    }

    @Test fun payrollScreen() {
        val session = session()
        shot("04-payroll") { MobilePayroll(session, org, "fixture-user", {}, {}) }
    }

    @Test fun profileScreen() {
        val session = session()
        shot("05-profile") { MobileProfile(session, org, "fixture-user", {}, {}) }
    }

    @Test fun requestsScreen() {
        val session = session()
        shot("07-requests") {
            MobileRequestsHost(session, org, "fixture-user", RequestsRoute.Queue(), onBack = {},
                onSessionRejected = {})
        }
    }

    private fun payrollGateway(): PayrollGateway = object : PayrollGateway {
        override suspend fun home() = PayrollHttp(200, payrollHome())
        override suspend fun run(runId: String) = PayrollHttp(200, payrollRunBody(runId))
        override suspend fun history(page: Int) = PayrollHttp(200, payrollHistory())
        override suspend fun employees(page: Int) = PayrollHttp(200, payrollEmployees())
        override suspend fun employee(id: String) = PayrollHttp(404, "")
        override suspend fun release(runId: String) = PayrollHttp(404, "")
        override suspend fun settings() = PayrollHttp(404, "")
        override suspend fun saveSettings(body: String, idempotencyKey: String) = PayrollHttp(404, "")
        override suspend fun payslips(runId: String?) = PayrollHttp(200, payrollPayslips())
        override suspend fun resendPayslip(itemId: String, email: String, idempotencyKey: String) =
            PayrollHttp(404, "")
        override suspend fun act(runId: String, action: String, body: String, idempotencyKey: String) =
            PayrollHttp(404, "")
        override suspend fun export(kind: String, runId: String) = PayrollBytes(404, ByteArray(0))
    }

    private fun hiringGateway(): HiringGateway = object : HiringGateway {
        override suspend fun board() = MobileHttpResult(200, hiringBoard())
        override suspend fun roles() = MobileHttpResult(200, hiringRoles())
        override suspend fun moveCandidate(applicationId: String, toStage: String, fromStage: String?,
            version: String?, key: String) = MobileHttpResult(404, "")
        override suspend fun archiveCandidate(candidateId: String, restore: Boolean) =
            MobileHttpResult(404, "")
        override suspend fun createRole(body: String) = MobileHttpResult(404, "")
        override suspend fun saveRole(roleId: String, body: String) = MobileHttpResult(404, "")
        override suspend fun roleState(roleId: String, action: String, version: String?) =
            MobileHttpResult(404, "")
        override suspend fun links() = MobileHttpResult(404, "")
        override suspend fun createLink(body: String) = MobileHttpResult(404, "")
        override suspend fun setLinkStatus(linkId: String, status: String) = MobileHttpResult(404, "")
        override suspend fun interviews() = MobileHttpResult(404, "")
        override suspend fun scheduleInterview(body: String, key: String) = MobileHttpResult(404, "")
        override suspend fun cancelInterview(id: String) = MobileHttpResult(404, "")
        override suspend fun dina() = MobileHttpResult(404, "")
        override suspend fun archive() = MobileHttpResult(404, "")
        override suspend fun importCv(filename: String, mime: String, bytes: ByteArray) =
            MobileHttpResult(404, "")
    }

    /** Every attendance read answers with the day above; every write answers as not there, because
     *  this walk only looks at the screens. */
    private fun attendanceApi(): AttendanceApi = object : AttendanceApi {
        override suspend fun month(month: String, employeeId: String?) = MobileHttpResult(404, "")
        override suspend fun day(date: String, employeeId: String?) =
            MobileHttpResult(200, attendanceDay().replace("\"2026-12-20\"", "\"" + date + "\""))
        override suspend fun myRequests() = MobileHttpResult(200, attendanceRequests())
        override suspend fun askCorrection(body: String, idempotencyKey: String) = MobileHttpResult(404, "")
        override suspend fun verifyQueue() = MobileHttpResult(404, "")
        override suspend fun decideCorrection(correctionId: String, body: String,
            idempotencyKey: String) = MobileHttpResult(404, "")
        override suspend fun setup() = MobileHttpResult(404, "")
        override suspend fun shifts() = MobileHttpResult(404, "")
        override suspend fun previewShiftAssign(shiftId: String, body: String) = MobileHttpResult(404, "")
        override suspend fun workingDays() = MobileHttpResult(404, "")
        override suspend fun directory() = MobileHttpResult(404, "")
        override suspend fun savePlace(body: String) = MobileHttpResult(404, "")
        override suspend fun archivePlace(placeId: String) = MobileHttpResult(404, "")
        override suspend fun setPin(placeId: String, body: String) = MobileHttpResult(404, "")
        override suspend fun spotStart(placeId: String) = MobileHttpResult(404, "")
        override suspend fun spotPhoto(placeId: String, body: String) = MobileHttpResult(404, "")
        override suspend fun spotPhotos(placeId: String, body: String) = MobileHttpResult(404, "")
        override suspend fun spotActivate(placeId: String, body: String) = MobileHttpResult(404, "")
        override suspend fun printedQr(placeId: String, body: String) = MobileHttpResult(404, "")
        override suspend fun previewWeek(body: String) = MobileHttpResult(404, "")
        override suspend fun saveWeek(body: String) = MobileHttpResult(404, "")
        override suspend fun shiftPeople(shiftId: String) = MobileHttpResult(404, "")
        override suspend fun assignShift(shiftId: String, body: String) = MobileHttpResult(404, "")
    }

    private fun workplaceApi(): WorkplaceApi = object : WorkplaceApi {
        override suspend fun office() = MobileHttpResult(200, officeFloor())
        override suspend fun saveRoom(body: String) = MobileHttpResult(404, "")
        override suspend fun publishLayout(body: String) = MobileHttpResult(404, "")
    }

    @Test fun attendanceDayScreen() {
        shot("13-attendance-day") {
            AttendanceDayScreen(attendanceApi(), org, "2026-12-20", null, true, {}, {}, {})
        }
    }

    @Test fun officeFloorScreen() {
        shot("14-office-floor") {
            MobileWorkplaceFloorScreen(workplaceApi(), org, {}, {}, {}, {})
        }
    }

    @Test fun hiringPipelineScreen() {
        shot("11-hiring-pipeline") { HiringFlow(hiringGateway(), org, {}, {}) }
    }

    @Test fun hiringRolesScreen() {
        shot("11-hiring-pipeline") { HiringFlow(hiringGateway(), org, {}, {}) }
        // The roles tab is a real tab in the bar, so the walk taps it the way a person would.
        val roles = testText(space.thefive.hr.R.string.mobile_hiring_tab_roles)
        compose.onNodeWithText(roles).performClick()
        compose.waitForIdle()
        Screenshot.hold(600)
        Screenshot.capture(compose, testLocale().language + "-12-hiring-roles")
    }

    @Test fun payrollHistoryScreen() {
        shot("21-payroll-history") { MobilePayrollHistory(payrollGateway(), org, {}, {}, {}) }
    }

    @Test fun payrollEmployeesScreen() {
        shot("22-payroll-people") { MobilePayrollEmployees(payrollGateway(), org, {}, {}, {}) }
    }

    @Test fun payrollPayslipsScreen() {
        shot("23-payroll-payslips") { MobilePayrollPayslips(payrollGateway(), org, {}, {}, {}, {}) }
    }

    @Test fun attendanceRequestsScreen() {
        shot("24-attendance-requests") { AttendanceRequestsScreen(attendanceApi(), org, null, {}, {}) }
    }

    @Test fun payrollHubScreen() {
        shot("09-payroll-hr") {
            MobilePayrollHub(payrollGateway(), org, onBack = {}, onSessionRejected = {})
        }
    }

    @Test fun payrollRunScreen() {
        shot("10-payroll-run") {
            MobilePayrollRun(payrollGateway(), org, "44444444-2222-4333-8444-555555555555",
                onChanged = {}, onOpenPayslips = {}, onBack = {}, onSessionRejected = {})
        }
        // The run is longer than one screen. The warning and the action row sit at the bottom, so
        // the second frame is the part a person actually acts on.
        repeat(3) {
            compose.onRoot().performTouchInput { swipeUp() }
            compose.waitForIdle()
        }
        Screenshot.hold(400)
        Screenshot.capture(compose, testLocale().language + "-10b-payroll-run-actions")
    }

    @Test fun personRecordScreen() {
        val session = session()
        shot("08-person") {
            MobilePersonRecord(peopleDocsApi(session), org, "fixture-user", personId, onBack = {},
                onSessionRejected = {})
        }
    }

    @Test fun settingsScreen() {
        shot("06-settings") {
            Lane6AccountScreen(lane6Api(session(), org, "fixture-user"), {}, {}, {}, {}, {}, {})
        }
    }
}

/** The account read lane 7 built, as the live account screen parses it. */
private fun accountData(org: String): String = JSONObject().put("orgId", org).put("role", "hr")
    .put("user", JSONObject().put("id", "fixture-user").put("name", "Fixture person")
        .put("email", "fixture@example.invalid"))
    .put("company", JSONObject().put("name", "Fixture company"))
    .put("mfa", JSONObject().put("enrolled", true))
    .put("sessions", JSONArray()
        .put(JSONObject().put("id", "session-1").put("device", "Pixel 7")
            .put("lastSeenAt", "2026-12-21T00:10:00Z").put("current", true))
        .put(JSONObject().put("id", "session-2").put("device", "Laptop")
            .put("lastSeenAt", "2026-12-20T18:00:00Z").put("current", false)))
    .toString()
