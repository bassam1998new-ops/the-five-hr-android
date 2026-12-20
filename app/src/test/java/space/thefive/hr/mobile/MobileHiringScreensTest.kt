package space.thefive.hr.mobile

import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.LayoutDirection
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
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

/** The hiring screens as pictures and as clicks, on the JVM.
 *
 * Every read goes through a gateway this test owns, so what is drawn is what the screens do with a
 * server answer — no network, no emulator. The clicks are the two writes that matter: a move, and a
 * save that refuses a band before it is sent. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class MobileHiringScreensTest {
    @get:Rule val compose = createComposeRule()
    private val org = "11111111-2222-4333-8444-555555555555"
    private val user = "fixture-user"

    @Before fun record() {
        System.setProperty("roborazzi.test.record", "true")
    }

    private class Call(val method: String, val args: List<String>)

    /** The server, as this test needs it: an answer per route, and a record of every write. */
    private class FakeGateway(
        private val board: String,
        private val roles: String = EMPTY_ROLES,
        private val links: String = EMPTY_LINKS,
        private val interviews: String = EMPTY_INTERVIEWS,
        private val dina: String = EMPTY_DINA,
        private val archive: String = EMPTY_ARCHIVE,
        private val moveStatus: Int = 200,
    ) : HiringGateway {
        val calls = mutableListOf<Call>()
        override suspend fun board() = MobileHttpResult(200, board)
        override suspend fun moveCandidate(applicationId: String, toStage: String, fromStage: String?,
            version: String?, key: String): MobileHttpResult {
            calls += Call("move", listOf(applicationId, toStage, fromStage ?: "", version ?: "", key))
            return MobileHttpResult(moveStatus, if (moveStatus == 200) "{\"ok\":true}" else "{\"movedSince\":true}")
        }
        override suspend fun archiveCandidate(candidateId: String, restore: Boolean): MobileHttpResult {
            calls += Call("archiveCandidate", listOf(candidateId, restore.toString()))
            return MobileHttpResult(200, "{\"ok\":true}")
        }
        override suspend fun roles() = MobileHttpResult(200, roles)
        override suspend fun createRole(body: String): MobileHttpResult {
            calls += Call("createRole", listOf(body))
            return MobileHttpResult(201, "{\"ok\":true}")
        }
        override suspend fun saveRole(roleId: String, body: String): MobileHttpResult {
            calls += Call("saveRole", listOf(roleId, body))
            return MobileHttpResult(200, "{\"ok\":true}")
        }
        override suspend fun roleState(roleId: String, action: String, version: String?): MobileHttpResult {
            calls += Call("roleState", listOf(roleId, action, version ?: ""))
            return MobileHttpResult(200, "{\"ok\":true}")
        }
        override suspend fun links() = MobileHttpResult(200, links)
        override suspend fun createLink(body: String): MobileHttpResult {
            calls += Call("createLink", listOf(body))
            return MobileHttpResult(201, "{\"ok\":true}")
        }
        override suspend fun setLinkStatus(linkId: String, status: String): MobileHttpResult {
            calls += Call("setLinkStatus", listOf(linkId, status))
            return MobileHttpResult(200, "{\"ok\":true}")
        }
        override suspend fun interviews() = MobileHttpResult(200, interviews)
        override suspend fun scheduleInterview(body: String, key: String): MobileHttpResult {
            calls += Call("scheduleInterview", listOf(body, key))
            return MobileHttpResult(201, "{\"ok\":true}")
        }
        override suspend fun cancelInterview(id: String): MobileHttpResult {
            calls += Call("cancelInterview", listOf(id))
            return MobileHttpResult(200, "{\"ok\":true}")
        }
        override suspend fun dina() = MobileHttpResult(200, dina)
        override suspend fun archive() = MobileHttpResult(200, archive)
        override suspend fun importCv(filename: String, mime: String, bytes: ByteArray): MobileHttpResult {
            calls += Call("importCv", listOf(filename, mime, bytes.size.toString()))
            return MobileHttpResult(201, """{"ok":true,"candidate":{"name":"Nour Adel","title":"Product designer"}}""")
        }
    }

    private fun boardJson() = JSONObject().put("allowed", true).put("reason", JSONObject.NULL)
        .put("stages", JSONArray()
            .put(JSONObject().put("key", "new").put("label", "New"))
            .put(JSONObject().put("key", "screen").put("label", "Screening"))
            .put(JSONObject().put("key", "offer").put("label", "Offer")))
        .put("candidates", JSONArray()
            .put(JSONObject().put("id", "c1").put("applicationId", "a1")
                .put("applicationVersion", "2026-12-19T09:00:00Z").put("name", "Nour Adel")
                .put("title", "Designer").put("stageKey", "new").put("stageLabel", "New")
                .put("roleId", "r1").put("roleTitle", "Product designer").put("source", "careers")
                .put("daysInStage", 4).put("match", 88))
            .put(JSONObject().put("id", "c2").put("applicationId", "a2").put("name", "Hassan Kamal")
                .put("title", "Engineer").put("stageKey", "new").put("stageLabel", "New")
                .put("roleId", "r2").put("roleTitle", "Backend engineer").put("source", "LinkedIn")
                .put("daysInStage", 2))
            .put(JSONObject().put("id", "c3").put("applicationId", "a3").put("name", "Mariam Fouad")
                .put("title", "Analyst").put("stageKey", "screen").put("stageLabel", "Screening")
                .put("roleId", "r1").put("roleTitle", "Product designer").put("source", "referral")
                .put("daysInStage", 9))
            .put(JSONObject().put("id", "c4").put("applicationId", JSONObject.NULL).put("name", "Tarek Sami")
                .put("title", "Designer").put("stageKey", JSONObject.NULL).put("stageLabel", "")
                .put("roleTitle", "").put("source", "import").put("daysInStage", JSONObject.NULL)))
        .toString()

    private fun rolesJson() = JSONObject().put("allowed", true).put("canManage", true)
        .put("roles", JSONArray()
            .put(JSONObject().put("id", "r1").put("title", "Product designer").put("state", "published")
                .put("city", "New Cairo").put("department", "Design").put("seniority", "Senior")
                .put("salaryMin", 34000).put("salaryMax", 48000).put("vacancies", 2)
                .put("applicationCount", 6).put("funnel", JSONObject().put("total", 6).put("offer", 1).put("filled", 0))
                .put("deadline", "2027-01-15").put("questionCount", 4)
                .put("description", "Own the product surface end to end, from the first sketch to the shipped flow.")
                .put("updatedAt", "2026-12-18T10:00:00Z").put("canManage", true))
            .put(JSONObject().put("id", "r2").put("title", "Backend engineer").put("state", "draft")
                .put("city", "Maadi · Cairo").put("department", "Engineering").put("seniority", "Mid")
                .put("salaryMin", 36000).put("salaryMax", 50000).put("vacancies", 1)
                .put("applicationCount", 0).put("updatedAt", "2026-12-17T10:00:00Z").put("canManage", true))
            .put(JSONObject().put("id", "r3").put("title", "Data analyst").put("state", "published")
                .put("city", "Dokki · Giza").put("department", "Finance").put("seniority", "Mid")
                .put("salaryMin", 24000).put("salaryMax", 30000).put("vacancies", 1)
                .put("applicationCount", 0).put("updatedAt", "2026-12-16T10:00:00Z").put("canManage", true)))
        .toString()

    private fun linksJson() = JSONObject().put("allowed", true).put("orgName", "The Five HR")
        .put("links", JSONArray()
            .put(JSONObject().put("id", "l1").put("roleId", "r1").put("roleTitle", "Product designer")
                .put("label", "New Cairo · walk-in").put("channel", "Walk-in").put("campaignState", "active")
                .put("effective", "active").put("publicPath", "/careers/the-five-hr/product-designer")
                .put("totalApplications", 12).put("isDefault", false))
            .put(JSONObject().put("id", "l2").put("roleId", "r1").put("roleTitle", "Product designer")
                .put("label", "Careers hub").put("channel", "Careers page").put("campaignState", "active")
                .put("effective", "expired").put("publicPath", "/careers/the-five-hr")
                .put("totalApplications", 41).put("isDefault", true)))
        .toString()

    private fun interviewsJson() = JSONObject().put("allowed", true)
        .put("items", JSONArray()
            .put(JSONObject().put("id", "i1").put("applicationId", "a1").put("candidateName", "Nour Adel")
                .put("roleTitle", "Product designer").put("kind", "HR screen")
                .put("startsAt", "2026-12-21T09:00:00Z").put("minutes", 45)
                .put("panelists", JSONArray().put("Omar Farouk").put("Mona Adel"))
                .put("status", "scheduled").put("location", "Google Meet"))
            .put(JSONObject().put("id", "i2").put("applicationId", "a3").put("candidateName", "Mariam Fouad")
                .put("roleTitle", "Product designer").put("kind", "Technical")
                .put("startsAt", "2026-12-21T09:15:00Z").put("minutes", 30)
                .put("panelists", JSONArray().put("Omar Farouk"))
                .put("status", "scheduled").put("location", "Office")))
        .toString()

    private fun dinaJson() = JSONObject().put("allowed", true)
        .put("items", JSONArray()
            .put(JSONObject().put("id", "d1").put("candidateName", "Hassan Kamal")
                .put("roleTitle", "Backend engineer").put("state", "completed").put("score", 82)
                .put("at", "2026-12-19T09:00:00Z"))
            .put(JSONObject().put("id", "d2").put("candidateName", "Mariam Fouad")
                .put("roleTitle", "Product designer").put("state", "live").put("score", JSONObject.NULL)))
        .toString()

    private fun archiveJson() = JSONObject().put("allowed", true)
        .put("candidates", JSONArray()
            .put(JSONObject().put("id", "c9").put("name", "Tarek Sami").put("roleTitle", "Designer")
                .put("archivedAt", "2026-12-01T09:00:00Z")))
        .put("roles", JSONArray()
            .put(JSONObject().put("id", "r9").put("title", "Graphic designer")
                .put("archivedAt", "2026-11-20T09:00:00Z")))
        .toString()

    private fun gateway(moveStatus: Int = 200) = FakeGateway(boardJson(), rolesJson(), linksJson(),
        interviewsJson(), dinaJson(), archiveJson(), moveStatus)

    /** The app's own theme and resources, in English, at a fixed phone size. */
    @Composable
    private fun AppTheme(arabic: Boolean = false, content: @Composable () -> Unit) {
        val context = LocalContext.current
        val base = LocalConfiguration.current
        val locale = if (arabic) Locale.forLanguageTag("ar-EG") else Locale.ENGLISH
        val local = remember(context, base, arabic) {
            context.createConfigurationContext(Configuration(base).apply {
                setLocale(locale)
                setLayoutDirection(locale)
            })
        }
        CompositionLocalProvider(
            LocalContext provides local,
            LocalConfiguration provides local.resources.configuration,
            LocalFiveHrResources provides local.resources,
            LocalFiveHrDirection provides if (arabic) LayoutDirection.Rtl else LayoutDirection.Ltr,
            androidx.compose.ui.platform.LocalLayoutDirection provides if (arabic) LayoutDirection.Rtl else LayoutDirection.Ltr,
        ) { TheFiveHrTheme(isRtlOverride = arabic, content = content) }
    }

    private fun shot(name: String, arabic: Boolean = false, screen: @Composable () -> Unit) {
        compose.setContent { AppTheme(arabic) { screen() } }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
    }

    /** A sheet lives in its own window, so the whole screen is what has to be captured. */
    private fun start(screen: @Composable () -> Unit) {
        compose.setContent { AppTheme { screen() } }
        compose.waitForIdle()
    }

    private fun capture(name: String) = captureScreenRoboImage("build/outputs/roborazzi/$name.png")

    @Test fun pipeline() {
        shot("hiring-01-pipeline") { HiringFlow(gateway(), org, {}, {}) }
    }

    @Test fun pipelineInArabic() {
        shot("hiring-01b-pipeline-ar", arabic = true) { HiringFlow(gateway(), org, {}, {}) }
    }

    @Test fun candidateDrawer() {
        start { HiringFlow(gateway(), org, {}, {}) }
        compose.onNodeWithTag("mobile-candidate-c1").performClick()
        compose.waitForIdle()
        capture("hiring-02-candidate")
    }

    @Test fun roles() {
        start { HiringFlow(gateway(), org, {}, {}) }
        compose.onNodeWithText("Roles").performClick()
        compose.waitForIdle()
        capture("hiring-03-roles")
    }

    @Test fun roleEditor() {
        start { HiringFlow(gateway(), org, {}, {}) }
        compose.onNodeWithText("Roles").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("New role").performScrollTo().performClick()
        compose.waitForIdle()
        capture("hiring-04-role-editor")
    }

    @Test fun interviews() {
        start { HiringFlow(gateway(), org, {}, {}) }
        compose.onNodeWithText("Interviews").performClick()
        compose.waitForIdle()
        capture("hiring-05-interviews")
    }

    @Test fun linksAndImport() {
        start { HiringFlow(gateway(), org, {}, {}) }
        compose.onNodeWithText("Links").performClick()
        compose.waitForIdle()
        capture("hiring-06-links")
    }

    @Test fun archive() {
        start { HiringFlow(gateway(), org, {}, {}) }
        compose.onNodeWithText("Archive").performClick()
        compose.waitForIdle()
        capture("hiring-07-archive")
    }

    @Test fun aMoveCarriesTheStageItSawAndAVersion() {
        val fake = gateway()
        compose.setContent { AppTheme { HiringFlow(fake, org, {}, {}) } }
        compose.waitForIdle()
        compose.onNodeWithTag("mobile-candidate-c1").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("mobile-move-screen").performClick()
        compose.waitForIdle()
        val move = fake.calls.firstOrNull { it.method == "move" }
        assertNotNull(move)
        assertEquals("a1", move!!.args[0])
        assertEquals("screen", move.args[1])
        assertEquals("new", move.args[2])                              // the stage the drawer saw
        assertEquals("2026-12-19T09:00:00Z", move.args[3])             // the version it read
        assertTrue(move.args[4].isNotBlank())                          // an idempotency key
    }

    @Test fun aMoveThatSomebodyElseWonSaysSo() {
        val fake = gateway(moveStatus = 409)
        compose.setContent { AppTheme { HiringFlow(fake, org, {}, {}) } }
        compose.waitForIdle()
        compose.onNodeWithTag("mobile-candidate-c1").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("mobile-move-screen").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Somebody moved this candidate first. The board is reloading.").assertExists()
    }

    @Test fun aSearchNarrowsTheBoard() {
        compose.setContent { AppTheme { HiringFlow(gateway(), org, {}, {}) } }
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Search candidates").performTextReplacement("mariam")
        compose.waitForIdle()
        compose.onNodeWithTag("mobile-candidate-c3").assertExists()
        compose.onNodeWithTag("mobile-candidate-c1").assertDoesNotExist()
    }

    @Test fun aBandWithItsFloorAboveItsCeilingIsNeverSent() {
        val fake = gateway()
        compose.setContent { AppTheme { HiringFlow(fake, org, {}, {}) } }
        compose.waitForIdle()
        compose.onNodeWithText("Roles").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("New role").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Job title").performTextReplacement("Designer")
        compose.onNodeWithContentDescription("Band min").performTextReplacement("50000")
        compose.onNodeWithContentDescription("Band max").performTextReplacement("30000")
        compose.onNodeWithText("Create role").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("The band min is above its max.").assertExists()
        assertTrue(fake.calls.none { it.method == "createRole" })
    }
}

private const val EMPTY_ROLES = "{\"allowed\":true,\"canManage\":true,\"roles\":[]}"
private const val EMPTY_LINKS = "{\"allowed\":true,\"orgName\":\"\",\"links\":[]}"
private const val EMPTY_INTERVIEWS = "{\"allowed\":true,\"items\":[]}"
private const val EMPTY_DINA = "{\"allowed\":true,\"items\":[]}"
private const val EMPTY_ARCHIVE = "{\"allowed\":true,\"candidates\":[],\"roles\":[]}"
